package com.projectlethe.app

import com.projectlethe.app.core.LetheException
import com.projectlethe.app.core.Crypto
import com.projectlethe.app.core.SoftwareIdentity
import com.projectlethe.app.core.wipe
import com.projectlethe.app.core.v2.AotbcInput
import com.projectlethe.app.core.v2.CompleteOutcomeV3
import com.projectlethe.app.core.v2.InMemoryTapFieldV2
import com.projectlethe.app.core.v2.IssuerV2
import com.projectlethe.app.core.v2.KeysV2
import com.projectlethe.app.core.v2.LetheDeviceV2
import com.projectlethe.app.core.v2.PolicyV2
import com.projectlethe.app.core.v2.ReceiveOutcomeV3
import com.projectlethe.app.link.Frame
import com.projectlethe.app.link.FrameChannel
import com.projectlethe.app.link.FrameType
import com.projectlethe.app.link.RealSessionV2
import com.projectlethe.app.link.ReceivedPackageV2
import com.projectlethe.app.link.SenderConfigV2
import com.projectlethe.app.link.SessionIdentityV2
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.charset.StandardCharsets
import java.util.concurrent.ExecutionException
import java.util.concurrent.Executors
import java.util.concurrent.Future
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

/**
 * JVM lifecycle tests for the real v2/v3 session engine: one session object and
 * one connection may carry exactly one transfer, abandoned AOTBC extra-round
 * handshakes are aborted and wiped, and the sender-side replay memory rejects
 * a Tap2 reused across sessions.
 */
class RealSessionHardeningTest {
    private val work = File(System.getProperty("java.io.tmpdir") ?: ".", "lethe-session-hardening-tests")
    private val strong = AotbcInput(420.0, 0.02, 0, true)
    private val weak = AotbcInput(3000.0, 0.5, 3, true)

    private class MemoryChannel : FrameChannel {
        val inbound = LinkedBlockingQueue<Frame>()
        var peer: MemoryChannel? = null
        @Volatile
        private var closed = false

        override fun send(type: Int, payload: ByteArray) {
            if (closed) throw java.io.IOException("channel closed")
            peer?.inbound?.put(Frame(type, payload.copyOf()))
        }

        override fun receive(): Frame {
            val frame = inbound.poll(30, TimeUnit.SECONDS) ?: throw java.io.IOException("receive timeout")
            if (frame.type == FrameType.ERROR) throw java.io.IOException("peer closed the link")
            return frame
        }

        override fun close() {
            if (closed) return
            closed = true
            peer?.inbound?.offer(Frame(FrameType.ERROR, "closed".toByteArray(StandardCharsets.UTF_8)))
        }
    }

    private class InterceptingChannel(
        private val delegate: FrameChannel,
        private val onSend: (Int, ByteArray) -> ByteArray
    ) : FrameChannel {
        override fun send(type: Int, payload: ByteArray) {
            delegate.send(type, onSend(type, payload))
        }

        override fun receive(): Frame = delegate.receive()

        override fun close() = delegate.close()
    }

    private data class Outcome(
        val sender: ReceivedPackageV2?,
        val receiver: ReceivedPackageV2?,
        val senderError: Throwable?,
        val receiverError: Throwable?,
        val senderSession: RealSessionV2,
        val receiverSession: RealSessionV2,
        val senderChannel: MemoryChannel,
        val receiverChannel: MemoryChannel
    )

    private fun pair(): Pair<MemoryChannel, MemoryChannel> {
        val a = MemoryChannel()
        val b = MemoryChannel()
        a.peer = b
        b.peer = a
        return a to b
    }

    private fun identity(name: String): SessionIdentityV2 {
        val signer = SoftwareIdentity.generate()
        val ring = IssuerV2.provisionRing(signer.publicKey, "recovery-$name")
        return SessionIdentityV2(name, signer, ring, IssuerV2.publicKey)
    }

    private fun sourceFile(name: String, text: String): File {
        work.mkdirs()
        val dir = File(work, "src-${System.nanoTime()}").apply { mkdirs() }
        return File(dir, name).apply { writeText(text, StandardCharsets.UTF_8) }
    }

    private fun await(future: Future<*>): Throwable? = try {
        future.get(45, TimeUnit.SECONDS)
        null
    } catch (e: ExecutionException) {
        e.cause ?: e
    } catch (e: Throwable) {
        e
    }

    private fun senderConfig(
        source: File,
        peerRing: com.projectlethe.app.core.Ring,
        sessionId: ByteArray = Crypto.randomBytes(16)
    ) = SenderConfigV2(
        sourceFile = source,
        displayName = source.name,
        mimeType = "text/plain",
        originalSize = source.length(),
        policy = PolicyV2(maxViews = 1, recipient = "@peer", recipientPub = "*"),
        expectedPeerRing = peerRing,
        expectedPeerName = "bravo",
        aotbc = strong,
        sessionId = sessionId
    )

    private fun runSession(
        alpha: SessionIdentityV2,
        bravo: SessionIdentityV2,
        source: File,
        senderSession: RealSessionV2? = null,
        receiverSession: RealSessionV2? = null,
        senderOnReplayMemory: (List<String>) -> Unit = {},
        receiverWrap: ((FrameChannel) -> FrameChannel)? = null,
        clock: () -> Long = { System.currentTimeMillis() / 1000L },
        sessionId: ByteArray = Crypto.randomBytes(16)
    ): Outcome {
        val (sendRaw, receiveRaw) = pair()
        val receiverChannel = receiverWrap?.invoke(receiveRaw) ?: receiveRaw
        val sender = senderSession ?: RealSessionV2(alpha, clock = clock, onReplayMemory = senderOnReplayMemory)
        val receiver = receiverSession ?: RealSessionV2(bravo, clock = clock)
        val executor = Executors.newFixedThreadPool(2)
        try {
            val senderTask = executor.submit<ReceivedPackageV2> {
                try {
                    sender.runSender(sendRaw, senderConfig(source, bravo.ring, sessionId))
                } finally {
                    runCatching { sendRaw.close() }
                    runCatching { receiveRaw.close() }
                }
            }
            val receiverTask = executor.submit<ReceivedPackageV2> {
                try {
                    receiver.runReceiver(
                        receiverChannel,
                        alpha.ring,
                        null,
                        strong,
                        File(work, "rx-${System.nanoTime()}").apply { mkdirs() }
                    )
                } finally {
                    runCatching { sendRaw.close() }
                    runCatching { receiveRaw.close() }
                }
            }
            val senderError = await(senderTask)
            val receiverError = await(receiverTask)
            val sent = if (senderError == null) senderTask.get(1, TimeUnit.SECONDS) else null
            val received = if (receiverError == null) receiverTask.get(1, TimeUnit.SECONDS) else null
            return Outcome(sent, received, senderError, receiverError, sender, receiver, sendRaw, receiveRaw)
        } finally {
            executor.shutdownNow()
        }
    }

    @Test
    fun oneSessionObjectAndOneConnectionCannotCarryASecondTransfer() {
        val source = sourceFile("single-use.txt", "one session, one file ".repeat(400))
        val alpha = identity("alpha")
        val bravo = identity("bravo")
        val senderSession = RealSessionV2(alpha)
        val receiverSession = RealSessionV2(bravo)
        val outcome = runSession(
            alpha, bravo, source,
            senderSession = senderSession,
            receiverSession = receiverSession
        )
        try {
            assertNull("first sender must succeed: ${outcome.senderError?.message}", outcome.senderError)
            assertNull("first receiver must succeed: ${outcome.receiverError?.message}", outcome.receiverError)
            assertNotNull(outcome.sender)
            assertNotNull(outcome.receiver)

            // Same sender object, fresh connection: the session object is spent.
            val (freshSend, freshReceive) = pair()
            val senderReuse = assertThrows(LetheException.HandshakeError::class.java) {
                senderSession.runSender(freshSend, senderConfig(source, bravo.ring))
            }
            assertTrue(
                "reuse should be rejected as an already-run session, got: ${senderReuse.message}",
                senderReuse.message?.contains("already run") == true
            )
            runCatching { freshSend.close() }
            runCatching { freshReceive.close() }

            // Same receiver object, fresh connection: the session object is spent.
            val (freshRecv, freshSender) = pair()
            val receiverReuse = assertThrows(LetheException.HandshakeError::class.java) {
                receiverSession.runReceiver(
                    freshRecv,
                    alpha.ring,
                    null,
                    strong,
                    File(work, "rx-reuse-${System.nanoTime()}").apply { mkdirs() }
                )
            }
            assertTrue(
                "reuse should be rejected as an already-run session, got: ${receiverReuse.message}",
                receiverReuse.message?.contains("already run") == true
            )
            runCatching { freshRecv.close() }
            runCatching { freshSender.close() }

            // A brand-new session object over the connection that already
            // carried the first transfer is rejected before any bytes are sent.
            val replacement = RealSessionV2(alpha)
            val channelReuse = assertThrows(LetheException.HandshakeError::class.java) {
                replacement.runSender(outcome.senderChannel, senderConfig(source, bravo.ring))
            }
            assertTrue(
                "connection reuse should be rejected, got: ${channelReuse.message}",
                channelReuse.message?.contains("already carried") == true
            )
        } finally {
            outcome.receiver?.let {
                wipe(it.masterKey, it.manifestKey)
                it.ciphertextFile?.delete()
                it.ciphertextFile?.parentFile?.deleteRecursively()
            }
            source.parentFile?.deleteRecursively()
        }
    }

    @Test
    fun abandonedAotbcExtraRoundIsClearedAndEphemeralWiped() {
        val alpha = identity("alpha")
        val bravo = identity("bravo")
        try {
            // Receiver-side pending extra: Tap1 is weak, so the receiver must
            // keep its ephemeral alive until the sender answers the extra round.
            val field = InMemoryTapFieldV2()
            val sender = LetheDeviceV2("alpha", alpha.signer, alpha.ring, alpha.issuerPub, requireTera = true)
            val receiver = LetheDeviceV2("bravo", bravo.signer, bravo.ring, bravo.issuerPub, requireTera = true)
            sender.bootstrapTap(field, "bravo", aotbc = weak)
            val received = receiver.receiveTapV3(field, aotbc = strong)
            assertTrue(received is ReceiveOutcomeV3.ExtraRequired)
            assertTrue("receiver must hold a pending extra handshake", receiver.requiresExtra)
            receiver.abortHandshake()
            assertFalse("abort must clear the pending extra handshake", receiver.requiresExtra)
            assertThrows(LetheException.HandshakeError::class.java) {
                receiver.completeExtraHandshake()
            }

            // Sender-side pending extra: Tap2 is weak, so the sender keeps its
            // original boot ephemeral in the pending state.
            val field2 = InMemoryTapFieldV2()
            val sender2 = LetheDeviceV2("alpha", alpha.signer, alpha.ring, alpha.issuerPub, requireTera = true)
            val receiver2 = LetheDeviceV2("bravo", bravo.signer, bravo.ring, bravo.issuerPub, requireTera = true)
            val boot = sender2.bootstrapTap(field2, "bravo", aotbc = strong)
            val received2 = receiver2.receiveTapV3(field2, aotbc = weak)
            assertTrue(received2 is ReceiveOutcomeV3.ExtraRequired)
            val completion = sender2.completeHandshakeV3(field2, boot.ephemeral, boot.message)
            assertTrue(completion is CompleteOutcomeV3.ExtraRequired)
            assertTrue(sender2.requiresExtra)
            assertFalse(
                "the sender ephemeral must stay usable while the extra round is pending",
                boot.ephemeral.privateKey.all { it == 0.toByte() }
            )
            sender2.abortHandshake()
            assertFalse("abort must clear the sender's pending extra handshake", sender2.requiresExtra)
            assertTrue(
                "abort must wipe the pending handshake ephemeral private key",
                boot.ephemeral.privateKey.all { it == 0.toByte() }
            )
            assertThrows(LetheException.HandshakeError::class.java) {
                sender2.completeExtraHandshake()
            }
            receiver2.abortHandshake()
        } finally {
            // No files are created by these core-only handshakes.
        }
    }

    @Test
    fun replayedTap2AcrossSessionsRejectedBeforeAnyFlight() {
        val fixedNow = 1790000000L
        val source = sourceFile("replay-tap2.txt", "sender replay memory test ".repeat(100))
        val alpha = identity("alpha")
        val bravo = identity("bravo")
        val sessionId = ByteArray(16) { (it + 1).toByte() }
        var capturedTap2: ByteArray? = null
        var senderMemory: List<String> = emptyList()
        val first = runSession(
            alpha, bravo, source,
            senderOnReplayMemory = { senderMemory = it },
            clock = { fixedNow },
            sessionId = sessionId,
            receiverWrap = { raw ->
                InterceptingChannel(raw) { type, payload ->
                    if (type == FrameType.TAP) {
                        val obj = JSONObject(String(payload, StandardCharsets.UTF_8))
                        if (obj.optString("tag") == "tap2") capturedTap2 = payload.copyOf()
                    }
                    payload
                }
            }
        )
        try {
            assertNull("first sender must succeed: ${first.senderError?.message}", first.senderError)
            assertNull("first receiver must succeed: ${first.receiverError?.message}", first.receiverError)
            assertNotNull("first session Tap2 must be captured", capturedTap2)
            assertTrue("sender replay memory must record the Tap2 nonce", senderMemory.isNotEmpty())
            first.receiver?.let {
                wipe(it.masterKey, it.manifestKey)
                it.ciphertextFile?.delete()
                it.ciphertextFile?.parentFile?.deleteRecursively()
            }

            // New sender session with the persisted replay snapshot, but a fake
            // receiver that only replays the previously captured signed Tap2.
            val (sendRaw, fakeRaw) = pair()
            val executor = Executors.newFixedThreadPool(2)
            try {
                val senderSession = RealSessionV2(
                    alpha,
                    clock = { fixedNow },
                    replaySnapshot = senderMemory
                )
                val senderTask = executor.submit<ReceivedPackageV2> {
                    try {
                        senderSession.runSender(
                            sendRaw,
                            SenderConfigV2(
                                sourceFile = source,
                                displayName = source.name,
                                mimeType = "text/plain",
                                originalSize = source.length(),
                                policy = PolicyV2(maxViews = 1, recipient = "@peer", recipientPub = "*"),
                                expectedPeerRing = bravo.ring,
                                expectedPeerName = "bravo",
                                aotbc = strong,
                                sessionId = sessionId
                            )
                        )
                    } finally {
                        runCatching { sendRaw.close() }
                        runCatching { fakeRaw.close() }
                    }
                }
                val hello = fakeRaw.receive()
                assertEquals(FrameType.HELLO, hello.type)
                val ready = JSONObject()
                    .put("v", 2)
                    .put("role", "receiver")
                    .put("name", "bravo")
                    .put("device_pub", bravo.signer.publicKey.joinToString("") { "%02x".format(it) })
                    .put("nonce", "11".repeat(16))
                    .put("ts", fixedNow)
                fakeRaw.send(FrameType.READY, ready.toString().toByteArray(StandardCharsets.UTF_8))
                val tap1 = fakeRaw.receive()
                assertEquals(FrameType.TAP, tap1.type)
                assertEquals("tap1", JSONObject(String(tap1.payload, StandardCharsets.UTF_8)).optString("tag"))
                fakeRaw.send(FrameType.TAP, capturedTap2!!)

                val failure = await(senderTask)
                assertNotNull("replayed Tap2 must be rejected", failure)
                assertTrue("expected HandshakeError, got: $failure", failure is LetheException.HandshakeError)
                assertTrue(
                    "a replayed Tap2 must fail the fresh transcript binding or the replay memory, got: ${failure?.message}",
                    failure?.message?.contains("replay") == true || failure?.message?.contains("challenge") == true
                )
            } finally {
                executor.shutdownNow()
                runCatching { sendRaw.close() }
                runCatching { fakeRaw.close() }
            }
        } finally {
            source.parentFile?.deleteRecursively()
        }
    }

    @Test
    fun senderReplayMemoryRejectsOldTap2WhenTheTranscriptIsReused() {
        val alpha = identity("alpha")
        val bravo = identity("bravo")
        val field = InMemoryTapFieldV2()
        val sender = LetheDeviceV2("alpha", alpha.signer, alpha.ring, alpha.issuerPub, requireTera = true)
        val receiver = LetheDeviceV2("bravo", bravo.signer, bravo.ring, bravo.issuerPub, requireTera = true)
        val boot = sender.bootstrapTap(field, "bravo", aotbc = strong)
        val received = receiver.receiveTapV3(field, aotbc = strong)
        assertTrue(received is ReceiveOutcomeV3.Completed)
        val tap2 = field.take("tap2")
        val completed = sender.completeHandshakeV3(field, boot.ephemeral, boot.message)
        assertTrue(completed is CompleteOutcomeV3.Completed)
        try {
            val senderMemory = sender.replayMemory
            assertTrue("sender must remember the audited Tap2 nonce", senderMemory.isNotEmpty())

            // A new sender session loaded from the persisted snapshot sees the
            // same session/challenge transcript. The old signed Tap2 passes the
            // transcript checks, so only the replay memory can reject it.
            val sender2 = LetheDeviceV2(
                "alpha",
                alpha.signer,
                alpha.ring,
                alpha.issuerPub,
                replaySnapshot = senderMemory,
                requireTera = true
            )
            val freshEphemeral = KeysV2.newEphemeral()
            val failure = assertThrows(LetheException.HandshakeError::class.java) {
                sender2.completeHandshakeV3(
                    InMemoryTapFieldV2().apply { put(tap2) },
                    freshEphemeral,
                    boot.message
                )
            }
            assertTrue(
                "rejection should name the replay, got: ${failure.message}",
                failure.message?.contains("replay") == true
            )
            assertTrue(
                "failed handshake must wipe its fresh ephemeral private key",
                freshEphemeral.privateKey.all { it == 0.toByte() }
            )
        } finally {
            (completed as CompleteOutcomeV3.Completed).result.keys.wiped()
            (received as ReceiveOutcomeV3.Completed).result.keys.wiped()
        }
    }
}

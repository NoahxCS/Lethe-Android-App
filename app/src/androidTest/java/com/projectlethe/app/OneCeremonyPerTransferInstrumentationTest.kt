package com.projectlethe.app

import android.os.SystemClock
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.projectlethe.app.core.Ring
import com.projectlethe.app.core.SoftwareIdentity
import com.projectlethe.app.core.v2.AotbcInput
import com.projectlethe.app.core.v2.TeraV2
import com.projectlethe.app.data.PocIssuer
import com.projectlethe.app.ui.LetheUiState
import com.projectlethe.app.ui.LetheViewModel
import com.projectlethe.app.ui.TransferStage
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.atomic.AtomicReference

/**
 * Product-level one-pin-per-transfer lifecycle through the real [LetheViewModel].
 *
 * The pure JVM tests cover [com.projectlethe.app.domain.CeremonyGrant] and
 * `TransferUi.withCeremonyConsumed()` in isolation. This instrumentation test
 * drives the ViewModel itself on the API 34 emulator against the real app
 * container (identity, ring, TERA store, AOTBC gates) and proves that:
 *
 *  - a start attempted before the own-ring TERA attestation is refused and does
 *    NOT spend the pin;
 *  - the start consumes the pin synchronously, before any peer connects, and
 *    wipes the visible peer pin fields;
 *  - a cancelled listening session leaves the pin consumed and cannot be reused
 *    by a second start;
 *  - a failed session (a non-LETHE TCP peer connects and hangs up) also burns
 *    the pin and cannot be reused;
 *  - a fresh NFC read creates a new unconsumed pin that authorises exactly one
 *    further attempt.
 *
 * Sockets bind to ports picked by the test from the OS ephemeral range so a
 * busy default port cannot make the lifecycle assertions flaky.
 */
@RunWith(AndroidJUnit4::class)
class OneCeremonyPerTransferInstrumentationTest {
    private lateinit var app: LetheApp
    private lateinit var vm: LetheViewModel

    private data class PeerCeremony(
        val ring: Ring,
        val tera: ByteArray,
        val aotbc: AotbcInput,
        val counter: Long
    )

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext<LetheApp>()
        ensureUsableDebugDevice()
        vm = onMain { LetheViewModel(app) }
        awaitState(BOOTSTRAP_TIMEOUT_MS, "initial device bootstrap") {
            !it.loading && (it.identity != null || it.fatalError != null)
        }
        val boot = vm.ui.value
        assertNull("Device bootstrap failed: ${boot.fatalError}", boot.fatalError)
        assertNotNull("Device identity must be available", boot.identity)
        assertNotNull("A ring must be provisioned in the debug factory build", boot.ring)
    }

    /**
     * Other instrumentation tests in the same run rotate the device identity
     * or delete its Keystore alias. This lifecycle test must be independent of
     * test order, so repair the stored ring (or, if the identity backing key is
     * gone, explicitly reset the debug identity) before bootstrapping.
     */
    private fun ensureUsableDebugDevice() {
        if (runCatching { app.container.device() }.isSuccess) return
        if (runCatching { app.container.repairRing() }.isSuccess) return
        runCatching { app.container.resetIdentity() }
    }

    @After
    fun tearDown() {
        if (::vm.isInitialized) {
            onMain { runCatching { vm.cancelTransfer() } }
        }
    }

    @Test
    fun onePinAuthorisesOneAttemptAndCancelledAttemptBurnsIt() {
        val peer = newPeerCeremony()
        val (firstPort, secondPort) = freePorts(2)

        onMain {
            vm.setPort(firstPort.toString())
            vm.pinPeerRingV2(peer.ring, peer.tera, peer.aotbc)
        }
        val pinned = vm.ui.value.transfer
        assertNotNull("A verified NFC read must expose the pinned peer ring", pinned.peerRing)
        assertArrayEquals(
            "The pinned ring must be the verified peer ring",
            peer.ring.pack(),
            pinned.peerRing!!.pack()
        )
        assertEquals(peer.counter, pinned.peerTeraCounter)
        assertEquals(firstPort.toString(), pinned.port)
        assertFalse("A fresh pin must be unconsumed", pinned.pinConsumed)
        assertFalse("A fresh pin must not carry an earlier own-ring attestation", pinned.ownAttestedSincePin)
        assertFalse("A 300 ms / 0.02 motion tap must pass the AOTBC gate without an extra round", pinned.extraRequired)
        assertNull("Pinning a verified ring must not leave a transfer error", pinned.error)

        // Starting before the own-ring attestation must be refused and must not spend the pin.
        val refused = onMain {
            vm.startManualHost()
            vm.ui.value
        }
        assertFalse("Attestation refusal must not consume the pin", refused.transfer.pinConsumed)
        assertNotNull("Attestation refusal must keep the pinned ring visible", refused.transfer.peerRing)
        assertFalse("Attestation refusal must not start a session", refused.transfer.running)
        assertEquals(
            "Attestation refusal must leave the transfer idle",
            TransferStage.IDLE,
            refused.transfer.stage
        )
        assertTrue(
            "Attestation refusal should point at the own-TERA gate, got: ${refused.notice?.text}",
            refused.notice?.isError == true && refused.notice?.text?.contains("Attest your ring") == true
        )

        val attested = onMain {
            vm.onOwnTeraCounterUpdated(1L)
            vm.ui.value
        }
        assertTrue("Own TERA attestation after the pin must open the gate", attested.transfer.ownAttestedSincePin)
        assertEquals(1L, attested.teraCounter)
        assertFalse("Attestation itself must not consume the pin", attested.transfer.pinConsumed)
        assertNotNull("Attestation itself must not clear the pin", attested.transfer.peerRing)

        // The ViewModel spends the ceremony at session start, not at completion.
        val started = onMain {
            vm.startManualHost()
            vm.ui.value
        }
        assertTrue("startManualHost must mark the pin consumed", started.transfer.pinConsumed)
        assertNull("startManualHost must clear the visible peer ring", started.transfer.peerRing)
        assertNull(started.transfer.peerTeraCounter)
        assertNull(started.transfer.peerAotbc)
        assertFalse(started.transfer.ownAttestedSincePin)

        val waiting = awaitState(8_000, "manual host listening") {
            it.transfer.running &&
                it.transfer.stage == TransferStage.WAITING &&
                it.transfer.pinConsumed &&
                it.transfer.peerRing == null
        }
        assertEquals(firstPort.toString(), waiting.transfer.port)
        assertNull("A listening transfer must not carry a visible peer pin", waiting.transfer.peerRing)
        assertNull("A listening transfer should have no error: ${waiting.transfer.error}", waiting.transfer.error)

        // Let the server socket open and accept() block, then cancel the listening session.
        SystemClock.sleep(300)
        val beforeCancel = vm.ui.value.transfer
        assertTrue(
            "Host must still be listening before cancel (error=${beforeCancel.error})",
            beforeCancel.running
        )

        onMain { vm.cancelTransfer() }
        // The cancelled session may surface its terminal state asynchronously.
        awaitState(3_000, "cancelled host to settle") {
            !it.transfer.running && it.transfer.stage != TransferStage.WAITING &&
                it.transfer.stage != TransferStage.CONNECTING &&
                it.transfer.stage != TransferStage.HANDSHAKING &&
                it.transfer.stage != TransferStage.TRANSFERRING
        }
        SystemClock.sleep(400)
        val cancelled = vm.ui.value.transfer
        assertTrue("A cancelled attempt must leave the pin consumed", cancelled.pinConsumed)
        assertNull("A cancelled attempt must not restore the peer pin", cancelled.peerRing)
        assertNull(cancelled.peerTeraCounter)
        assertNull(cancelled.peerAotbc)
        assertFalse("A cancelled attempt must not leave a running session", cancelled.running)
        assertFalse(cancelled.ownAttestedSincePin)

        // Reusing the consumed pin must be refused without starting a session.
        val reused = onMain {
            vm.startManualHost()
            vm.ui.value
        }
        assertTrue("The consumed pin must stay consumed", reused.transfer.pinConsumed)
        assertNull("A refused reuse must not expose a peer pin", reused.transfer.peerRing)
        assertFalse("A refused reuse must not start a session", reused.transfer.running)
        assertTrue(
            "Refused reuse should send the user back to NFC, got: ${reused.notice?.text}",
            reused.notice?.isError == true && reused.notice?.text?.contains("Read the other phone's ring") == true
        )
        SystemClock.sleep(300)
        val stillIdle = vm.ui.value.transfer
        assertFalse("No new session may start without a fresh pin", stillIdle.running)
        assertTrue(
            "A refused reuse must not enter a session stage: ${stillIdle.stage}",
            stillIdle.stage != TransferStage.WAITING &&
                stillIdle.stage != TransferStage.CONNECTING &&
                stillIdle.stage != TransferStage.HANDSHAKING &&
                stillIdle.stage != TransferStage.TRANSFERRING
        )
        assertTrue(stillIdle.pinConsumed)
        assertNull(stillIdle.peerRing)

        // A fresh physical ring read creates a new, unconsumed one-shot pin.
        val repinned = onMain {
            vm.setPort(secondPort.toString())
            vm.pinPeerRingV2(peer.ring, peer.tera, peer.aotbc)
            vm.ui.value
        }
        assertNotNull("A fresh ring read must re-pin the peer", repinned.transfer.peerRing)
        assertFalse("A fresh ring read must create an unconsumed pin", repinned.transfer.pinConsumed)
        assertFalse("A fresh ring read must require its own attestation", repinned.transfer.ownAttestedSincePin)
        assertEquals(secondPort.toString(), repinned.transfer.port)
        SystemClock.sleep(200)
        assertFalse(
            "The fresh pin must survive any late cleanup from the cancelled attempt",
            vm.ui.value.transfer.pinConsumed
        )
        assertNotNull(vm.ui.value.transfer.peerRing)

        // The fresh pin authorises exactly one further attempt and is spent on that start too.
        onMain { vm.onOwnTeraCounterUpdated(2L) }
        val secondStarted = onMain {
            vm.startManualHost()
            vm.ui.value
        }
        assertTrue("The second pin must be consumed by the second start", secondStarted.transfer.pinConsumed)
        assertNull(secondStarted.transfer.peerRing)
        val secondWaiting = awaitState(8_000, "second manual host listening") {
            it.transfer.running && it.transfer.stage == TransferStage.WAITING && it.transfer.pinConsumed
        }
        assertEquals(secondPort.toString(), secondWaiting.transfer.port)
        SystemClock.sleep(300)
        onMain { vm.cancelTransfer() }
        awaitState(3_000, "second cancelled host to settle") {
            !it.transfer.running && it.transfer.stage != TransferStage.WAITING
        }
        val afterSecond = vm.ui.value.transfer
        assertTrue("The second attempt must end with its pin consumed", afterSecond.pinConsumed)
        assertNull(afterSecond.peerRing)
        assertFalse(afterSecond.running)
    }

    @Test
    fun failedTransferAttemptStillBurnsPinAndRejectsReuse() {
        val peer = newPeerCeremony()
        val port = freePorts(1).single()

        onMain {
            vm.setPort(port.toString())
            vm.pinPeerRingV2(peer.ring, peer.tera, peer.aotbc)
        }
        onMain { vm.onOwnTeraCounterUpdated(1L) }
        val started = onMain {
            vm.startManualHost()
            vm.ui.value
        }
        assertTrue("Starting the host must consume the pin", started.transfer.pinConsumed)
        assertNull(started.transfer.peerRing)

        awaitState(8_000, "manual host listening") {
            it.transfer.running && it.transfer.stage == TransferStage.WAITING && it.transfer.pinConsumed
        }

        // A non-LETHE TCP peer connects and immediately hangs up: accept() returns,
        // the handshake fails, and the ViewModel must fail closed and burn the pin.
        connectToPort(port).close()
        val failed = awaitState(10_000, "session failure after the non-LETHE peer hung up") {
            !it.transfer.running && it.transfer.stage == TransferStage.FAILED
        }
        assertTrue("A failed attempt must keep the pin consumed", failed.transfer.pinConsumed)
        assertNull("A failed attempt must not expose a reusable peer pin", failed.transfer.peerRing)
        assertNotNull("A failed attempt must surface an error", failed.transfer.error)
        assertFalse(failed.transfer.ownAttestedSincePin)

        val reused = onMain {
            vm.startManualHost()
            vm.ui.value
        }
        assertTrue(
            "Reuse after failure must remain refused",
            reused.transfer.pinConsumed && reused.transfer.peerRing == null
        )
        assertFalse("Reuse after failure must not start a session", reused.transfer.running)
        assertTrue(
            "Reuse after failure should send the user back to NFC, got: ${reused.notice?.text}",
            reused.notice?.isError == true && reused.notice?.text?.contains("Read the other phone's ring") == true
        )
    }

    // ------------------------------------------------------------- helpers

    private fun newPeerCeremony(counter: Long = 1L): PeerCeremony {
        val peer = SoftwareIdentity.generate()
        val ring = PocIssuer.provisionRing(peer.publicKey, "one-ceremony-test")
        return PeerCeremony(
            ring = ring,
            tera = TeraV2.createRecord(ring, peer, counter),
            aotbc = AotbcInput(300.0, 0.02, 0, true),
            counter = counter
        )
    }

    /** Pick [count] distinct currently-free ports from the OS ephemeral range. */
    private fun freePorts(count: Int): List<Int> {
        val sockets = List(count) { ServerSocket(0) }
        return try {
            sockets.map { it.localPort }
        } finally {
            sockets.forEach { runCatching { it.close() } }
        }
    }

    private fun connectToPort(port: Int, timeoutMs: Long = 5_000): Socket {
        val deadline = SystemClock.uptimeMillis() + timeoutMs
        var lastError: Exception? = null
        while (SystemClock.uptimeMillis() < deadline) {
            val socket = Socket()
            try {
                socket.connect(InetSocketAddress("127.0.0.1", port), 250)
                return socket
            } catch (e: Exception) {
                lastError = e
                runCatching { socket.close() }
                SystemClock.sleep(25)
            }
        }
        throw AssertionError(
            "Timed out connecting to the host listener on 127.0.0.1:$port: ${lastError?.message}",
            lastError
        )
    }

    private fun <T> onMain(block: () -> T): T {
        val result = AtomicReference<T>()
        val failure = AtomicReference<Throwable>()
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            try {
                result.set(block())
            } catch (t: Throwable) {
                failure.set(t)
            }
        }
        failure.get()?.let { throw it }
        return result.get()
    }

    private fun awaitState(
        timeoutMs: Long,
        description: String,
        predicate: (LetheUiState) -> Boolean
    ): LetheUiState {
        val deadline = SystemClock.uptimeMillis() + timeoutMs
        while (true) {
            val state = vm.ui.value
            if (predicate(state)) return state
            if (SystemClock.uptimeMillis() >= deadline) {
                fail("Timed out after $timeoutMs ms waiting for $description; ${describe(state)}")
            }
            SystemClock.sleep(25)
        }
    }

    private fun describe(state: LetheUiState): String {
        val t = state.transfer
        return "stage=${t.stage}, running=${t.running}, pinConsumed=${t.pinConsumed}, " +
            "peerPinned=${t.peerRing != null}, peerTeraCounter=${t.peerTeraCounter}, " +
            "ownAttestedSincePin=${t.ownAttestedSincePin}, error=${t.error}, " +
            "notice=${state.notice?.text}, loading=${state.loading}, fatalError=${state.fatalError}"
    }

    companion object {
        private const val BOOTSTRAP_TIMEOUT_MS = 20_000L
    }
}

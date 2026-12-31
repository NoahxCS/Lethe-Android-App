package com.noahx.lethe.domain

import com.noahx.lethe.core.Crypto
import com.noahx.lethe.core.InMemoryTapField
import com.noahx.lethe.core.LetheDevice
import com.noahx.lethe.core.LetheException
import com.noahx.lethe.core.Policy
import com.noahx.lethe.core.Ring
import com.noahx.lethe.core.SoftwareIdentity
import com.noahx.lethe.core.constantTimeEquals
import com.noahx.lethe.core.sha256
import com.noahx.lethe.core.toHex
import com.noahx.lethe.core.wipe
import com.noahx.lethe.data.CreatePackageInput
import com.noahx.lethe.data.CreatedPackage
import com.noahx.lethe.data.DeviceIdentity
import com.noahx.lethe.data.PocIssuer
import com.noahx.lethe.data.ReplayStore
import com.noahx.lethe.data.VaultStore
import java.io.File
import java.util.Locale
import java.util.UUID

enum class PhaseStatus(val label: String) {
    COMPLETE("Complete"),
    FAILED("Failed"),
    PENDING("Pending"),
    SKIPPED("Skipped")
}

data class PhaseResult(
    val phase: Int,
    val title: String,
    val subtitle: String,
    val lines: List<Pair<String, String>>,
    val durationMs: Long,
    val status: PhaseStatus
)

data class CeremonyOptions(
    val sourceFile: File,
    val displayName: String,
    val mimeType: String?,
    val originalSize: Long,
    val maxViews: Int,
    val expirySeconds: Long?,
    val note: String,
    val trustScore: Double,
    val senderClockSkewSeconds: Long
)

data class CeremonyOutcome(
    val success: Boolean,
    val steps: List<PhaseResult>,
    val packageId: String? = null,
    val error: String? = null,
    val errorPhase: Int? = null,
    val created: CreatedPackage? = null,
    val keyFingerprint: String? = null
)

/**
 * Runs one complete LETHE ceremony on this device.
 *
 * Alpha is the real, Keystore-backed device identity and its persistent ring.
 * Bravo is a virtual peer generated fresh for this ceremony with a software
 * Ed25519 key and its own POC-issuer ring. The NFC field and flight are
 * simulated in-process (the paper's PC prototype makes the same stand-in);
 * all cryptographic primitives, wire formats, policy, and erasure are real.
 *
 * Phases 1-8 run here. Phase 9 is armed by the wrapping KeySlot and completes
 * when the package is opened once in the vault / ceremony screen.
 */
class CeremonyRunner(
    private val identity: DeviceIdentity,
    private val ring: Ring,
    private val replayStore: ReplayStore,
    private val vaultStore: VaultStore,
    private val log: (String, String) -> Unit = { _, _ -> },
    private val clock: () -> Long = { System.currentTimeMillis() / 1000L }
) {
    fun run(options: CeremonyOptions): CeremonyOutcome {
        val now = clock()
        val startedAt = System.nanoTime()
        val peerName = if (identity.name.equals("bravo", ignoreCase = true)) "bravo-demo" else "bravo"
        val alphaName = identity.name

        // ---------------------------------------------------------- Phase 1
        val p1Start = System.nanoTime()
        val bravoIdentity = try {
            SoftwareIdentity.generate()
        } catch (e: Exception) {
            return rejected(listOf(failedStep(1, "Device identity", "Ed25519 keys · device UUID", e.message ?: "identity generation failed")), 1, e.message)
        }
        val bravoRing = try {
            PocIssuer.provisionRing(bravoIdentity.publicKey, "lethe-poc-recovery-$peerName")
        } catch (e: Exception) {
            return rejected(listOf(failedStep(1, "Device identity", "Ed25519 keys · device UUID", e.message ?: "ring for peer failed")), 1, e.message)
        }
        val steps = ArrayList<PhaseResult>()
        steps += completeStep(
            1, "Device identity", "Ed25519 keys · device UUID",
            listOf(
                "This device" to "$alphaName · ${identity.uidHex.take(8)}…",
                "Key custody" to identity.modeLabel,
                "Security level" to identity.securityLabel,
                "Public key" to identity.shortPublicKey,
                "Counterpart" to "$peerName · software Ed25519 (virtual peer)"
            ),
            elapsedMs(p1Start)
        )

        // ---------------------------------------------------------- Phase 2
        val p2Start = System.nanoTime()
        val ringsOk = PocIssuer.selfCheck() &&
            ring.verify(PocIssuer.publicKey) &&
            bravoRing.verify(PocIssuer.publicKey) &&
            ring.devicePub.contentEquals(identity.publicKey) &&
            bravoRing.devicePub.contentEquals(bravoIdentity.publicKey)
        if (!ringsOk) {
            return rejected(steps + failedStep(2, "Ring initialisation", "128 of 504 bytes · issuer-attested", "ring issuer/binding verification failed"), 2, "ring issuer/binding verification failed")
        }
        steps += completeStep(
            2, "Ring initialisation", "128 of 504 bytes · issuer-attested",
            listOf(
                "Ring image" to "128 B of 504 B NTAG215 user memory",
                "Alpha owner" to ring.ownerId.toHex().take(16) + "…",
                "Bravo owner" to bravoRing.ownerId.toHex().take(16) + "…",
                "Issuer seal" to "Ed25519 verified for both rings",
                "Device binding" to "Issuer-signed public keys equal the two device identities",
                "Issuer" to "POC demo authority (embedded; not a production factory)"
            ),
            elapsedMs(p2Start)
        )

        // ---------------------------------------------------------- Phase 3
        val p3Start = System.nanoTime()
        val field = InMemoryTapField()
        val alphaDevice = LetheDevice(
            name = alphaName,
            identity = identity,
            ring = ring,
            issuerPub = PocIssuer.publicKey,
            clock = { clock() + options.senderClockSkewSeconds },
            replaySnapshot = replayStore.load()
        )
        val bravoDevice = LetheDevice(
            name = peerName,
            identity = bravoIdentity,
            ring = bravoRing,
            issuerPub = PocIssuer.publicKey,
            clock = { clock() }
        )
        val boot = try {
            alphaDevice.bootstrapTap(field, peerName, options.trustScore)
        } catch (e: Exception) {
            return rejected(steps + failedStep(3, "Secure handshake — Tap1", "signed transcript · trust only", e.message ?: "Tap1 failed"), 3, e.message)
        }
        val tap1 = boot.message
        steps += completeStep(
            3, "Secure handshake — Tap1", "signed transcript · trust only",
            listOf(
                "Tap" to "tap1 → logical NFC field",
                "Receiver" to peerName,
                "Ephemeral X25519 pub" to tap1.ephPub.toHex().take(16) + "…",
                "Nonce / challenge" to "16 B / 32 B, fresh",
                "Session id" to (tap1.meta["session"] as? String ?: "").take(16) + "…",
                "AOTBC score" to String.format(Locale.US, "%.3f", (tap1.meta["trust_score"] as? Number)?.toDouble() ?: 1.0) + " (admission only; never in HKDF)",
                "Canonical transcript" to "${tap1.canon().size} B signed by ${identity.modeLabel}",
                "File bytes on tap" to "0 — trust information only"
            ),
            elapsedMs(p3Start)
        )

        // ---------------------------------------------------------- Phase 4
        val p4Start = System.nanoTime()
        val received = try {
            bravoDevice.receiveTap(field)
        } catch (e: LetheException) {
            val msg = e.message ?: "Tap1 rejected"
            return rejected(
                steps + failedStep(
                    4, "Mutual authentication", "challenge → response → verified", msg,
                    listOf("Bravo Tap1 audit" to "rejected", "Reason" to msg, "Tap2" to "not sent")
                ),
                4, msg
            )
        }
        val complete = try {
            alphaDevice.completeHandshake(field, boot.ephemeral, tap1)
        } catch (e: Exception) {
            wipe(received.aesKey, boot.ephemeral.privateKey)
            val msg = e.message ?: "Tap2 verification failed"
            return rejected(
                steps + failedStep(4, "Mutual authentication", "challenge → response → verified", msg),
                4, msg
            )
        }
        replayStore.save(alphaDevice.replayMemory)
        val tap2 = received.reply
        steps += completeStep(
            4, "Mutual authentication", "challenge → response → verified",
            listOf(
                "Bravo audit" to "issuer seal ✓ · device signature ✓ · freshness ±60 s ✓ · nonce unseen ✓ · AOTBC ≥ 0.7 ✓",
                "Bravo response" to "signed Alpha's 32 B challenge with its device key",
                "Tap2" to "ephemeral pub, nonce, echoed challenge, 64 B response, ring, signature",
                "Alpha checks" to "receiver label ✓ · session ✓ · challenge echo ✓ · Tap2 signature ✓ · challenge-response ✓",
                "Result" to "mutual authentication complete"
            ),
            elapsedMs(p4Start)
        )

        // ---------------------------------------------------------- Phase 5
        val keyA = complete.aesKey
        val keyB = received.aesKey
        try {
            val p5Start = System.nanoTime()
            if (!constantTimeEquals(keyA, keyB) || keyA.size != 32) {
                val msg = "session keys differ between devices"
                return rejected(steps + failedStep(5, "Session key generation", "X25519 → HKDF-SHA256 → AES-256", msg), 5, msg)
            }
            val fingerprint = keyA.sha256().toHex().take(16)
            val sessionId = received.sessionId
            steps += completeStep(
                5, "Session key generation", "X25519 → HKDF-SHA256 → AES-256",
                listOf(
                    "Shared secret" to "X25519(eph_A, eph_B) == X25519(eph_B, eph_A) — computed locally on each side",
                    "HKDF" to "SHA-256 · salt = 16 B session id · info = LETHE:AES256-GCM:v1",
                    "Key fingerprint" to "$fingerprint… (SHA-256 prefix of both identical keys)",
                    "Key transmitted" to "none — the 32 B AES key never crossed the field",
                    "AOTBC score" to "excluded from derivation (admission gate only)"
                ),
                elapsedMs(p5Start)
            )

            // ------------------------------------------------------ Phase 6-8
            val packageId = UUID.randomUUID().toString()
            val expiresAt = options.expirySeconds?.let { now + it }
            val policy = Policy(
                maxViews = options.maxViews,
                expiresAt = expiresAt,
                recipient = peerName,
                destruction = "cryptographic_erasure",
                note = options.note.take(120)
            )
            val input = CreatePackageInput(
                packageId = packageId,
                sourceFile = options.sourceFile,
                displayName = options.displayName,
                mimeType = options.mimeType,
                originalSize = options.originalSize,
                senderName = alphaName,
                receiverName = peerName,
                senderIdentity = identity,
                senderDevicePub = identity.publicKey,
                receiverDevicePub = bravoIdentity.publicKey,
                sessionId = sessionId,
                key = keyB,
                policy = policy,
                createdAt = now
            )
            var sealDoneAt = 0L
            var verifyDoneAt = 0L
            var stage: String? = null
            val createStart = System.nanoTime()
            val created: CreatedPackage? = try {
                vaultStore.createPackage(input) { update ->
                    stage = update
                    when (update) {
                        "sealed" -> sealDoneAt = System.nanoTime()
                        "verified" -> verifyDoneAt = System.nanoTime()
                    }
                }
            } catch (e: Exception) {
                val msg = e.message ?: "package creation failed"
                val failedPhase = when (stage) {
                    null -> 6
                    "sealed" -> 7
                    else -> 8
                }
                // Preserve completed phases before the failing one.
                if (failedPhase >= 7) {
                    steps += completeStep(
                        6, "High-speed transfer", "AES-256-GCM · 64 KiB frames",
                        listOf("Seal" to "flight produced", "Next failure" to msg), 0
                    )
                }
                if (failedPhase >= 8) {
                    steps += completeStep(
                        7, "Zero-trust verification", "manifest + per-chunk tags",
                        listOf("Verification" to "flight passed manifest/GCM checks"), 0
                    )
                }
                val title = phaseTitle(failedPhase)
                return rejected(steps + failedStep(failedPhase, title, phaseSubtitle(failedPhase), msg), failedPhase, msg)
            }
            if (created == null) {
                val msg = "package creation failed"
                return rejected(steps + failedStep(8, "Policy engine (PCCP)", "signed access contract", msg), 8, msg)
            }

            steps += completeStep(
                6, "High-speed transfer", "AES-256-GCM · 64 KiB frames",
                listOf(
                    "Plaintext" to "${options.displayName} · ${created.sealStats.plaintextBytes} B",
                    "Ciphertext" to "${created.meta.ciphertextSize} B in ${created.sealStats.chunkCount} frame(s)",
                    "Frame" to "nonce(12) | BE32 sealed length | ciphertext + GCM tag(16)",
                    "Chunk bound" to "64 KiB plaintext per frame; random 96-bit nonce per frame",
                    "Manifest" to "SHA-256 of ciphertext = ${created.sealStats.manifestHex.take(20)}…",
                    "Session key" to "AES-256, derived locally; never written to the field"
                ),
                if (sealDoneAt > 0) (sealDoneAt - createStart) / 1_000_000L else 0L
            )
            steps += completeStep(
                7, "Zero-trust verification", "manifest + per-chunk tags",
                listOf(
                    "Checks" to "ciphertext manifest checked before decryption; every GCM tag (including the last) verified",
                    "Recovered" to "${created.verifyStats.plaintextBytes} B, ${created.verifyStats.chunkCount} frame(s)",
                    "Round-trip SHA-256" to "${created.plaintextSha256Hex.take(20)}… — source == recovered",
                    "Atomic output" to "verified in a temp file, renamed only on success; verification copy deleted",
                    "Fail-closed" to "tamper, wrong key, truncation or manifest mismatch reject the whole file"
                ),
                if (sealDoneAt > 0 && verifyDoneAt > sealDoneAt) (verifyDoneAt - sealDoneAt) / 1_000_000L else 0L
            )
            val p8End = System.nanoTime()
            steps += completeStep(
                8, "Policy engine (PCCP)", "signed access contract",
                listOf(
                    "Envelope" to "${created.envelope.filename} · Ed25519 signed by Alpha",
                    "Policy" to "max_views=${policy.maxViews} · recipient=$peerName · expiry=${if (expiresAt == null) "none" else "+${options.expirySeconds}s"} · destruction=${policy.destruction}",
                    "Note" to (policy.note.ifBlank { "(none)" }),
                    "Signature" to "PCCP envelope signature verified; policy edits break the seal",
                    "Sender binding" to "envelope sender_pub == the device key authenticated in Tap1/Tap2",
                    "Integrity" to "signed sha256:${created.meta.manifestHex.take(20)}… == ciphertext manifest",
                    "KeySlot" to "armed for ${policy.maxViews} view(s); wrapped under per-package AndroidKeyStore AES-256-GCM key (hardware level not assumed)"
                ),
                if (verifyDoneAt > 0) (p8End - verifyDoneAt) / 1_000_000L else 0L
            )
            steps += PhaseResult(
                phase = 9,
                title = "Cryptographic destruction",
                subtitle = "one permitted view, then the key dies",
                lines = listOf(
                    "Status" to "Awaiting a permitted view",
                    "Slot" to "Wrapped KeySlot armed for ${policy.maxViews} view(s); no key released yet",
                    "On final view" to "deliver verified plaintext once, then delete the wrapping key and unlink the slot file",
                    "Afterwards" to "ciphertext stays as noise; second access returns the access-denied line"
                ),
                durationMs = 0L,
                status = PhaseStatus.PENDING
            )
            log("INFO", "Nine-phase ceremony reached phase 8: package $packageId sealed and armed (${options.displayName}, ${created.sealStats.plaintextBytes} B, ${created.sealStats.chunkCount} frames, ${policy.maxViews} view(s))")
            return CeremonyOutcome(
                success = true,
                steps = steps,
                packageId = packageId,
                created = created,
                keyFingerprint = fingerprint
            )
        } finally {
            wipe(keyA, keyB)
            boot.ephemeral.wipe()
        }
    }

    private fun rejected(steps: List<PhaseResult>, phase: Int, error: String?): CeremonyOutcome {
        val filled = steps.toMutableList()
        val existing = filled.map { it.phase }.toSet()
        for (p in 1..9) {
            if (p !in existing) {
                filled += PhaseResult(p, phaseTitle(p), phaseSubtitle(p), emptyList(), 0L, PhaseStatus.SKIPPED)
            }
        }
        val message = error ?: "ceremony stopped at phase $phase"
        log("WARN", "Ceremony stopped at phase $phase: $message")
        return CeremonyOutcome(
            success = false,
            steps = filled.sortedBy { it.phase },
            error = message,
            errorPhase = phase
        )
    }

    private fun failedStep(
        phase: Int,
        title: String = phaseTitle(phase),
        subtitle: String = phaseSubtitle(phase),
        error: String,
        extraLines: List<Pair<String, String>> = emptyList()
    ): PhaseResult = PhaseResult(
        phase = phase,
        title = title,
        subtitle = subtitle,
        lines = extraLines + ("Result" to "rejected — $error"),
        durationMs = 0L,
        status = PhaseStatus.FAILED
    )

    private fun completeStep(
        phase: Int,
        title: String,
        subtitle: String,
        lines: List<Pair<String, String>>,
        durationMs: Long
    ): PhaseResult = PhaseResult(phase, title, subtitle, lines, durationMs, PhaseStatus.COMPLETE)

    private fun elapsedMs(startNanos: Long): Long = (System.nanoTime() - startNanos) / 1_000_000L

    companion object {
        private val TITLES = listOf(
            "Device identity",
            "Ring initialisation",
            "Secure handshake — Tap1",
            "Mutual authentication",
            "Session key generation",
            "High-speed transfer",
            "Zero-trust verification",
            "Policy engine (PCCP)",
            "Cryptographic destruction"
        )
        private val SUBTITLES = listOf(
            "Ed25519 keys · device UUID",
            "128 of 504 bytes · issuer-attested",
            "signed transcript · trust only",
            "challenge → response → verified",
            "X25519 → HKDF-SHA256 → AES-256",
            "AES-256-GCM · 64 KiB frames",
            "manifest + per-chunk tags",
            "signed access contract",
            "one permitted view, then the key dies"
        )

        fun phaseTitle(phase: Int): String = TITLES.getOrElse(phase - 1) { "Phase $phase" }
        fun phaseSubtitle(phase: Int): String = SUBTITLES.getOrElse(phase - 1) { "" }
    }
}

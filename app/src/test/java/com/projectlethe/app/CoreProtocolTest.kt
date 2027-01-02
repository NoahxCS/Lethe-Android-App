package com.projectlethe.app

import com.projectlethe.app.selftest.ProtocolAttackBattery
import com.projectlethe.app.selftest.ProtocolSelfTest
import com.projectlethe.app.selftest.ReferenceVectorChecks
import com.projectlethe.app.core.FileTransfer
import com.projectlethe.app.core.KeySlot
import com.projectlethe.app.core.LetheException
import com.projectlethe.app.core.Transfer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.charset.StandardCharsets

/**
 * JVM-side lead tests: the same suites the app's Developer mode runs, plus the
 * Python reference vectors generated under tools/.
 */
class CoreProtocolTest {
    private val workDir = File(System.getProperty("java.io.tmpdir") ?: ".", "lethe-android-tests")

    @Test
    fun selfTestFifteenInvariants() {
        val suite = ProtocolSelfTest.run(workDir)
        suite.results.forEach { println("[${if (it.passed) "ok" else "FAIL"}] ${it.id}. ${it.name} :: ${it.detail}") }
        assertEquals("unexpected invariant failures", 15, suite.passed)
        assertEquals("all 15 invariants must pass", 0, suite.failed)
    }

    @Test
    fun attackBatteryFifteenScenarios() {
        val suite = ProtocolAttackBattery.run(workDir)
        suite.results.forEach { println("[${if (it.passed) "SAFE" else "BREACH"}] ${it.id}. ${it.name} :: ${it.detail}") }
        assertEquals("unexpected attack breaches", 15, suite.passed)
        assertEquals("all 15 attacks must be blocked", 0, suite.failed)
    }

    @Test
    fun pythonReferenceVectors() {
        val json = javaClass.classLoader.getResourceAsStream("lethe_vectors.json")?.use {
            String(it.readBytes(), StandardCharsets.UTF_8)
        } ?: error("lethe_vectors.json missing from test resources")
        val suite = ReferenceVectorChecks.run(json, workDir)
        suite.results.forEach { println("[${if (it.passed) "ok" else "FAIL"}] ${it.id}. ${it.name} :: ${it.detail}") }
        assertTrue("no vector checks ran", suite.results.isNotEmpty())
        assertEquals("all ${suite.total} cross-language vector checks must pass", suite.total, suite.passed)
        assertEquals(0, suite.failed)
    }

    @Test
    fun failedSlotDestructionIsNotReportedAsConfirmed() {
        var failDestruction = true
        var onDestroyCalls = 0
        val slot = KeySlot(
            created = 1L,
            maxViews = 1L,
            expiresAt = null,
            key = ByteArray(32) { 7 },
            persist = {},
            onDestroy = {
                onDestroyCalls += 1
                if (failDestruction) throw IllegalStateException("simulated Keystore deletion failure")
            }
        )
        assertEquals(32, slot.tryView(nowOverride = 10L).size)
        val failure = assertThrows(LetheException.StorageError::class.java) {
            slot.tryView(nowOverride = 10L)
        }
        assertTrue(failure.message?.contains("could not be confirmed") == true)
        assertFalse(
            "a failed host destruction must not be reported as confirmed",
            slot.destroyIfConsumed(nowOverride = 10L)
        )
        failDestruction = false
        assertTrue(
            "retrying after the host recovers must confirm destruction",
            slot.destroyIfConsumed(nowOverride = 10L)
        )
        assertTrue(onDestroyCalls >= 3)
    }

    @Test
    fun verifyStagedRejectsBadGcmTagEvenWhenTheManifestMatches() {
        val dir = File(workDir, "verify-staged-${System.nanoTime()}").apply { mkdirs() }
        try {
            val key = ByteArray(32) { (it * 11 + 5).toByte() }
            val source = File(dir, "plain.bin").apply {
                writeBytes(ByteArray(70_000) { (it * 3 + 1).toByte() })
            }
            val sealed = File(dir, "payload.enc")
            val stats = FileTransfer.sealFile(key, source, sealed)
            FileTransfer.verifyStaged(key, sealed, stats.manifestHex)

            // Flip one byte of the GCM tag, then authenticate the modified
            // ciphertext under a freshly computed manifest. Size and manifest
            // still agree, so only the tag verification can reject it.
            val tampered = sealed.readBytes()
            tampered[tampered.size - 1] = (tampered[tampered.size - 1].toInt() xor 0x01).toByte()
            sealed.writeBytes(tampered)
            val tamperedManifest = Transfer.sha256Hex(sealed)
            val failure = assertThrows(LetheException.TransferError::class.java) {
                FileTransfer.verifyStaged(key, sealed, tamperedManifest)
            }
            assertTrue(
                "expected a tag failure, got: ${failure.message}",
                failure.message?.contains("tag") == true || failure.message?.contains("tampered") == true
            )

            // The manifest itself is still checked first.
            val manifestFailure = assertThrows(LetheException.TransferError::class.java) {
                FileTransfer.verifyStaged(key, sealed, "00".repeat(32))
            }
            assertTrue(
                "expected a manifest failure, got: ${manifestFailure.message}",
                manifestFailure.message?.contains("manifest") == true
            )
        } finally {
            dir.deleteRecursively()
        }
    }
}

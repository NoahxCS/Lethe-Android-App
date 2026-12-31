package com.noahx.lethe

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.noahx.lethe.core.Crypto
import com.noahx.lethe.core.LetheException
import com.noahx.lethe.core.Policy
import com.noahx.lethe.core.SoftwareIdentity
import com.noahx.lethe.data.CreatePackageInput
import com.noahx.lethe.data.KeystoreCrypto
import com.noahx.lethe.data.PackageStatus
import com.noahx.lethe.data.SealedKeySlotStore
import com.noahx.lethe.data.VaultStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.nio.charset.StandardCharsets
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class VaultIntegrationTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val now: Long get() = System.currentTimeMillis() / 1000L

    private fun create(
        vault: VaultStore,
        id: String,
        maxViews: Int,
        expiresAt: Long? = null,
        plaintext: String = "vault integration payload $id",
        sender: SoftwareIdentity = SoftwareIdentity.generate()
    ): Pair<File, Long> {
        val source = File(context.cacheDir, "vault-test-$id.txt")
        source.writeText(plaintext, StandardCharsets.UTF_8)
        val createdAt = now
        val input = CreatePackageInput(
            packageId = id,
            sourceFile = source,
            displayName = "vault-test-$id.txt",
            mimeType = "text/plain",
            originalSize = source.length(),
            senderName = "alpha",
            receiverName = "bravo",
            senderIdentity = sender,
            senderDevicePub = sender.publicKey,
            receiverDevicePub = Crypto.randomBytes(32),
            sessionId = Crypto.randomBytes(16),
            key = Crypto.randomBytes(32),
            policy = Policy(maxViews = maxViews, expiresAt = expiresAt, recipient = "bravo", note = "android instrumentation test"),
            createdAt = createdAt
        )
        vault.createPackage(input)
        return source to createdAt
    }

    @Test
    fun oneViewIsGrantedThenWrappingKeyAndSlotAreDestroyed() {
        val vault = VaultStore(context, SealedKeySlotStore(context))
        val id = UUID.randomUUID().toString()
        val (source, _) = create(vault, id, maxViews = 1, plaintext = "one view only")
        try {
            assertTrue("slot wrapping key should exist before the view", KeystoreCrypto.hasKey("lethe.slot.$id"))
            val outcome = vault.viewPackage(id)
            assertTrue(outcome.previewText?.contains("one view only") == true)
            assertEquals(1L, outcome.meta.viewsGranted)
            assertTrue(outcome.keyDestroyed)
            assertEquals(0L, outcome.viewsRemaining)
            assertNotNull(outcome.openedFile)
            assertTrue(File(outcome.openedFile!!).isFile)

            assertFalse("Keystore wrapping key must be deleted after the final view", KeystoreCrypto.hasKey("lethe.slot.$id"))
            assertFalse("Slot file must be unlinked after the final view", File(context.noBackupFilesDir, "slots/$id.slot").exists())
            assertTrue("Ciphertext must remain as noise", File(context.noBackupFilesDir, "packages/$id/payload.enc").isFile)

            val denied = assertThrows(LetheException.AccessError::class.java) { vault.viewPackage(id) }
            assertEquals("Access denied. Cryptographic key has been destroyed.", denied.message)
            val summary = vault.listPackages().first { it.meta.id == id }
            assertEquals(PackageStatus.DESTROYED, summary.status)
        } finally {
            vault.deletePackage(id)
            source.delete()
        }
    }

    @Test
    fun twoViewsAreEnforcedAndTheSecondDestroysTheKey() {
        val vault = VaultStore(context, SealedKeySlotStore(context))
        val id = UUID.randomUUID().toString()
        val (source, _) = create(vault, id, maxViews = 2, plaintext = "two views allowed")
        try {
            val first = vault.viewPackage(id)
            assertFalse(first.keyDestroyed)
            assertEquals(1L, first.viewsRemaining)
            assertTrue(KeystoreCrypto.hasKey("lethe.slot.$id"))
            assertEquals(PackageStatus.PARTIALLY_VIEWED, vault.listPackages().first { it.meta.id == id }.status)

            val second = vault.viewPackage(id)
            assertTrue(second.keyDestroyed)
            assertEquals(0L, second.viewsRemaining)
            assertFalse(KeystoreCrypto.hasKey("lethe.slot.$id"))

            val denied = assertThrows(LetheException.AccessError::class.java) { vault.viewPackage(id) }
            assertEquals("Access denied. Cryptographic key has been destroyed.", denied.message)
        } finally {
            vault.deletePackage(id)
            source.delete()
        }
    }

    @Test
    fun expiredPolicyDeniesAndDestroysTheSlot() {
        val vault = VaultStore(context, SealedKeySlotStore(context))
        val id = UUID.randomUUID().toString()
        val (source, _) = create(vault, id, maxViews = 1, expiresAt = now - 5, plaintext = "already expired")
        try {
            assertTrue(KeystoreCrypto.hasKey("lethe.slot.$id"))
            val expired = assertThrows(LetheException.PolicyError::class.java) { vault.viewPackage(id) }
            assertTrue(expired.message?.contains("expired") == true)
            assertFalse("expired slot's wrapping key must be destroyed by the app-layer expiry cleanup", KeystoreCrypto.hasKey("lethe.slot.$id"))
            val summary = vault.listPackages().first { it.meta.id == id }
            assertEquals(PackageStatus.EXPIRED, summary.status)
        } finally {
            vault.deletePackage(id)
            source.delete()
        }
    }

    @Test
    fun tamperedCiphertextFailsClosedAndConsumesTheView() {
        val vault = VaultStore(context, SealedKeySlotStore(context))
        val id = UUID.randomUUID().toString()
        val (source, _) = create(vault, id, maxViews = 1, plaintext = "tamper test payload")
        try {
            val payload = File(context.noBackupFilesDir, "packages/$id/payload.enc")
            val bytes = payload.readBytes()
            bytes[bytes.lastIndex] = (bytes[bytes.lastIndex].toInt() xor 0x01).toByte()
            payload.writeBytes(bytes)
            val failure = assertThrows(LetheException.TransferError::class.java) { vault.viewPackage(id) }
            assertTrue(failure.message?.contains("manifest") == true || failure.message?.contains("tag") == true)
            assertFalse("final view budget was consumed before decryption failed", KeystoreCrypto.hasKey("lethe.slot.$id"))
            val denied = assertThrows(LetheException.AccessError::class.java) { vault.viewPackage(id) }
            assertEquals("Access denied. Cryptographic key has been destroyed.", denied.message)
        } finally {
            vault.deletePackage(id)
            source.delete()
        }
    }

    @Test
    fun deletingAPackageRemovesCiphertextSlotAndWrappingKey() {
        val vault = VaultStore(context, SealedKeySlotStore(context))
        val id = UUID.randomUUID().toString()
        val (source, _) = create(vault, id, maxViews = 1, plaintext = "delete me")
        try {
            assertTrue(KeystoreCrypto.hasKey("lethe.slot.$id"))
            vault.deletePackage(id)
            assertFalse(KeystoreCrypto.hasKey("lethe.slot.$id"))
            assertFalse(File(context.noBackupFilesDir, "packages/$id").exists())
            assertFalse(File(context.noBackupFilesDir, "slots/$id.slot").exists())
            assertTrue(vault.listPackages().none { it.meta.id == id })
        } finally {
            vault.deletePackage(id)
            source.delete()
        }
    }
}

package com.noahx.lethe

import android.content.Context
import android.os.Build
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.noahx.lethe.core.Crypto
import com.noahx.lethe.data.IdentityStore
import com.noahx.lethe.data.KeyMode
import com.noahx.lethe.data.KeystoreCrypto
import com.noahx.lethe.data.KeystoreEd25519
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class KeystoreIntegrationTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @Test
    fun aesWrappingKeyRoundTripTamperAndMissingKey() {
        val alias = "lethe.test.wrap.${System.nanoTime()}"
        KeystoreCrypto.deleteKey(alias)
        val secret = Crypto.randomBytes(32)
        try {
            val wrapped = KeystoreCrypto.wrap(alias, secret)
            assertTrue("wrap format must have version + IV + ciphertext/tag", wrapped.size > 1 + 12 + 16)
            assertTrue(KeystoreCrypto.unwrap(alias, wrapped).contentEquals(secret))

            val tampered = wrapped.copyOf()
            tampered[tampered.lastIndex] = (tampered[tampered.lastIndex].toInt() xor 0x01).toByte()
            assertThrows(Exception::class.java) { KeystoreCrypto.unwrap(alias, tampered) }
        } finally {
            KeystoreCrypto.deleteKey(alias)
        }
        // Missing wrapping key fails closed even with the original wrapped bytes.
        val wrapped = KeystoreCrypto.wrap(alias, secret)
        KeystoreCrypto.deleteKey(alias)
        assertThrows(Exception::class.java) { KeystoreCrypto.unwrap(alias, wrapped) }
    }

    @Test
    fun keystoreEd25519ProbeAndRawVerifyWhenSupported() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        assertTrue("API 33+ emulator/device should pass the Ed25519 probe", KeystoreEd25519.probe())

        val alias = "lethe.test.ed25519.${System.nanoTime()}"
        KeystoreCrypto.deleteKey(alias)
        try {
            val pair = KeystoreEd25519.generate(alias)
            val raw = KeystoreEd25519.rawPublicKey(pair.public.encoded)
                ?: throw AssertionError("Keystore public key is not the 44-byte Ed25519 SPKI")
            assertEquals(32, raw.size)
            val message = "unit-test-ed25519".toByteArray()
            val signature = KeystoreEd25519.sign(pair.private, message)
            assertEquals(64, signature.size)
            assertTrue(Crypto.ed25519Verify(raw, message, signature))
            assertFalse(Crypto.ed25519Verify(raw, "different".toByteArray(), signature))
        } finally {
            KeystoreCrypto.deleteKey(alias)
        }
    }

    @Test
    fun identityStorePersistsAndSigns() {
        val store = IdentityStore(context)
        val identity = store.loadOrCreate()
        assertTrue("Keystore Ed25519 is expected to work on API 33+", identity.keyMode == KeyMode.KEYSTORE_ED25519)
        assertEquals(32, identity.publicKey.size)
        val message = "identity-persistence".toByteArray()
        val signature = identity.sign(message)
        assertEquals(64, signature.size)
        assertTrue(Crypto.ed25519Verify(identity.publicKey, message, signature))

        val again = IdentityStore(context).loadOrCreate()
        assertTrue("identity must persist across store instances", again.publicKey.contentEquals(identity.publicKey))
        assertEquals(identity.uidHex, again.uidHex)
    }
}


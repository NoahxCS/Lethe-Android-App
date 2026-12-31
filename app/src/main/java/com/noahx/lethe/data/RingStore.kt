package com.noahx.lethe.data

import android.content.Context
import com.noahx.lethe.core.Crypto
import com.noahx.lethe.core.LetheException
import com.noahx.lethe.core.Ring

/**
 * Persists this device's issuer-attested ring image. A ring is bound to one
 * device public key; if the identity changes (or the stored image no longer
 * verifies) a fresh ring is provisioned by the POC demo issuer.
 */
class RingStore(
    context: Context,
    private val log: (String, String) -> Unit = { _, _ -> }
) {
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    @Synchronized
    fun getOrCreate(identity: DeviceIdentity): Ring {
        if (!prefs.contains(KEY_RING)) return provisionFresh(identity, reason = "first launch")
        loadValid(identity)?.let { return it }
        log("WARN", "Stored ring failed issuer/device-key verification; refusing to replace it automatically.")
        throw LetheException.RingError(
            "The stored ring is invalid or no longer matches this device key. It was not replaced automatically. Choose 'Provision new ring for this identity' to replace it explicitly."
        )
    }

    @Synchronized
    fun reset(identity: DeviceIdentity): Ring = provisionFresh(identity, reason = "manual ring reset")

    private fun loadValid(identity: DeviceIdentity): Ring? {
        val hex = prefs.getString(KEY_RING, null) ?: return null
        return try {
            val ring = Ring.unpack(hexToBytes(hex))
            if (!ring.verify(PocIssuer.publicKey)) return null
            if (!ring.devicePub.contentEquals(identity.publicKey)) return null
            ring
        } catch (_: Exception) {
            null
        }
    }

    private fun provisionFresh(identity: DeviceIdentity, reason: String): Ring {
        val recoveryCode = "lethe-poc-recovery-" + Crypto.randomBytes(8).joinToString("") { "%02x".format(it) }
        val ring = try {
            PocIssuer.provisionRing(identity.publicKey, recoveryCode)
        } catch (e: Exception) {
            throw LetheException.RingError("ring provisioning failed: ${e.message}", e)
        }
        val committed = prefs.edit()
            .putString(KEY_RING, ring.pack().joinToString("") { "%02x".format(it) })
            .putLong(KEY_CREATED, System.currentTimeMillis() / 1000L)
            .commit()
        if (!committed) {
            throw LetheException.RingError("could not persist the newly provisioned ring")
        }
        log("INFO", "Ring provisioned ($reason): 128 B of 504, issuer seal verified, owner ${ring.ownerId.joinToString("") { "%02x".format(it) }.take(16)}…")
        return ring
    }

    private fun hexToBytes(hex: String): ByteArray {
        if (hex.length % 2 != 0) throw IllegalArgumentException("bad hex")
        return ByteArray(hex.length / 2) { i ->
            hex.substring(i * 2, i * 2 + 2).toInt(16).toByte()
        }
    }

    companion object {
        private const val PREFS = "lethe_ring"
        private const val KEY_RING = "ring_hex"
        private const val KEY_CREATED = "created_at"
    }
}

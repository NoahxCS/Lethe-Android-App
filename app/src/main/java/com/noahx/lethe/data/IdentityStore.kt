package com.noahx.lethe.data

import android.content.Context
import android.os.Build
import com.noahx.lethe.core.Crypto
import com.noahx.lethe.core.Ed25519Signer
import com.noahx.lethe.core.LetheException
import com.noahx.lethe.core.wipe
import java.security.PrivateKey
import java.util.Base64

enum class KeyMode(val storage: String, val title: String) {
    KEYSTORE_ED25519("keystore_ed25519", "AndroidKeyStore Ed25519"),
    WRAPPED_SOFTWARE("wrapped_software", "Keystore-wrapped software Ed25519");

    companion object {
        fun fromStorage(value: String?): KeyMode? = entries.firstOrNull { it.storage == value }
    }
}

/**
 * A device identity for LETHE. The signer closure either calls the
 * AndroidKeyStore Ed25519 key (private key material never enters the app) or
 * unwraps a software seed under a per-identity Keystore AES key for the
 * duration of one signature.
 */
class DeviceIdentity(
    val name: String,
    val uidHex: String,
    val keyMode: KeyMode,
    val securityLevel: String,
    val createdAt: Long,
    override val publicKey: ByteArray,
    private val signerFn: (ByteArray) -> ByteArray
) : Ed25519Signer {
    override fun sign(data: ByteArray): ByteArray = signerFn(data)

    val publicKeyHex: String get() = publicKey.joinToString("") { "%02x".format(it) }
    val shortPublicKey: String get() = publicKeyHex.take(16) + "…"
    val modeLabel: String get() = keyMode.title
    val securityLabel: String get() = KeystoreCrypto.humanSecurityLevel(securityLevel, keyMode)
    val hardwareBackedSigning: Boolean get() = keyMode == KeyMode.KEYSTORE_ED25519 && securityLevel == "tee"

    fun withName(newName: String): DeviceIdentity =
        DeviceIdentity(newName, uidHex, keyMode, securityLevel, createdAt, publicKey, signerFn)
}

/**
 * First-run identity provisioning, persistence, and key recovery.
 *
 * Mode selection is fixed on first launch: AndroidKeyStore Ed25519 is used
 * only on API 33+ when a generate/sign/raw-verify probe succeeds; otherwise a
 * software seed wrapped by a non-exportable Keystore AES-256-GCM key is used.
 * If the backing key is lost (e.g. Keystore reset while prefs survive), a new
 * identity is generated with a loud warning and the ring is re-provisioned;
 * we never silently present the old device key as valid.
 */
class IdentityStore(
    private val context: Context,
    private val log: (String, String) -> Unit = { _, _ -> }
) {
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    @Synchronized
    fun loadOrCreate(): DeviceIdentity {
        loadExisting()?.let { return it }
        if (prefs.contains(KEY_MODE)) {
            log("WARN", "Device identity: backing key was unavailable. Generating a new identity; the old ring is invalid and will be re-provisioned.")
        }
        return createFresh()
    }

    @Synchronized
    fun reset(): DeviceIdentity {
        KeystoreCrypto.deleteKey(ALIAS_ED25519)
        KeystoreCrypto.deleteKey(ALIAS_WRAP)
        prefs.edit()
            .remove(KEY_MODE)
            .remove(KEY_UID)
            .remove(KEY_PUB)
            .remove(KEY_CREATED)
            .remove(KEY_SECURITY)
            .remove(KEY_WRAPPED)
            .apply()
        log("WARN", "Device identity reset requested: old private key deleted, new identity being created.")
        return createFresh()
    }

    @Synchronized
    fun rename(newName: String): DeviceIdentity {
        val clean = sanitizeName(newName)
        prefs.edit().putString(KEY_NAME, clean).apply()
        return loadOrCreate()
    }

    fun deviceName(): String = prefs.getString(KEY_NAME, null)?.let { sanitizeName(it) } ?: DEFAULT_NAME

    private fun loadExisting(): DeviceIdentity? {
        val mode = KeyMode.fromStorage(prefs.getString(KEY_MODE, null)) ?: return null
        val name = prefs.getString(KEY_NAME, null)?.let { sanitizeName(it) } ?: DEFAULT_NAME
        val uid = prefs.getString(KEY_UID, null) ?: return null
        val pubHex = prefs.getString(KEY_PUB, null) ?: return null
        val createdAt = prefs.getLong(KEY_CREATED, 0L).takeIf { it > 0 } ?: return null
        val security = prefs.getString(KEY_SECURITY, null) ?: "unknown"
        val expectedPub = try {
            hexToBytes(pubHex)
        } catch (_: Exception) {
            return null
        }
        return try {
            when (mode) {
                KeyMode.KEYSTORE_ED25519 -> loadKeystoreIdentity(name, uid, expectedPub, security, createdAt)
                KeyMode.WRAPPED_SOFTWARE -> loadWrappedIdentity(name, uid, expectedPub, createdAt)
            }
        } catch (e: Exception) {
            log("WARN", "Device identity load failed (${e.message ?: e::class.java.simpleName}). It will be replaced.")
            null
        }
    }

    private fun loadKeystoreIdentity(
        name: String,
        uid: String,
        expectedPub: ByteArray,
        security: String,
        createdAt: Long
    ): DeviceIdentity? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return null
        val keystore = KeystoreCrypto.keyStore()
        val privateKey = keystore.getKey(ALIAS_ED25519, null) as? PrivateKey ?: return null
        val certificate = keystore.getCertificate(ALIAS_ED25519) ?: return null
        val raw = KeystoreEd25519.rawPublicKey(certificate.publicKey.encoded) ?: return null
        if (!raw.contentEquals(expectedPub)) return null
        val probe = "lethe-identity-load-probe".toByteArray(Charsets.UTF_8)
        val signature = try {
            KeystoreEd25519.sign(privateKey, probe)
        } catch (_: Exception) {
            return null
        }
        if (!Crypto.ed25519Verify(raw, probe, signature)) return null
        val level = KeystoreCrypto.securityLevelOf(privateKey)
        return DeviceIdentity(
            name = name,
            uidHex = uid,
            keyMode = KeyMode.KEYSTORE_ED25519,
            securityLevel = level,
            createdAt = createdAt,
            publicKey = raw,
            signerFn = { data -> KeystoreEd25519.sign(privateKey, data) }
        )
    }

    private fun loadWrappedIdentity(
        name: String,
        uid: String,
        expectedPub: ByteArray,
        createdAt: Long
    ): DeviceIdentity? {
        val encoded = prefs.getString(KEY_WRAPPED, null) ?: return null
        val wrapped = Base64.getDecoder().decode(encoded)
        if (!KeystoreCrypto.hasKey(ALIAS_WRAP)) return null
        val seed = KeystoreCrypto.unwrap(ALIAS_WRAP, wrapped)
        val raw = try {
            if (seed.size != Crypto.ED25519_KEY_BYTES) return null
            Crypto.ed25519PublicFromSeed(seed)
        } finally {
            wipe(seed)
        }
        if (!raw.contentEquals(expectedPub)) return null
        return DeviceIdentity(
            name = name,
            uidHex = uid,
            keyMode = KeyMode.WRAPPED_SOFTWARE,
            securityLevel = "wrapped-software",
            createdAt = createdAt,
            publicKey = raw,
            signerFn = { data ->
                val unwrapped = KeystoreCrypto.unwrap(ALIAS_WRAP, wrapped)
                try {
                    Crypto.ed25519Sign(unwrapped, data)
                } finally {
                    wipe(unwrapped)
                }
            }
        )
    }

    private fun createFresh(): DeviceIdentity {
        val name = deviceName()
        val uid = Crypto.randomBytes(16).joinToString("") { "%02x".format(it) }
        val createdAt = System.currentTimeMillis() / 1000L
        var seedForWipe: ByteArray? = null

        // Prefer a non-exportable Keystore Ed25519 key on API 33+ after a probe.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && KeystoreEd25519.probe()) {
            try {
                KeystoreCrypto.deleteKey(ALIAS_ED25519)
                val pair = KeystoreEd25519.generate(ALIAS_ED25519)
                val raw = KeystoreEd25519.rawPublicKey(pair.public.encoded)
                    ?: throw LetheException.IdentityError("Keystore returned a non-Ed25519 public key")
                val probe = "lethe-identity-probe".toByteArray(Charsets.UTF_8)
                val signature = KeystoreEd25519.sign(pair.private, probe)
                if (!Crypto.ed25519Verify(raw, probe, signature)) {
                    throw LetheException.IdentityError("Keystore Ed25519 self-test failed")
                }
                val level = KeystoreCrypto.securityLevelOf(pair.private)
                savePrefs(KeyMode.KEYSTORE_ED25519, uid, raw, createdAt, level, null)
                log("INFO", "Identity created: AndroidKeyStore Ed25519 (security level: $level)")
                return DeviceIdentity(
                    name = name,
                    uidHex = uid,
                    keyMode = KeyMode.KEYSTORE_ED25519,
                    securityLevel = level,
                    createdAt = createdAt,
                    publicKey = raw,
                    signerFn = { data -> KeystoreEd25519.sign(pair.private, data) }
                )
            } catch (e: Exception) {
                log("WARN", "Keystore Ed25519 unavailable after probe (${e.message ?: e::class.java.simpleName}); using wrapped-software fallback.")
                KeystoreCrypto.deleteKey(ALIAS_ED25519)
            }
        }

        // Fallback: software seed wrapped under a non-exportable Keystore AES key.
        KeystoreCrypto.deleteKey(ALIAS_ED25519)
        KeystoreCrypto.deleteKey(ALIAS_WRAP)
        val seed = Crypto.generateEd25519Seed()
        seedForWipe = seed
        try {
            val raw = Crypto.ed25519PublicFromSeed(seed)
            val wrapped = KeystoreCrypto.wrap(ALIAS_WRAP, seed)
            savePrefs(KeyMode.WRAPPED_SOFTWARE, uid, raw, createdAt, "wrapped-software", wrapped)
            log("INFO", "Identity created: Keystore-wrapped software Ed25519 (not hardware-backed signing)")
            return DeviceIdentity(
                name = name,
                uidHex = uid,
                keyMode = KeyMode.WRAPPED_SOFTWARE,
                securityLevel = "wrapped-software",
                createdAt = createdAt,
                publicKey = raw,
                signerFn = { data ->
                    val unwrapped = KeystoreCrypto.unwrap(ALIAS_WRAP, wrapped)
                    try {
                        Crypto.ed25519Sign(unwrapped, data)
                    } finally {
                        wipe(unwrapped)
                    }
                }
            )
        } catch (e: Exception) {
            throw LetheException.IdentityError("could not create a device identity: ${e.message}", e)
        } finally {
            if (seedForWipe != null) wipe(seedForWipe)
        }
    }

    private fun savePrefs(
        mode: KeyMode,
        uid: String,
        rawPub: ByteArray,
        createdAt: Long,
        security: String,
        wrapped: ByteArray?
    ) {
        val editor = prefs.edit()
            .putString(KEY_MODE, mode.storage)
            .putString(KEY_UID, uid)
            .putString(KEY_PUB, rawPub.joinToString("") { "%02x".format(it) })
            .putLong(KEY_CREATED, createdAt)
            .putString(KEY_SECURITY, security)
        if (wrapped != null) {
            editor.putString(KEY_WRAPPED, Base64.getEncoder().encodeToString(wrapped))
        } else {
            editor.remove(KEY_WRAPPED)
        }
        editor.apply()
    }

    private fun sanitizeName(value: String): String {
        val clean = value.trim().replace(Regex("\\s+"), " ")
        if (clean.isEmpty()) return DEFAULT_NAME
        return clean.take(40)
    }

    private fun hexToBytes(hex: String): ByteArray {
        if (hex.length % 2 != 0) throw IllegalArgumentException("bad hex")
        return ByteArray(hex.length / 2) { i ->
            hex.substring(i * 2, i * 2 + 2).toInt(16).toByte()
        }
    }

    companion object {
        const val DEFAULT_NAME = "alpha"
        private const val PREFS = "lethe_identity"
        private const val KEY_NAME = "name"
        private const val KEY_MODE = "mode"
        private const val KEY_UID = "uid"
        private const val KEY_PUB = "public_key"
        private const val KEY_CREATED = "created_at"
        private const val KEY_SECURITY = "security_level"
        private const val KEY_WRAPPED = "wrapped_seed"
        private const val ALIAS_ED25519 = "lethe.identity.ed25519.v1"
        private const val ALIAS_WRAP = "lethe.identity.wrap.v1"
    }
}


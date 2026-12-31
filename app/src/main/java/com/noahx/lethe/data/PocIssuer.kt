package com.noahx.lethe.data

import com.noahx.lethe.core.Crypto
import com.noahx.lethe.core.Ring

/**
 * PROOF-OF-CONCEPT FACTORY ISSUER ONLY.
 *
 * LETHE's reference model separates the factory (issuer private key) from
 * devices (issuer public key only). This app is a single installable POC for
 * a paper prototype, so it carries one fixed demo issuer pair. The private key
 * below is therefore NOT a secret and MUST NOT be used for anything real.
 *
 * Production shape: generate the issuer keypair in an offline factory/HSM,
 * provision each NTAG215 there, and ship only the 32-byte public key in
 * verifier builds. The reserved word "issuer" in this project always means
 * this public, reproducible demo authority unless docs/SECURITY.md says
 * otherwise.
 */
object PocIssuer {
    const val PRIVATE_KEY_HEX = "9286f5ea9de39f1e02cbe15cd6c062a612cb3bc1af7af980ae2fcf5c96642ec7"
    const val PUBLIC_KEY_HEX = "7bcd181f62c335bb0653ec2fc9e3f5df003bcd2df42bd97dc9543a35dc0a9a19"

    val privateSeed: ByteArray get() = PRIVATE_KEY_HEX.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
    val publicKey: ByteArray get() = PUBLIC_KEY_HEX.chunked(2).map { it.toInt(16).toByte() }.toByteArray()

    fun provisionRing(
        devicePublicKey: ByteArray,
        recoveryCode: String,
        ownerId: ByteArray? = null
    ): Ring = if (ownerId == null) {
        Ring.provision(devicePublicKey, recoveryCode, privateSeed)
    } else {
        Ring.provision(devicePublicKey, recoveryCode, privateSeed, ownerId)
    }

    /** Sanity check used by tests and startup diagnostics. */
    fun selfCheck(): Boolean {
        return try {
            val seed = privateSeed
            val derived = Crypto.ed25519PublicFromSeed(seed)
            derived.contentEquals(publicKey)
        } catch (_: Exception) {
            false
        }
    }
}


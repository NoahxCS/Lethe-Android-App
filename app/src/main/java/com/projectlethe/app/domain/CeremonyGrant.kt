package com.projectlethe.app.domain

import com.projectlethe.app.core.Ring
import com.projectlethe.app.core.v2.AotbcInput
import com.projectlethe.app.core.v2.TeraV2

/** Raised when a transfer is started without an unconsumed peer-ring pin. */
class CeremonyGrantException(message: String) : IllegalStateException(message)

/**
 * One-shot authentication grant for a LETHE transfer.
 *
 * A grant is created when the user pins the peer's physical ring (issuer seal,
 * TERA record and AOTBC measurement already verified by the caller). The grant
 * is spent the moment a transfer session starts: [consumeForSession] atomically
 * moves the pin out of the grant, and no API can put it back. A failed,
 * cancelled or rejected transfer therefore still burns the pin; another file
 * requires a fresh physical ring read and a new grant.
 *
 * State transitions:
 *
 *     (initial) --pin--> PINNED --consume--> CONSUMED --pin--> PINNED
 *                          |                    |
 *                          +------clear---------+-----> (initial)
 *
 * [clear] drops an outstanding pin and the consumed marker; it never creates
 * or restores a usable grant. [pin] while a pin is outstanding replaces it
 * with a new, higher-id grant, invalidating the older one.
 *
 * Every method is synchronized on the instance, so a concurrent
 * [consumeForSession] has exactly one winner and the other callers throw
 * [CeremonyGrantException]. This class holds no Android dependencies and does
 * no I/O; the caller remains responsible for the cryptographic verification
 * of the ring, TERA record and AOTBC input before calling [pin].
 */
class CeremonyGrant {
    /**
     * The material pinned by the user for exactly one transfer session.
     * [tera] returns a defensive copy of the peer's TERA record bytes.
     */
    class Pin internal constructor(
        val grantId: Long,
        val ring: Ring,
        teraPayload: ByteArray,
        val aotbc: AotbcInput
    ) {
        private val teraBytes: ByteArray = teraPayload.copyOf()

        /** Peer TERA record payload captured during the ring pin, as a copy. */
        val tera: ByteArray get() = teraBytes.copyOf()

        override fun toString(): String =
            "Pin(grantId=$grantId, owner=${ring.ownerId.joinToString("") { "%02x".format(it) }.take(16)}…, teraBytes=${teraBytes.size})"
    }

    private val lock = Any()
    private var active: Pin? = null
    private var consumed: Pin? = null
    private var lastGrantId: Long = 0L

    /** True while an unconsumed grant is available. */
    val isPinned: Boolean
        get() = synchronized(lock) { active != null }

    /** True after a grant was consumed and before it is cleared or replaced by a new pin. */
    val isConsumed: Boolean
        get() = synchronized(lock) { consumed != null }

    /** Id of the outstanding grant, or null when nothing is pinned. */
    val activeGrantId: Long?
        get() = synchronized(lock) { active?.grantId }

    /** Id of the most recently consumed grant, or null when none is outstanding. */
    val consumedGrantId: Long?
        get() = synchronized(lock) { consumed?.grantId }

    /** Highest grant id issued so far. Ids are monotonic for the lifetime of this object. */
    val lastIssuedGrantId: Long
        get() = synchronized(lock) { lastGrantId }

    /**
     * Pin the peer's ring and its measured authentication material, creating a
     * new grant. Replaces any outstanding pin; the previous pin can no longer
     * be consumed.
     *
     * @throws com.projectlethe.app.core.LetheException.TapError when the AOTBC
     * input fails the hard admission gates.
     * @throws CeremonyGrantException when the TERA payload is not a 105-byte
     * TERA record.
     */
    fun pin(ring: Ring, teraPayload: ByteArray, aotbc: AotbcInput): Pin {
        aotbc.requireAdmissionGates()
        if (teraPayload.size != TeraV2.recordSize) {
            throw CeremonyGrantException(
                "TERA record must be ${TeraV2.recordSize} bytes, got ${teraPayload.size}"
            )
        }
        synchronized(lock) {
            val nextId = lastGrantId + 1
            lastGrantId = nextId
            val grant = Pin(nextId, ring.copy(), teraPayload, aotbc)
            active = grant
            consumed = null
            return grant
        }
    }

    /**
     * Consume the outstanding grant for a session start. Exactly one caller can
     * receive the pin; every later call fails until a new [pin] is created.
     *
     * Callers must use the returned pin's ring, TERA material and AOTBC input
     * for the whole session. Failures and cancellation must not return the
     * pin; call [clear] on terminal UI states.
     *
     * @throws CeremonyGrantException when no unconsumed pin is outstanding.
     */
    fun consumeForSession(): Pin = synchronized(lock) {
        val grant = active ?: throw CeremonyGrantException(
            "No peer ring is pinned — read the other phone's ring over NFC first"
        )
        active = null
        consumed = grant
        grant
    }

    /** Non-throwing variant of [consumeForSession]; returns null when no pin is outstanding. */
    fun consumeOrNull(): Pin? = synchronized(lock) {
        val grant = active
        if (grant == null) {
            null
        } else {
            active = null
            consumed = grant
            grant
        }
    }

    /**
     * Clear the outstanding pin and the consumed marker (terminal-state
     * cleanup, user cancellation, or a new transfer screen). This never makes
     * a consumed grant usable again; the next session still needs a new pin.
     */
    fun clear() {
        synchronized(lock) {
            active = null
            consumed = null
        }
    }
}

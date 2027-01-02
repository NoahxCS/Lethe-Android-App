package com.projectlethe.app

import com.projectlethe.app.core.LetheException
import com.projectlethe.app.core.Ring
import com.projectlethe.app.core.v2.AotbcInput
import com.projectlethe.app.domain.CeremonyGrant
import com.projectlethe.app.domain.CeremonyGrantException
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/**
 * JVM tests for the one-shot transfer authentication grant. A grant is the
 * pure lifecycle layer that makes one physical peer-ring read authorize
 * exactly one file transfer, independent of the transport and the UI.
 */
class CeremonyGrantTest {
    private val strong = AotbcInput(420.0, 0.02, 0, true)

    private fun ring(seed: Int): Ring = Ring(
        ByteArray(16) { (seed + it).toByte() },
        ByteArray(32) { (seed * 3 + it).toByte() },
        ByteArray(16) { (seed * 5 + it).toByte() },
        ByteArray(64) { (seed * 7 + it).toByte() }
    )

    private fun tera(seed: Int): ByteArray = ByteArray(105) { (seed + it).toByte() }

    @Test
    fun pinThenConsumeOnceAndSecondConsumeFails() {
        val grant = CeremonyGrant()
        val peerRing = ring(1)
        val teraPayload = tera(9)
        assertFalse(grant.isPinned)
        assertFalse(grant.isConsumed)

        val pinned = grant.pin(peerRing, teraPayload, strong)
        assertEquals(1L, pinned.grantId)
        assertTrue(grant.isPinned)
        assertFalse(grant.isConsumed)
        assertEquals(1L, grant.activeGrantId)
        assertNull(grant.consumedGrantId)

        val consumed = grant.consumeForSession()
        assertEquals(pinned.grantId, consumed.grantId)
        assertArrayEquals(peerRing.pack(), consumed.ring.pack())
        assertArrayEquals(teraPayload, consumed.tera)
        assertEquals(strong, consumed.aotbc)
        assertFalse(grant.isPinned)
        assertTrue(grant.isConsumed)
        assertNull(grant.activeGrantId)
        assertEquals(1L, grant.consumedGrantId)

        val second = assertThrows(CeremonyGrantException::class.java) {
            grant.consumeForSession()
        }
        assertTrue(second.message!!.contains("pinned", ignoreCase = true))
        assertNull(grant.consumeOrNull())
        assertFalse(grant.isPinned)
    }

    @Test
    fun consumeWithoutPinFailsAndConsumeOrNullReturnsNull() {
        val grant = CeremonyGrant()
        assertThrows(CeremonyGrantException::class.java) { grant.consumeForSession() }
        assertNull(grant.consumeOrNull())
        assertFalse(grant.isConsumed)
    }

    @Test
    fun failedOrCancelledTransferStillBurnsTheGrant() {
        val grant = CeremonyGrant()
        grant.pin(ring(1), tera(1), strong)

        // A session starts, then fails: the pin was already consumed before the
        // transport/handshake work, so there is nothing left to retry with.
        val pin = grant.consumeForSession()
        assertNotNull(pin)
        grant.clear() // terminal failure/cancel cleanup
        assertFalse(grant.isPinned)
        assertFalse(grant.isConsumed)
        assertThrows(CeremonyGrantException::class.java) { grant.consumeForSession() }
        assertNull(grant.consumeOrNull())

        // A failed attempt cannot be "released" back into the grant by clearing
        // or by observing state: only a brand-new pin creates a new grant.
        assertFalse(grant.isPinned)
        assertNull(grant.activeGrantId)
    }

    @Test
    fun clearBeforeConsumeInvalidatesThePin() {
        val grant = CeremonyGrant()
        grant.pin(ring(2), tera(2), strong)
        grant.clear()
        assertFalse(grant.isPinned)
        assertThrows(CeremonyGrantException::class.java) { grant.consumeForSession() }
    }

    @Test
    fun rePinCreatesANewMonotonicGrantAndCannotReuseTheOldOne() {
        val grant = CeremonyGrant()
        val first = grant.pin(ring(1), tera(1), strong)
        val firstConsumed = grant.consumeForSession()
        assertEquals(first.grantId, firstConsumed.grantId)

        val second = grant.pin(ring(2), tera(2), strong)
        assertTrue("grant ids must increase", second.grantId > first.grantId)
        assertFalse("a fresh pin resets the consumed marker", grant.isConsumed)
        assertTrue(grant.isPinned)
        assertEquals(second.grantId, grant.activeGrantId)

        val secondConsumed = grant.consumeForSession()
        assertEquals(second.grantId, secondConsumed.grantId)
        assertArrayEquals("the new grant must carry the new ring", ring(2).pack(), secondConsumed.ring.pack())
        assertArrayEquals(tera(2), secondConsumed.tera)
        assertThrows(CeremonyGrantException::class.java) { grant.consumeForSession() }
        assertEquals(second.grantId, grant.lastIssuedGrantId)
    }

    @Test
    fun rePinWhilePinnedReplacesTheOutstandingGrant() {
        val grant = CeremonyGrant()
        val first = grant.pin(ring(3), tera(3), strong)
        val second = grant.pin(ring(4), tera(4), strong)
        assertTrue(second.grantId > first.grantId)

        val consumed = grant.consumeForSession()
        assertEquals("only the newest pin may be consumed", second.grantId, consumed.grantId)
        assertArrayEquals(ring(4).pack(), consumed.ring.pack())
        assertThrows(CeremonyGrantException::class.java) { grant.consumeForSession() }
    }

    @Test
    fun oneGrantCannotAuthorizeTwoSessions() {
        val grant = CeremonyGrant()
        grant.pin(ring(5), tera(5), strong)
        assertEquals(1, grant.lastIssuedGrantId)

        val firstSession = grant.consumeForSession()
        assertNotNull(firstSession)
        assertNull(grant.consumeOrNull())
        assertThrows(CeremonyGrantException::class.java) { grant.consumeForSession() }

        // Even clearing the terminal UI state must not mint or restore anything.
        grant.clear()
        assertNull(grant.consumeOrNull())
        assertThrows(CeremonyGrantException::class.java) { grant.consumeForSession() }
        assertEquals(1, grant.lastIssuedGrantId)
    }

    @Test
    fun concurrentConsumeHasExactlyOneWinner() {
        val threads = 16
        val grant = CeremonyGrant()
        val expected = grant.pin(ring(6), tera(6), strong)
        val start = CountDownLatch(1)
        val winners = AtomicInteger(0)
        val losers = AtomicInteger(0)
        val exceptions = AtomicInteger(0)
        val executor = Executors.newFixedThreadPool(threads)
        try {
            val tasks = (0 until threads).map {
                executor.submit {
                    start.await(5, TimeUnit.SECONDS)
                    val pin = try {
                        grant.consumeOrNull()
                    } catch (e: Exception) {
                        exceptions.incrementAndGet()
                        null
                    }
                    if (pin != null) {
                        if (pin.grantId == expected.grantId) winners.incrementAndGet() else exceptions.incrementAndGet()
                    } else {
                        losers.incrementAndGet()
                    }
                }
            }
            start.countDown()
            tasks.forEach { it.get(10, TimeUnit.SECONDS) }
        } finally {
            executor.shutdownNow()
        }
        assertEquals("exactly one concurrent consumer may win", 1, winners.get())
        assertEquals(threads - 1, losers.get())
        assertEquals(0, exceptions.get())
        assertFalse(grant.isPinned)
        assertTrue(grant.isConsumed)
        assertEquals(expected.grantId, grant.consumedGrantId)
    }

    @Test
    fun pinDefensivelyCopiesTheTeraPayload() {
        val grant = CeremonyGrant()
        val teraPayload = tera(7)
        grant.pin(ring(7), teraPayload, strong)
        teraPayload[0] = (teraPayload[0].toInt() xor 0x7f).toByte()

        val pin = grant.consumeForSession()
        assertArrayEquals("mutating the caller's array must not change the grant", tera(7), pin.tera)
        val copy = pin.tera
        copy[0] = (copy[0].toInt() xor 0x55).toByte()
        assertArrayEquals("mutating a returned copy must not change the grant", tera(7), pin.tera)
    }

    @Test
    fun pinRejectsInvalidAdmissionGatesAndMalformedTera() {
        val grant = CeremonyGrant()
        val noAttestation = AotbcInput(420.0, 0.02, 0, false)
        assertThrows(LetheException.TapError::class.java) {
            grant.pin(ring(8), tera(8), noAttestation)
        }
        assertThrows(CeremonyGrantException::class.java) {
            grant.pin(ring(8), ByteArray(104), strong)
        }
        assertFalse("a rejected pin must not leave a usable grant", grant.isPinned)
        assertEquals(0L, grant.lastIssuedGrantId)
    }

    @Test
    fun weakButAdmissibleMeasurementCanBePinnedForTheExtraRound() {
        val grant = CeremonyGrant()
        val weak = AotbcInput(3000.0, 0.5, 3, true)
        assertTrue("fixture should be below the 0.70 admission score", weak.score() < 0.70)
        val pin = grant.pin(ring(9), tera(9), weak)
        assertNotEquals(0L, pin.grantId)
        assertEquals(weak, grant.consumeForSession().aotbc)
    }
}

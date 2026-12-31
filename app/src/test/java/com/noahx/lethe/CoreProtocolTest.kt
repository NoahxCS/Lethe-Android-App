package com.noahx.lethe

import com.noahx.lethe.selftest.ProtocolAttackBattery
import com.noahx.lethe.selftest.ProtocolSelfTest
import com.noahx.lethe.selftest.ReferenceVectorChecks
import org.junit.Assert.assertEquals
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
}


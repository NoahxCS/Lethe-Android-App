package com.noahx.lethe.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.noahx.lethe.LetheApp
import com.noahx.lethe.core.Crypto
import com.noahx.lethe.core.FileTransfer
import com.noahx.lethe.core.LetheException
import com.noahx.lethe.core.Transfer
import com.noahx.lethe.core.wipe
import com.noahx.lethe.domain.CeremonyOptions
import com.noahx.lethe.domain.CeremonyRunner
import com.noahx.lethe.selftest.ProtocolAttackBattery
import com.noahx.lethe.selftest.ProtocolSelfTest
import com.noahx.lethe.selftest.ReferenceVectorChecks
import com.noahx.lethe.selftest.SuiteResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.charset.StandardCharsets
import java.util.UUID
import java.util.concurrent.atomic.AtomicLong

class LetheViewModel(application: Application) : AndroidViewModel(application) {
    private val app: LetheApp get() = getApplication()
    private val container get() = app.container
    private val noticeIds = AtomicLong(0L)

    private val _ui = MutableStateFlow(LetheUiState())
    val ui: StateFlow<LetheUiState> = _ui.asStateFlow()

    init {
        refreshAll()
    }

    // ------------------------------------------------------------ bootstrap
    fun retryLoad() = refreshAll()

    /**
     * Explicit recovery from the fatal identity screen. This is the ONLY path
     * (besides the Device-screen rotate button) that replaces an existing
     * identity when prefs already exist. Nothing rotates automatically.
     */
    fun resetIdentityFromFatal() {
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { container.resetIdentity() }
                refreshAll()
                notify("Device identity and ring reset")
            } catch (e: Exception) {
                _ui.update {
                    it.copy(loading = false, fatalError = e.message ?: e::class.java.simpleName)
                }
                notify(e.message ?: "Identity reset failed", true)
            }
        }
    }

    /** Explicitly replace an invalid/corrupt ring without rotating the identity. */
    fun repairRingFromFatal() {
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { container.repairRing() }
                refreshAll()
                notify("Ring re-provisioned for the existing identity")
            } catch (e: Exception) {
                _ui.update {
                    it.copy(loading = false, fatalError = e.message ?: e::class.java.simpleName)
                }
                notify(e.message ?: "Ring provisioning failed", true)
            }
        }
    }

    private fun refreshAll() {
        viewModelScope.launch {
            _ui.update { it.copy(loading = true, fatalError = null) }
            try {
                val loaded = withContext(Dispatchers.IO) {
                    val device = container.device()
                    val packages = container.vaultStore.listPackages()
                    val logs = container.devLog.tail(240)
                    val settings = container.devSettings
                    Loaded(device.identity, device.ring, packages, logs, settings.developerMode, settings.trustScore, settings.senderClockSkewSeconds)
                }
                _ui.update {
                    it.copy(
                        loading = false,
                        fatalError = null,
                        identity = loaded.identity,
                        ring = loaded.ring,
                        packages = loaded.packages,
                        logs = loaded.logs,
                        devEnabled = loaded.devEnabled,
                        trustScore = loaded.trustScore,
                        skewSeconds = loaded.skewSeconds
                    )
                }
            } catch (e: Exception) {
                _ui.update {
                    it.copy(
                        loading = false,
                        fatalError = e.message ?: e::class.java.simpleName
                    )
                }
            }
        }
    }

    private data class Loaded(
        val identity: com.noahx.lethe.data.DeviceIdentity,
        val ring: com.noahx.lethe.core.Ring,
        val packages: List<com.noahx.lethe.data.PackageSummary>,
        val logs: List<com.noahx.lethe.data.LogEntry>,
        val devEnabled: Boolean,
        val trustScore: Double,
        val skewSeconds: Long
    )

    private suspend fun reloadVaultAndLogs() {
        val (packages, logs) = withContext(Dispatchers.IO) {
            container.vaultStore.listPackages() to container.devLog.tail(240)
        }
        _ui.update { it.copy(packages = packages, logs = logs) }
    }

    private suspend fun reloadDeviceAndVault() {
        val loaded = withContext(Dispatchers.IO) {
            val d = container.device()
            Loaded(
                d.identity, d.ring, container.vaultStore.listPackages(), container.devLog.tail(240),
                container.devSettings.developerMode, container.devSettings.trustScore, container.devSettings.senderClockSkewSeconds
            )
        }
        _ui.update {
            it.copy(
                identity = loaded.identity,
                ring = loaded.ring,
                packages = loaded.packages,
                logs = loaded.logs,
                devEnabled = loaded.devEnabled,
                trustScore = loaded.trustScore,
                skewSeconds = loaded.skewSeconds
            )
        }
    }

    fun clearNotice() {
        _ui.update { it.copy(notice = null) }
    }

    private fun notify(text: String, isError: Boolean = false) {
        _ui.update { it.copy(notice = UiNotice(noticeIds.incrementAndGet(), text, isError)) }
    }

    // --------------------------------------------------------------- settings
    fun updateDeviceName(newName: String) {
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { container.renameDevice(newName) }
                reloadDeviceAndVault()
                notify("Device name saved")
            } catch (e: Exception) {
                notify(e.message ?: "Could not rename device", true)
            }
        }
    }

    fun setDeveloperMode(enabled: Boolean) {
        container.devSettings.developerMode = enabled
        _ui.update { it.copy(devEnabled = enabled) }
        withContextLog("INFO", "dev", "Developer mode ${if (enabled) "enabled" else "disabled"}")
        notify(if (enabled) "Developer mode enabled" else "Developer mode disabled")
    }

    fun setTrustScore(score: Double) {
        val clamped = score.coerceIn(0.0, 1.0)
        container.devSettings.trustScore = clamped
        _ui.update { it.copy(trustScore = clamped) }
        withContextLog("INFO", "dev", "AOTBC caller-supplied score set to ${"%.2f".format(clamped)}")
    }

    fun setSkewSeconds(seconds: Long) {
        val clamped = seconds.coerceIn(-86_400L, 86_400L)
        container.devSettings.senderClockSkewSeconds = clamped
        _ui.update { it.copy(skewSeconds = clamped) }
        withContextLog("INFO", "dev", "Sender clock skew set to ${clamped}s for the next ceremony")
    }

    fun resetCeremonyKnobs() {
        container.devSettings.resetCeremonyKnobs()
        _ui.update { it.copy(trustScore = 1.0, skewSeconds = 0L) }
        withContextLog("INFO", "dev", "Ceremony knobs reset to AOTBC 1.0 / skew 0s")
        notify("Ceremony knobs reset")
    }

    private fun withContextLog(level: String, event: String, detail: String) {
        // Logging itself is tiny IO; run off-main and refresh the visible log snapshot.
        viewModelScope.launch {
            withContext(Dispatchers.IO) { container.devLog.add(level, event, detail) }
            reloadVaultAndLogs()
        }
    }

    // ------------------------------------------------------- developer suites
    fun runSelfTest() = runSuite("selftest")
    fun runAttackBattery() = runSuite("attacks")
    fun runVectorChecks() = runSuite("vectors")

    private fun runSuite(kind: String) {
        if (_ui.value.runningSuite != null) return
        _ui.update { it.copy(runningSuite = kind) }
        viewModelScope.launch {
            try {
                val suite: SuiteResult = withContext(Dispatchers.IO) {
                    val work = File(app.cacheDir, "dev-tests").apply { mkdirs() }
                    when (kind) {
                        "selftest" -> ProtocolSelfTest.run(work)
                        "attacks" -> ProtocolAttackBattery.run(work)
                        else -> ReferenceVectorChecks.run(container.vectorJson, work)
                    }
                }
                val logs = withContext(Dispatchers.IO) {
                    container.devLog.add(
                        if (suite.ok) "INFO" else "ERROR", "dev",
                        "${suite.title}: ${suite.passed}/${suite.total} passed, ${suite.failed} failed"
                    )
                    container.devLog.tail(240)
                }
                _ui.update { state ->
                    val updated = when (kind) {
                        "selftest" -> state.copy(selfTest = suite)
                        "attacks" -> state.copy(attackSuite = suite)
                        else -> state.copy(vectorSuite = suite)
                    }
                    updated.copy(runningSuite = null, logs = logs)
                }
                if (suite.ok) notify("${suite.passed}/${suite.total} checks passed")
                else notify("${suite.failed} check(s) failed — see Developer log", true)
            } catch (e: Exception) {
                _ui.update { it.copy(runningSuite = null) }
                notify(e.message ?: "Suite crashed", true)
            }
        }
    }

    fun runBenchmark() {
        if (_ui.value.benchmarkRunning) return
        _ui.update { it.copy(benchmarkRunning = true) }
        viewModelScope.launch {
            try {
                val rows = withContext(Dispatchers.IO) {
                    val work = File(app.cacheDir, "benchmark").apply {
                        deleteRecursively()
                        mkdirs()
                    }
                    val sizes = listOf(
                        "0.1 MiB" to 104_858L,
                        "1 MiB" to 1_048_576L,
                        "5 MiB" to 5_242_880L,
                        "20 MiB" to 20_971_520L
                    )
                    val result = ArrayList<BenchmarkRow>()
                    for ((label, size) in sizes) {
                        val key = Crypto.randomBytes(32)
                        val source = File(work, "src-$label.bin")
                        val payload = File(work, "payload.enc")
                        val opened = File(work, "opened.bin")
                        try {
                            writePattern(source, size)
                            val seal = FileTransfer.sealFile(key, source, payload)
                            val open = FileTransfer.openFile(key, payload, opened, seal.manifestHex)
                            val sourceHash = Transfer.sha256Hex(source)
                            val openedHash = Transfer.sha256Hex(opened)
                            if (sourceHash != openedHash) {
                                throw LetheException.TransferError("benchmark round-trip mismatch at $label")
                            }
                            result += BenchmarkRow(
                                label = label,
                                plaintextBytes = seal.plaintextBytes,
                                ciphertextBytes = seal.ciphertextBytes,
                                chunkCount = seal.chunkCount,
                                sealMs = seal.elapsedMs,
                                openMs = open.elapsedMs
                            )
                            payload.delete()
                            opened.delete()
                            source.delete()
                        } finally {
                            wipe(key)
                        }
                    }
                    work.deleteRecursively()
                    result
                }
                val logs = withContext(Dispatchers.IO) {
                    container.devLog.add(
                        "INFO", "dev",
                        "Benchmark on this phone (local files, no radio): " +
                            rows.joinToString("; ") { "${it.label}: ${it.chunkCount} chunks, seal ${it.sealMs} ms, open ${it.openMs} ms" }
                    )
                    container.devLog.tail(240)
                }
                _ui.update { it.copy(benchmarkRunning = false, benchmark = rows, logs = logs) }
                notify("Benchmark complete")
            } catch (e: Exception) {
                _ui.update { it.copy(benchmarkRunning = false) }
                notify(e.message ?: "Benchmark failed", true)
            }
        }
    }

    // --------------------------------------------------------------- ceremony
    fun startCeremony(source: CeremonySource, setup: CeremonySetup) {
        if (_ui.value.ceremony.running) return
        val maxViews = setup.maxViews.coerceIn(1, 100)
        val note = setup.note.trim().take(120)
        val displayHint = when (source) {
            CeremonySource.Sample -> SAMPLE_NAME
            is CeremonySource.Picked -> source.displayName
        }
        _ui.update {
            it.copy(
                ceremony = CeremonyUi(running = true, displayName = displayHint),
                open = null
            )
        }
        viewModelScope.launch {
            var staging: File? = null
            try {
                val prepared = withContext(Dispatchers.IO) {
                    prepareStaging(source, setup, maxViews, note).also { staging = it.dir }
                }
                val outcome = withContext(Dispatchers.IO) {
                    val dev = container.devSettings
                    val trust = if (dev.developerMode) dev.trustScore else 1.0
                    val skew = if (dev.developerMode) dev.senderClockSkewSeconds else 0L
                    container.newCeremonyRunner().run(
                        CeremonyOptions(
                            sourceFile = prepared.file,
                            displayName = prepared.displayName,
                            mimeType = prepared.mimeType,
                            originalSize = prepared.size,
                            maxViews = maxViews,
                            expirySeconds = setup.expirySeconds,
                            note = note,
                            trustScore = trust,
                            senderClockSkewSeconds = skew
                        )
                    )
                }
                val (packages, logs) = withContext(Dispatchers.IO) {
                    container.vaultStore.listPackages() to container.devLog.tail(240)
                }
                _ui.update {
                    it.copy(
                        ceremony = CeremonyUi(
                            running = false,
                            steps = outcome.steps,
                            success = outcome.success,
                            packageId = outcome.packageId,
                            error = outcome.error,
                            errorPhase = outcome.errorPhase,
                            keyFingerprint = outcome.keyFingerprint,
                            displayName = prepared.displayName
                        ),
                        packages = packages,
                        logs = logs
                    )
                }
                if (!outcome.success) {
                    notify("Ceremony stopped at phase ${outcome.errorPhase}: ${outcome.error}", true)
                }
            } catch (e: Exception) {
                val message = e.message ?: e::class.java.simpleName
                withContext(Dispatchers.IO) { container.devLog.add("ERROR", "ceremony", "Ceremony failed: $message") }
                _ui.update {
                    it.copy(
                        ceremony = CeremonyUi(running = false, success = false, error = message, displayName = displayHint),
                        logs = container.devLog.tail(240)
                    )
                }
                notify("Ceremony failed: $message", true)
            } finally {
                withContext(Dispatchers.IO) { staging?.deleteRecursively() }
            }
        }
    }

    private data class PreparedSource(
        val dir: File,
        val file: File,
        val displayName: String,
        val mimeType: String?,
        val size: Long
    )

    private fun prepareStaging(
        source: CeremonySource,
        setup: CeremonySetup,
        maxViews: Int,
        note: String
    ): PreparedSource {
        val id = UUID.randomUUID().toString()
        val dir = File(app.cacheDir, "stage/$id")
        dir.mkdirs()
        return try {
            when (source) {
            CeremonySource.Sample -> {
                val file = File(dir, SAMPLE_NAME)
                file.writeText(SAMPLE_BRIEF, StandardCharsets.UTF_8)
                PreparedSource(dir, file, SAMPLE_NAME, "text/plain", file.length())
            }
            is CeremonySource.Picked -> {
                val candidate = source.displayName.trim().ifBlank { "lethe-file" }
                val safeName = candidate.replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), "_").take(80).ifBlank { "lethe-file" }
                if (source.suppliedSize != null && source.suppliedSize > MAX_INPUT_BYTES) {
                    throw LetheException.StorageError("Selected file is larger than the POC limit of ${MAX_INPUT_BYTES / (1024 * 1024)} MiB")
                }
                val file = File(dir, safeName)
                val input = app.contentResolver.openInputStream(source.uri)
                    ?: throw LetheException.StorageError("could not open the selected file (permission or provider issue)")
                input.use { ins ->
                    file.outputStream().use { outs -> ins.copyTo(outs) }
                }
                if (file.length() > MAX_INPUT_BYTES) {
                    throw LetheException.StorageError("Selected file is larger than the POC limit of ${MAX_INPUT_BYTES / (1024 * 1024)} MiB")
                }
                if (file.length() == 0L) {
                    // The reference can seal an empty file, but a proof-of-concept demo is
                    // more useful with content; still allow it (preview will simply be empty).
                }
                val mime = source.mimeType ?: app.contentResolver.getType(source.uri)
                PreparedSource(dir, file, candidate.take(96), mime, file.length())
            }
            }
        } catch (e: Exception) {
            dir.deleteRecursively()
            throw e
        }
    }

    fun resetCeremony() {
        _ui.update { it.copy(ceremony = CeremonyUi(), open = null) }
    }

    // ------------------------------------------------------------------ view
    fun attemptView(packageId: String) {
        if (_ui.value.open?.loading == true) return
        _ui.update { it.copy(open = OpenUi(packageId, loading = true)) }
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { container.vaultStore.viewPackage(packageId) }
            }
            val refreshed = withContext(Dispatchers.IO) {
                runCatching { container.vaultStore.listPackages() to container.devLog.tail(240) }
            }
            val packages = refreshed.getOrNull()?.first ?: _ui.value.packages
            val logs = refreshed.getOrNull()?.second ?: _ui.value.logs
            result.fold(
                onSuccess = { outcome ->
                    _ui.update {
                        it.copy(
                            open = OpenUi(packageId, loading = false, outcome = outcome),
                            packages = packages,
                            logs = logs
                        )
                    }
                },
                onFailure = { error ->
                    val denied = error is LetheException.AccessError
                    _ui.update {
                        it.copy(
                            open = OpenUi(
                                packageId = packageId,
                                loading = false,
                                deniedMessage = if (denied) (error.message ?: com.noahx.lethe.core.ACCESS_DENIED) else null,
                                error = if (denied) null else (error.message ?: error::class.java.simpleName)
                            ),
                            packages = packages,
                            logs = logs
                        )
                    }
                }
            )
        }
    }

    fun clearOpenResult() {
        _ui.update { it.copy(open = null) }
    }

    // ---------------------------------------------------------------- manage
    fun deletePackage(packageId: String) {
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { container.vaultStore.deletePackage(packageId) }
                _ui.update { state ->
                    state.copy(open = if (state.open?.packageId == packageId) null else state.open)
                }
                reloadVaultAndLogs()
                notify("Package deleted")
            } catch (e: Exception) {
                notify(e.message ?: "Could not delete package", true)
            }
        }
    }

    fun clearAllPackages() {
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { container.vaultStore.clearAllPackages() }
                _ui.update { it.copy(open = null) }
                reloadVaultAndLogs()
                notify("Vault cleared")
            } catch (e: Exception) {
                notify(e.message ?: "Could not clear vault", true)
            }
        }
    }

    fun clearOpenedCache() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { container.vaultStore.clearOpenedCache() }
            _ui.update { it.copy(open = null) }
            notify("Decrypted cache copies cleared")
        }
    }

    fun resetRing() {
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { container.resetRing() }
                reloadDeviceAndVault()
                notify("Ring re-provisioned")
            } catch (e: Exception) {
                notify(e.message ?: "Ring provisioning failed", true)
            }
        }
    }

    fun resetIdentity() {
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { container.resetIdentity() }
                reloadDeviceAndVault()
                notify("Device identity rotated; a new ring was provisioned")
            } catch (e: Exception) {
                notify(e.message ?: "Identity rotation failed", true)
            }
        }
    }

    fun clearLogs() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                container.devLog.clear()
                container.devLog.add("INFO", "dev", "Audit log cleared by user")
            }
            reloadVaultAndLogs()
            notify("Audit log cleared")
        }
    }

    fun logNfcEvent(level: String, detail: String) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { container.devLog.add(level, "nfc", detail) }
            reloadVaultAndLogs()
        }
    }

    private fun writePattern(file: File, size: Long) {
        val block = Crypto.randomBytes(64 * 1024)
        file.outputStream().use { out ->
            var remaining = size
            while (remaining > 0) {
                val n = minOf(remaining, block.size.toLong()).toInt()
                out.write(block, 0, n)
                remaining -= n
            }
        }
        wipe(block)
    }

    companion object {
        const val SAMPLE_NAME = "lethe-brief.txt"
        private const val MAX_INPUT_BYTES = 100L * 1024 * 1024
        val SAMPLE_BRIEF = """
            LETHE FIELD DEMO PAYLOAD — SAMPLE ONLY
            ==========================================================
            Memo: Offline clinical handoff, Ward 7B
            Patient rounds summary and medication schedule for the night shift.
            This file must reach the on-call team with no network, no cloud,
            and no central server — trust established by tap, key never sent.

            If you are reading this plaintext, the session key handshake worked
            and the single permitted view was consumed.
            After Phase 9 the wrapping key is deleted, the slot is unlinked,
            and this payload remains only as AES-256-GCM ciphertext.

            This is a proof-of-concept fixture generated by the app, not real
            patient data. -- Team LETHE / VJCET project
        """.trimIndent()
    }
}

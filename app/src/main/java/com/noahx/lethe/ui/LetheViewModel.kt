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
import com.noahx.lethe.core.Ring
import com.noahx.lethe.core.Policy
import com.noahx.lethe.core.toHex
import com.noahx.lethe.core.base64ToBytes
import com.noahx.lethe.core.hexToBytes
import com.noahx.lethe.link.FrameChannel
import com.noahx.lethe.link.PeerLink
import com.noahx.lethe.link.RealSession
import com.noahx.lethe.link.ReceivedPackage
import com.noahx.lethe.link.SenderConfig
import com.noahx.lethe.link.SessionIdentity
import com.noahx.lethe.link.WifiDirectManager
import com.noahx.lethe.link.FrameType
import com.noahx.lethe.data.PocIssuer
import android.net.wifi.p2p.WifiP2pDevice
import android.net.wifi.p2p.WifiP2pInfo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import java.net.ServerSocket
import java.net.SocketTimeoutException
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

    // ------------------------------------------------------- two-phone link
    private var p2p: WifiDirectManager? = null
    private var serverSocket: ServerSocket? = null
    private var activeChannel: FrameChannel? = null
    private var transferJob: Job? = null
    private var pendingSendSource: CeremonySource? = null
    private var pendingSendDisplayName: String? = null
    private var pendingReceived: ReceivedPackage? = null
    private var receiveWorkDir: File? = null
    private var groupHandled: Boolean = false
    private var p2pWantsHost: Boolean = false
    private var pendingPackageId: String? = null
    private var transferMaxViews: Int = 1
    private var transferExpirySeconds: Long? = null
    private var transferNote: String = "One view, then the key is erased."

    init {
        refreshAll()
    }

    override fun onCleared() {
        cleanupTransferResources()
        super.onCleared()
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

    // ============================================================ two-phone
    fun setTransferRole(role: LinkRole) {
        if (_ui.value.transfer.running) return
        _ui.update { it.copy(transfer = it.transfer.copy(role = role, sentSummary = null, received = null)) }
    }

    fun setTransferMode(mode: LinkMode) {
        if (_ui.value.transfer.running) return
        _ui.update { it.copy(transfer = it.transfer.copy(mode = mode, p2pError = null)) }
    }

    fun setHostAddress(text: String) {
        _ui.update { it.copy(transfer = it.transfer.copy(hostAddress = text.trim().take(120))) }
    }

    fun setPort(text: String) {
        _ui.update { it.copy(transfer = it.transfer.copy(port = text.filter { c -> c.isDigit() }.take(5))) }
    }

    fun setTransferSource(source: CeremonySource) {
        pendingSendSource = source
    }

    fun setTransferPolicy(maxViews: Int, expirySeconds: Long?, note: String) {
        transferMaxViews = maxViews.coerceIn(1, 100)
        transferExpirySeconds = expirySeconds?.let { it.coerceIn(1L, 86_400L * 30) }
        transferNote = note.trim().take(120)
    }

    /** Pin the peer's physical ring as the expected identity for this session. */
    fun pinPeerRing(ring: Ring) {
        try {
            if (!ring.verify(PocIssuer.publicKey)) {
                throw com.noahx.lethe.core.LetheException.RingError("ring issuer seal invalid — not a LETHE POC ring")
            }
            val own = _ui.value.identity
            if (own != null && ring.devicePub.contentEquals(own.publicKey)) {
                throw com.noahx.lethe.core.LetheException.RingError("that is this phone's ring — read the OTHER phone's ring")
            }
            _ui.update {
                it.copy(
                    transfer = it.transfer.copy(
                        peerRing = ring,
                        message = "Peer ring pinned: owner ${ring.ownerId.toHex().take(16)}… · device key ${ring.devicePub.toHex().take(12)}…",
                        error = null
                    )
                )
            }
        } catch (e: Exception) {
            notify(e.message ?: "Could not pin peer ring", true)
        }
    }

    /** Emulator/no-NFC fallback: paste the 128-byte ring image as hex or base64. */
    fun pinPeerRingText(text: String) {
        try {
            val normalized = text.trim().replace(Regex("\\s+"), "")
            if (normalized.isEmpty()) throw IllegalArgumentException("Paste the other phone's ring image first")
            val bytes = if (normalized.matches(Regex("[0-9a-fA-F]+"))) {
                normalized.hexToBytes()
            } else {
                try {
                    android.util.Base64.decode(normalized, android.util.Base64.DEFAULT)
                } catch (_: Exception) {
                    android.util.Base64.decode(normalized, android.util.Base64.URL_SAFE)
                }
            }
            pinPeerRing(Ring.unpack(bytes))
        } catch (e: Exception) {
            notify(e.message ?: "Ring image is not valid hex/base64", true)
        }
    }

    private fun isTransferBusy(): Boolean {
        if (_ui.value.transfer.running) {
            notify("A transfer is already running", true)
            return true
        }
        if (pendingReceived != null) {
            notify("Accept or discard the received package first", true)
            return true
        }
        return false
    }

    private fun requirePinnedPeer(): Ring? {
        val ring = _ui.value.transfer.peerRing
        if (ring == null) notify("Tap or paste the other phone's ring first", true)
        return ring
    }

    private fun resetLinkUi(role: LinkRole, mode: LinkMode, stage: TransferStage, message: String) {
        _ui.update { state ->
            val old = state.transfer
            state.copy(
                transfer = TransferUi(
                    mode = mode,
                    role = role,
                    stage = stage,
                    running = true,
                    message = message,
                    progress = message,
                    peerRing = old.peerRing,
                    hostAddress = old.hostAddress,
                    port = old.port
                )
            )
        }
    }

    fun startManualHost() {
        if (isTransferBusy() || requirePinnedPeer() == null) return
        val role = _ui.value.transfer.role
        val port = _ui.value.transfer.port.toIntOrNull()?.takeIf { it in 1024..65535 } ?: PeerLink.DEFAULT_PORT
        cleanupTransferResources()
        resetLinkUi(role, LinkMode.MANUAL_IP, TransferStage.WAITING, "Listening on port $port — waiting for the other phone…")
        transferJob = viewModelScope.launch {
            try {
                val ips = withContext(Dispatchers.IO) { PeerLink.localAddresses(app) }
                val all = (listOfNotNull(ips.wifiIp) + ips.others).distinct()
                _ui.update {
                    it.copy(
                        transfer = it.transfer.copy(
                            localIps = all,
                            message = "Listening on port $port. Other phone: enter this phone's Wi-Fi IP and port $port."
                        )
                    )
                }
                val server = withContext(Dispatchers.IO) { PeerLink.openServer(port) }
                serverSocket = server
                val channel = withContext(Dispatchers.IO) { PeerLink.accept(server) }
                activeChannel = channel
                runTransferSession(channel)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                failTransfer(e)
            }
        }
    }

    fun joinManual() {
        if (isTransferBusy() || requirePinnedPeer() == null) return
        val role = _ui.value.transfer.role
        val host = _ui.value.transfer.hostAddress.trim()
        val port = _ui.value.transfer.port.toIntOrNull()?.takeIf { it in 1024..65535 } ?: PeerLink.DEFAULT_PORT
        if (host.isEmpty()) {
            notify("Enter the host phone's Wi-Fi IP address", true)
            return
        }
        cleanupTransferResources()
        resetLinkUi(role, LinkMode.MANUAL_IP, TransferStage.CONNECTING, "Connecting to $host:$port…")
        transferJob = viewModelScope.launch {
            try {
                val channel = withContext(Dispatchers.IO) { PeerLink.connect(host, port) }
                activeChannel = channel
                runTransferSession(channel)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                failTransfer(e)
            }
        }
    }

    private fun ensureP2p(): WifiDirectManager {
        var manager = p2p
        if (manager == null) {
            manager = WifiDirectManager(app)
            manager.listener = object : WifiDirectManager.Listener {
                override fun onStateChanged(enabled: Boolean, reason: String?) {
                    if (!enabled) {
                        val message = reason ?: "Wi-Fi Direct is disabled"
                        if (_ui.value.transfer.running && _ui.value.transfer.mode == LinkMode.WIFI_DIRECT) {
                            failTransferMessage(message)
                        } else {
                            _ui.update { it.copy(transfer = it.transfer.copy(p2pError = message)) }
                        }
                    }
                }

                override fun onPeersChanged(peers: List<WifiP2pDevice>) {
                    _ui.update { it.copy(transfer = it.transfer.copy(peers = peers)) }
                }

                override fun onGroupInfo(info: WifiP2pInfo?) {
                    if (info == null || !info.groupFormed) return
                    val owner = info.isGroupOwner
                    _ui.update {
                        it.copy(
                            transfer = it.transfer.copy(
                                isGroupOwner = owner,
                                groupOwnerAddress = info.groupOwnerAddress?.hostAddress
                            )
                        )
                    }
                    if (groupHandled || !_ui.value.transfer.running) return
                    groupHandled = true
                    startP2pSocket(owner, info.groupOwnerAddress?.hostAddress)
                }

                override fun onError(message: String) {
                    if (_ui.value.transfer.running) failTransferMessage(message)
                }
            }
            p2p = manager
        }
        manager.start()
        return manager
    }

    private fun p2pPreflight(): WifiDirectManager? {
        val manager = ensureP2p()
        if (!manager.isSupported()) {
            failTransferMessage("Wi-Fi Direct is not supported on this phone — use Manual IP / hotspot")
            return null
        }
        val permission = manager.requiredRuntimePermission()
        if (permission != null && app.checkSelfPermission(permission) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            failTransferMessage("Permission required for Wi-Fi Direct: $permission")
            return null
        }
        if (!manager.isWifiEnabled()) {
            failTransferMessage("Wi-Fi is off — turn it on, or use Manual IP / hotspot")
            return null
        }
        if (!manager.isLocationEnabled()) {
            failTransferMessage("Location services must be on for Wi-Fi Direct peer discovery — enable Location or use Manual IP / hotspot")
            return null
        }
        return manager
    }

    private fun startP2pSocket(isOwner: Boolean, ownerAddress: String?) {
        val port = PeerLink.DEFAULT_PORT
        transferJob = viewModelScope.launch {
            try {
                _ui.update {
                    it.copy(
                        transfer = it.transfer.copy(
                            stage = TransferStage.CONNECTING,
                            running = true,
                            message = if (isOwner) "Wi-Fi Direct group ready at ${ownerAddress ?: "192.168.49.1"} — waiting for the joiner…"
                            else "Wi-Fi Direct group joined (owner ${ownerAddress ?: "?"}) — connecting…"
                        )
                    )
                }
                val channel = withContext(Dispatchers.IO) {
                    if (isOwner) {
                        val server = PeerLink.openServer(port)
                        serverSocket = server
                        PeerLink.accept(server)
                    } else {
                        PeerLink.connect(ownerAddress ?: "192.168.49.1", port)
                    }
                }
                activeChannel = channel
                runTransferSession(channel)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                failTransfer(e)
            }
        }
    }

    /** Host: create a Wi-Fi Direct group and wait for the joiner's TCP connection. */
    fun startWifiHost() {
        if (isTransferBusy() || requirePinnedPeer() == null) return
        val role = _ui.value.transfer.role
        cleanupTransferResources()
        resetLinkUi(role, LinkMode.WIFI_DIRECT, TransferStage.WAITING, "Creating a Wi-Fi Direct group…")
        val manager = p2pPreflight() ?: return
        p2pWantsHost = true
        groupHandled = false
        manager.createGroup()
    }

    /** Joiner: discover Wi-Fi Direct peers (the host phone should already be hosting). */
    fun discoverWifiPeers() {
        if (_ui.value.transfer.running) {
            // Re-discovery while the joiner is waiting is allowed.
            val manager = p2pPreflight() ?: return
            manager.discoverPeers()
            manager.requestPeers()
            return
        }
        if (requirePinnedPeer() == null) return
        val role = _ui.value.transfer.role
        cleanupTransferResources()
        resetLinkUi(role, LinkMode.WIFI_DIRECT, TransferStage.WAITING, "Searching for the host phone…")
        val manager = p2pPreflight() ?: return
        p2pWantsHost = false
        groupHandled = false
        manager.discoverPeers()
        manager.requestPeers()
    }

    /** Joiner: connect to the selected host device; ownership is read from WifiP2pInfo. */
    fun connectWifiPeer(deviceAddress: String) {
        if (!_ui.value.transfer.running) {
            notify("Start discovery first", true)
            return
        }
        val manager = p2pPreflight() ?: return
        groupHandled = false
        _ui.update {
            it.copy(transfer = it.transfer.copy(stage = TransferStage.CONNECTING, message = "Negotiating a Wi-Fi Direct group with the host…", progress = "Connecting…"))
        }
        manager.connect(deviceAddress)
    }

    private suspend fun runTransferSession(channel: FrameChannel) {
        val transfer = _ui.value.transfer
        val deviceState = withContext(Dispatchers.IO) { container.device() }
        val identity = SessionIdentity(
            name = deviceState.identity.name,
            signer = deviceState.identity,
            ring = deviceState.ring,
            issuerPub = PocIssuer.publicKey
        )
        val dev = container.devSettings
        val trust = if (dev.developerMode) dev.trustScore else 1.0
        val session = RealSession(
            identity = identity,
            log = { level, message ->
                // Called on the IO worker; the logger is safe to use there.
                runCatching { container.devLog.add(level, "link", message) }
            },
            onProgress = { progress ->
                val stage = if (
                    progress.contains("flight", true) || progress.contains("ciphertext", true) ||
                    progress.contains("Sealing", true)
                ) TransferStage.TRANSFERRING else TransferStage.HANDSHAKING
                _ui.update {
                    it.copy(transfer = it.transfer.copy(stage = stage, progress = progress, message = progress, error = null))
                }
            },
            replaySnapshot = container.replayStore.load(),
            onReplayMemory = { nonces -> runCatching { container.replayStore.save(nonces) } }
        )
        try {
            when (transfer.role) {
                LinkRole.SEND -> {
                    val source = pendingSendSource ?: CeremonySource.Sample
                    val prepared = withContext(Dispatchers.IO) {
                        prepareStaging(source, CeremonySetup(), transferMaxViews, transferNote)
                    }
                    try {
                        val policy = Policy(
                            maxViews = transferMaxViews,
                            expiresAt = transferExpirySeconds?.let { System.currentTimeMillis() / 1000L + it },
                            recipient = "@peer",
                            destruction = "cryptographic_erasure",
                            note = transferNote
                        )
                        val received = withContext(Dispatchers.IO) {
                            session.runSender(
                                channel,
                                SenderConfig(
                                    sourceFile = prepared.file,
                                    displayName = prepared.displayName,
                                    mimeType = prepared.mimeType,
                                    originalSize = prepared.size,
                                    policy = policy,
                                    expectedPeerRing = transfer.peerRing!!,
                                    expectedPeerName = null,
                                    trustScore = trust
                                )
                            )
                        }
                        _ui.update {
                            it.copy(
                                transfer = it.transfer.copy(
                                    stage = TransferStage.DONE,
                                    running = false,
                                    peerName = received.peerName,
                                    progress = "",
                                    message = "Flight delivered to signed peer ${received.peerName}; the receiver's session-key receipt is authenticated. Vault acceptance is a separate receiver step and is not confirmed back to this phone. The receiver's own key is erased after its allowed views.",
                                    sentSummary = SentSummary(
                                        displayName = received.displayName,
                                        ciphertextBytes = received.ciphertextSize,
                                        originalBytes = received.originalSize,
                                        chunkCount = received.chunkCount,
                                        manifestHex = received.manifestHex,
                                        receiverName = received.peerName,
                                        maxViews = received.envelope.policy.maxViews,
                                        recipient = received.envelope.policy.recipient,
                                        transferMs = received.flightElapsedMs
                                    )
                                )
                            )
                        }
                        notify("Flight delivered to ${received.peerName}; receiver must accept it into its vault")
                    } finally {
                        withContext(Dispatchers.IO) { prepared.dir.deleteRecursively() }
                    }
                }

                LinkRole.RECEIVE -> {
                    val workDir = File(app.cacheDir, "transfer-verify/${UUID.randomUUID()}").apply { mkdirs() }
                    receiveWorkDir = workDir
                    val received = withContext(Dispatchers.IO) {
                        session.runReceiver(channel, transfer.peerRing!!, null, workDir)
                    }
                    val packageId = "rx-" + UUID.randomUUID().toString().take(18)
                    pendingReceived = received
                    pendingPackageId = packageId
                    _ui.update {
                        it.copy(
                            transfer = it.transfer.copy(
                                stage = TransferStage.AWAITING_ACCEPT,
                                running = false,
                                peerName = received.peerName,
                                progress = "",
                                message = "Received from signed peer ${received.peerName}. Envelope signature, ring pin, manifest and ciphertext hash were checked. GCM tags are verified only when you open the package. Accept it into this phone's vault to enforce the policy locally.",
                                received = ReceivedUi(
                                    packageId = packageId,
                                    displayName = received.displayName,
                                    mimeType = received.mimeType,
                                    ciphertextBytes = received.ciphertextSize,
                                    originalBytes = received.originalSize,
                                    chunkCount = received.chunkCount,
                                    manifestHex = received.manifestHex,
                                    senderName = received.peerName,
                                    senderDevicePubHex = received.peerDevicePub.toHex(),
                                    maxViews = received.envelope.policy.maxViews,
                                    recipient = received.envelope.policy.recipient,
                                    expiresAt = received.envelope.policy.expiresAt,
                                    note = received.envelope.policy.note,
                                    transferMs = received.flightElapsedMs,
                                    accepted = false
                                )
                            )
                        )
                    }
                    notify("Flight received and integrity-checked — accept it into the vault")
                }
            }
            reloadVaultAndLogs()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            receiveWorkDir?.deleteRecursively()
            receiveWorkDir = null
            failTransfer(e)
        } finally {
            PeerLink.closeQuietly(channel)
            activeChannel = null
            try {
                serverSocket?.close()
            } catch (_: Exception) {
            }
            serverSocket = null
        }
    }

    /** Receiver: ingest the staged package into the local vault with a fresh wrapped KeySlot. */
    fun acceptReceived() {
        if (_ui.value.transfer.accepting || _ui.value.transfer.running) return
        val received = pendingReceived ?: return
        if (received.aesKey.size != 32) return
        val packageId = pendingPackageId ?: return
        val identity = _ui.value.identity ?: return
        _ui.update {
            it.copy(
                transfer = it.transfer.copy(
                    accepting = true,
                    message = "Accepting into this phone's vault…",
                    progress = "Creating a receiver-local wrapped KeySlot…"
                )
            )
        }
        viewModelScope.launch {
            try {
                val meta = withContext(Dispatchers.IO) {
                    container.vaultStore.ingestReceivedPackage(
                        packageId = packageId,
                        displayName = received.displayName,
                        mimeType = received.mimeType,
                        originalSize = received.originalSize,
                        chunkCount = received.chunkCount,
                        encryptedCiphertext = received.ciphertextFile
                            ?: throw LetheException.TransferError("staged ciphertext is missing"),
                        envelope = received.envelope,
                        senderName = received.peerName,
                        receiverName = identity.name,
                        senderDevicePub = received.peerDevicePub,
                        receiverDevicePub = identity.publicKey,
                        sessionId = received.sessionId,
                        manifestHex = received.manifestHex,
                        aesKey = received.aesKey
                    )
                }
                wipe(received.aesKey)
                pendingReceived?.ciphertextFile?.delete()
                pendingReceived?.ciphertextFile?.parentFile?.deleteRecursively()
                receiveWorkDir?.deleteRecursively()
                receiveWorkDir = null
                pendingReceived = null
                pendingPackageId = null
                _ui.update {
                    it.copy(
                        transfer = it.transfer.copy(
                            stage = TransferStage.DONE,
                            running = false,
                            accepting = false,
                            progress = "",
                            message = "Stored in this phone's vault as a normal package. Open it from the Vault to use a permitted view (${meta.maxViews} allowed).",
                            received = it.transfer.received?.copy(packageId = meta.id, accepted = true)
                        )
                    )
                }
                reloadVaultAndLogs()
                notify("Received package stored in the vault")
            } catch (e: Exception) {
                failTransfer(e)
            }
        }
    }

    fun cancelTransfer() {
        if (_ui.value.transfer.accepting) {
            notify("Accept is in progress; wait for it to finish", true)
            return
        }
        cleanupTransferResources()
        _ui.update { state ->
            val old = state.transfer
            state.copy(
                transfer = TransferUi(
                    mode = old.mode,
                    role = old.role,
                    peerRing = old.peerRing,
                    hostAddress = old.hostAddress,
                    port = old.port,
                    message = "Transfer cancelled. Sockets were closed, the staged ciphertext was deleted and the pending receiver key was wiped."
                )
            )
        }
    }

    private fun cleanupTransferResources() {
        transferJob?.cancel()
        transferJob = null
        PeerLink.closeQuietly(activeChannel)
        activeChannel = null
        try {
            serverSocket?.close()
        } catch (_: Exception) {
        }
        serverSocket = null
        pendingReceived?.aesKey?.let { wipe(it) }
        pendingReceived?.ciphertextFile?.delete()
        pendingReceived = null
        receiveWorkDir?.deleteRecursively()
        receiveWorkDir = null
        pendingPackageId = null
        groupHandled = false
        try {
            p2p?.removeGroup()
            p2p?.stop()
        } catch (_: Exception) {
        }
    }

    private fun failTransfer(e: Throwable) {
        failTransferMessage(e.message ?: e::class.java.simpleName)
    }

    private fun failTransferMessage(message: String) {
        _ui.update {
            it.copy(
                transfer = it.transfer.copy(
                    stage = TransferStage.FAILED,
                    running = false,
                    accepting = false,
                    error = message,
                    progress = "",
                    message = "Transfer failed"
                )
            )
        }
        withContextLog("ERROR", "link", "Transfer failed: $message")
        notify("Transfer failed: $message", true)
    }

    fun reportTransferSetupError(message: String) {
        notify(message, true)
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

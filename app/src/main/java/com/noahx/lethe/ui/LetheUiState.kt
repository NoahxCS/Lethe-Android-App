package com.noahx.lethe.ui

import android.net.Uri
import com.noahx.lethe.core.Ring
import com.noahx.lethe.data.DeviceIdentity
import com.noahx.lethe.data.LogEntry
import com.noahx.lethe.data.PackageSummary
import com.noahx.lethe.data.ViewOutcome
import com.noahx.lethe.domain.PhaseResult
import com.noahx.lethe.selftest.SuiteResult

data class UiNotice(
    val id: Long,
    val text: String,
    val isError: Boolean = false
)

data class CeremonyUi(
    val running: Boolean = false,
    val steps: List<PhaseResult> = emptyList(),
    val success: Boolean? = null,
    val packageId: String? = null,
    val error: String? = null,
    val errorPhase: Int? = null,
    val keyFingerprint: String? = null,
    val displayName: String? = null
) {
    val started: Boolean get() = running || steps.isNotEmpty() || success != null || error != null
}

data class OpenUi(
    val packageId: String,
    val loading: Boolean = false,
    val outcome: ViewOutcome? = null,
    val deniedMessage: String? = null,
    val error: String? = null
)

data class BenchmarkRow(
    val label: String,
    val plaintextBytes: Long,
    val ciphertextBytes: Long,
    val chunkCount: Int,
    val sealMs: Long,
    val openMs: Long
)

sealed interface CeremonySource {
    data object Sample : CeremonySource
    data class Picked(
        val uri: Uri,
        val displayName: String,
        val mimeType: String?,
        val suppliedSize: Long?
    ) : CeremonySource
}

data class CeremonySetup(
    val maxViews: Int = 1,
    val expirySeconds: Long? = null,
    val note: String = "One view, then the key is erased."
)

data class LetheUiState(
    val loading: Boolean = true,
    val fatalError: String? = null,
    val identity: DeviceIdentity? = null,
    val ring: Ring? = null,
    val packages: List<PackageSummary> = emptyList(),
    val ceremony: CeremonyUi = CeremonyUi(),
    val open: OpenUi? = null,
    val devEnabled: Boolean = false,
    val trustScore: Double = 1.0,
    val skewSeconds: Long = 0L,
    val selfTest: SuiteResult? = null,
    val attackSuite: SuiteResult? = null,
    val vectorSuite: SuiteResult? = null,
    val runningSuite: String? = null,
    val benchmark: List<BenchmarkRow> = emptyList(),
    val benchmarkRunning: Boolean = false,
    val logs: List<LogEntry> = emptyList(),
    val notice: UiNotice? = null
)


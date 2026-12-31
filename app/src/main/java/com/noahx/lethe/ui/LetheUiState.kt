package com.noahx.lethe.ui

import android.net.Uri
import com.noahx.lethe.core.Ring
import com.noahx.lethe.data.DeviceIdentity
import com.noahx.lethe.data.LogEntry
import com.noahx.lethe.data.PackageSummary
import com.noahx.lethe.data.ViewOutcome
import com.noahx.lethe.domain.PhaseResult
import com.noahx.lethe.selftest.SuiteResult
import android.net.wifi.p2p.WifiP2pDevice
import com.noahx.lethe.data.PackageStatus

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

enum class LinkMode(val label: String, val hint: String) {
    WIFI_DIRECT("Wi-Fi Direct", "No router needed. Host creates a group; joiner discovers and connects."),
    MANUAL_IP("Manual IP / hotspot", "Use any shared Wi-Fi or phone hotspot. Host shows its IP; joiner enters it.")
}

enum class LinkRole(val label: String) {
    SEND("Send a file"),
    RECEIVE("Receive a file")
}

enum class TransferStage(val label: String) {
    IDLE("Not started"),
    WAITING("Waiting"),
    CONNECTING("Connecting"),
    HANDSHAKING("Ring-pinned handshake"),
    TRANSFERRING("Transferring"),
    AWAITING_ACCEPT("Awaiting receiver acceptance"),
    DONE("Done"),
    FAILED("Failed")
}

data class TransferUi(
    val mode: LinkMode = LinkMode.WIFI_DIRECT,
    val role: LinkRole = LinkRole.SEND,
    val stage: TransferStage = TransferStage.IDLE,
    val running: Boolean = false,
    val message: String = "",
    val progress: String = "",
    val peerName: String? = null,
    val peerRing: Ring? = null,
    val isGroupOwner: Boolean? = null,
    val groupOwnerAddress: String? = null,
    val localIps: List<String> = emptyList(),
    val peers: List<WifiP2pDevice> = emptyList(),
    val p2pError: String? = null,
    val hostAddress: String = "192.168.49.1",
    val port: String = "8988",
    val received: ReceivedUi? = null,
    val sentSummary: SentSummary? = null,
    val accepting: Boolean = false,
    val error: String? = null
) {
    val active: Boolean get() = running || stage == TransferStage.DONE || stage == TransferStage.FAILED || stage == TransferStage.AWAITING_ACCEPT
}

data class ReceivedUi(
    val packageId: String,
    val displayName: String,
    val mimeType: String?,
    val ciphertextBytes: Long,
    val originalBytes: Long,
    val chunkCount: Int,
    val manifestHex: String,
    val senderName: String,
    val senderDevicePubHex: String,
    val maxViews: Int,
    val recipient: String,
    val expiresAt: Long?,
    val note: String,
    val transferMs: Long,
    val accepted: Boolean,
    val autoViewed: Boolean = false
)

data class SentSummary(
    val displayName: String,
    val ciphertextBytes: Long,
    val originalBytes: Long,
    val chunkCount: Int,
    val manifestHex: String,
    val receiverName: String,
    val maxViews: Int,
    val recipient: String,
    val transferMs: Long
)

/** Link UI callback types kept in this file so screens stay simple. */
data class TransferSettings(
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
    val transfer: TransferUi = TransferUi(),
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

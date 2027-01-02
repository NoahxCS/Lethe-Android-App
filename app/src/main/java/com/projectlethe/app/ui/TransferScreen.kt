package com.projectlethe.app.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Nfc
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.projectlethe.app.core.toHex
import com.projectlethe.app.core.v2.V2
import com.projectlethe.app.ui.theme.LetheAmber
import com.projectlethe.app.ui.theme.LetheBlue
import com.projectlethe.app.ui.theme.LetheMuted
import com.projectlethe.app.ui.theme.LetheRose
import com.projectlethe.app.ui.theme.LetheTeal
import com.projectlethe.app.ui.theme.LetheText
import java.util.Locale

private val TRANSFER_EXPIRY = listOf(
    "Never" to null,
    "1 hour" to 3_600L,
    "24 hours" to 86_400L,
    "7 days" to 604_800L
)
private val TRANSFER_NOT_BEFORE = listOf(
    "None" to null,
    "+1 min" to 60L,
    "+5 min" to 300L,
    "+30 min" to 1_800L
)
private val TRANSFER_VIEWS = listOf(1, 2, 3, 5)

private enum class NfcPurpose { PIN_PEER, EXTRA_TAP, ATTEST_OWN }

@Composable
fun TransferScreen(
    ui: LetheUiState,
    viewModel: LetheViewModel,
    onOpenPackage: (String) -> Unit
) {
    val context = LocalContext.current
    val transfer = ui.transfer
    val ownRing = ui.ring

    var nfcPurpose by remember { mutableStateOf<NfcPurpose?>(null) }
    var pickedLabel by rememberSaveable { mutableStateOf("lethe-brief.txt") }
    var maxViews by rememberSaveable { mutableIntStateOf(1) }
    var expiryIndex by rememberSaveable { mutableIntStateOf(0) }
    var notBeforeIndex by rememberSaveable { mutableIntStateOf(0) }
    var note by rememberSaveable { mutableStateOf("One view, then the key is erased.") }
    var showAdvancedPolicy by rememberSaveable { mutableStateOf(false) }
    var extraLabel by rememberSaveable { mutableStateOf("") }
    var extraPub by rememberSaveable { mutableStateOf("") }
    var extraViews by rememberSaveable { mutableStateOf("1") }
    var extraExpiry by rememberSaveable { mutableStateOf("") }
    var pendingP2pAction by remember { mutableStateOf<(() -> Unit)?>(null) }

    val p2pPermissions = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            arrayOf(Manifest.permission.NEARBY_WIFI_DEVICES)
        } else {
            arrayOf(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION
            )
        }
    }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        val action = pendingP2pAction
        pendingP2pAction = null
        if (p2pPermissions.all { result[it] == true }) {
            action?.invoke()
        } else {
            viewModel.reportTransferSetupError("Wi-Fi Direct permission denied — use Manual IP / hotspot instead")
        }
    }
    val withP2pPermission: (() -> Unit) -> Unit = { action ->
        if (p2pPermissions.all {
                ContextCompat.checkSelfPermission(context, it) == android.content.pm.PackageManager.PERMISSION_GRANTED
            }) {
            action()
        } else {
            pendingP2pAction = action
            permissionLauncher.launch(p2pPermissions)
        }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val info = queryFileInfo(context, uri)
            pickedLabel = info.name
            viewModel.setTransferSource(
                PayloadSource.Picked(uri, info.name, info.mimeType, info.size)
            )
        }
    }

    LaunchedEffect(Unit) {
        viewModel.setTransferSource(PayloadSource.Sample)
        viewModel.setTransferPolicy(maxViews, TRANSFER_EXPIRY[expiryIndex].second, TRANSFER_NOT_BEFORE[notBeforeIndex].second, note)
    }
    LaunchedEffect(maxViews, expiryIndex, notBeforeIndex, note) {
        viewModel.setTransferPolicy(maxViews, TRANSFER_EXPIRY[expiryIndex].second, TRANSFER_NOT_BEFORE[notBeforeIndex].second, note)
    }

    val activePurpose = nfcPurpose
    if (activePurpose != null && ownRing != null) {
        val mode = when (activePurpose) {
            NfcPurpose.PIN_PEER, NfcPurpose.EXTRA_TAP -> NfcMode.READ_PEER
            NfcPurpose.ATTEST_OWN -> NfcMode.ATTEST_OWN
        }
        val onPeerRead: ((com.projectlethe.app.data.NfcRingRead, com.projectlethe.app.core.v2.AotbcInput, Double, Int) -> Unit)? =
            if (mode == NfcMode.READ_PEER) {
                { read, aotbc, _, _ ->
                    val payload = read.teraPayload
                    if (payload != null) {
                        when (activePurpose) {
                            NfcPurpose.PIN_PEER -> viewModel.pinPeerRingV2(read.ring, payload, aotbc)
                            NfcPurpose.EXTRA_TAP -> viewModel.recordExtraAotbc(read.ring, payload, aotbc)
                            NfcPurpose.ATTEST_OWN -> Unit
                        }
                        nfcPurpose = null
                    } else {
                        viewModel.logNfcEvent("ERROR", "NFC read returned no TERA payload; refusing to accept the ring read")
                    }
                }
            } else null
        NfcRingScreen(
            mode = mode,
            currentRing = ownRing,
            viewModel = viewModel,
            identity = ui.identity,
            onBack = { nfcPurpose = null },
            onLog = viewModel::logNfcEvent,
            onPeerRead = onPeerRead
        )
        return
    }

    val pinned = transfer.peerRing
    val pinSpent = transfer.pinConsumed && pinned == null

    LazyColumn(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item(key = "intro") {
            ScreenHeader(
                eyebrow = "Two-phone transfer",
                title = if (transfer.role == LinkRole.SEND) "Send to the other phone" else "Receive from the other phone",
                subtitle = "Each phone reads the other's ring over NFC first. One ring read authorises one transfer, and the key is erased after the last view you allow."
            )
        }

        item(key = "role") {
            LetheCard {
                SectionLabel("1 · Your role")
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ChoiceChip("Send", transfer.role == LinkRole.SEND) {
                        if (!transfer.running) viewModel.setTransferRole(LinkRole.SEND)
                    }
                    ChoiceChip("Receive", transfer.role == LinkRole.RECEIVE) {
                        if (!transfer.running) viewModel.setTransferRole(LinkRole.RECEIVE)
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    if (transfer.role == LinkRole.SEND) {
                        "You start the transfer: this phone signs Tap 1 and sends the sealed file."
                    } else {
                        "The other phone starts. This phone answers Tap 2, verifies every frame, then accepts the file into your vault."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = LetheMuted,
                    lineHeight = 18.sp
                )
            }
        }

        item(key = "peer-ring") {
            LetheCard {
                SectionLabel("2 · Pin the other phone's ring")
                Spacer(Modifier.height(8.dp))
                Text(
                    "Hold the other phone's ring to the back of this phone. Its issuer seal and revocation status are checked, its TERA counter must not go backwards, and the tap is scored from device-reported tap telemetry (AOTBC) — a heuristic, not a relay or distance proof. A low score asks for a second tap.",
                    style = MaterialTheme.typography.bodySmall,
                    color = LetheMuted,
                    lineHeight = 18.sp
                )
                Spacer(Modifier.height(12.dp))
                if (ownRing != null) {
                    PillButton(
                        text = if (pinSpent) "Read the ring again" else "Read the other phone's ring",
                        onClick = { nfcPurpose = NfcPurpose.PIN_PEER },
                        icon = Icons.Rounded.Nfc,
                        style = if (pinned == null) PillButtonStyle.Primary else PillButtonStyle.Glass,
                        enabled = !transfer.running,
                        modifier = Modifier.fillMaxWidth(),
                        minHeight = 50.dp,
                        horizontalPadding = 16.dp
                    )
                } else {
                    Text("This device has no ring loaded.", style = MaterialTheme.typography.bodySmall, color = LetheRose)
                }
                if (pinSpent) {
                    Spacer(Modifier.height(10.dp))
                    GlassNotice(
                        text = "One ring read authorises one transfer. This pin has been spent, so the other phone's ring is no longer held — read it again before another transfer.",
                        tint = LetheAmber,
                        icon = Icons.Rounded.Lock,
                        title = "Ring pin used"
                    )
                }
                if (pinned != null) {
                    Spacer(Modifier.height(12.dp))
                    ChipRow {
                        StatusChip("Peer ring pinned", LetheTeal)
                        transfer.peerTeraCounter?.let { StatusChip("TERA #$it", LetheBlue) }
                        transfer.aotbcScore?.let { score ->
                            StatusChip(
                                "AOTBC ${String.format(Locale.US, "%.3f", score)}",
                                if (score >= V2.AOTBC_MIN) LetheTeal else LetheAmber
                            )
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    InfoRow(label = "Peer device key", value = pinned.devicePub.toHex().take(32) + "…", mono = true, valueColor = LetheBlue)
                    InfoRow(label = "Issuer seal", value = "valid under pinned issuer", valueColor = LetheTeal)
                    transfer.peerTeraCounter?.let {
                        InfoRow(label = "TERA counter", value = it.toString(), mono = true, valueColor = LetheTeal)
                    }
                    val aotbc = transfer.peerAotbc
                    if (aotbc != null) {
                        val score = transfer.aotbcScore
                        InfoRow(
                            label = "AOTBC score",
                            value = score?.let { String.format(Locale.US, "%.3f", it) } ?: "invalid",
                            mono = true,
                            valueColor = if ((score ?: 0.0) >= V2.AOTBC_MIN) LetheTeal else LetheAmber
                        )
                        InfoRow(label = "tap_ms", value = String.format(Locale.US, "%.1f", aotbc.tapMs), mono = true)
                        InfoRow(label = "motion_var", value = String.format(Locale.US, "%.5f", aotbc.motionVar), mono = true)
                        InfoRow(label = "retries", value = aotbc.retries.toString(), mono = true)
                        InfoRow(
                            label = "attestation",
                            value = aotbc.attestation.toString(),
                            mono = true,
                            valueColor = if (aotbc.attestation) LetheTeal else LetheRose
                        )
                        if (score != null && score < V2.AOTBC_MIN) {
                            Spacer(Modifier.height(8.dp))
                            GlassNotice(
                                text = "The hard gates passed, but the score is below ${V2.AOTBC_MIN}. Take a second verification tap before starting.",
                                tint = LetheAmber,
                                icon = Icons.Rounded.Nfc
                            )
                        }
                    } else {
                        Spacer(Modifier.height(8.dp))
                        GlassNotice(
                            text = "No tap-telemetry score is held for this ring. Read the other phone's ring again before starting.",
                            tint = LetheAmber,
                            icon = Icons.Rounded.Nfc
                        )
                    }
                    if (transfer.extraRequired) {
                        Spacer(Modifier.height(12.dp))
                        val extra = transfer.extraAotbc
                        val extraScore = transfer.extraAotbcScore
                        ChipRow {
                            if (extra == null) {
                                StatusChip("Extra tap required", LetheAmber)
                            } else {
                                StatusChip(
                                    "Extra AOTBC ${String.format(Locale.US, "%.3f", extraScore ?: 0.0)}",
                                    if ((extraScore ?: 0.0) >= V2.AOTBC_MIN) LetheTeal else LetheAmber
                                )
                                transfer.extraTeraCounter?.let { StatusChip("TERA #$it", LetheBlue) }
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        PillButton(
                            text = if (extra == null) "Second verification tap" else "Repeat second tap",
                            onClick = { nfcPurpose = NfcPurpose.EXTRA_TAP },
                            icon = Icons.Rounded.Nfc,
                            style = PillButtonStyle.Glass,
                            enabled = !transfer.running,
                            modifier = Modifier.fillMaxWidth(),
                            minHeight = 50.dp,
                            horizontalPadding = 16.dp
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "The second tap re-reads the same ring and records a fresh device-reported tap-telemetry score. It confirms a fresh tap; it is not a relay or distance proof.",
                            style = MaterialTheme.typography.bodySmall,
                            color = LetheMuted,
                            lineHeight = 18.sp
                        )
                    }
                }
            }
        }

        item(key = "own-tera") {
            LetheCard {
                SectionLabel("Your ring's TERA counter")
                Spacer(Modifier.height(10.dp))
                ChipRow {
                    StatusChip("Own TERA #${ui.teraCounter}", LetheBlue)
                    if (transfer.peerRing != null) {
                        StatusChip(
                            if (transfer.ownAttestedSincePin) "Attested since pin" else "Not attested since pin",
                            if (transfer.ownAttestedSincePin) LetheTeal else LetheAmber
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    "Every signed tap carries this phone's current TERA counter. After both rings are read, attest your ring so its counter is above the baseline the other phone pinned; otherwise the peer rejects the tap.",
                    style = MaterialTheme.typography.bodySmall,
                    color = LetheMuted,
                    lineHeight = 18.sp
                )
                if (transfer.peerRing != null && !transfer.ownAttestedSincePin) {
                    Spacer(Modifier.height(8.dp))
                    GlassNotice(
                        text = "Your ring hasn't been attested since the other phone was pinned. Attest it now, and make sure the other phone attests its own ring too.",
                        tint = LetheAmber,
                        icon = Icons.Rounded.VerifiedUser
                    )
                }
                Spacer(Modifier.height(12.dp))
                PillButton(
                    text = "Attest your ring",
                    onClick = { nfcPurpose = NfcPurpose.ATTEST_OWN },
                    icon = Icons.Rounded.VerifiedUser,
                    style = PillButtonStyle.Glass,
                    enabled = ownRing != null && !transfer.running,
                    modifier = Modifier.fillMaxWidth(),
                    minHeight = 50.dp
                )
            }
        }

        if (transfer.role == LinkRole.SEND) {
            item(key = "payload") {
                LetheCard {
                    SectionLabel("3 · File and access policy")
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ChoiceChip("Sample brief", pickedLabel == "lethe-brief.txt") {
                            pickedLabel = "lethe-brief.txt"
                            viewModel.setTransferSource(PayloadSource.Sample)
                        }
                        ChoiceChip("Choose a file", pickedLabel != "lethe-brief.txt") {
                            picker.launch(arrayOf("*/*"))
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(pickedLabel, style = MaterialTheme.typography.titleMedium, color = LetheText)
                    Spacer(Modifier.height(14.dp))
                    Text("Allowed views", style = MaterialTheme.typography.labelMedium, color = LetheMuted)
                    Spacer(Modifier.height(6.dp))
                    ChipRow {
                        TRANSFER_VIEWS.forEach { views ->
                            ChoiceChip(views.toString(), maxViews == views) { maxViews = views }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Text("Expiry", style = MaterialTheme.typography.labelMedium, color = LetheMuted)
                    Spacer(Modifier.height(6.dp))
                    ChipRow {
                        TRANSFER_EXPIRY.forEachIndexed { index, option ->
                            ChoiceChip(option.first, expiryIndex == index) { expiryIndex = index }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Text("Not-before gate", style = MaterialTheme.typography.labelMedium, color = LetheMuted)
                    Spacer(Modifier.height(6.dp))
                    ChipRow {
                        TRANSFER_NOT_BEFORE.forEachIndexed { index, option ->
                            ChoiceChip(option.first, notBeforeIndex == index) { notBeforeIndex = index }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "The app refuses to open the package before the selected delay. This is an app-enforced gate: the receiver's key slot already holds the key before that time.",
                        style = MaterialTheme.typography.bodySmall,
                        color = LetheMuted,
                        lineHeight = 18.sp
                    )
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = note,
                        onValueChange = { note = it.take(120) },
                        label = { Text("Policy note (signed in the envelope)") },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        colors = letheTextFieldColors()
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "The policy is bound to the pinned phone's key and signed into the envelope. It is enforced on the receiver after it accepts the file.",
                        style = MaterialTheme.typography.bodySmall,
                        color = LetheMuted,
                        lineHeight = 18.sp
                    )
                    Spacer(Modifier.height(6.dp))
                    TextButton(onClick = { showAdvancedPolicy = !showAdvancedPolicy }) {
                        Text(
                            if (showAdvancedPolicy) "Hide additional policies" else "Add additional recipient policies",
                            color = LetheBlue
                        )
                    }
                    if (showAdvancedPolicy) {
                        Text(
                            "Extra policies are signed into the same envelope for specific recipient keys. In the two-phone flow, the policy bound to the pinned phone is always the one selected; extra policies are carried but not selectable on the peer phone.",
                            style = MaterialTheme.typography.bodySmall,
                            color = LetheMuted,
                            lineHeight = 18.sp
                        )
                        Spacer(Modifier.height(10.dp))
                        OutlinedTextField(
                            value = extraLabel,
                            onValueChange = { extraLabel = it.take(64) },
                            label = { Text("Recipient label (e.g. Sam)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            enabled = !transfer.running,
                            shape = RoundedCornerShape(18.dp),
                            colors = letheTextFieldColors()
                        )
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = extraPub,
                            onValueChange = { extraPub = it.trim().take(64) },
                            label = { Text("Recipient device public key (64 hex)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            enabled = !transfer.running,
                            shape = RoundedCornerShape(18.dp),
                            colors = letheTextFieldColors()
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = extraViews,
                                onValueChange = { extraViews = it.filter { c -> c.isDigit() }.take(3) },
                                label = { Text("Max views") },
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                                enabled = !transfer.running,
                                shape = RoundedCornerShape(18.dp),
                                colors = letheTextFieldColors()
                            )
                            OutlinedTextField(
                                value = extraExpiry,
                                onValueChange = { extraExpiry = it.filter { c -> c.isDigit() }.take(8) },
                                label = { Text("Expiry sec (opt.)") },
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                                enabled = !transfer.running,
                                shape = RoundedCornerShape(18.dp),
                                colors = letheTextFieldColors()
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        PillButton(
                            text = "Add additional policy",
                            onClick = {
                                viewModel.addExtraPolicy(
                                    label = extraLabel,
                                    recipientPubHex = extraPub,
                                    maxViews = extraViews.toIntOrNull() ?: 1,
                                    expirySeconds = extraExpiry.toLongOrNull()
                                )
                                extraLabel = ""
                                extraPub = ""
                                extraViews = "1"
                                extraExpiry = ""
                            },
                            enabled = !transfer.running && extraPub.isNotBlank(),
                            style = PillButtonStyle.Glass,
                            modifier = Modifier.fillMaxWidth(),
                            minHeight = 48.dp
                        )
                        if (transfer.extraPolicies.isNotEmpty()) {
                            Spacer(Modifier.height(10.dp))
                            transfer.extraPolicies.forEachIndexed { index, policy ->
                                val itemShape = RoundedCornerShape(18.dp)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 3.dp)
                                        .clip(itemShape)
                                        .background(LetheBlue.copy(alpha = 0.08f), itemShape)
                                        .border(1.dp, LetheBlue.copy(alpha = 0.28f), itemShape)
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            "${policy.recipient} · ${policy.maxViews} view(s)" +
                                                (policy.expiresAt?.let { " · expires ${formatTimestamp(it)}" } ?: ""),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = LetheText
                                        )
                                        Text(
                                            shortHex(policy.recipientPub, 14, 6),
                                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                            color = LetheMuted
                                        )
                                    }
                                    TextButton(onClick = { viewModel.removeExtraPolicy(index) }) {
                                        Text("Remove", color = LetheRose)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        item(key = "link") {
            LetheCard {
                SectionLabel(if (transfer.role == LinkRole.SEND) "4 · Connection" else "3 · Connection")
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ChoiceChip(LinkMode.WIFI_DIRECT.label, transfer.mode == LinkMode.WIFI_DIRECT) {
                        if (!transfer.running) viewModel.setTransferMode(LinkMode.WIFI_DIRECT)
                    }
                    ChoiceChip("Manual IP / hotspot", transfer.mode == LinkMode.MANUAL_IP) {
                        if (!transfer.running) viewModel.setTransferMode(LinkMode.MANUAL_IP)
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    transfer.mode.hint,
                    style = MaterialTheme.typography.bodySmall,
                    color = LetheMuted,
                    lineHeight = 18.sp
                )
                Spacer(Modifier.height(12.dp))

                if (transfer.mode == LinkMode.WIFI_DIRECT) {
                    GlassNotice(
                        text = "Both phones need Wi-Fi on, and location services must be on for discovery. Android 13+ asks for Nearby Wi-Fi Devices; older versions ask for location.",
                        tint = LetheAmber
                    )
                    transfer.p2pError?.let { p2pError ->
                        Spacer(Modifier.height(8.dp))
                        GlassNotice(text = p2pError, tint = LetheRose, icon = Icons.Rounded.Wifi)
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        PillButton(
                            text = "Host",
                            onClick = { withP2pPermission { viewModel.startWifiHost() } },
                            icon = Icons.Rounded.Wifi,
                            enabled = !transfer.running,
                            modifier = Modifier.weight(1f),
                            minHeight = 48.dp,
                            horizontalPadding = 12.dp
                        )
                        PillButton(
                            text = if (transfer.running && transfer.stage == TransferStage.WAITING) "Refresh" else "Find host",
                            onClick = { withP2pPermission { viewModel.discoverWifiPeers() } },
                            style = PillButtonStyle.Glass,
                            enabled = transfer.peerRing != null && (!transfer.running || transfer.stage == TransferStage.WAITING),
                            modifier = Modifier.weight(1.2f),
                            minHeight = 48.dp,
                            horizontalPadding = 12.dp
                        )
                    }
                    if (transfer.peers.isNotEmpty()) {
                        Spacer(Modifier.height(12.dp))
                        Text("Nearby devices", style = MaterialTheme.typography.labelMedium, color = LetheMuted)
                        Spacer(Modifier.height(6.dp))
                        transfer.peers.forEach { peer ->
                            PillButton(
                                text = "Connect to ${peer.deviceName.take(28)}",
                                onClick = { viewModel.connectWifiPeer(peer.deviceAddress) },
                                style = PillButtonStyle.Glass,
                                enabled = !transfer.running || transfer.groupOwnerAddress == null,
                                modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                                minHeight = 48.dp,
                                horizontalPadding = 14.dp
                            )
                        }
                    }
                    if (transfer.groupOwnerAddress != null) {
                        Spacer(Modifier.height(8.dp))
                        InfoRow(label = "Group owner", value = transfer.groupOwnerAddress ?: "?", mono = true)
                        InfoRow(label = "This phone is GO", value = if (transfer.isGroupOwner == true) "yes" else "no")
                    }
                } else {
                    GlassNotice(
                        text = "Put both phones on the same Wi-Fi or hotspot. The host shows its address; the joiner enters it. The same signed protocol runs over plain TCP.",
                        tint = LetheAmber
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        PillButton(
                            text = "Start hosting",
                            onClick = { viewModel.startManualHost() },
                            enabled = !transfer.running,
                            modifier = Modifier.weight(1f),
                            minHeight = 48.dp,
                            horizontalPadding = 12.dp
                        )
                        PillButton(
                            text = "Join",
                            onClick = { viewModel.joinManual() },
                            style = PillButtonStyle.Glass,
                            enabled = !transfer.running,
                            modifier = Modifier.weight(1f),
                            minHeight = 48.dp,
                            horizontalPadding = 12.dp
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    if (transfer.localIps.isNotEmpty()) {
                        Text("This phone's addresses", style = MaterialTheme.typography.labelMedium, color = LetheMuted)
                        Spacer(Modifier.height(2.dp))
                        transfer.localIps.forEach { ip ->
                            InfoRow(label = "IP", value = "$ip  (port ${transfer.port})", mono = true, valueColor = LetheBlue)
                        }
                        Spacer(Modifier.height(6.dp))
                    }
                    OutlinedTextField(
                        value = transfer.hostAddress,
                        onValueChange = { viewModel.setHostAddress(it) },
                        label = { Text("Host IP (the joiner enters it)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !transfer.running,
                        shape = RoundedCornerShape(18.dp),
                        colors = letheTextFieldColors()
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = transfer.port,
                        onValueChange = { viewModel.setPort(it) },
                        label = { Text("Port") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !transfer.running,
                        shape = RoundedCornerShape(18.dp),
                        colors = letheTextFieldColors()
                    )
                }
            }
        }

        if (transfer.stage != TransferStage.IDLE || transfer.error != null) {
            item(key = "status") {
                LetheCard(
                    containerColor = when (transfer.stage) {
                        TransferStage.FAILED -> LetheRose.copy(alpha = 0.08f)
                        TransferStage.DONE -> LetheTeal.copy(alpha = 0.07f)
                        else -> Color.Transparent
                    },
                    borderColor = when (transfer.stage) {
                        TransferStage.FAILED -> LetheRose.copy(alpha = 0.40f)
                        TransferStage.DONE -> LetheTeal.copy(alpha = 0.36f)
                        else -> Color.Transparent
                    }
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        SectionLabel("Transfer status")
                        StatusChip(
                            transfer.stage.label,
                            when (transfer.stage) {
                                TransferStage.FAILED -> LetheRose
                                TransferStage.DONE -> LetheTeal
                                TransferStage.AWAITING_ACCEPT -> LetheAmber
                                else -> LetheBlue
                            }
                        )
                    }
                    if (transfer.running || transfer.accepting) {
                        Spacer(Modifier.height(12.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = LetheBlue
                            )
                            Text(
                                if (transfer.accepting) "Accepting into the vault…" else "Working…",
                                style = MaterialTheme.typography.bodySmall,
                                color = LetheMuted
                            )
                        }
                    }
                    if (transfer.message.isNotBlank()) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            transfer.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = LetheText,
                            lineHeight = 21.sp
                        )
                    }
                    if (transfer.progress.isNotBlank() && transfer.progress != transfer.message) {
                        Spacer(Modifier.height(4.dp))
                        Text(transfer.progress, style = MaterialTheme.typography.bodySmall, color = LetheMuted)
                    }
                    transfer.error?.let { error ->
                        Spacer(Modifier.height(8.dp))
                        GlassNotice(text = error, tint = LetheRose)
                    }
                    val sent = transfer.sentSummary
                    if (sent != null) {
                        Spacer(Modifier.height(12.dp))
                        GradientRule()
                        Spacer(Modifier.height(8.dp))
                        InfoRow(label = "File", value = sent.displayName)
                        InfoRow(label = "Receiver", value = sent.receiverName)
                        InfoRow(label = "Ciphertext", value = "${formatBytes(sent.ciphertextBytes)} · ${sent.chunkCount} frames")
                        InfoRow(label = "Original", value = formatBytes(sent.originalBytes))
                        InfoRow(
                            label = "Policy",
                            value = "${sent.maxViews} view(s) · recipient ${sent.recipient} · ${sent.policiesCount} total polic${if (sent.policiesCount == 1) "y" else "ies"}"
                        )
                        InfoRow(label = "Recipient pub", value = shortHex(sent.recipientPub, 14, 6), mono = true)
                        InfoRow(label = "Not-before gate", value = formatNotBefore(sent.notBefore, System.currentTimeMillis() / 1000L))
                        InfoRow(label = "Expiry", value = formatExpiry(sent.expiresAt, System.currentTimeMillis() / 1000L))
                        InfoRow(label = "Transfer", value = "${sent.transferMs} ms")
                        if (sent.extraUsed) InfoRow(label = "AOTBC extra round", value = "verified (signed)", valueColor = LetheTeal)
                        InfoRow(label = "Manifest digest", value = shortHex(sent.manifestDigestHex, 20, 8), mono = true, valueColor = LetheBlue)
                        InfoRow(label = "Manifest MAC", value = shortHex(sent.manifestMacHex, 20, 8), mono = true, valueColor = LetheBlue)
                        InfoRow(label = "Session id", value = sent.sessionIdHex, mono = true)
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "The receiver confirmed the flight arrived and its ciphertext matched. Accepting it into the vault is a separate step on the receiver. This phone sent ciphertext only and kept no plaintext or session key.",
                            style = MaterialTheme.typography.bodySmall,
                            color = LetheMuted,
                            lineHeight = 18.sp
                        )
                    }
                    val received = transfer.received
                    if (received != null) {
                        Spacer(Modifier.height(12.dp))
                        GradientRule()
                        Spacer(Modifier.height(8.dp))
                        InfoRow(label = "File", value = received.displayName)
                        InfoRow(label = "Sender signed id", value = received.senderName)
                        InfoRow(label = "Sender / peer key", value = shortHex(received.senderDevicePubHex, 20, 8), mono = true, valueColor = LetheBlue)
                        InfoRow(label = "Ciphertext", value = "${formatBytes(received.ciphertextBytes)} · ${received.chunkCount} frames")
                        InfoRow(label = "MIME (unverified hint)", value = received.mimeType ?: "(not supplied)")
                        InfoRow(label = "Original (unverified hint)", value = formatBytes(received.originalBytes))
                        InfoRow(label = "Manifest digest", value = shortHex(received.manifestDigestHex, 20, 8), mono = true, valueColor = LetheBlue)
                        InfoRow(label = "Manifest MAC", value = shortHex(received.manifestMacHex, 20, 8), mono = true, valueColor = LetheBlue)
                        InfoRow(label = "Session id", value = received.sessionIdHex, mono = true)
                        InfoRow(
                            label = "Selected policy",
                            value = "${received.maxViews} view(s) · recipient ${received.recipient} · ${received.policiesCount} total polic${if (received.policiesCount == 1) "y" else "ies"}"
                        )
                        InfoRow(label = "Recipient pub", value = shortHex(received.recipientPub, 14, 6), mono = true)
                        InfoRow(label = "Not-before gate", value = formatNotBefore(received.notBefore, System.currentTimeMillis() / 1000L))
                        InfoRow(label = "Expiry", value = formatExpiry(received.expiresAt, System.currentTimeMillis() / 1000L))
                        InfoRow(label = "Destruction", value = received.destruction)
                        InfoRow(label = "Note", value = received.note.ifBlank { "(none)" })
                        InfoRow(label = "Transfer", value = "${received.transferMs} ms")
                        if (received.extraUsed) InfoRow(label = "AOTBC extra round", value = "verified (signed)", valueColor = LetheTeal)
                        Spacer(Modifier.height(10.dp))
                        ChipRow {
                            StatusChip("Pre-accept verified", LetheTeal)
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "Every frame was verified before acceptance: envelope signature, sender pin, manifest MAC, ciphertext digest and each GCM tag. MIME type and original size are unverified hints; the filename comes from the signed envelope.",
                            style = MaterialTheme.typography.bodySmall,
                            color = LetheMuted,
                            lineHeight = 18.sp
                        )
                        Spacer(Modifier.height(12.dp))
                        if (!received.accepted) {
                            PillButton(
                                text = "Accept into vault",
                                onClick = { viewModel.acceptReceived() },
                                enabled = !transfer.accepting && !transfer.running,
                                loading = transfer.accepting,
                                modifier = Modifier.fillMaxWidth(),
                                minHeight = 50.dp
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                "Nothing is stored yet. Accepting writes the ciphertext into this phone's vault with its own wrapped key slot and wipes the staged keys. It does not decrypt. Opening it later uses a view and erases the key after the last permitted one.",
                                style = MaterialTheme.typography.bodySmall,
                                color = LetheMuted,
                                lineHeight = 18.sp
                            )
                        } else {
                            PillButton(
                                text = "Open received package",
                                onClick = { onOpenPackage(received.packageId) },
                                modifier = Modifier.fillMaxWidth(),
                                minHeight = 50.dp
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                "Views are enforced by this phone's vault: envelope signature, policy digest, recipient binding, not-before gate, expiry, view budget, sender binding, manifest MAC, ciphertext digest and every GCM tag. The final permitted view destroys the wrapping key and unlinks the slot.",
                                style = MaterialTheme.typography.bodySmall,
                                color = LetheMuted,
                                lineHeight = 18.sp
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    if (received != null && !received.accepted && !transfer.accepting) {
                        TextButton(onClick = { viewModel.discardReceived() }) {
                            Text("Discard received package", color = LetheRose)
                        }
                    }
                    if (transfer.running && !transfer.accepting) {
                        TextButton(onClick = { viewModel.cancelTransfer() }) {
                            Text("Cancel transfer", color = LetheRose)
                        }
                    }
                    if (!transfer.running && !transfer.accepting && transfer.stage == TransferStage.FAILED && received == null) {
                        TextButton(onClick = { viewModel.cancelTransfer() }) {
                            Text("Reset", color = LetheRose)
                        }
                    }
                    if (transfer.stage == TransferStage.DONE && (transfer.sentSummary != null || received?.accepted == true)) {
                        Spacer(Modifier.height(4.dp))
                        PillButton(
                            text = "Start another transfer",
                            onClick = { viewModel.cancelTransfer() },
                            style = PillButtonStyle.Tinted,
                            modifier = Modifier.fillMaxWidth(),
                            minHeight = 48.dp
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "A new transfer needs a fresh ring read. The pin from the last one has been used.",
                            style = MaterialTheme.typography.bodySmall,
                            color = LetheMuted,
                            lineHeight = 18.sp
                        )
                    }
                }
            }
        }
    }
}

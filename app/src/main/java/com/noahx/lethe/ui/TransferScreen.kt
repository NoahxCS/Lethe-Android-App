package com.noahx.lethe.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.rounded.Nfc
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.noahx.lethe.core.toHex
import com.noahx.lethe.ui.theme.LetheAmber
import com.noahx.lethe.ui.theme.LetheBlue
import com.noahx.lethe.ui.theme.LetheMuted
import com.noahx.lethe.ui.theme.LetheOutline
import com.noahx.lethe.ui.theme.LetheTeal
import com.noahx.lethe.ui.theme.LetheText
import com.noahx.lethe.ui.theme.LetheRose

private val TRANSFER_EXPIRY = listOf(
    "Never" to null,
    "1 hour" to 3_600L,
    "24 hours" to 86_400L,
    "7 days" to 604_800L
)
private val TRANSFER_VIEWS = listOf(1, 2, 3, 5)

@Composable
fun TransferScreen(
    ui: LetheUiState,
    viewModel: LetheViewModel,
    onOpenPackage: (String) -> Unit
) {
    val context = LocalContext.current
    val transfer = ui.transfer
    val ownRing = ui.ring

    var showNfc by remember { mutableStateOf(false) }
    var showPaste by remember { mutableStateOf(false) }
    var pasted by rememberSaveable { mutableStateOf("") }
    var pickedLabel by remember { mutableStateOf("lethe-brief.txt") }
    var maxViews by rememberSaveable { mutableIntStateOf(1) }
    var expiryIndex by rememberSaveable { mutableIntStateOf(0) }
    var note by rememberSaveable { mutableStateOf("One view, then the key is erased.") }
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
                CeremonySource.Picked(uri, info.name, info.mimeType, info.size)
            )
        }
    }

    LaunchedEffect(Unit) {
        viewModel.setTransferSource(CeremonySource.Sample)
        viewModel.setTransferPolicy(maxViews, TRANSFER_EXPIRY[expiryIndex].second, note)
    }
    LaunchedEffect(maxViews, expiryIndex, note) {
        viewModel.setTransferPolicy(maxViews, TRANSFER_EXPIRY[expiryIndex].second, note)
    }

    if (showNfc && ownRing != null) {
        NfcRingScreen(
            mode = NfcMode.READ,
            currentRing = ownRing,
            onBack = { showNfc = false },
            onLog = viewModel::logNfcEvent,
            onRingRead = { ring ->
                viewModel.pinPeerRing(ring)
                showNfc = false
            }
        )
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item(key = "intro") {
            Column {
                SectionLabel("Two phones · two rings · one flight")
                Spacer(Modifier.height(6.dp))
                Text("Real end-to-end transfer", style = MaterialTheme.typography.headlineMedium, color = LetheText)
                Spacer(Modifier.height(6.dp))
                Text(
                    "Each phone reads the OTHER phone's physical NTAG215 ring first. That ring is pinned as the expected peer identity. The peer link carries the signed Tap1/Tap2 and the AES-256-GCM ciphertext; the receiver stores the package under its own wrapped KeySlot and destroys it after its permitted views.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = LetheMuted
                )
            }
        }

        item(key = "role") {
            LetheCard {
                SectionLabel("1 · This phone's role")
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
                    if (transfer.role == LinkRole.SEND) "Sender (Alpha) initiates the signed Tap1 and sends the sealed flight."
                    else "Receiver (Bravo) answers Tap2, verifies the flight, then accepts it into this phone's vault.",
                    style = MaterialTheme.typography.bodySmall,
                    color = LetheMuted
                )
            }
        }

        item(key = "peer-ring") {
            LetheCard {
                SectionLabel("2 · Pin the other phone's ring")
                Spacer(Modifier.height(8.dp))
                Text(
                    "Tap the OTHER phone's ring to the back of this phone. The ring image is checked against the embedded POC issuer and pinned for this session. Names are labels only; the ring's device key is the identity.",
                    style = MaterialTheme.typography.bodySmall,
                    color = LetheMuted
                )
                Spacer(Modifier.height(10.dp))
                if (ownRing != null) {
                    Button(
                        onClick = { showNfc = true },
                        enabled = !transfer.running,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        androidx.compose.material3.Icon(Icons.Rounded.Nfc, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Read the other phone's ring (NFC)")
                    }
                } else {
                    Text("This device has no ring loaded.", style = MaterialTheme.typography.bodySmall, color = LetheRose)
                }
                Spacer(Modifier.height(8.dp))
                TextButton(onClick = { showPaste = !showPaste }) {
                    Text(if (showPaste) "Hide ring image field" else "No NFC here? Paste the other phone's ring image (hex/base64)", color = LetheBlue)
                }
                if (showPaste) {
                    OutlinedTextField(
                        value = pasted,
                        onValueChange = { pasted = it },
                        label = { Text("128-byte ring image (256 hex chars or base64)") },
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !transfer.running
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = { viewModel.pinPeerRingText(pasted) },
                        enabled = !transfer.running && pasted.isNotBlank(),
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp)
                    ) { Text("Pin this ring image") }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Emulator/test fallback only. On the physical phones use the NFC read above. The other phone's ring image is shown on its Device screen.",
                        style = MaterialTheme.typography.bodySmall,
                        color = LetheAmber
                    )
                }
                val pinned = transfer.peerRing
                if (pinned != null) {
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        StatusChip("Peer ring pinned", LetheTeal)
                        Text("owner ${pinned.ownerId.toHex().take(12)}…", style = MaterialTheme.typography.bodySmall, color = LetheMuted)
                    }
                    Spacer(Modifier.height(4.dp))
                    InfoRow(label = "Peer device key", value = pinned.devicePub.toHex().take(32) + "…", mono = true, valueColor = LetheBlue)
                    InfoRow(label = "Issuer seal", value = "valid under embedded POC issuer", valueColor = LetheTeal)
                }
            }
        }

        if (transfer.role == LinkRole.SEND) {
            item(key = "payload") {
                LetheCard {
                    SectionLabel("3 · Payload and policy")
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ChoiceChip("Sample brief", pickedLabel == "lethe-brief.txt") {
                            pickedLabel = "lethe-brief.txt"
                            viewModel.setTransferSource(CeremonySource.Sample)
                        }
                        ChoiceChip("Choose a file", pickedLabel != "lethe-brief.txt") {
                            picker.launch(arrayOf("*/*"))
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(pickedLabel, style = MaterialTheme.typography.titleMedium, color = LetheText)
                    Spacer(Modifier.height(12.dp))
                    Text("Allowed views", style = MaterialTheme.typography.labelMedium, color = LetheMuted)
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TRANSFER_VIEWS.forEach { views ->
                            ChoiceChip(views.toString(), maxViews == views) { maxViews = views }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Text("Expiry", style = MaterialTheme.typography.labelMedium, color = LetheMuted)
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TRANSFER_EXPIRY.forEachIndexed { index, option ->
                            ChoiceChip(option.first, expiryIndex == index) { expiryIndex = index }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = note,
                        onValueChange = { note = it.take(120) },
                        label = { Text("Policy note (signed in the envelope)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(6.dp))
                    Text("The policy is signed in the PCCP envelope and enforced on the receiver after it accepts the package.", style = MaterialTheme.typography.bodySmall, color = LetheMuted)
                }
            }
        }

        item(key = "link") {
            LetheCard {
                SectionLabel(if (transfer.role == LinkRole.SEND) "4 · Peer link" else "3 · Peer link")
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
                Text(transfer.mode.hint, style = MaterialTheme.typography.bodySmall, color = LetheMuted)
                Spacer(Modifier.height(12.dp))

                if (transfer.mode == LinkMode.WIFI_DIRECT) {
                    Text(
                        "Host creates a Wi-Fi Direct group; the joiner discovers it and connects. Both phones must have Wi-Fi on. Location services must be on for peer discovery; Android 13+ asks for Nearby Wi-Fi Devices, Android 8–12 for fine location.",
                        style = MaterialTheme.typography.bodySmall,
                        color = LetheAmber
                    )
                    transfer.p2pError?.let { p2pError ->
                        Spacer(Modifier.height(6.dp))
                        Text(p2pError, style = MaterialTheme.typography.bodySmall, color = LetheRose)
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { withP2pPermission { viewModel.startWifiHost() } },
                            enabled = !transfer.running,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            androidx.compose.material3.Icon(Icons.Rounded.Wifi, contentDescription = null, modifier = Modifier.size(17.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Host")
                        }
                        OutlinedButton(
                            onClick = { withP2pPermission { viewModel.discoverWifiPeers() } },
                            enabled = transfer.peerRing != null,
                            modifier = Modifier.weight(1.35f),
                            shape = RoundedCornerShape(16.dp)
                        ) { Text("Find host phone") }
                    }
                    if (transfer.peers.isNotEmpty()) {
                        Spacer(Modifier.height(10.dp))
                        Text("Nearby Wi-Fi Direct devices", style = MaterialTheme.typography.labelMedium, color = LetheMuted)
                        Spacer(Modifier.height(4.dp))
                        transfer.peers.forEach { peer ->
                            OutlinedButton(
                                onClick = { viewModel.connectWifiPeer(peer.deviceAddress) },
                                enabled = !transfer.running || transfer.groupOwnerAddress == null,
                                modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, LetheOutline)
                            ) {
                                Text("Connect to ${peer.deviceName.take(28)}", color = LetheText)
                            }
                        }
                    }
                    if (transfer.groupOwnerAddress != null) {
                        Spacer(Modifier.height(6.dp))
                        InfoRow(label = "Group owner", value = transfer.groupOwnerAddress ?: "?", mono = true)
                        InfoRow(label = "This phone is GO", value = if (transfer.isGroupOwner == true) "yes" else "no")
                    }
                } else {
                    Text(
                        "Put both phones on the same Wi-Fi or phone hotspot. The host shows its Wi-Fi IP address below; the joiner enters it. The fallback uses the same signed-tap protocol and AES-GCM flight over plain TCP.",
                        style = MaterialTheme.typography.bodySmall,
                        color = LetheAmber
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { viewModel.startManualHost() },
                            enabled = !transfer.running,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(16.dp)
                        ) { Text("Host: start listening") }
                        OutlinedButton(
                            onClick = { viewModel.joinManual() },
                            enabled = !transfer.running,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(16.dp)
                        ) { Text("Joiner: connect") }
                    }
                    Spacer(Modifier.height(10.dp))
                    if (transfer.localIps.isNotEmpty()) {
                        Text("This phone's local IP(s)", style = MaterialTheme.typography.labelMedium, color = LetheMuted)
                        transfer.localIps.forEach { ip ->
                            InfoRow(label = "IP", value = "$ip  (port ${transfer.port})", mono = true, valueColor = LetheBlue)
                        }
                        Spacer(Modifier.height(6.dp))
                    }
                    OutlinedTextField(
                        value = transfer.hostAddress,
                        onValueChange = { viewModel.setHostAddress(it) },
                        label = { Text("Host IP (joiner enters the host's IP; emulator test: 10.0.2.2)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !transfer.running
                    )
                    Spacer(Modifier.height(6.dp))
                    OutlinedTextField(
                        value = transfer.port,
                        onValueChange = { viewModel.setPort(it) },
                        label = { Text("Port") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !transfer.running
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
                        else -> com.noahx.lethe.ui.theme.LetheSurface
                    },
                    borderColor = when (transfer.stage) {
                        TransferStage.FAILED -> LetheRose.copy(alpha = 0.45f)
                        TransferStage.DONE -> LetheTeal.copy(alpha = 0.4f)
                        else -> LetheOutline.copy(alpha = 0.65f)
                    }
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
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
                    Spacer(Modifier.height(8.dp))
                    if (transfer.running || transfer.accepting) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = LetheTeal)
                        Spacer(Modifier.height(8.dp))
                    }
                    if (transfer.message.isNotBlank()) {
                        Text(transfer.message, style = MaterialTheme.typography.bodyMedium, color = LetheText)
                    }
                    if (transfer.progress.isNotBlank() && transfer.progress != transfer.message) {
                        Spacer(Modifier.height(4.dp))
                        Text(transfer.progress, style = MaterialTheme.typography.bodySmall, color = LetheMuted)
                    }
                    transfer.error?.let { error ->
                        Spacer(Modifier.height(6.dp))
                        Text(error, style = MaterialTheme.typography.bodySmall, color = LetheRose)
                    }
                    val sent = transfer.sentSummary
                    if (sent != null) {
                        Spacer(Modifier.height(10.dp))
                        InfoRow(label = "File", value = sent.displayName)
                        InfoRow(label = "Receiver", value = sent.receiverName)
                        InfoRow(label = "Ciphertext", value = "${formatBytes(sent.ciphertextBytes)} · ${sent.chunkCount} frames")
                        InfoRow(label = "Original", value = formatBytes(sent.originalBytes))
                        InfoRow(label = "Policy", value = "${sent.maxViews} view(s) · recipient ${sent.recipient}")
                        InfoRow(label = "Transfer", value = "${sent.transferMs} ms")
                        InfoRow(label = "Manifest", value = sent.manifestHex.take(32) + "…", mono = true, valueColor = LetheBlue)
                        Spacer(Modifier.height(6.dp))
                        Text("The receiver's session-key-authenticated receipt confirmed its flight arrived and its ciphertext hash matched. Vault acceptance is a separate receiver step and is not confirmed to this phone. This phone sent ciphertext only and kept no plaintext or session key.", style = MaterialTheme.typography.bodySmall, color = LetheMuted)
                    }
                    val received = transfer.received
                    if (received != null) {
                        Spacer(Modifier.height(10.dp))
                        InfoRow(label = "File", value = received.displayName)
                        InfoRow(label = "Sender", value = received.senderName)
                        InfoRow(label = "Sender key", value = received.senderDevicePubHex.take(32) + "…", mono = true, valueColor = LetheBlue)
                        InfoRow(label = "Ciphertext", value = "${formatBytes(received.ciphertextBytes)} · ${received.chunkCount} frames")
                        InfoRow(label = "MIME (hint)", value = received.mimeType ?: "(not supplied)")
                        InfoRow(label = "Original (hint)", value = formatBytes(received.originalBytes))
                        InfoRow(label = "Policy", value = "${received.maxViews} view(s) · recipient ${received.recipient}")
                        InfoRow(label = "Note", value = received.note.ifBlank { "(none)" })
                        received.expiresAt?.let { InfoRow(label = "Expires at", value = it.toString()) }
                        InfoRow(label = "Transfer", value = "${received.transferMs} ms")
                        InfoRow(label = "Manifest", value = received.manifestHex.take(32) + "…", mono = true, valueColor = LetheBlue)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "Sender label comes from the signed Tap1; filename comes from the signed envelope. MIME, original size, chunk count and timing are transport hints and are not covered by the signature. GCM tags are checked when the package is opened.",
                            style = MaterialTheme.typography.bodySmall,
                            color = LetheMuted
                        )
                        Spacer(Modifier.height(10.dp))
                        if (!received.accepted) {
                            Button(
                                onClick = { viewModel.acceptReceived() },
                                enabled = !transfer.accepting,
                                modifier = Modifier.fillMaxWidth().height(48.dp),
                                shape = RoundedCornerShape(16.dp)
                            ) {
                                Text(if (transfer.accepting) "Accepting into vault…" else "Accept into this phone's vault")
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(
                                "Nothing has been stored yet. Accepting writes the ciphertext into this phone's vault with its own wrapped KeySlot. It does not decrypt. Opening the package later grants a view and erases the local key after the last permitted view.",
                                style = MaterialTheme.typography.bodySmall,
                                color = LetheMuted
                            )
                        } else {
                            Button(
                                onClick = { onOpenPackage(received.packageId) },
                                modifier = Modifier.fillMaxWidth().height(48.dp),
                                shape = RoundedCornerShape(16.dp)
                            ) {
                                Text("Open received package in the vault")
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(
                                "Viewing is enforced by this phone's vault: recipient, expiry, view budget, envelope signature, sender binding, manifest and every GCM tag. The final permitted view destroys the wrapping key and unlinks the slot.",
                                style = MaterialTheme.typography.bodySmall,
                                color = LetheMuted
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (!transfer.accepting && (transfer.running || received != null && !received.accepted || transfer.stage == TransferStage.FAILED)) {
                            TextButton(onClick = { viewModel.cancelTransfer() }) {
                                Text(if (transfer.running) "Cancel transfer" else "Discard / reset", color = LetheRose)
                            }
                        }
                        if (transfer.stage == TransferStage.DONE && transfer.sentSummary != null) {
                            TextButton(onClick = { viewModel.cancelTransfer() }) {
                                Text("Start another transfer", color = LetheTeal)
                            }
                        }
                    }
                }
            }
        }

        item(key = "claim") {
            LetheCard(containerColor = com.noahx.lethe.ui.theme.LetheSurfaceHigh.copy(alpha = 0.42f)) {
                SectionLabel("Read this first")
                Spacer(Modifier.height(8.dp))
                Text(
                    "This is a real two-phone transport, not the single-phone simulation: TCP over Wi-Fi Direct or a shared Wi-Fi/hotspot carries real signed taps and real AES-256-GCM ciphertext. The peer pin is a physical NTAG215 ring read over NFC; on an emulator without NFC, pasting the other phone's ring image is a test-only substitute. The POC issuer private key is embedded in the APK, the release is debug-signed, and this is not formally verified. Device compromise, relay/distance attacks and side channels are out of scope.",
                    style = MaterialTheme.typography.bodySmall,
                    color = LetheMuted
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatusChip("Real socket flight", LetheTeal)
                    StatusChip("POC issuer embedded", LetheAmber)
                }
            }
        }
    }
}

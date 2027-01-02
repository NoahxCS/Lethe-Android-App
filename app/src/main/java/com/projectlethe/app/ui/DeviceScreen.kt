package com.projectlethe.app.ui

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
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Nfc
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.projectlethe.app.core.toHex
import com.projectlethe.app.data.DeviceIdentity
import com.projectlethe.app.data.KeyMode
import com.projectlethe.app.data.PocIssuer
import com.projectlethe.app.ui.theme.LetheAmber
import com.projectlethe.app.ui.theme.LetheBlue
import com.projectlethe.app.ui.theme.LetheMuted
import com.projectlethe.app.ui.theme.LetheRose
import com.projectlethe.app.ui.theme.LetheTeal
import com.projectlethe.app.ui.theme.LetheText

@Composable
fun DeviceScreen(ui: LetheUiState, viewModel: LetheViewModel) {
    val context = LocalContext.current
    val identity = ui.identity
    val ring = ui.ring
    val nfcState = rememberNfcState()
    val nfcAvailable = nfcState.adapter != null
    val nfcOn = nfcAvailable && nfcState.enabled
    var nfcMode by remember { mutableStateOf<NfcMode?>(null) }
    var confirmRing by remember { mutableStateOf(false) }
    var confirmIdentity by remember { mutableStateOf(false) }
    var importText by rememberSaveable { mutableStateOf("") }

    if (identity == null || ring == null) {
        Text("Loading device…", color = LetheMuted, modifier = Modifier.padding(24.dp))
        return
    }

    if (nfcMode != null) {
        NfcRingScreen(
            mode = nfcMode!!,
            currentRing = ring,
            viewModel = viewModel,
            identity = identity,
            onBack = { nfcMode = null },
            onLog = viewModel::logNfcEvent
        )
        return
    }

    val factoryMode = PocIssuer.factoryMode
    val keystoreChipText = when {
        identity.keyMode == KeyMode.KEYSTORE_ED25519 && identity.securityLevel == "tee" -> "Keystore · TEE"
        identity.keyMode == KeyMode.KEYSTORE_ED25519 && identity.securityLevel == "software" -> "Keystore · software"
        identity.keyMode == KeyMode.KEYSTORE_ED25519 -> "Keystore · level unknown"
        else -> "Wrapped software"
    }
    val keystoreChipColor = if (identity.hardwareBackedSigning) LetheTeal else LetheAmber

    LazyColumn(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item(key = "head") {
            ScreenHeader(
                eyebrow = "Identity & ring",
                title = "Device & ring",
                subtitle = "Your signing identity, the ring that carries it, and the signed TERA counter that keeps copies fresh."
            )
        }

        item(key = "identity") {
            LetheCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SectionLabel("Signing identity", modifier = Modifier.weight(1f))
                    StatusChip(keystoreChipText, keystoreChipColor)
                }
                Spacer(Modifier.height(6.dp))
                Text(identity.name, style = MaterialTheme.typography.titleLarge, color = LetheText)
                Spacer(Modifier.height(2.dp))
                Text(
                    "Ed25519 · 16-byte device ID",
                    style = MaterialTheme.typography.bodySmall,
                    color = LetheMuted
                )
                Spacer(Modifier.height(12.dp))
                InfoRow("Device UID", identity.uidHex, mono = true)
                InfoRow("Key custody", identity.modeLabel)
                InfoRow(
                    "Security",
                    identity.securityLabel,
                    valueColor = if (identity.hardwareBackedSigning) LetheTeal else LetheAmber
                )
                InfoRow("Created", formatTimestamp(identity.createdAt))
                Spacer(Modifier.height(8.dp))
                GradientRule()
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Public key · 32 B",
                        style = MaterialTheme.typography.labelMedium,
                        color = LetheMuted,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = { copyText(context, "Public key", identity.publicKeyHex) }) {
                        Icon(
                            Icons.Rounded.ContentCopy,
                            contentDescription = null,
                            tint = LetheBlue,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Copy", color = LetheBlue)
                    }
                }
                MonoBlock(identity.publicKeyHex.chunked(64).joinToString("\n"), textColor = LetheBlue)
                Spacer(Modifier.height(10.dp))
                Text(
                    identityExplanation(identity),
                    style = MaterialTheme.typography.bodySmall,
                    color = LetheMuted,
                    lineHeight = 19.sp
                )
            }
        }

        item(key = "ring") {
            LetheCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SectionLabel("Ring + TERA", modifier = Modifier.weight(1f))
                    StatusChip("128 / 504 B", LetheBlue)
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    "Issuer-attested identity",
                    style = MaterialTheme.typography.titleLarge,
                    color = LetheText
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    "NTAG215 · 128 B ring + 105 B TERA record",
                    style = MaterialTheme.typography.bodySmall,
                    color = LetheMuted
                )
                Spacer(Modifier.height(12.dp))
                ChipRow {
                    StatusChip("Issuer seal valid", LetheTeal, icon = Icons.Rounded.VerifiedUser)
                    StatusChip("Bound to this key", LetheTeal)
                    StatusChip("TERA counter ${ui.teraCounter}", LetheBlue)
                }
                Spacer(Modifier.height(8.dp))
                ChipRow {
                    when {
                        ui.ownRingRevoked -> StatusChip("Revoked by list", LetheRose)
                        ui.revocationError != null -> StatusChip("Revocation unavailable", LetheRose)
                        ui.revocationLoaded -> StatusChip("Not revoked · epoch ${ui.revocationEpoch}", LetheTeal)
                        else -> StatusChip("No revocation list imported", LetheMuted)
                    }
                }
                Spacer(Modifier.height(10.dp))
                InfoRow("Owner ID", ring.ownerId.toHex(), mono = true)
                InfoRow("Recovery hash", ring.recoveryHash.toHex(), mono = true)
                InfoRow("Device key", ring.devicePub.toHex().take(24) + "…", mono = true)
                InfoRow("TERA counter", ui.teraCounter.toString(), mono = true, valueColor = LetheBlue)
                InfoRow("Issuer", shortHex(PocIssuer.PUBLIC_KEY_HEX, 16, 8), mono = true)
                Spacer(Modifier.height(8.dp))
                GradientRule()
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Ring image · 128 B",
                        style = MaterialTheme.typography.labelMedium,
                        color = LetheMuted,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = { copyText(context, "Ring image", ring.pack().toHex()) }) {
                        Icon(
                            Icons.Rounded.ContentCopy,
                            contentDescription = null,
                            tint = LetheBlue,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Copy", color = LetheBlue)
                    }
                }
                MonoBlock(ring.pack().toHex().chunked(64).joinToString("\n"), textColor = LetheBlue)
                Spacer(Modifier.height(10.dp))
                Text(
                    "The ring holds public identity only and can be copied safely. Its TERA record is a counter signed by this phone, which makes stale or replayed tag copies detectable at the next check — it does not prevent a simultaneous clone. A copied ring still can't answer a challenge without this phone's private key.",
                    style = MaterialTheme.typography.bodySmall,
                    color = LetheMuted,
                    lineHeight = 19.sp
                )
            }
        }

        item(key = "actions") {
            LetheCard {
                SectionLabel("Ring & identity")
                Spacer(Modifier.height(12.dp))
                PillButton(
                    text = "Write ring + TERA to tag",
                    onClick = { nfcMode = NfcMode.WRITE_OWN },
                    icon = Icons.Rounded.Nfc,
                    enabled = nfcOn,
                    modifier = Modifier.fillMaxWidth(),
                    minHeight = 50.dp
                )
                Spacer(Modifier.height(10.dp))
                PillButton(
                    text = "Read & verify a ring",
                    onClick = { nfcMode = NfcMode.READ_VERIFY },
                    icon = Icons.Rounded.Nfc,
                    style = PillButtonStyle.Glass,
                    enabled = nfcOn,
                    modifier = Modifier.fillMaxWidth(),
                    minHeight = 50.dp
                )
                Spacer(Modifier.height(10.dp))
                PillButton(
                    text = "Attest ring (TERA)",
                    onClick = { nfcMode = NfcMode.ATTEST_OWN },
                    icon = Icons.Rounded.VerifiedUser,
                    style = PillButtonStyle.Glass,
                    enabled = nfcOn,
                    modifier = Modifier.fillMaxWidth(),
                    minHeight = 50.dp
                )
                if (!nfcAvailable) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "This phone has no NFC reader. Writing, reading and attesting a ring need an NFC-capable phone.",
                        style = MaterialTheme.typography.bodySmall,
                        color = LetheMuted,
                        lineHeight = 18.sp
                    )
                } else if (!nfcOn) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "NFC is off. Turn it on to write, read or attest a ring.",
                        style = MaterialTheme.typography.bodySmall,
                        color = LetheAmber,
                        lineHeight = 18.sp
                    )
                    TextButton(onClick = { openNfcSettings(context) }) {
                        Text("Open NFC settings", color = LetheAmber)
                    }
                }
                Spacer(Modifier.height(16.dp))
                GradientRule()
                Spacer(Modifier.height(16.dp))
                SectionLabel("Import a ring")
                Spacer(Modifier.height(6.dp))
                Text(
                    "Paste a 128-byte ring image as 256 hex characters or base64. It must verify under the pinned issuer and match this phone's key.",
                    style = MaterialTheme.typography.bodySmall,
                    color = LetheMuted,
                    lineHeight = 18.sp
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = importText,
                    onValueChange = { importText = it },
                    label = { Text("Ring image (256 hex or base64)") },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 2,
                    maxLines = 4,
                    shape = RoundedCornerShape(18.dp),
                    colors = letheTextFieldColors()
                )
                Spacer(Modifier.height(10.dp))
                PillButton(
                    text = "Import ring image",
                    onClick = { viewModel.importRing(importText) },
                    enabled = importText.isNotBlank(),
                    style = PillButtonStyle.Glass,
                    modifier = Modifier.fillMaxWidth(),
                    minHeight = 48.dp
                )
                if (factoryMode) {
                    Spacer(Modifier.height(16.dp))
                    GradientRule()
                    Spacer(Modifier.height(16.dp))
                    PillButton(
                        text = "Provision a new ring",
                        onClick = { confirmRing = true },
                        icon = Icons.Rounded.Refresh,
                        style = PillButtonStyle.Glass,
                        modifier = Modifier.fillMaxWidth(),
                        minHeight = 50.dp
                    )
                }
                Spacer(Modifier.height(10.dp))
                PillButton(
                    text = "Rotate identity & ring",
                    onClick = { confirmIdentity = true },
                    style = PillButtonStyle.Destructive,
                    modifier = Modifier.fillMaxWidth(),
                    minHeight = 50.dp
                )
            }
        }
    }

    if (confirmRing) {
        LetheDialog(
            title = "Provision a new ring?",
            body = "A fresh owner ID, recovery hash and issuer signature will be generated for the same device key. Existing packages are unaffected. The old ring becomes an unrelated identity until you rewrite the tag.",
            confirmLabel = "Provision",
            onConfirm = {
                confirmRing = false
                viewModel.resetRing()
            },
            onDismiss = { confirmRing = false },
            confirmColor = LetheBlue
        )
    }

    if (confirmIdentity) {
        LetheDialog(
            title = "Rotate identity & ring?",
            body = if (factoryMode) {
                "The old device key is deleted from AndroidKeyStore and can't be recovered. A new Ed25519 identity and ring are created, and old TERA counters are cleared. Packages bound to the old key will no longer open."
            } else {
                "The old device key is deleted from AndroidKeyStore and can't be recovered. A new identity is created; you'll be asked to import a factory-provisioned ring for it. Packages bound to the old key will no longer open."
            },
            confirmLabel = "Rotate",
            onConfirm = {
                confirmIdentity = false
                viewModel.resetIdentity()
            },
            onDismiss = { confirmIdentity = false },
            confirmColor = LetheRose
        )
    }
}

private fun identityExplanation(identity: DeviceIdentity): String =
    if (identity.keyMode == KeyMode.KEYSTORE_ED25519) {
        "Your private key is generated inside Android's Keystore and never leaves it. It signs your taps, your access policy and TERA ring records — the app never sees the private bytes."
    } else {
        "This phone's Keystore doesn't support Ed25519 signing directly, so a software key is wrapped by a non-exportable Keystore key. Each signature unwraps it briefly and wipes it afterwards. It is protected by the device keystore, but not by dedicated signing hardware."
    }

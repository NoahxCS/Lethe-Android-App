package com.noahx.lethe.ui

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
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Nfc
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.noahx.lethe.core.toHex
import com.noahx.lethe.data.KeyMode
import com.noahx.lethe.data.NfcRing
import com.noahx.lethe.data.PocIssuer
import com.noahx.lethe.ui.theme.LetheAmber
import com.noahx.lethe.ui.theme.LetheBlue
import com.noahx.lethe.ui.theme.LetheMuted
import com.noahx.lethe.ui.theme.LetheOutline
import com.noahx.lethe.ui.theme.LetheRose
import com.noahx.lethe.ui.theme.LetheSurfaceHigh
import com.noahx.lethe.ui.theme.LetheTeal
import com.noahx.lethe.ui.theme.LetheText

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

    if (identity == null || ring == null) {
        Text("Loading device…", color = LetheMuted, modifier = Modifier.padding(24.dp))
        return
    }

    if (nfcMode != null) {
        NfcRingScreen(
            mode = nfcMode!!,
            currentRing = ring,
            onBack = { nfcMode = null },
            onLog = viewModel::logNfcEvent
        )
        return
    }

    val keystoreChipText = when {
        identity.keyMode == KeyMode.KEYSTORE_ED25519 && identity.securityLevel == "tee" -> "Keystore · TEE"
        identity.keyMode == KeyMode.KEYSTORE_ED25519 && identity.securityLevel == "software" -> "Keystore · software"
        identity.keyMode == KeyMode.KEYSTORE_ED25519 -> "Keystore · level unknown"
        else -> "Wrapped software"
    }
    val keystoreChipColor = if (identity.hardwareBackedSigning) LetheTeal else LetheAmber

    LazyColumn(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item(key = "head") {
            Column {
                SectionLabel("Device identity & wearable root")
                Spacer(Modifier.height(5.dp))
                Text("Device & ring", style = MaterialTheme.typography.headlineMedium, color = LetheText)
                Spacer(Modifier.height(6.dp))
                Text(
                    "Phase 1 creates the signing identity. Phase 2 binds its public key to a 128-byte issuer-attested ring. The ring is public, copyable identity — not a vault.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = LetheMuted
                )
            }
        }

        item(key = "identity") {
            LetheCard {
                SectionLabel("Phase 1 · Device identity")
                Spacer(Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(identity.name, style = MaterialTheme.typography.titleLarge, color = LetheText)
                        Spacer(Modifier.height(2.dp))
                        Text("Ed25519 · 16-byte device UUID", style = MaterialTheme.typography.bodySmall, color = LetheMuted)
                    }
                    StatusChip(keystoreChipText, keystoreChipColor)
                }
                Spacer(Modifier.height(10.dp))
                InfoRow("Device UID", identity.uidHex, mono = true)
                InfoRow("Key custody", identity.modeLabel)
                InfoRow("Security", identity.securityLabel, valueColor = if (identity.hardwareBackedSigning) LetheTeal else LetheAmber)
                InfoRow("Created", formatTimestamp(identity.createdAt))
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Public key · 32 B", style = MaterialTheme.typography.labelMedium, color = LetheMuted, modifier = Modifier.weight(1f))
                    TextButton(onClick = { copyText(context, "Public key", identity.publicKeyHex) }) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = null, tint = LetheTeal, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("Copy", color = LetheTeal)
                    }
                }
                MonoBlock(identity.publicKeyHex.chunked(64).joinToString("\n"), textColor = LetheBlue)
                Spacer(Modifier.height(8.dp))
                Text(
                    if (identity.keyMode == KeyMode.KEYSTORE_ED25519) {
                        "The private key was generated inside AndroidKeyStore and is non-exportable. In the two-phone flow this device signs Tap1 as sender or Tap2 as receiver, and signs its own PCCP envelope as sender, through Keystore; the app never sees the private bytes. Verification uses the raw 32-byte public key with BouncyCastle. The single-phone demo signs as the local Alpha role."
                    } else {
                        "This device did not pass the AndroidKeyStore Ed25519 probe, so the fallback is a 32-byte software Ed25519 seed wrapped under a non-exportable Keystore AES-256-GCM key. Signing unwraps the seed into app memory for the duration of one signature and then wipes it. This is not hardware-backed signing."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = LetheMuted,
                    lineHeight = 18.sp
                )
            }
        }

        item(key = "ring") {
            LetheCard {
                SectionLabel("Phase 2 · Ring")
                Spacer(Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Issuer-attested identity", style = MaterialTheme.typography.titleLarge, color = LetheText)
                        Spacer(Modifier.height(2.dp))
                        Text("NTAG215 image · 128 of 504 bytes", style = MaterialTheme.typography.bodySmall, color = LetheMuted)
                    }
                    StatusChip("128 / 504 B", LetheBlue)
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatusChip("Issuer seal valid", LetheTeal, icon = Icons.Rounded.VerifiedUser)
                    StatusChip("Bound to this key", LetheTeal)
                }
                Spacer(Modifier.height(8.dp))
                InfoRow("Owner ID", ring.ownerId.toHex(), mono = true)
                InfoRow("Recovery hash", ring.recoveryHash.toHex(), mono = true)
                InfoRow("Device key", ring.devicePub.toHex().take(24) + "…", mono = true)
                InfoRow("Issuer", shortHex(PocIssuer.PUBLIC_KEY_HEX, 16, 8), mono = true)
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Ring image · 128 B", style = MaterialTheme.typography.labelMedium, color = LetheMuted, modifier = Modifier.weight(1f))
                    TextButton(onClick = { copyText(context, "Ring image", ring.pack().toHex()) }) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = null, tint = LetheTeal, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("Copy", color = LetheTeal)
                    }
                }
                MonoBlock(ring.pack().toHex().chunked(64).joinToString("\n"), textColor = LetheBlue)
                Spacer(Modifier.height(8.dp))
                Text(
                    "Layout: owner_id(16) ‖ device_pub(32) ‖ SHA256(recovery_code)[:16] ‖ Ed25519_issuer_sig(64). The ring is public data and can be cloned; a clone still cannot answer a challenge without the bound device private key. No recovery flow is implemented — only the 16-byte recovery hash is stored.",
                    style = MaterialTheme.typography.bodySmall,
                    color = LetheMuted,
                    lineHeight = 18.sp
                )
            }
        }

        item(key = "actions") {
            LetheCard {
                SectionLabel("Ring & identity actions")
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = { nfcMode = NfcMode.WRITE },
                    enabled = nfcOn,
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Rounded.Nfc, contentDescription = null, modifier = Modifier.size(19.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Write ring to NFC tag")
                }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = { nfcMode = NfcMode.READ },
                    enabled = nfcOn,
                    modifier = Modifier.fillMaxWidth().height(46.dp),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, LetheOutline)
                ) {
                    Icon(Icons.Rounded.Nfc, contentDescription = null, tint = LetheTeal, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Read a ring and verify issuer", color = LetheText)
                }
                if (!nfcAvailable) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "No NFC reader is available here (emulators have no NFC hardware). The NFC write/read path is implemented for a physical NFC phone with an NTAG215 tag.",
                        style = MaterialTheme.typography.bodySmall,
                        color = LetheMuted,
                        lineHeight = 17.sp
                    )
                } else if (!nfcOn) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "NFC is turned off on this phone. Enable it in system settings to write or read a ring.",
                        style = MaterialTheme.typography.bodySmall,
                        color = LetheAmber,
                        lineHeight = 17.sp
                    )
                    TextButton(onClick = { openNfcSettings(context) }) {
                        Text("Open NFC settings", color = LetheAmber)
                    }
                }
                Spacer(Modifier.height(12.dp))
                OutlinedButton(
                    onClick = { confirmRing = true },
                    modifier = Modifier.fillMaxWidth().height(46.dp),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, LetheOutline)
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, tint = LetheBlue, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Provision a new ring for this key", color = LetheText)
                }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = { confirmIdentity = true },
                    modifier = Modifier.fillMaxWidth().height(46.dp),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, LetheRose.copy(alpha = 0.5f))
                ) {
                    Text("Rotate device identity & ring", color = LetheRose)
                }
            }
        }

        item(key = "issuer-note") {
            LetheCard(containerColor = LetheSurfaceHigh.copy(alpha = 0.42f)) {
                SectionLabel("Issuer custody · POC disclosure")
                Spacer(Modifier.height(8.dp))
                Text(
                    "This single-APK proof-of-concept embeds one fixed demo issuer keypair so the app can provision its own rings. The issuer private key is therefore not a secret. The reference trust split — issuer private key only at an offline factory, verifier builds carrying only the 32-byte issuer public key — is the production design, not this build. Do not trust rings from this app for anything real.",
                    style = MaterialTheme.typography.bodySmall,
                    color = LetheMuted,
                    lineHeight = 18.sp
                )
            }
        }
    }

    if (confirmRing) {
        AlertDialog(
            onDismissRequest = { confirmRing = false },
            containerColor = LetheSurfaceHigh,
            title = { Text("Provision a new ring?", color = LetheText) },
            text = {
                Text(
                    "A fresh owner ID, recovery hash and issuer signature will be generated for the same device key. Existing packages are unaffected. The old ring becomes an unrelated identity until it is rewritten.",
                    color = LetheMuted
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmRing = false
                    viewModel.resetRing()
                }) { Text("Provision", color = LetheTeal) }
            },
            dismissButton = { TextButton(onClick = { confirmRing = false }) { Text("Cancel", color = LetheText) } }
        )
    }

    if (confirmIdentity) {
        AlertDialog(
            onDismissRequest = { confirmIdentity = false },
            containerColor = LetheSurfaceHigh,
            title = { Text("Rotate identity & ring?", color = LetheText) },
            text = {
                Text(
                    "The old device key is deleted from AndroidKeyStore and cannot be recovered. A new Ed25519 identity and a new ring are created. Existing packages keep their original sender key record and per-package slot keys, but this device's ring and signed transcript identity change.",
                    color = LetheMuted
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmIdentity = false
                    viewModel.resetIdentity()
                }) { Text("Rotate", color = LetheRose) }
            },
            dismissButton = { TextButton(onClick = { confirmIdentity = false }) { Text("Cancel", color = LetheText) } }
        )
    }
}

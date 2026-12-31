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
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.noahx.lethe.BuildConfig
import com.noahx.lethe.ui.theme.LetheAmber
import com.noahx.lethe.ui.theme.LetheBlue
import com.noahx.lethe.ui.theme.LetheMuted
import com.noahx.lethe.ui.theme.LetheOutline
import com.noahx.lethe.ui.theme.LetheRose
import com.noahx.lethe.ui.theme.LetheTeal
import com.noahx.lethe.ui.theme.LetheText
import java.util.Locale

@Composable
fun SettingsScreen(ui: LetheUiState, viewModel: LetheViewModel) {
    val context = LocalContext.current
    var name by rememberSaveable(ui.identity?.name) { mutableStateOf(ui.identity?.name ?: "") }
    val currentTrust = String.format(Locale.US, "%.2f", ui.trustScore)

    LazyColumn(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item(key = "head") {
            Column {
                SectionLabel("Settings & about")
                Spacer(Modifier.height(5.dp))
                Text("How this proof works", style = MaterialTheme.typography.headlineMedium, color = LetheText)
                Spacer(Modifier.height(6.dp))
                Text(
                    "Device preferences, developer mode, data controls and the honest claim ledger for this build.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = LetheMuted
                )
            }
        }

        item(key = "name") {
            LetheCard {
                SectionLabel("Device name")
                Spacer(Modifier.height(8.dp))
                Text(
                    "A human label bound into signed taps and policy recipient checks. It is not a cryptographic identity; the ring's device key is.",
                    style = MaterialTheme.typography.bodySmall,
                    color = LetheMuted,
                    lineHeight = 18.sp
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = name,
                    onValueChange = { if (it.length <= 40) name = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Device name") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = LetheTeal,
                        unfocusedBorderColor = LetheOutline,
                        focusedLabelColor = LetheTeal,
                        unfocusedLabelColor = LetheMuted,
                        cursorColor = LetheTeal,
                        focusedTextColor = LetheText,
                        unfocusedTextColor = LetheText
                    )
                )
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = { viewModel.updateDeviceName(name) },
                    enabled = name.trim().isNotEmpty() && name.trim() != ui.identity?.name,
                    shape = RoundedCornerShape(14.dp)
                ) { Text("Save name") }
            }
        }

        item(key = "dev") {
            LetheCard {
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        SectionLabel("Developer mode")
                        Spacer(Modifier.height(5.dp))
                        Text("Test bench & protocol inspector", style = MaterialTheme.typography.titleMedium, color = LetheText)
                    }
                    Switch(checked = ui.devEnabled, onCheckedChange = { viewModel.setDeveloperMode(it) })
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    "Enables the Developer tab: on-device 15 invariants, 15 attack scenarios, Python vector interop, phone file-flight benchmark, audit log, and admission/clock knobs for the next ceremony.",
                    style = MaterialTheme.typography.bodySmall,
                    color = LetheMuted,
                    lineHeight = 18.sp
                )
                if (ui.devEnabled) {
                    Spacer(Modifier.height(10.dp))
                    StatusChip(
                        if (ui.trustScore != 1.0 || ui.skewSeconds != 0L)
                            "Knobs active · AOTBC $currentTrust · skew ${if (ui.skewSeconds >= 0) "+" else ""}${ui.skewSeconds}s"
                        else "Developer tab available in the bottom bar",
                        if (ui.trustScore != 1.0 || ui.skewSeconds != 0L) LetheAmber else LetheTeal
                    )
                }
            }
        }

        item(key = "data") {
            LetheCard {
                SectionLabel("Data & cache controls")
                Spacer(Modifier.height(8.dp))
                Text(
                    "Ciphertext, signed envelopes and wrapped slots live in no-backup app storage. A decrypted view lands in app cache only for the current session; clearing it does not change any package.",
                    style = MaterialTheme.typography.bodySmall,
                    color = LetheMuted,
                    lineHeight = 18.sp
                )
                Spacer(Modifier.height(10.dp))
                OutlinedButton(
                    onClick = { viewModel.clearOpenedCache() },
                    modifier = Modifier.fillMaxWidth().height(44.dp),
                    shape = RoundedCornerShape(13.dp),
                    border = BorderStroke(1.dp, LetheOutline)
                ) { Text("Clear decrypted cache copies", color = LetheText) }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = { viewModel.clearLogs() },
                    modifier = Modifier.fillMaxWidth().height(44.dp),
                    shape = RoundedCornerShape(13.dp),
                    border = BorderStroke(1.dp, LetheOutline)
                ) { Text("Clear audit log", color = LetheText) }
                Spacer(Modifier.height(8.dp))
                Text(
                    "The audit log contains protocol events and non-secret metadata only. It never records private keys, seeds, session keys, plaintext or decrypted bytes.",
                    style = MaterialTheme.typography.bodySmall,
                    color = LetheMuted,
                    lineHeight = 17.sp
                )
            }
        }

        item(key = "claims") {
            LetheCard(containerColor = androidx.compose.ui.graphics.Color(0xFF0B1626), borderColor = LetheBlue.copy(alpha = 0.25f)) {
                SectionLabel("Claim ledger · what this build shows")
                Spacer(Modifier.height(8.dp))
                ClaimLine("Implemented in code", "Ed25519 identities and issuer-attested rings, signed Tap1/Tap2, X25519 + HKDF-SHA256, 64 KiB AES-256-GCM frames with ciphertext manifest, signed PCCP envelope with peer/integrity binding, wrapped KeySlot lifecycle, AndroidKeyStore Ed25519 where the probe passes with a Keystore-wrapped software fallback otherwise, NDEF ring read/write, the 15-invariant / 15-attack / 8-vector test bench, and Developer mode.", LetheTeal)
                ClaimLine("Validated in the 31 Dec 2026 API 34 emulator session", "JVM: 15/15 invariants, 15/15 attacks, 8/8 Python reference vectors, plus an unconfirmed-destruction retry test. On-device and Android instrumentation: 15/15 test methods (Keystore AES wrapping and Ed25519 probe, identity persistence and no-silent-rotation, one/two-view destruction, expiry, ciphertext tamper, delete, peer/manifest tamper, unsigned-expiry refusal, validly signed non-peer expiry refusal, missing-slot preservation, plaintext-cache cleanup). Manual: one permitted view then denial, AOTBC fail-closed at phase 4, two-view enforcement, four-size file-flight benchmark. Keystore Ed25519 passed with public-API security level software, not TEE. Separate AndroidKeyStore AES wrapping keys per package do not expose a security level through the public API, so no TEE/StrongBox wrapping claim is made. The NDEF ring path was not exercised on physical NTAG215 hardware, and the wrapped-software fallback was not runtime-tested on the API 34 emulator.", LetheBlue)
                ClaimLine("Simulated or caller-supplied", "The primary flow is a real two-phone transfer: each phone pins the other's ring over NFC (or the documented emulator paste fallback) and the signed taps and AES-256-GCM flight cross a real Wi-Fi Direct or manual-IP TCP link. Physical NFC and Wi-Fi Direct were not hardware-tested in this build. The Home single-phone demo still uses in-process logical channels and a fresh virtual peer. AOTBC is a caller-supplied admission score, not a measured radio/motion estimate. The issuer private key is embedded for this demo. AndroidKeyStore AES wrapping keys are used per package, but the public API does not report their security level, so no TEE/StrongBox wrapping claim is made. QR taps are not implemented.", LetheAmber)
                ClaimLine("Roadmap, not implemented", "TERA attestation, CoRDe duress PIN/decoy, per-chunk FSKE ratchet, measured AOTBC, Tamarin proofs, post-quantum migration, recovery flow, Wi-Fi Direct/QR transport and an external factory issuer.", LetheBlue)
                ClaimLine("Out of scope", "Device malware or compromise, physical coercion, side channels, relay/distance attacks, a malicious viewer that skips the cooperating gate, copies made of already-delivered plaintext, and flash-level physical sanitisation. Nothing here is formally verified or unhackable.", LetheRose)
            }
        }

        item(key = "links") {
            LetheCard {
                SectionLabel("Source & paper")
                Spacer(Modifier.height(6.dp))
                LinkRow("Project_LETHE reference core", "github.com/The-Peacemaker/Project_LETHE") {
                    openUrl(context, "https://github.com/The-Peacemaker/Project_LETHE")
                }
                LinkRow("LETHE build-state dossier / paper notes", "blogs.benedictchacko.tech") {
                    openUrl(context, "https://blogs.benedictchacko.tech/blog/lethe-cryptographic-erasure")
                }
                LinkRow("This Android port", "github.com/NoahxCS/Lethe-Android-App") {
                    openUrl(context, "https://github.com/NoahxCS/Lethe-Android-App")
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    "LETHE Android ${BuildConfig.VERSION_NAME} · POC build · no network permissions.\nA research prototype for a paper; not for real secrets.",
                    style = MaterialTheme.typography.bodySmall,
                    color = LetheMuted,
                    lineHeight = 17.sp
                )
            }
        }
    }
}

@Composable
private fun ClaimLine(title: String, body: String, color: androidx.compose.ui.graphics.Color) {
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.Top) {
        Spacer(
            modifier = Modifier
                .padding(top = 6.dp)
                .size(6.dp)
                .then(Modifier)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = color)
            Spacer(Modifier.height(2.dp))
            Text(body, style = MaterialTheme.typography.bodySmall, color = LetheMuted, lineHeight = 18.sp)
        }
    }
}

@Composable
private fun LinkRow(title: String, subtitle: String, onClick: () -> Unit) {
    TextButton(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 0.dp, vertical = 8.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = LetheText)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = LetheMuted)
        }
        Icon(Icons.Rounded.OpenInNew, contentDescription = null, tint = LetheTeal, modifier = Modifier.size(17.dp))
    }
}

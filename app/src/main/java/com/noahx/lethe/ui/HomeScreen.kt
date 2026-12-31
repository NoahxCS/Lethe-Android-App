package com.noahx.lethe.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowForward
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.noahx.lethe.ui.theme.LetheAmber
import com.noahx.lethe.ui.theme.LetheBlue
import com.noahx.lethe.ui.theme.LetheMuted
import com.noahx.lethe.ui.theme.LetheOutline
import com.noahx.lethe.ui.theme.LetheSurface
import com.noahx.lethe.ui.theme.LetheSurfaceHigh
import com.noahx.lethe.ui.theme.LetheTeal
import com.noahx.lethe.ui.theme.LetheText

@Composable
fun HomeScreen(
    ui: LetheUiState,
    onStartTransfer: () -> Unit,
    onStartCeremony: () -> Unit,
    onOpenVault: () -> Unit,
    onOpenPackage: (String) -> Unit,
    onOpenDevice: () -> Unit
) {
    val identity = ui.identity
    val ring = ui.ring
    LazyColumn(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        item(key = "hero") {
            HeroCard(onStartTransfer = onStartTransfer, onStartCeremony = onStartCeremony, onOpenVault = onOpenVault)
        }

        if (identity != null && ring != null) {
            item(key = "device") {
                LetheCard(onClick = onOpenDevice) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.weight(1f)) {
                            SectionLabel("This device")
                            Spacer(Modifier.height(5.dp))
                            Text(identity.name, style = MaterialTheme.typography.titleLarge, color = LetheText)
                            Spacer(Modifier.height(2.dp))
                            Text(identity.modeLabel, style = MaterialTheme.typography.bodySmall, color = LetheMuted)
                        }
                        RingMark(size = 54.dp)
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        StatusChip("Ring attested", LetheTeal, icon = Icons.Rounded.VerifiedUser)
                        StatusChip("128 / 504 B", LetheBlue)
                    }
                    Spacer(Modifier.height(6.dp))
                    InfoRow(
                        label = "Device key",
                        value = identity.shortPublicKey,
                        mono = true,
                        valueColor = LetheBlue,
                        labelWidth = 86.dp
                    )
                    InfoRow(
                        label = "Security",
                        value = identity.securityLabel,
                        labelWidth = 86.dp,
                        valueColor = if (identity.hardwareBackedSigning) LetheTeal else LetheAmber
                    )
                }
            }
        }

        item(key = "phases") {
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom
                ) {
                    Column {
                        SectionLabel("The protocol")
                        Spacer(Modifier.height(4.dp))
                        Text("Nine phases, one policy", style = MaterialTheme.typography.headlineSmall, color = LetheText)
                    }
                    Text("2 taps · 1 key", style = MaterialTheme.typography.labelMedium, color = LetheMuted)
                }
                Spacer(Modifier.height(12.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    itemsIndexed(
                        listOf(
                            "Identity" to "Ed25519 device identity",
                            "Ring" to "128 B issuer-attested",
                            "Tap1" to "signed trust only",
                            "Mutual auth" to "challenge–response",
                            "Session key" to "X25519 → HKDF",
                            "Flight" to "64 KiB GCM frames",
                            "Verify" to "manifest + tags",
                            "Policy" to "signed PCCP envelope",
                            "Erase" to "key erased after final view"
                        )
                    ) { index, item ->
                        PhasePreviewCard(index + 1, item.first, item.second)
                    }
                }
            }
        }

        item(key = "vault-preview") {
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom
                ) {
                    Column {
                        SectionLabel("Vault")
                        Spacer(Modifier.height(4.dp))
                        Text(
                            if (ui.packages.isEmpty()) "Nothing sealed yet" else "Recent packages",
                            style = MaterialTheme.typography.headlineSmall,
                            color = LetheText
                        )
                    }
                    if (ui.packages.isNotEmpty()) {
                        TextButton(onClick = onOpenVault) {
                            Text("View all", color = LetheTeal)
                            Spacer(Modifier.width(2.dp))
                            Icon(Icons.Rounded.ArrowForward, contentDescription = null, tint = LetheTeal, modifier = Modifier.size(16.dp))
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                if (ui.packages.isEmpty()) {
                    LetheCard {
                        Text(
                            "Run the ceremony to seal a real file with a signed access policy. It will land here with its view budget and its wrapped key slot.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = LetheMuted
                        )
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        ui.packages.take(2).forEach { summary ->
                            PackageCard(summary = summary, onClick = { onOpenPackage(summary.meta.id) })
                        }
                    }
                }
            }
        }

        item(key = "claim") {
            LetheCard(containerColor = LetheSurfaceHigh.copy(alpha = 0.42f)) {
                SectionLabel("Read this first")
                Spacer(Modifier.height(8.dp))
                Text(
                    "A research prototype, not a product and not formally verified. The primary flow is now a real two-phone transfer: the other phone's NTAG215 ring is pinned over NFC and the signed taps and AES-256-GCM flight travel over a real Wi-Fi Direct or manual-IP TCP link. The single-phone ceremony remains a labelled demo in which the field and flight are simulated in-process. The POC issuer private key is embedded; the release is debug-signed. Device compromise, relay/distance attacks, side channels and coercion are out of scope.",
                    style = MaterialTheme.typography.bodySmall,
                    color = LetheMuted,
                    lineHeight = 19.sp
                )
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatusChip("Not formally verified", LetheAmber)
                    StatusChip("POC issuer embedded", LetheMuted)
                }
            }
        }

        item(key = "footer") {
            Text(
                "LETHE · Wearable NFC-anchored offline file exchange\nProof-of-concept build 0.2.0-poc · Project_LETHE companion",
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace, fontSize = 11.sp, lineHeight = 17.sp),
                color = LetheMuted.copy(alpha = 0.8f)
            )
        }
    }
}

@Composable
private fun HeroCard(onStartTransfer: () -> Unit, onStartCeremony: () -> Unit, onOpenVault: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(
                Brush.linearGradient(
                    listOf(Color(0xFF0E2D2B), LetheSurface, Color(0xFF111B36))
                )
            )
            .border(1.dp, LetheTeal.copy(alpha = 0.20f), RoundedCornerShape(28.dp))
            .padding(22.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            SectionLabel(
                "Offline · zero-trust · erasure",
                modifier = Modifier.weight(1f).padding(end = 8.dp)
            )
            StatusChip("Research POC", LetheAmber)
        }
        Spacer(Modifier.height(18.dp))
        Text(
            "The ring has never\nseen the file.",
            style = MaterialTheme.typography.displaySmall,
            color = LetheText
        )
        Spacer(Modifier.height(14.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Two phones, two rings. Each phone reads the other's ring, the signed taps and sealed file cross a real peer link, and the receiver's own key is erased after the last permitted view.",
                style = MaterialTheme.typography.bodyMedium,
                color = LetheMuted,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(10.dp))
            RingMark(size = 104.dp)
        }
        Spacer(Modifier.height(18.dp))
        Button(
            onClick = onStartTransfer,
            modifier = Modifier.fillMaxWidth().height(52.dp),
            shape = RoundedCornerShape(16.dp)
        ) {
            Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text("Send to the other phone", style = MaterialTheme.typography.labelLarge)
        }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(
            onClick = onOpenVault,
            modifier = Modifier.fillMaxWidth().height(46.dp),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, LetheOutline)
        ) {
            Text("Open the vault", color = LetheText)
        }
        Spacer(Modifier.height(2.dp))
        TextButton(onClick = onStartCeremony, modifier = Modifier.fillMaxWidth()) {
            Text("Single-phone demo (simulated field and flight)", color = LetheMuted)
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatusChip("2 taps", LetheTeal)
            StatusChip("64 KiB GCM frames", LetheBlue)
            StatusChip("Final view erases", LetheAmber)
        }
    }
}

@Composable
private fun PhasePreviewCard(phase: Int, title: String, subtitle: String) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = LetheSurface.copy(alpha = 0.92f),
        border = BorderStroke(1.dp, LetheOutline.copy(alpha = 0.55f)),
        modifier = Modifier.width(146.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                phase.toString().padStart(2, '0'),
                style = MaterialTheme.typography.labelMedium.copy(
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp
                ),
                color = LetheTeal
            )
            Spacer(Modifier.height(14.dp))
            Text(title, style = MaterialTheme.typography.titleSmall, color = LetheText, maxLines = 1)
            Spacer(Modifier.height(3.dp))
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = LetheMuted, maxLines = 2, lineHeight = 16.sp)
        }
    }
}

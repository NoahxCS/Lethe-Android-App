package com.projectlethe.app.ui

import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.ArrowOutward
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.projectlethe.app.ui.theme.LetheAmber
import com.projectlethe.app.ui.theme.LetheBlue
import com.projectlethe.app.ui.theme.LetheGlassBorderMid
import com.projectlethe.app.ui.theme.LetheGlassFill
import com.projectlethe.app.ui.theme.LetheMuted
import com.projectlethe.app.ui.theme.LetheShapePanel
import com.projectlethe.app.ui.theme.LetheTeal
import com.projectlethe.app.ui.theme.LetheText

/** The protocol at a glance — ten steps from ring to erasure. */
private val PROTOCOL_STEPS = listOf(
    "Identity" to "Ed25519 device identity",
    "Ring + TERA" to "Signed ring + live counter",
    "Tap telemetry" to "Timing, motion, retries",
    "Tap 1" to "Signed handshake transcript",
    "Mutual auth" to "Challenge–response",
    "Session key" to "X25519 → HKDF-SHA256",
    "Flight" to "Per-chunk key ratchet + GCM",
    "Verify" to "Manifest digest, MAC, tags",
    "Policy" to "Signed policy + not-before gate",
    "Erase" to "Key erased after final view"
)

@Composable
fun HomeScreen(
    ui: LetheUiState,
    onStartTransfer: (LinkRole) -> Unit,
    onOpenVault: () -> Unit,
    onOpenPackage: (String) -> Unit,
    onOpenDevice: () -> Unit
) {
    val identity = ui.identity
    val ring = ui.ring
    val visiblePackages = ui.visiblePackages
    LazyColumn(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        item(key = "hero") {
            HeroCard(
                onSend = { onStartTransfer(LinkRole.SEND) },
                onReceive = { onStartTransfer(LinkRole.RECEIVE) },
                onOpenVault = onOpenVault
            )
        }

        if (identity != null && ring != null) {
            item(key = "device") {
                LetheCard(onClick = onOpenDevice) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            SectionLabel("This device")
                            Spacer(Modifier.height(5.dp))
                            Text(identity.name, style = MaterialTheme.typography.titleLarge, color = LetheText)
                            Spacer(Modifier.height(2.dp))
                            Text(identity.modeLabel, style = MaterialTheme.typography.bodySmall, color = LetheMuted)
                        }
                        RingMark(size = 58.dp)
                    }
                    Spacer(Modifier.height(14.dp))
                    ChipRow {
                        StatusChip("Ring attested", LetheTeal, icon = Icons.Rounded.VerifiedUser)
                        StatusChip("TERA #${ui.teraCounter}", LetheBlue)
                        StatusChip("128 / 504 B", LetheBlue)
                    }
                    Spacer(Modifier.height(8.dp))
                    InfoRow(
                        label = "Device key",
                        value = identity.shortPublicKey,
                        mono = true,
                        valueColor = LetheBlue,
                        labelWidth = 88.dp
                    )
                    InfoRow(
                        label = "Security",
                        value = identity.securityLabel,
                        labelWidth = 88.dp,
                        valueColor = if (identity.hardwareBackedSigning) LetheTeal else LetheAmber
                    )
                }
            }
        }

        item(key = "protocol") {
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        SectionLabel("How it works")
                        Spacer(Modifier.height(5.dp))
                        Text(
                            "From ring to erasure",
                            style = MaterialTheme.typography.headlineSmall,
                            color = LetheText
                        )
                    }
                    Text(
                        "2 taps · 1 key",
                        style = MaterialTheme.typography.labelMedium,
                        color = LetheMuted
                    )
                }
                Spacer(Modifier.height(12.dp))
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(end = 4.dp)
                ) {
                    itemsIndexed(PROTOCOL_STEPS) { index, item ->
                        PhasePreviewCard(index + 1, item.first, item.second)
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    "Tap telemetry (AOTBC) is device-reported — a heuristic, not a relay or distance proof.",
                    style = MaterialTheme.typography.bodySmall,
                    color = LetheMuted,
                    lineHeight = 17.sp
                )
            }
        }

        item(key = "vault-preview") {
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        SectionLabel("Vault")
                        Spacer(Modifier.height(5.dp))
                        Text(
                            if (visiblePackages.isEmpty()) "Nothing sealed yet" else "Recent packages",
                            style = MaterialTheme.typography.headlineSmall,
                            color = LetheText
                        )
                    }
                    if (visiblePackages.isNotEmpty()) {
                        TextButton(onClick = onOpenVault) {
                            Text(
                                "View all",
                                color = LetheBlue,
                                style = MaterialTheme.typography.labelLarge
                            )
                            Spacer(Modifier.width(2.dp))
                            Icon(
                                Icons.AutoMirrored.Rounded.ArrowForward,
                                contentDescription = null,
                                tint = LetheBlue,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                if (visiblePackages.isEmpty()) {
                    LetheCard {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(46.dp)
                                    .clip(CircleShape)
                                    .background(LetheBlue.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Rounded.Lock,
                                    contentDescription = null,
                                    tint = LetheBlue,
                                    modifier = Modifier.size(21.dp)
                                )
                            }
                            Spacer(Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "Your vault is empty",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = LetheText
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    "Packages you send or receive appear here with their view budget and wrapped key.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = LetheMuted,
                                    lineHeight = 18.sp
                                )
                            }
                        }
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        visiblePackages.take(2).forEach { summary ->
                            PackageCard(summary = summary, onClick = { onOpenPackage(summary.meta.id) })
                        }
                    }
                }
            }
        }

        item(key = "footer") {
            Column(
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    RingMark(size = 18.dp)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "Lethe · Sealed for the phone you pin",
                        style = MaterialTheme.typography.labelMedium,
                        color = LetheMuted.copy(alpha = 0.75f)
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    "Security & limits in Settings",
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.5.sp),
                    color = LetheMuted.copy(alpha = 0.65f)
                )
            }
        }
    }
}

@Composable
private fun HeroCard(onSend: () -> Unit, onReceive: () -> Unit, onOpenVault: () -> Unit) {
    GlassPanel(
        shape = LetheShapePanel,
        sheen = Color.Transparent,
        contentPadding = PaddingValues(24.dp),
        elevation = 28.dp
    ) {
        SectionLabel("Private file handoff")
        Spacer(Modifier.height(12.dp))
        Text(
            "The ring has never seen the file.",
            style = MaterialTheme.typography.displaySmall,
            color = LetheText
        )
        Spacer(Modifier.height(14.dp))
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Text(
                "Send a file to another phone, ring to ring. It's sealed for the phone you pin, and the key that opens it is erased after the last view you allow.",
                style = MaterialTheme.typography.bodyMedium,
                color = LetheMuted,
                lineHeight = 21.sp,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(12.dp))
            RingMark(size = 82.dp)
        }
        Spacer(Modifier.height(22.dp))
        PillButton(
            text = "Send to the other phone",
            onClick = onSend,
            icon = Icons.Rounded.ArrowOutward,
            modifier = Modifier.fillMaxWidth(),
            minHeight = 54.dp
        )
        Spacer(Modifier.height(10.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PillButton(
                text = "Receive",
                onClick = onReceive,
                icon = Icons.Rounded.Download,
                style = PillButtonStyle.Glass,
                modifier = Modifier.weight(1f),
                minHeight = 50.dp,
                horizontalPadding = 12.dp
            )
            PillButton(
                text = "Vault",
                onClick = onOpenVault,
                icon = Icons.Rounded.Inventory2,
                style = PillButtonStyle.Glass,
                modifier = Modifier.weight(1f),
                minHeight = 50.dp,
                horizontalPadding = 12.dp
            )
        }
        Spacer(Modifier.height(18.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(LetheGlassFill)
                .padding(vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            HeroFact("Ring taps", "2 taps", Modifier.weight(1f))
            HeroDivider()
            HeroFact("File flight", "64 KiB", Modifier.weight(1f))
            HeroDivider()
            HeroFact("Last view", "Erases key", Modifier.weight(1f))
        }
    }
}

@Composable
private fun HeroFact(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            value,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            color = LetheText,
            maxLines = 1
        )
        Spacer(Modifier.height(3.dp))
        Text(
            label,
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.5.sp),
            color = LetheMuted,
            maxLines = 1
        )
    }
}

@Composable
private fun HeroDivider() {
    Box(
        modifier = Modifier
            .width(1.dp)
            .height(28.dp)
            .background(LetheGlassBorderMid)
    )
}

@Composable
private fun PhasePreviewCard(phase: Int, title: String, subtitle: String) {
    Column(
        modifier = Modifier
            .width(156.dp)
            .height(150.dp)
            .glassSurface(shape = RoundedCornerShape(26.dp), elevation = 10.dp)
            .padding(16.dp)
    ) {
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(CircleShape)
                .background(LetheBlue.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center
        ) {
            Text(
                phase.toString(),
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = LetheBlue
            )
        }
        Spacer(Modifier.height(12.dp))
        Text(title, style = MaterialTheme.typography.titleSmall, color = LetheText, maxLines = 1)
        Spacer(Modifier.height(3.dp))
        Text(
            subtitle,
            style = MaterialTheme.typography.bodySmall.copy(lineHeight = 17.sp),
            color = LetheMuted,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis
        )
    }
}

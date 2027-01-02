package com.projectlethe.app.ui

import android.content.Context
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.projectlethe.app.core.hexToBytes
import com.projectlethe.app.core.toHex
import com.projectlethe.app.core.v2.PccpV2
import com.projectlethe.app.data.PackageStatus
import com.projectlethe.app.data.PackageSummaryV2
import com.projectlethe.app.data.SlotState
import com.projectlethe.app.data.VaultStoreV2
import com.projectlethe.app.data.ViewOutcomeV2
import com.projectlethe.app.ui.theme.LetheAmber
import com.projectlethe.app.ui.theme.LetheBlue
import com.projectlethe.app.ui.theme.LetheMuted
import com.projectlethe.app.ui.theme.LetheRose
import com.projectlethe.app.ui.theme.LetheTeal
import com.projectlethe.app.ui.theme.LetheText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

@Composable
fun fileIcon(mimeType: String?) = when {
    mimeType?.startsWith("image/") == true -> Icons.Rounded.Image
    mimeType?.startsWith("text/") == true || mimeType == "application/json" -> Icons.Rounded.Description
    else -> Icons.AutoMirrored.Rounded.InsertDriveFile
}

@Composable
fun PackageCard(
    summary: PackageSummaryV2,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val meta = summary.meta
    val color = statusColor(summary.status)
    val now = System.currentTimeMillis() / 1000L
    val policy = summary.envelope?.policy
    val shownMaxViews = policy?.maxViews ?: meta.maxViews
    val shownExpiry = policy?.expiresAt ?: meta.expiresAt
    val shownNotBefore = policy?.notBefore ?: meta.notBefore
    val policiesCount = 1 + (summary.envelope?.policies?.size ?: 0)
    LetheCard(onClick = onClick, modifier = modifier, contentPadding = PaddingValues(18.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val iconShape = RoundedCornerShape(16.dp)
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(iconShape)
                    .background(color.copy(alpha = 0.14f), iconShape)
                    .border(1.dp, color.copy(alpha = 0.22f), iconShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(fileIcon(meta.mimeType), contentDescription = null, tint = color, modifier = Modifier.size(22.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    meta.displayName,
                    style = MaterialTheme.typography.titleMedium,
                    color = LetheText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    "${meta.senderName} → ${meta.receiverName} · ${formatBytes(meta.originalSize)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = LetheMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(8.dp))
            StatusChip(summary.status.label, color)
        }
        if (policiesCount > 1 || (shownNotBefore != null && now < shownNotBefore) || meta.keyDestroyed) {
            Spacer(Modifier.height(10.dp))
            ChipRow {
                if (policiesCount > 1) StatusChip("$policiesCount policies", LetheBlue)
                if (shownNotBefore != null && now < shownNotBefore) StatusChip("Not-before gate", LetheAmber)
                if (meta.keyDestroyed) StatusChip("Key destroyed", LetheAmber)
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "$shownMaxViews view${if (shownMaxViews == 1) "" else "s"} · " +
                    "${if (summary.slot.state == SlotState.AVAILABLE) summary.slot.views else meta.viewsGranted} consumed · ${expirySummary(shownExpiry, now)}",
                style = MaterialTheme.typography.bodySmall,
                color = LetheMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Text(
                formatTimestamp(meta.createdAt).substringBefore(" ·"),
                style = MaterialTheme.typography.labelMedium,
                color = LetheMuted
            )
        }
    }
}

@Composable
fun VaultScreen(
    ui: LetheUiState,
    viewModel: LetheViewModel,
    onOpenPackage: (String) -> Unit,
    onStartTransfer: () -> Unit
) {
    val locked = ui.coRdeEnabled && (ui.vaultLocked || !ui.vaultUnlocked)
    if (locked) {
        VaultLockedGate(viewModel = viewModel)
        return
    }

    var confirmClear by remember { mutableStateOf(false) }
    val visible = ui.visiblePackages
    val totalBytes = visible.sumOf { it.meta.ciphertextSize }
    LazyColumn(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item(key = "vault-head") {
            Column {
                ScreenHeader(
                    eyebrow = "Vault",
                    title = "Sealed packages",
                    subtitle = "${visible.size} package${if (visible.size == 1) "" else "s"} · ${formatBytes(totalBytes)} of ciphertext retained"
                )
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (ui.coRdeEnabled) {
                        TextButton(onClick = { viewModel.lockVault() }) {
                            Text("Lock vault", color = LetheAmber)
                        }
                    } else {
                        Spacer(Modifier.width(1.dp))
                    }
                    if (visible.isNotEmpty()) {
                        TextButton(onClick = { confirmClear = true }) {
                            Text("Clear all", color = LetheRose)
                        }
                    }
                }
            }
        }

        if (visible.isEmpty()) {
            item(key = "empty") {
                LetheCard(contentPadding = PaddingValues(24.dp)) {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(LetheBlue.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.Lock, contentDescription = null, tint = LetheBlue, modifier = Modifier.size(26.dp))
                    }
                    Spacer(Modifier.height(16.dp))
                    Text("Your vault is empty", style = MaterialTheme.typography.titleLarge, color = LetheText)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Send a file to another phone, or receive one from the other phone. Only ciphertext, its signed envelope and a wrapped key slot are stored here.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = LetheMuted,
                        lineHeight = 21.sp
                    )
                    Spacer(Modifier.height(18.dp))
                    PillButton(
                        text = "Start a transfer",
                        onClick = onStartTransfer,
                        icon = Icons.Rounded.Visibility,
                        modifier = Modifier.fillMaxWidth(),
                        minHeight = 50.dp
                    )
                }
            }
        } else {
            items(visible, key = { it.meta.id }) { summary ->
                PackageCard(summary = summary, onClick = { onOpenPackage(summary.meta.id) })
            }
            item(key = "vault-foot") {
                Text(
                    "Views are enforced by a per-package wrapped key slot. After the last permitted view, the key slot is deleted and the ciphertext that remains is unreadable.",
                    style = MaterialTheme.typography.bodySmall,
                    color = LetheMuted,
                    lineHeight = 18.sp
                )
            }
        }
    }

    if (confirmClear) {
        LetheDialog(
            title = "Clear the vault?",
            body = "This deletes every package's ciphertext, signed envelope, wrapped key slot and Keystore wrapping key. It can't be undone.",
            confirmLabel = "Clear all",
            onConfirm = {
                confirmClear = false
                viewModel.clearAllPackages()
            },
            onDismiss = { confirmClear = false },
            confirmColor = LetheRose
        )
    }
}

@Composable
private fun VaultLockedGate(viewModel: LetheViewModel) {
    var pin by remember { mutableStateOf("") }
    LazyColumn(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item(key = "gate-head") {
            ScreenHeader(
                eyebrow = "Vault",
                title = "Vault locked",
                subtitle = "Enter your PIN to unlock. PINs are checked against salted verifiers in app-private storage and are never kept in plaintext."
            )
        }
        item(key = "gate-card") {
            LetheCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(LetheAmber.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.Lock, contentDescription = null, tint = LetheAmber, modifier = Modifier.size(22.dp))
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Unlock with your PIN", style = MaterialTheme.typography.titleMedium, color = LetheText)
                        Spacer(Modifier.height(2.dp))
                        Text(
                            "A wrong PIN is rejected. The secondary PIN opens only the reserved package.",
                            style = MaterialTheme.typography.bodySmall,
                            color = LetheMuted,
                            lineHeight = 17.sp
                        )
                    }
                }
                Spacer(Modifier.height(14.dp))
                OutlinedTextField(
                    value = pin,
                    onValueChange = { pin = it.take(64) },
                    label = { Text("Enter PIN to unlock vault") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    colors = letheTextFieldColors()
                )
                Spacer(Modifier.height(12.dp))
                PillButton(
                    text = "Unlock",
                    onClick = {
                        viewModel.unlockVault(pin)
                        pin = ""
                    },
                    icon = Icons.Rounded.Lock,
                    enabled = pin.isNotEmpty(),
                    modifier = Modifier.fillMaxWidth(),
                    minHeight = 50.dp
                )
            }
        }
    }
}

@Composable
fun PackageDetailScreen(
    ui: LetheUiState,
    packageId: String,
    viewModel: LetheViewModel,
    onBack: () -> Unit,
    onViewInApp: (ViewOutcomeV2) -> Unit = {}
) {
    val context = LocalContext.current
    val locked = ui.coRdeEnabled && (ui.vaultLocked || !ui.vaultUnlocked)
    val summary = ui.visiblePackages.firstOrNull { it.meta.id == packageId }
    if (locked || summary == null) {
        LazyColumn(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                ScreenHeader(
                    eyebrow = "Package",
                    title = if (locked) "Vault locked" else "Package not found",
                    subtitle = if (locked) {
                        "Unlock the vault in the Vault tab before opening a package."
                    } else {
                        "It may have been deleted or cleared from the vault."
                    }
                )
                Spacer(Modifier.height(8.dp))
                PillButton(
                    text = "Back to vault",
                    onClick = onBack,
                    style = PillButtonStyle.Glass,
                    modifier = Modifier.fillMaxWidth(),
                    minHeight = 48.dp
                )
            }
        }
        return
    }
    val meta = summary.meta
    val now = System.currentTimeMillis() / 1000L
    val envelope = summary.envelope
    val open = ui.open?.takeIf { it.packageId == packageId }
    var showEnvelope by rememberSaveable(packageId) { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val cipherHead by produceState(initialValue = "", packageId) {
        value = withContext(Dispatchers.IO) { ciphertextHead(context, packageId) }
    }

    val sigValid = envelope?.verifySignature() == true
    val peerOk = envelope != null && runCatching {
        envelope.senderPub.contentEquals(meta.senderDevicePubHex.hexToBytes())
    }.getOrDefault(false)
    val integrityOk = envelope?.checkIntegrityHash(meta.manifestHex) == true
    val sessionOk = envelope != null && runCatching {
        meta.sessionIdHex.hexToBytes().contentEquals(envelope.sessionId)
    }.getOrDefault(false)
    val manifestMacOk = envelope != null && meta.manifestMacHex.equals(envelope.manifestMac, ignoreCase = true)
    val policyDigestOk = envelope != null && runCatching {
        PccpV2.policyDigest(envelope.policy, envelope.policies).toHex() == envelope.policyDigest.toHex()
    }.getOrDefault(false)

    val slot = summary.slot
    val slotState = slot.state
    val live = slotState == SlotState.AVAILABLE && slot.live
    val viewsConsumed = if (slotState == SlotState.AVAILABLE) slot.views else meta.viewsGranted
    val policy = envelope?.policy
    val effectiveExpiry = policy?.expiresAt ?: meta.expiresAt
    val effectiveNotBefore = policy?.notBefore ?: meta.notBefore
    val effectiveRecipient = policy?.recipient ?: meta.recipient
    val effectiveRecipientPub = policy?.recipientPub ?: meta.recipientPub
    val effectiveDestruction = policy?.destruction ?: meta.destruction
    val effectiveNote = policy?.note ?: meta.note
    val effectiveMaxViews = policy?.maxViews ?: meta.maxViews
    val policiesCount = 1 + (envelope?.policies?.size ?: 0)
    val additionalPolicies = envelope?.policies ?: emptyList()
    val timeLockedNow = effectiveNotBefore != null && now < effectiveNotBefore

    LazyColumn(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item(key = "header") {
            ScreenHeader(
                eyebrow = "Package",
                title = meta.displayName,
                subtitle = "${meta.mimeType ?: "application/octet-stream"} · ${formatBytes(meta.originalSize)}"
            )
        }

        item(key = "summary") {
            LetheCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val iconShape = RoundedCornerShape(16.dp)
                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .clip(iconShape)
                            .background(statusColor(summary.status).copy(alpha = 0.14f), iconShape)
                            .border(1.dp, statusColor(summary.status).copy(alpha = 0.22f), iconShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            fileIcon(meta.mimeType),
                            contentDescription = null,
                            tint = statusColor(summary.status),
                            modifier = Modifier.size(25.dp)
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "${meta.senderName} → ${meta.receiverName}",
                            style = MaterialTheme.typography.titleMedium,
                            color = LetheText,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            "Sealed ${formatTimestamp(meta.createdAt)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = LetheMuted
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                ChipRow {
                    StatusChip(summary.status.label, statusColor(summary.status))
                    if (timeLockedNow) StatusChip("Not-before gate", LetheAmber)
                    if (meta.keyDestroyed) StatusChip("Key destroyed", LetheAmber)
                }
                Spacer(Modifier.height(10.dp))
                InfoRow("Last viewed", meta.lastViewedAt?.let { formatTimestamp(it) } ?: "Never")
                InfoRow("Ciphertext", "${formatBytes(meta.ciphertextSize)} in ${meta.chunkCount} frame(s)")
                InfoRow("Manifest digest", shortHex(meta.manifestHex, 16, 8), mono = true, valueColor = LetheBlue)
                InfoRow("Manifest MAC", shortHex(meta.manifestMacHex, 16, 8), mono = true, valueColor = LetheBlue)
                InfoRow("Session id", meta.sessionIdHex, mono = true)
                InfoRow("Handshake peer", shortHex(meta.senderDevicePubHex, 14, 6), mono = true)
                InfoRow("Recipient pub", shortHex(effectiveRecipientPub, 14, 6), mono = true)
            }
        }

        item(key = "policy") {
            LetheCard {
                SectionLabel("Signed access policy")
                Spacer(Modifier.height(10.dp))
                ChipRow {
                    StatusChip(if (sigValid) "Envelope signature ✓" else "Envelope signature ✗", if (sigValid) LetheTeal else LetheRose)
                    StatusChip(if (peerOk) "Peer-bound ✓" else "Peer mismatch ✗", if (peerOk) LetheTeal else LetheRose)
                    StatusChip(if (integrityOk) "Signed digest = manifest ✓" else "Integrity mismatch ✗", if (integrityOk) LetheTeal else LetheRose)
                    StatusChip(if (sessionOk) "Session-bound ✓" else "Session mismatch ✗", if (sessionOk) LetheTeal else LetheRose)
                    StatusChip(if (manifestMacOk) "Manifest MAC ✓" else "Manifest MAC ✗", if (manifestMacOk) LetheTeal else LetheRose)
                    StatusChip(if (policyDigestOk) "Policy digest ✓" else "Policy digest ✗", if (policyDigestOk) LetheTeal else LetheRose)
                }
                Spacer(Modifier.height(10.dp))
                InfoRow("Max views", effectiveMaxViews.toString())
                InfoRow("Recipient", effectiveRecipient)
                InfoRow("Recipient pub", effectiveRecipientPub, mono = true)
                InfoRow(
                    "Not-before gate",
                    formatNotBefore(effectiveNotBefore, now),
                    valueColor = if (timeLockedNow) LetheAmber else LetheTeal
                )
                InfoRow(
                    "Expiry",
                    if (effectiveExpiry == null) "No expiry"
                    else formatExpiry(effectiveExpiry, now) + " · " + expirySummary(effectiveExpiry, now)
                )
                InfoRow("Destruction", effectiveDestruction)
                InfoRow("Note", effectiveNote.ifBlank { "—" })
                InfoRow("Policies", "$policiesCount total (1 primary + ${additionalPolicies.size} additional)")
                if (additionalPolicies.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    Text("Additional recipient policies", style = MaterialTheme.typography.labelMedium, color = LetheMuted)
                    Spacer(Modifier.height(6.dp))
                    additionalPolicies.forEachIndexed { index, p ->
                        val itemShape = RoundedCornerShape(18.dp)
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 3.dp)
                                .clip(itemShape)
                                .background(LetheBlue.copy(alpha = 0.08f), itemShape)
                                .border(1.dp, LetheBlue.copy(alpha = 0.28f), itemShape)
                                .padding(12.dp)
                        ) {
                            Text(
                                "#${index + 2} · recipient ${p.recipient} · ${p.maxViews} view(s)",
                                style = MaterialTheme.typography.bodySmall,
                                color = LetheText
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                "recipient_pub ${shortHex(p.recipientPub, 16, 8)} · not_before ${p.notBefore ?: "null"} · expires ${p.expiresAt ?: "null"}",
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace, fontSize = 11.sp),
                                color = LetheMuted
                            )
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                GradientRule()
                Spacer(Modifier.height(10.dp))
                Text(
                    "Lethe pins the sender key to the one authenticated in the tap, checks the signed policy digest against the policy set (also bound into every frame), and verifies the signed manifest digest and MAC before decrypting. The not-before gate is enforced by the app; the receiver's key slot already holds the key before that time.",
                    style = MaterialTheme.typography.bodySmall,
                    color = LetheMuted,
                    lineHeight = 18.sp
                )
            }
        }

        item(key = "destruction") {
            LetheCard {
                SectionLabel("Key slot & destruction")
                Spacer(Modifier.height(10.dp))
                ChipRow {
                    StatusChip(
                        when {
                            slotState == SlotState.ERROR -> "Slot state unavailable"
                            live -> "Wrapped key slot armed"
                            else -> "Key destroyed"
                        },
                        when {
                            slotState == SlotState.ERROR -> LetheRose
                            live -> LetheTeal
                            else -> LetheAmber
                        },
                        icon = Icons.Rounded.Lock
                    )
                }
                Spacer(Modifier.height(10.dp))
                InfoRow("Views", "$viewsConsumed of $effectiveMaxViews consumed")
                InfoRow(
                    "Slot",
                    when {
                        slotState == SlotState.ERROR -> "Could not inspect slot: ${slot.error ?: "unknown error"}"
                        live -> "${slot.viewsRemaining} remaining · wrapped under a per-package AndroidKeyStore AES-256-GCM key"
                        else -> "Key deletion confirmed; slot file removed; in-memory key wiped"
                    }
                )
                InfoRow("Wrapped slot id", shortHex(packageId, 14, 6), mono = true)
                Spacer(Modifier.height(10.dp))

                if (open != null) {
                    when {
                        open.loading -> Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(vertical = 8.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), color = LetheBlue, strokeWidth = 2.dp)
                            Text(
                                "Enforcing the policy, opening the slot and verifying the manifest MAC and every frame…",
                                style = MaterialTheme.typography.bodySmall,
                                color = LetheMuted
                            )
                        }
                        open.outcome != null -> {
                            val outcome = open.outcome
                            ViewOutcomeCard(
                                outcome = outcome,
                                onViewInApp = { onViewInApp(outcome) }
                            )
                        }
                        open.deniedMessage != null -> OpenDeniedCard(open.deniedMessage)
                        open.error != null -> OpenErrorCard(open.error)
                    }
                    Spacer(Modifier.height(12.dp))
                }

                val buttonLabel = when {
                    live && (slot.viewsRemaining) == 0L -> "Retry key cleanup"
                    live && timeLockedNow -> "Attempt access (gate closed)"
                    live -> {
                        val left = slot.viewsRemaining
                        if (viewsConsumed > 0) "Take next view ($left left)" else "Take the permitted view ($left left)"
                    }
                    slotState == SlotState.ERROR -> "Attempt access (slot unavailable)"
                    summary.status == PackageStatus.EXPIRED -> "Attempt access (expired)"
                    summary.status == PackageStatus.TAMPERED || summary.status == PackageStatus.ERROR -> "Attempt access"
                    open?.deniedMessage != null -> "Attempt access again"
                    else -> "Attempt access (key destroyed)"
                }
                PillButton(
                    text = buttonLabel,
                    onClick = { viewModel.attemptView(packageId) },
                    icon = if (live) Icons.Rounded.Visibility else Icons.Rounded.Lock,
                    enabled = open?.loading != true,
                    loading = open?.loading == true,
                    modifier = Modifier.fillMaxWidth(),
                    minHeight = 52.dp
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    "A view is consumed before decryption; if a later frame fails, the view stays consumed. On the final permitted view the app destroys the slot immediately. Expired or spent slots are cleaned up whenever the vault is listed.",
                    style = MaterialTheme.typography.bodySmall,
                    color = LetheMuted,
                    lineHeight = 18.sp
                )
            }
        }

        if (cipherHead.isNotEmpty()) {
            item(key = "cipher") {
                LetheCard {
                    SectionLabel("Ciphertext")
                    Spacer(Modifier.height(10.dp))
                    MonoBlock(
                        "${VaultStoreV2.PAYLOAD_FILE} · first ${cipherHead.length / 2} bytes\n${cipherHead.chunked(64).joinToString("\n")}",
                        textColor = LetheBlue
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "After the key is destroyed this blob is still on disk. It is AES-256-GCM ciphertext sealed with the per-chunk key ratchet; for multi-view packages the chain root stays in the key slot until the final view. There is no recoverable package key left in the app.",
                        style = MaterialTheme.typography.bodySmall,
                        color = LetheMuted,
                        lineHeight = 18.sp
                    )
                }
            }
        }

        item(key = "envelope") {
            LetheCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SectionLabel("Signed envelope")
                    TextButton(onClick = { showEnvelope = !showEnvelope }) {
                        Text(if (showEnvelope) "Hide JSON" else "Show JSON", color = LetheBlue)
                    }
                }
                if (showEnvelope) {
                    val pretty = envelope?.let {
                        runCatching { org.json.JSONObject(it.toJson()).toString(2) }.getOrElse { _ -> it.toJson() }
                    }
                    MonoBlock(pretty ?: "Envelope is missing or unreadable.", textColor = LetheText)
                } else {
                    Text(
                        "Filename ${meta.encryptedFilename} · signature ${envelope?.signature?.take(24) ?: "missing"}…\nThe full envelope is stored beside the ciphertext and re-verified on every open.",
                        style = MaterialTheme.typography.bodySmall,
                        color = LetheMuted,
                        lineHeight = 18.sp
                    )
                }
            }
        }

        item(key = "delete") {
            PillButton(
                text = "Delete package",
                onClick = { confirmDelete = true },
                icon = Icons.Rounded.DeleteOutline,
                style = PillButtonStyle.Destructive,
                modifier = Modifier.fillMaxWidth(),
                minHeight = 48.dp
            )
        }
    }

    if (confirmDelete) {
        LetheDialog(
            title = "Delete this package?",
            body = "This removes the ciphertext, signed envelope, wrapped key slot and its Keystore wrapping key, plus any decrypted cache copy.",
            confirmLabel = "Delete",
            onConfirm = {
                confirmDelete = false
                viewModel.deletePackage(packageId)
                onBack()
            },
            onDismiss = { confirmDelete = false },
            confirmColor = LetheRose
        )
    }
}

private fun ciphertextHead(context: Context, packageId: String): String {
    val file = File(context.noBackupFilesDir, "packages/$packageId/${VaultStoreV2.PAYLOAD_FILE}")
    if (!file.isFile) return ""
    return try {
        val buffer = ByteArray(96)
        val read = file.inputStream().use { it.read(buffer) }
        if (read <= 0) "" else buffer.copyOf(read).joinToString("") { "%02x".format(it) }
    } catch (_: Exception) {
        ""
    }
}

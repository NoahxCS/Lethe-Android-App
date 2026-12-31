package com.noahx.lethe.ui

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.HourglassEmpty
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.noahx.lethe.data.PackageStatus
import com.noahx.lethe.data.SlotState
import com.noahx.lethe.domain.CeremonyRunner
import com.noahx.lethe.domain.PhaseResult
import com.noahx.lethe.domain.PhaseStatus
import com.noahx.lethe.ui.theme.LetheAmber
import com.noahx.lethe.ui.theme.LetheBlue
import com.noahx.lethe.ui.theme.LetheMuted
import com.noahx.lethe.ui.theme.LetheOutline
import com.noahx.lethe.ui.theme.LetheRose
import com.noahx.lethe.ui.theme.LetheSurfaceHigh
import com.noahx.lethe.ui.theme.LetheTeal
import com.noahx.lethe.ui.theme.LetheText
import java.util.Locale

private val EXPIRY_OPTIONS = listOf(
    "Never" to null,
    "1 hour" to 3_600L,
    "24 hours" to 86_400L,
    "7 days" to 604_800L
)
private val VIEW_OPTIONS = listOf(1, 2, 3, 5)

@Composable
fun CeremonyScreen(
    ui: LetheUiState,
    viewModel: LetheViewModel,
    onOpenVault: () -> Unit
) {
    val ceremony = ui.ceremony
    when {
        ceremony.running -> RunningContent()
        ceremony.steps.isNotEmpty() || ceremony.success == true || ceremony.error != null -> ResultContent(
            ui = ui,
            viewModel = viewModel,
            onOpenVault = onOpenVault
        )
        else -> CeremonySetupContent(ui = ui, viewModel = viewModel)
    }
}

@Composable
private fun CeremonySetupContent(ui: LetheUiState, viewModel: LetheViewModel) {
    val context = LocalContext.current
    var source by remember { mutableStateOf<CeremonySource>(CeremonySource.Sample) }
    var pickedInfo by remember { mutableStateOf<PickedFileInfo?>(null) }
    var maxViews by rememberSaveable { mutableIntStateOf(1) }
    var expiryIndex by rememberSaveable { mutableIntStateOf(0) }
    var note by rememberSaveable { mutableStateOf("One view, then the key is erased.") }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val info = queryFileInfo(context, uri)
            pickedInfo = info
            source = CeremonySource.Picked(uri, info.name, info.mimeType, info.size)
        }
    }
    val peerName = if (ui.identity?.name.equals("bravo", ignoreCase = true)) "bravo-demo" else "bravo"
    val devKnobs = ui.devEnabled && (ui.trustScore != 1.0 || ui.skewSeconds != 0L)

    LazyColumn(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item(key = "intro") {
            Column {
                SectionLabel("One tap. One key. One view.")
                Spacer(Modifier.height(6.dp))
                Text("Stage the proof", style = MaterialTheme.typography.headlineMedium, color = LetheText)
                Spacer(Modifier.height(6.dp))
                Text(
                    "The ceremony runs phases 1–8 now and arms phase 9. Every cryptographic step is real; the NFC field and flight are logical channels inside this app, and the counterpart is a fresh virtual peer.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = LetheMuted
                )
            }
        }

        if (devKnobs) {
            item(key = "dev-banner") {
                LetheCard(
                    containerColor = LetheAmber.copy(alpha = 0.08f),
                    borderColor = LetheAmber.copy(alpha = 0.45f)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            SectionLabel("Developer conditions active")
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "AOTBC score ${String.format(Locale.US, "%.2f", ui.trustScore)} · sender clock skew ${if (ui.skewSeconds >= 0) "+" else ""}${ui.skewSeconds}s. " +
                                    "A score below 0.70 or |skew| above 60 s is expected to stop the ceremony at phase 4.",
                                style = MaterialTheme.typography.bodySmall,
                                color = LetheText
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = { viewModel.resetCeremonyKnobs() },
                        shape = MaterialTheme.shapes.medium,
                        border = BorderStroke(1.dp, LetheAmber.copy(alpha = 0.6f))
                    ) { Text("Reset knobs", color = LetheAmber) }
                }
            }
        }

        item(key = "source") {
            LetheCard {
                SectionLabel("1 · Payload")
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ChoiceChip("Sample brief", source is CeremonySource.Sample) {
                        source = CeremonySource.Sample
                        pickedInfo = null
                    }
                    ChoiceChip("Choose a file", source is CeremonySource.Picked) {
                        picker.launch(arrayOf("*/*"))
                    }
                }
                Spacer(Modifier.height(12.dp))
                when (val selected = source) {
                    CeremonySource.Sample -> {
                        Text("lethe-brief.txt", style = MaterialTheme.typography.titleMedium, color = LetheText)
                        Spacer(Modifier.height(3.dp))
                        Text(
                            "A short clinical-handoff fixture generated by the app. It contains no real data.",
                            style = MaterialTheme.typography.bodySmall,
                            color = LetheMuted
                        )
                    }
                    is CeremonySource.Picked -> {
                        Text(selected.displayName, style = MaterialTheme.typography.titleMedium, color = LetheText)
                        Spacer(Modifier.height(3.dp))
                        Text(
                            "${pickedInfo?.mimeType ?: selected.mimeType ?: "application/octet-stream"} · " +
                                (pickedInfo?.size?.let { formatBytes(it) } ?: "size read at staging"),
                            style = MaterialTheme.typography.bodySmall,
                            color = LetheMuted
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    "The plaintext is read only for sealing and phase-7 verification inside app-private cache. It is not copied into the vault.",
                    style = MaterialTheme.typography.bodySmall,
                    color = LetheMuted,
                    lineHeight = 17.sp
                )
            }
        }

        item(key = "policy") {
            LetheCard {
                SectionLabel("2 · Access contract")
                Spacer(Modifier.height(10.dp))
                Text("View budget", style = MaterialTheme.typography.labelLarge, color = LetheText)
                Spacer(Modifier.height(7.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    VIEW_OPTIONS.forEach { option ->
                        ChoiceChip(if (option == 1) "1 view" else "$option views", maxViews == option) {
                            maxViews = option
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
                Text("Expiry", style = MaterialTheme.typography.labelLarge, color = LetheText)
                Spacer(Modifier.height(7.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    EXPIRY_OPTIONS.forEachIndexed { index, option ->
                        ChoiceChip(option.first, expiryIndex == index) { expiryIndex = index }
                    }
                }
                Spacer(Modifier.height(14.dp))
                OutlinedTextField(
                    value = note,
                    onValueChange = { if (it.length <= 120) note = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Policy note") },
                    supportingText = { Text("${note.length}/120 · signed into the envelope", style = MaterialTheme.typography.bodySmall) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = LetheTeal,
                        unfocusedBorderColor = LetheOutline,
                        focusedLabelColor = LetheTeal,
                        unfocusedLabelColor = LetheMuted,
                        cursorColor = LetheTeal,
                        focusedTextColor = LetheText,
                        unfocusedTextColor = LetheText,
                        focusedSupportingTextColor = LetheMuted,
                        unfocusedSupportingTextColor = LetheMuted
                    )
                )
                Spacer(Modifier.height(10.dp))
                InfoRow("Recipient", "$peerName (virtual peer, policy-pinned)")
                InfoRow("Destruction", "cryptographic_erasure")
                InfoRow("Signer", "${ui.identity?.name ?: "alpha"} · ${ui.identity?.modeLabel ?: "Ed25519"}")
            }
        }

        item(key = "start") {
            Button(
                onClick = {
                    viewModel.startCeremony(
                        source = source,
                        setup = CeremonySetup(
                            maxViews = maxViews,
                            expirySeconds = EXPIRY_OPTIONS[expiryIndex].second,
                            note = note
                        )
                    )
                },
                modifier = Modifier.fillMaxWidth().height(54.dp),
                shape = RoundedCornerShape(16.dp)
            ) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text("Run phases 1–8 and arm the key slot")
            }
            Spacer(Modifier.height(8.dp))
            Text(
                "Phase 9 completes when you take the permitted view. Nothing is decrypted until then.",
                style = MaterialTheme.typography.bodySmall,
                color = LetheMuted,
                lineHeight = 17.sp
            )
        }
    }
}

@Composable
private fun RunningContent() {
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 28.dp, vertical = 54.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        RingMark(size = 150.dp)
        Spacer(Modifier.height(24.dp))
        SectionLabel("LETHE ceremony")
        Spacer(Modifier.height(10.dp))
        Text("Deriving, sealing, signing…", style = MaterialTheme.typography.headlineSmall, color = LetheText)
        Spacer(Modifier.height(8.dp))
        Text(
            "The Keystore is signing, X25519 is agreeing, AES-256-GCM is sealing, and the wrapped key slot is being armed.",
            style = MaterialTheme.typography.bodyMedium,
            color = LetheMuted
        )
        Spacer(Modifier.height(22.dp))
        CircularProgressIndicator(color = LetheTeal, strokeWidth = 3.dp)
    }
}

@Composable
private fun ResultContent(
    ui: LetheUiState,
    viewModel: LetheViewModel,
    onOpenVault: () -> Unit
) {
    val ceremony = ui.ceremony
    val success = ceremony.success == true
    LazyColumn(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "result-head") {
            Column {
                SectionLabel(if (success) "Phases 1–8 complete" else "Ceremony stopped")
                Spacer(Modifier.height(5.dp))
                Text(
                    if (success) "The package is sealed.\nThe key is armed." else "Fail-closed at phase ${ceremony.errorPhase ?: "?"}",
                    style = MaterialTheme.typography.headlineMedium,
                    color = LetheText
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    if (success) {
                        "AES-256-GCM flight verified, signed policy applied, and a wrapped key slot created for ${ceremony.displayName ?: "the package"}. ${if (ceremony.keyFingerprint != null) "Session key fingerprint ${ceremony.keyFingerprint}…" else ""} Phase 9 is waiting for its first permitted view; the final permitted view destroys the key."
                    } else {
                        "Nothing was sealed. ${ceremony.error ?: "The protocol rejected the ceremony."} Rejections are the protocol working as intended; reset the developer knobs or try again."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = LetheMuted
                )
            }
        }

        if (ceremony.success == false && ceremony.error != null) {
            item(key = "failure") {
                OpenErrorCard(
                    message = ceremony.error,
                    modifier = Modifier,
                    title = "Ceremony rejected fail-closed",
                    note = "No package was created. Rejections are the protocol working as intended; reset the developer knobs or adjust the conditions and run again."
                )
            }
        }

        val listSteps = if (success) ceremony.steps.filter { it.phase < 9 } else ceremony.steps
        items(listSteps.size, key = { "phase-${listSteps[it].phase}" }) { index ->
            PhaseCard(listSteps[index])
        }

        if (success && ceremony.packageId != null) {
            item(key = "phase9") {
                PhaseNineCard(
                    packageId = ceremony.packageId,
                    ui = ui,
                    viewModel = viewModel,
                    onOpenVault = onOpenVault
                )
            }
        }

        item(key = "actions") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (success) {
                    OutlinedButton(
                        onClick = onOpenVault,
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, LetheOutline)
                    ) { Text("Open in Vault", color = LetheText) }
                }
                TextButton(
                    onClick = { viewModel.resetCeremony() },
                    modifier = Modifier.fillMaxWidth()
                ) { Text(if (success) "Run another ceremony" else "Back to ceremony setup", color = LetheTeal) }
            }
        }
    }
}

@Composable
private fun PhaseCard(step: PhaseResult) {
    val statusColor = when (step.status) {
        PhaseStatus.COMPLETE -> LetheTeal
        PhaseStatus.FAILED -> LetheRose
        PhaseStatus.PENDING -> LetheAmber
        PhaseStatus.SKIPPED -> LetheMuted.copy(alpha = 0.6f)
    }
    LetheCard(
        containerColor = if (step.status == PhaseStatus.FAILED) LetheRose.copy(alpha = 0.06f) else LetheSurfaceHigh.copy(alpha = if (step.status == PhaseStatus.SKIPPED) 0.25f else 0.42f),
        borderColor = statusColor.copy(alpha = if (step.status == PhaseStatus.COMPLETE) 0.25f else 0.4f),
        contentPadding = PaddingValues(16.dp)
    ) {
        PhaseHeader(step.phase, step.title, step.subtitle, step.status, step.durationMs)
        if (step.lines.isNotEmpty()) {
            Spacer(Modifier.height(11.dp))
            step.lines.forEach { (label, value) ->
                InfoRow(label = label, value = value, labelWidth = 112.dp, valueColor = if (step.status == PhaseStatus.FAILED) LetheText else LetheText.copy(alpha = 0.92f))
            }
        }
    }
}

@Composable
private fun PhaseHeader(
    phase: Int,
    title: String,
    subtitle: String,
    status: PhaseStatus,
    durationMs: Long
) {
    val statusColor = when (status) {
        PhaseStatus.COMPLETE -> LetheTeal
        PhaseStatus.FAILED -> LetheRose
        PhaseStatus.PENDING -> LetheAmber
        PhaseStatus.SKIPPED -> LetheMuted.copy(alpha = 0.6f)
    }
    val icon = when (status) {
        PhaseStatus.COMPLETE -> Icons.Rounded.CheckCircle
        PhaseStatus.FAILED -> Icons.Rounded.Error
        PhaseStatus.PENDING -> Icons.Rounded.HourglassEmpty
        PhaseStatus.SKIPPED -> Icons.Rounded.RemoveCircleOutline
    }
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(statusColor.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center
        ) {
            Text(
                phase.toString().padStart(2, '0'),
                style = MaterialTheme.typography.labelMedium.copy(
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp,
                    letterSpacing = 0.sp
                ),
                color = statusColor
            )
        }
        Spacer(Modifier.width(11.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = if (status == PhaseStatus.SKIPPED) LetheMuted else LetheText)
            Spacer(Modifier.height(2.dp))
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = LetheMuted)
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            if (durationMs > 0 && status == PhaseStatus.COMPLETE) {
                Text(
                    "${durationMs} ms",
                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
                    color = LetheMuted
                )
            }
            Icon(icon, contentDescription = status.label, tint = statusColor, modifier = Modifier.size(19.dp))
        }
    }
}

@Composable
private fun PhaseNineCard(
    packageId: String,
    ui: LetheUiState,
    viewModel: LetheViewModel,
    onOpenVault: () -> Unit
) {
    val context = LocalContext.current
    val summary = ui.packages.firstOrNull { it.meta.id == packageId }
    val open = ui.open?.takeIf { it.packageId == packageId }
    val outcome = open?.outcome
    val keyDestroyed = outcome?.keyDestroyed == true || summary?.status == PackageStatus.DESTROYED
    val remainingViews = summary?.slot?.let { if (it.state == SlotState.AVAILABLE) it.viewsRemaining else 0L } ?: 0L
    val deletionPending = outcome != null && !outcome.deletionConfirmed
    val status = when {
        open?.loading == true -> PhaseStatus.PENDING
        outcome != null && !outcome.deletionConfirmed -> PhaseStatus.FAILED
        outcome != null && outcome.keyDestroyed -> PhaseStatus.COMPLETE
        outcome != null -> PhaseStatus.PENDING
        open?.deniedMessage != null -> PhaseStatus.COMPLETE
        open?.error != null -> PhaseStatus.FAILED
        else -> PhaseStatus.PENDING
    }
    val title = "Cryptographic destruction"
    LetheCard(
        containerColor = if (status == PhaseStatus.COMPLETE) LetheTeal.copy(alpha = 0.05f) else LetheSurfaceHigh.copy(alpha = 0.42f),
        borderColor = if (status == PhaseStatus.FAILED) LetheRose.copy(alpha = 0.45f) else LetheTeal.copy(alpha = 0.3f),
        contentPadding = PaddingValues(16.dp)
    ) {
        PhaseHeader(
            9, title, "final permitted view, then the key dies",
            status, if (outcome != null) 0L else 0L
        )
        Spacer(Modifier.height(12.dp))
        if (summary != null) {
            val views = summary.slot?.views ?: summary.meta.viewsGranted
            InfoRow("Package", summary.meta.displayName, labelWidth = 112.dp)
            InfoRow(
                "Slot",
                when {
                    deletionPending -> "key deletion NOT confirmed — slot left for retry; do not claim erasure yet"
                    keyDestroyed -> "destroyed — wrapping key deletion confirmed, slot file unlinked"
                    summary.slot?.state == SlotState.ERROR -> "slot state unavailable: ${summary.slot.error ?: "unknown error"}"
                    else -> "${summary.slot?.viewsRemaining ?: (summary.meta.maxViews - views)} of ${summary.meta.maxViews} view(s) left · wrapped KeySlot armed"
                },
                labelWidth = 112.dp
            )
            Spacer(Modifier.height(4.dp))
        }

        when {
            open?.loading == true -> Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(vertical = 6.dp)
            ) {
                CircularProgressIndicator(modifier = Modifier.size(20.dp), color = LetheTeal, strokeWidth = 2.dp)
                Text("Enforcing policy, unwrapping the slot and verifying every GCM tag…", style = MaterialTheme.typography.bodySmall, color = LetheMuted)
            }
            outcome != null -> {
                ViewOutcomeCard(
                    outcome = outcome,
                    onOpenExternal = {
                        val path = outcome.openedFile
                        if (path == null || !openDecryptedWith(context, path, summary?.meta?.mimeType)) {
                            Toast.makeText(context, "No app can open this decrypted copy", Toast.LENGTH_LONG).show()
                        }
                    }
                )
                Spacer(Modifier.height(10.dp))
                if (!outcome.deletionConfirmed) {
                    OutlinedButton(
                        onClick = { viewModel.attemptView(packageId) },
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, LetheRose.copy(alpha = 0.6f))
                    ) {
                        Icon(Icons.Rounded.HourglassEmpty, contentDescription = null, tint = LetheRose, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Retry key cleanup", color = LetheRose)
                    }
                    Spacer(Modifier.height(5.dp))
                    Text(
                        "The final view was delivered, but Keystore key deletion was not confirmed. Erasure is not complete; retry cleanup (or use Vault). Do not claim the key was destroyed yet.",
                        style = MaterialTheme.typography.bodySmall,
                        color = LetheRose
                    )
                } else if (!outcome.keyDestroyed) {
                    Button(
                        onClick = { viewModel.attemptView(packageId) },
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Rounded.FileOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Open the next permitted view")
                    }
                } else {
                    OutlinedButton(
                        onClick = { viewModel.attemptView(packageId) },
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, LetheAmber.copy(alpha = 0.55f))
                    ) {
                        Icon(Icons.Rounded.HourglassEmpty, contentDescription = null, tint = LetheAmber, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Simulate a second access", color = LetheAmber)
                    }
                    Spacer(Modifier.height(5.dp))
                    Text(
                        "The key is already gone. This button only demonstrates that the ciphertext can no longer be opened.",
                        style = MaterialTheme.typography.bodySmall,
                        color = LetheMuted
                    )
                }
            }
            open?.deniedMessage != null -> {
                OpenDeniedCard(open.deniedMessage)
                Spacer(Modifier.height(5.dp))
                Text(
                    "The ciphertext remains in the vault and in the package directory. It is AES-256-GCM noise without the deleted wrapping key.",
                    style = MaterialTheme.typography.bodySmall,
                    color = LetheMuted
                )
            }
            open?.error != null -> OpenErrorCard(open.error)
            else -> {
                Text(
                    "Phase 9 is armed. The package has been verified, signed and placed in the vault with a wrapped key slot. Take the next permitted view: the app unwraps the slot once, verifies the manifest and every GCM tag, delivers the plaintext, and on the final permitted view immediately deletes the wrapping key and unlinks the slot.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = LetheMuted
                )
                Spacer(Modifier.height(12.dp))
                Button(
                    onClick = { viewModel.attemptView(packageId) },
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    shape = RoundedCornerShape(15.dp)
                ) {
                    Icon(Icons.Rounded.FileOpen, contentDescription = null, modifier = Modifier.size(19.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        if (remainingViews == 1L) "Take the final permitted view and destroy the key"
                        else if (remainingViews > 1L) "Take a permitted view ($remainingViews left)"
                        else "Take a permitted view"
                    )
                }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = onOpenVault,
                    modifier = Modifier.fillMaxWidth().height(46.dp),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, LetheOutline)
                ) { Text("Leave phase 9 pending for now", color = LetheText) }
            }
        }
    }
}

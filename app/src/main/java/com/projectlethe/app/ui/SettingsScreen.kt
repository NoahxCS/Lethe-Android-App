package com.projectlethe.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.RadioButtonChecked
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.projectlethe.app.data.PackageSummaryV2
import com.projectlethe.app.data.PocIssuer
import com.projectlethe.app.data.ThemeMode
import com.projectlethe.app.ui.theme.LetheAmber
import com.projectlethe.app.ui.theme.LetheBlue
import com.projectlethe.app.ui.theme.LetheChipBorderTop
import com.projectlethe.app.ui.theme.LetheChipBottom
import com.projectlethe.app.ui.theme.LetheMuted
import com.projectlethe.app.ui.theme.LetheRose
import com.projectlethe.app.ui.theme.LetheSurfaceHigh
import com.projectlethe.app.ui.theme.LetheTeal
import com.projectlethe.app.ui.theme.LetheText

/**
 * Safety disclosure shown in ordinary Settings (not Developer mode). It is
 * product copy that states the limits of the build, not a development note.
 */
private val SECURITY_LIMITS = listOf(
    "Research build — not formally verified. Deterministic tests and byte vectors are engineering evidence, not proofs.",
    "Tap telemetry (AOTBC) is device-reported; it is a heuristic, not a relay or distance proof.",
    "TERA detects stale or replayed ring copies at the next check; it does not prevent a simultaneous clone.",
    "The v3 per-chunk key ratchet keeps a chain root in the key slot for multi-view packages; compromise before the final view exposes all chunks.",
    "The not-before time lock is an app-enforced view gate; the receiver's key slot already holds the key before that time.",
    "The vault lock is a procedural duress lock; the primary PIN still opens the real vault.",
    "Physical NFC, Wi-Fi Direct, TEE/StrongBox and biometrics have not been validated on hardware in this build. Debug builds embed a public test issuer key; release APKs are debug-signed.",
    "Erasure is cryptographic key destruction in a cooperating runtime, not NAND sanitisation. Plaintext on screen can still be photographed."
)

@Composable
fun SettingsScreen(ui: LetheUiState, viewModel: LetheViewModel) {
    val context = LocalContext.current
    var name by rememberSaveable(ui.identity?.name) { mutableStateOf(ui.identity?.name ?: "") }

    // CoRDe setup form. PIN material is kept only in composition state
    // (remember, not rememberSaveable) so it never enters saved instance state.
    var realPin by remember { mutableStateOf("") }
    var realPinConfirm by remember { mutableStateOf("") }
    var duressPin by remember { mutableStateOf("") }
    var duressPinConfirm by remember { mutableStateOf("") }
    val visiblePackages = ui.visiblePackages
    val visibleIds = visiblePackages.joinToString(",") { it.meta.id }
    var selectedDecoy by remember(ui.coRdeEnabled, visibleIds) {
        mutableStateOf(
            if (!ui.coRdeEnabled) {
                ui.coRdeDecoyId
                    ?: visiblePackages.firstOrNull { it.meta.isDecoy }?.meta?.id
                    ?: visiblePackages.firstOrNull()?.meta?.id
                    ?: ""
            } else {
                ""
            }
        )
    }
    var confirmDisable by rememberSaveable { mutableStateOf(false) }
    var disablePin by remember { mutableStateOf("") }
    // Signed revocation list JSON paste box (kept only in composition memory).
    var revocationImport by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item(key = "head") {
            ScreenHeader(
                eyebrow = "Lethe",
                title = "Settings",
                subtitle = "Device, vault lock, data, security and developer options."
            )
        }

        item(key = "name") {
            LetheCard {
                SectionLabel("Device name")
                Spacer(Modifier.height(6.dp))
                Text(
                    "The name other phones see when you send or receive. It's a label, not an identity — your device key is.",
                    style = MaterialTheme.typography.bodySmall,
                    color = LetheMuted,
                    lineHeight = 18.sp
                )
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = name,
                    onValueChange = { if (it.length <= 40) name = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Device name") },
                    singleLine = true,
                    shape = RoundedCornerShape(18.dp),
                    colors = letheTextFieldColors()
                )
                Spacer(Modifier.height(12.dp))
                PillButton(
                    text = "Save name",
                    onClick = { viewModel.updateDeviceName(name) },
                    enabled = name.trim().isNotEmpty() && name.trim() != ui.identity?.name,
                    modifier = Modifier.fillMaxWidth(),
                    minHeight = 48.dp
                )
            }
        }

        item(key = "theme") {
            LetheCard {
                SectionLabel("Appearance")
                Spacer(Modifier.height(8.dp))
                Text(
                    "Theme",
                    style = MaterialTheme.typography.titleMedium,
                    color = LetheText
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "Light, Pure Black or Midnight. The background is a solid colour; only the glass surfaces use a soft sheen.",
                    style = MaterialTheme.typography.bodySmall,
                    color = LetheMuted,
                    lineHeight = 18.sp
                )
                Spacer(Modifier.height(12.dp))
                ChipRow {
                    ThemeMode.values().forEach { mode ->
                        ChoiceChip(mode.label, ui.themeMode == mode) {
                            viewModel.setTheme(mode)
                        }
                    }
                }
            }
        }

        item(key = "corde") {
            LetheCard {
                if (ui.coRdeEnabled) {
                    SectionLabel("Vault lock")
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Vault lock is on. The vault needs a PIN to unlock; PINs are kept only as salted verifiers, never in plaintext.",
                        style = MaterialTheme.typography.bodySmall,
                        color = LetheMuted,
                        lineHeight = 18.sp
                    )
                    Spacer(Modifier.height(12.dp))
                    StatusChip(
                        if (ui.vaultUnlocked) "Vault unlocked" else "Vault locked",
                        if (ui.vaultUnlocked) LetheTeal else LetheAmber
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        PillButton(
                            text = "Lock vault",
                            onClick = { viewModel.lockVault() },
                            style = PillButtonStyle.Glass,
                            modifier = Modifier.weight(1f),
                            minHeight = 48.dp,
                            horizontalPadding = 12.dp
                        )
                        PillButton(
                            text = "Disable lock",
                            onClick = { confirmDisable = true },
                            style = PillButtonStyle.Destructive,
                            modifier = Modifier.weight(1f),
                            minHeight = 48.dp,
                            horizontalPadding = 12.dp
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "Unlock with a PIN in the Vault tab. Disabling the lock needs the current PIN; packages and keys stay untouched.",
                        style = MaterialTheme.typography.bodySmall,
                        color = LetheMuted,
                        lineHeight = 17.sp
                    )
                } else {
                    SectionLabel("Vault lock")
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Two PINs, one reserved package",
                        style = MaterialTheme.typography.titleMedium,
                        color = LetheText
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "An optional duress lock. The primary PIN opens your vault. The secondary PIN clears every other package key and cache, then opens only the reserved package.",
                        style = MaterialTheme.typography.bodySmall,
                        color = LetheMuted,
                        lineHeight = 18.sp
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "The lock can't hide that a real vault exists if your primary PIN is coerced.",
                        style = MaterialTheme.typography.bodySmall,
                        color = LetheMuted,
                        lineHeight = 18.sp
                    )
                    Spacer(Modifier.height(12.dp))
                    StatusChip("Vault lock off", LetheMuted)
                    Spacer(Modifier.height(16.dp))
                    Text(
                        "Reserved package",
                        style = MaterialTheme.typography.labelMedium,
                        color = LetheMuted
                    )
                    Spacer(Modifier.height(8.dp))
                    if (visiblePackages.isEmpty()) {
                        Text(
                            "No packages yet. Receive a package into the vault first, then reserve it here.",
                            style = MaterialTheme.typography.bodySmall,
                            color = LetheMuted,
                            lineHeight = 17.sp
                        )
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            visiblePackages.forEach { summary ->
                                ReservedPackageRow(
                                    summary = summary,
                                    selected = selectedDecoy == summary.meta.id,
                                    onClick = { selectedDecoy = summary.meta.id }
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    OutlinedTextField(
                        value = realPin,
                        onValueChange = { realPin = it.take(64) },
                        label = { Text("Primary PIN (min 6 characters)") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        colors = letheTextFieldColors()
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = realPinConfirm,
                        onValueChange = { realPinConfirm = it.take(64) },
                        label = { Text("Confirm primary PIN") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        colors = letheTextFieldColors()
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = duressPin,
                        onValueChange = { duressPin = it.take(64) },
                        label = { Text("Secondary PIN (must differ)") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        colors = letheTextFieldColors()
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = duressPinConfirm,
                        onValueChange = { duressPinConfirm = it.take(64) },
                        label = { Text("Confirm secondary PIN") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        colors = letheTextFieldColors()
                    )
                    val pinsMatch = realPin.isNotEmpty() && realPin == realPinConfirm &&
                        duressPin.isNotEmpty() && duressPin == duressPinConfirm
                    if (realPinConfirm.isNotEmpty() && duressPinConfirm.isNotEmpty() && !pinsMatch) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "PINs do not match their confirmation fields.",
                            style = MaterialTheme.typography.bodySmall,
                            color = LetheRose
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    PillButton(
                        text = "Enable vault lock",
                        onClick = {
                            viewModel.enableCoRDe(realPin, duressPin, selectedDecoy)
                            realPin = ""
                            realPinConfirm = ""
                            duressPin = ""
                            duressPinConfirm = ""
                        },
                        enabled = pinsMatch && selectedDecoy.isNotBlank(),
                        modifier = Modifier.fillMaxWidth(),
                        minHeight = 50.dp
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "PINs are at least 6 characters and can't be all the same character. The reserved package must be sealed with a view remaining; the check doesn't consume a view. Enabling locks the vault — unlock with a PIN in the Vault tab.",
                        style = MaterialTheme.typography.bodySmall,
                        color = LetheMuted,
                        lineHeight = 17.sp
                    )
                }
            }
        }

        item(key = "dev") {
            LetheCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        SectionLabel("Developer mode")
                        Spacer(Modifier.height(5.dp))
                        Text(
                            "Test bench & inspector",
                            style = MaterialTheme.typography.titleMedium,
                            color = LetheText
                        )
                    }
                    Switch(
                        checked = ui.devEnabled,
                        onCheckedChange = { viewModel.setDeveloperMode(it) },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = LetheBlue,
                            checkedBorderColor = Color.Transparent,
                            uncheckedThumbColor = LetheText,
                            uncheckedTrackColor = LetheChipBottom,
                            uncheckedBorderColor = LetheChipBorderTop
                        )
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    "Adds the Developer tab with the self-test suites, file-flight benchmark, audit log and protocol controls.",
                    style = MaterialTheme.typography.bodySmall,
                    color = LetheMuted,
                    lineHeight = 18.sp
                )
                if (ui.devEnabled) {
                    Spacer(Modifier.height(10.dp))
                    StatusChip("Developer tab available in the bottom bar", LetheTeal)
                }
            }
        }

        item(key = "data") {
            LetheCard {
                SectionLabel("Data & cache")
                Spacer(Modifier.height(8.dp))
                Text(
                    "Sealed packages stay in app-private storage. Files open only in Lethe's in-app viewer; the decrypted cache copy is deleted when the viewer closes, when you lock the vault or clear the cache. Screenshots and screen recording are blocked. Once plaintext is on screen, someone can still photograph it.",
                    style = MaterialTheme.typography.bodySmall,
                    color = LetheMuted,
                    lineHeight = 18.sp
                )
                Spacer(Modifier.height(12.dp))
                PillButton(
                    text = "Clear decrypted cache",
                    onClick = { viewModel.clearOpenedCache() },
                    style = PillButtonStyle.Glass,
                    modifier = Modifier.fillMaxWidth(),
                    minHeight = 48.dp
                )
                Spacer(Modifier.height(8.dp))
                PillButton(
                    text = "Clear audit log",
                    onClick = { viewModel.clearLogs() },
                    style = PillButtonStyle.Glass,
                    modifier = Modifier.fillMaxWidth(),
                    minHeight = 48.dp
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    "The audit log holds protocol events and metadata only — never keys, plaintext, PINs or decrypted bytes.",
                    style = MaterialTheme.typography.bodySmall,
                    color = LetheMuted,
                    lineHeight = 17.sp
                )
            }
        }

        item(key = "revocation") {
            LetheCard {
                SectionLabel("Revocation list")
                Spacer(Modifier.height(10.dp))
                ChipRow {
                    when {
                        ui.revocationError != null -> StatusChip("Revocation state error", LetheRose)
                        !ui.revocationLoaded -> StatusChip("No list imported", LetheMuted)
                        else -> StatusChip("Epoch ${ui.revocationEpoch}", LetheTeal)
                    }
                    if (ui.ownRingRevoked) StatusChip("This phone's ring revoked", LetheRose)
                }
                Spacer(Modifier.height(10.dp))
                if (ui.revocationLoaded) {
                    InfoRow("Epoch", ui.revocationEpoch?.toString() ?: "—", mono = true)
                    InfoRow("Revoked entries", ui.revocationEntries.toString(), mono = true)
                    InfoRow("List hash", shortHex(ui.revocationHash ?: "", 16, 8), mono = true, valueColor = LetheBlue)
                    InfoRow("Issuer signature", "verified under pinned issuer", valueColor = LetheTeal)
                    InfoRow(
                        "This phone's ring",
                        if (ui.ownRingRevoked) "revoked — rejected" else "not revoked",
                        valueColor = if (ui.ownRingRevoked) LetheRose else LetheTeal
                    )
                } else if (ui.revocationError != null) {
                    Text(
                        "Stored revocation state is unreadable; revocation checks fail closed. ${ui.revocationError}",
                        style = MaterialTheme.typography.bodySmall,
                        color = LetheRose
                    )
                } else {
                    Text(
                        "No signed revocation list imported yet. Import one to reject revoked rings at ring import, peer pin and session start.",
                        style = MaterialTheme.typography.bodySmall,
                        color = LetheMuted,
                        lineHeight = 18.sp
                    )
                }
                Spacer(Modifier.height(8.dp))
                InfoRow("Pinned issuer", shortHex(PocIssuer.PUBLIC_KEY_HEX, 16, 8), mono = true)
                Spacer(Modifier.height(8.dp))
                GradientRule()
                Spacer(Modifier.height(10.dp))
                Text(
                    "Paste the signed JSON from the provisioning authority. Lists signed by another key, tampered lists and older epochs are rejected. A revoked ring is only rejected by phones that hold the current list.",
                    style = MaterialTheme.typography.bodySmall,
                    color = LetheMuted,
                    lineHeight = 18.sp
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = revocationImport,
                    onValueChange = { revocationImport = it },
                    label = { Text("Signed revocation list JSON") },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 2,
                    maxLines = 6,
                    shape = RoundedCornerShape(18.dp),
                    colors = letheTextFieldColors()
                )
                Spacer(Modifier.height(10.dp))
                PillButton(
                    text = "Import signed revocation list",
                    onClick = {
                        viewModel.importRevocationList(revocationImport)
                        revocationImport = ""
                    },
                    enabled = revocationImport.isNotBlank(),
                    style = PillButtonStyle.Glass,
                    modifier = Modifier.fillMaxWidth(),
                    minHeight = 48.dp
                )
            }
        }

        item(key = "limits") {
            LetheCard {
                SectionLabel("Security & limits")
                Spacer(Modifier.height(6.dp))
                Text(
                    "What this build does — and doesn't — promise",
                    style = MaterialTheme.typography.titleMedium,
                    color = LetheText
                )
                Spacer(Modifier.height(10.dp))
                SECURITY_LIMITS.forEach { limit ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Box(
                            modifier = Modifier
                                .padding(top = 7.dp)
                                .size(5.dp)
                                .clip(CircleShape)
                                .background(LetheBlue.copy(alpha = 0.85f))
                        )
                        Spacer(Modifier.width(11.dp))
                        Text(
                            text = limit,
                            style = MaterialTheme.typography.bodySmall,
                            color = LetheMuted,
                            lineHeight = 18.sp,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        item(key = "links") {
            LetheCard {
                SectionLabel("About & links")
                Spacer(Modifier.height(8.dp))
                LinkRow("Project_LETHE", "github.com/The-Peacemaker/Project_LETHE") {
                    openUrl(context, "https://github.com/The-Peacemaker/Project_LETHE")
                }
                LinkRow("Design notes", "blogs.benedictchacko.tech") {
                    openUrl(context, "https://blogs.benedictchacko.tech/blog/lethe-cryptographic-erasure")
                }
                LinkRow("Android app", "github.com/The-Peacemaker/Project_LETHE/tree/main/android") {
                    openUrl(context, "https://github.com/The-Peacemaker/Project_LETHE/tree/main/android")
                }
                Spacer(Modifier.height(6.dp))
                GradientRule()
                Spacer(Modifier.height(10.dp))
                Text(
                    "No accounts, no cloud, no analytics. The network permission is used only for the direct phone-to-phone link.",
                    style = MaterialTheme.typography.bodySmall,
                    color = LetheMuted,
                    lineHeight = 17.sp
                )
            }
        }
    }

    if (confirmDisable) {
        AlertDialog(
            onDismissRequest = { confirmDisable = false; disablePin = "" },
            shape = RoundedCornerShape(28.dp),
            containerColor = LetheSurfaceHigh,
            titleContentColor = LetheText,
            textContentColor = LetheMuted,
            title = { Text("Disable vault lock?", style = MaterialTheme.typography.titleLarge, color = LetheText) },
            text = {
                Column {
                    Text(
                        "Enter the current PIN to remove the vault lock. Existing packages and keys are not changed.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = LetheMuted,
                        lineHeight = 21.sp
                    )
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = disablePin,
                        onValueChange = { disablePin = it.take(64) },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Current PIN") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        shape = RoundedCornerShape(18.dp),
                        colors = letheTextFieldColors()
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val supplied = disablePin
                    disablePin = ""
                    confirmDisable = false
                    viewModel.disableCoRDe(supplied)
                    realPin = ""
                    realPinConfirm = ""
                    duressPin = ""
                    duressPinConfirm = ""
                }) { Text("Disable", color = LetheRose, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDisable = false }) { Text("Cancel", color = LetheText) }
            }
        )
    }
}

@Composable
private fun ReservedPackageRow(
    summary: PackageSummaryV2,
    selected: Boolean,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(18.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(
                if (selected) LetheBlue.copy(alpha = 0.14f) else LetheChipBottom,
                shape
            )
            .border(
                width = 1.dp,
                color = if (selected) LetheBlue.copy(alpha = 0.55f) else LetheChipBorderTop,
                shape = shape
            )
            .clickable(role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = if (selected) Icons.Rounded.RadioButtonChecked else Icons.Rounded.RadioButtonUnchecked,
            contentDescription = null,
            tint = if (selected) LetheBlue else LetheMuted,
            modifier = Modifier.size(20.dp)
        )
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                summary.meta.displayName,
                style = MaterialTheme.typography.titleSmall,
                color = LetheText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(1.dp))
            Text(
                "${summary.meta.id.take(10)}… · ${summary.meta.maxViews} view(s)",
                style = MaterialTheme.typography.bodySmall,
                color = LetheMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun LinkRow(title: String, subtitle: String, onClick: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = LetheText)
            Spacer(Modifier.height(2.dp))
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = LetheMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.width(10.dp))
        Icon(
            Icons.AutoMirrored.Rounded.OpenInNew,
            contentDescription = null,
            tint = LetheMuted,
            modifier = Modifier.size(18.dp)
        )
    }
}

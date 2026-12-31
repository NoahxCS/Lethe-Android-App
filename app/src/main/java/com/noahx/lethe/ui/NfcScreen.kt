package com.noahx.lethe.ui

import android.content.Context
import android.content.Intent
import android.nfc.NfcAdapter
import android.nfc.NfcManager
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Nfc
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.noahx.lethe.core.Ring
import com.noahx.lethe.core.toHex
import com.noahx.lethe.data.NfcRing
import com.noahx.lethe.data.PocIssuer
import com.noahx.lethe.ui.theme.LetheAmber
import com.noahx.lethe.ui.theme.LetheBlue
import com.noahx.lethe.ui.theme.LetheMuted
import com.noahx.lethe.ui.theme.LetheOutline
import com.noahx.lethe.ui.theme.LetheRose
import com.noahx.lethe.ui.theme.LetheTeal
import com.noahx.lethe.ui.theme.LetheText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean

enum class NfcMode { READ, WRITE }

data class NfcState(val adapter: NfcAdapter?, val enabled: Boolean)

/** Adapter existence + enabled state, refreshed whenever the screen resumes. */
@Composable
fun rememberNfcState(): NfcState {
    val context = LocalContext.current
    val adapter = remember(context) {
        (context.getSystemService(Context.NFC_SERVICE) as? NfcManager)?.defaultAdapter
    }
    var enabled by remember { mutableStateOf(false) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, adapter) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                enabled = try {
                    adapter?.isEnabled == true
                } catch (_: Exception) {
                    false
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        enabled = try {
            adapter?.isEnabled == true
        } catch (_: Exception) {
            false
        }
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    return NfcState(adapter, enabled)
}

fun openNfcSettings(context: Context) {
    try {
        context.startActivity(Intent(Settings.ACTION_NFC_SETTINGS))
    } catch (_: Exception) {
        try {
            context.startActivity(Intent(Settings.ACTION_WIRELESS_SETTINGS))
        } catch (_: Exception) {
        }
    }
}

/**
 * Real NDEF read/write UI for the static 128-byte ring image.
 *
 * Uses reader mode without FLAG_READER_SKIP_NDEF_CHECK so the platform reads
 * the NDEF message before handing us the Tag. All tag I/O happens off the main
 * thread. There is no NFC hardware on the Android emulator; this path requires
 * a physical NTAG215 tag and an NFC-capable phone.
 */
@Composable
fun NfcRingScreen(
    mode: NfcMode,
    currentRing: Ring,
    onBack: () -> Unit,
    onLog: (String, String) -> Unit,
    onRingRead: ((Ring) -> Unit)? = null
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val nfcState = rememberNfcState()
    val adapter = nfcState.adapter
    val nfcOn = nfcState.enabled
    val scope = rememberCoroutineScope()
    val busy = remember { AtomicBoolean(false) }
    var instruction by remember(mode) {
        mutableStateOf(if (mode == NfcMode.WRITE) "Hold an NTAG215 ring to the back of the phone to write this device's ring." else "Hold a LETHE ring to the back of the phone to read and verify it.")
    }
    var busyNow by remember { mutableStateOf(false) }
    var success by remember { mutableStateOf<Boolean?>(null) }
    var detail by remember { mutableStateOf("") }
    var scannedRing by remember { mutableStateOf<Ring?>(null) }
    var scannedIsThisDevice by remember { mutableStateOf<Boolean?>(null) }

    BackHandler(onBack = onBack)

    DisposableEffect(activity, adapter, mode, nfcOn) {
        if (activity == null || adapter == null || !nfcOn) {
            onDispose { }
        } else {
            val callback = NfcAdapter.ReaderCallback { tag ->
                if (!busy.compareAndSet(false, true)) return@ReaderCallback
                scope.launch {
                    busyNow = true
                    success = null
                    scannedRing = null
                    scannedIsThisDevice = null
                    try {
                        val result = withContext(Dispatchers.IO) {
                            when (mode) {
                                NfcMode.READ -> NfcRing.read(tag, PocIssuer.publicKey)
                                NfcMode.WRITE -> {
                                    NfcRing.write(tag, currentRing, PocIssuer.publicKey)
                                    currentRing
                                }
                            }
                        }
                        if (mode == NfcMode.READ) {
                            scannedRing = result
                            scannedIsThisDevice = result.devicePub.contentEquals(currentRing.devicePub)
                            if (!result.devicePub.contentEquals(currentRing.devicePub)) {
                                onRingRead?.invoke(result)
                            }
                            success = true
                            detail = "Ring verified: issuer seal valid, 128-byte payload, owner ${result.ownerId.toHex().take(16)}…"
                            instruction = "Ring read. You can hold another ring, or close this screen."
                            onLog("INFO", "NFC ring read: issuer seal verified, owner ${result.ownerId.toHex().take(16)}… (${if (scannedIsThisDevice == true) "this device" else "another device"})")
                        } else {
                            success = true
                            detail = "Wrote ${result.pack().size} B as one NDEF MIME record (${Ring.NDEF_MIME_TYPE}) and verified it by read-back: owner ${result.ownerId.toHex().take(16)}…, issuer seal valid."
                            instruction = "Ring written and read-back verified. Close this screen."
                            onLog("INFO", "NFC ring written and read-back verified: 128-byte NDEF MIME record ${Ring.NDEF_MIME_TYPE}")
                        }
                    } catch (e: Exception) {
                        success = false
                        detail = e.message ?: "NFC operation failed"
                        instruction = "That tap did not complete. Hold the ring steady and try again."
                        onLog("WARN", "NFC ${if (mode == NfcMode.WRITE) "write" else "read"} failed: ${e.message}")
                    } finally {
                        try {
                            adapter.ignore(tag, 800, null, Handler(Looper.getMainLooper()))
                        } catch (_: Exception) {
                        }
                        busyNow = false
                        busy.set(false)
                    }
                }
            }
            try {
                adapter.enableReaderMode(
                    activity,
                    callback,
                    NfcAdapter.FLAG_READER_NFC_A,
                    null
                )
            } catch (e: Exception) {
                onLog("ERROR", "NFC reader mode could not be enabled: ${e.message}")
            }
            onDispose {
                try {
                    adapter.disableReaderMode(activity)
                } catch (_: Exception) {
                }
            }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item(key = "head") {
            Column {
                SectionLabel("Phase 2 · NTAG215 ring")
                Spacer(Modifier.height(5.dp))
                Text(if (mode == NfcMode.WRITE) "Write the ring" else "Read a ring", style = MaterialTheme.typography.headlineMedium, color = LetheText)
                Spacer(Modifier.height(6.dp))
                Text(
                    "The ring holds 128 bytes of public, issuer-attested identity as one NDEF MIME record. It never stores a file or a symmetric key.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = LetheMuted
                )
            }
        }

        if (adapter == null || activity == null) {
            item(key = "no-nfc") {
                LetheCard(containerColor = LetheAmber.copy(alpha = 0.07f), borderColor = LetheAmber.copy(alpha = 0.4f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(Icons.Rounded.Nfc, contentDescription = null, tint = LetheAmber, modifier = Modifier.size(22.dp))
                        Text("No NFC reader is available on this device. This is expected on the emulator; ring provisioning over NFC needs a physical NFC-capable phone and an NTAG215 tag.", style = MaterialTheme.typography.bodyMedium, color = LetheText)
                    }
                }
            }
        } else if (!nfcOn) {
            item(key = "nfc-off") {
                LetheCard(containerColor = LetheAmber.copy(alpha = 0.07f), borderColor = LetheAmber.copy(alpha = 0.4f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(Icons.Rounded.Nfc, contentDescription = null, tint = LetheAmber, modifier = Modifier.size(22.dp))
                        Text("NFC is turned off. Enable it in system settings, then come back; reader mode starts again when this screen resumes.", style = MaterialTheme.typography.bodyMedium, color = LetheText)
                    }
                    Spacer(Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = { openNfcSettings(context) },
                        shape = RoundedCornerShape(13.dp),
                        border = BorderStroke(1.dp, LetheAmber.copy(alpha = 0.55f))
                    ) { Text("Open NFC settings", color = LetheAmber) }
                }
            }
        } else {
            item(key = "nfc-status") {
                LetheCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(58.dp)
                                .clip(CircleShape)
                                .background(LetheTeal.copy(alpha = 0.12f)),
                            contentAlignment = Alignment.Center
                        ) {
                            if (busyNow) CircularProgressIndicator(color = LetheTeal, strokeWidth = 2.dp, modifier = Modifier.size(24.dp))
                            else Icon(Icons.Rounded.Nfc, contentDescription = null, tint = LetheTeal, modifier = Modifier.size(28.dp))
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(instruction, style = MaterialTheme.typography.bodyMedium, color = LetheText)
                            Spacer(Modifier.height(4.dp))
                            Text("Reader mode stays active while this screen is open.", style = MaterialTheme.typography.bodySmall, color = LetheMuted)
                        }
                    }
                    if (success != null) {
                        Spacer(Modifier.height(12.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background((if (success == true) LetheTeal else LetheRose).copy(alpha = 0.1f))
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Icon(
                                if (success == true) Icons.Rounded.VerifiedUser else Icons.Rounded.Nfc,
                                contentDescription = null,
                                tint = if (success == true) LetheTeal else LetheRose,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(detail, style = MaterialTheme.typography.bodySmall, color = LetheText)
                        }
                    }
                    if (scannedRing != null) {
                        val r = scannedRing!!
                        Spacer(Modifier.height(10.dp))
                        InfoRow("Owner ID", r.ownerId.toHex(), mono = true, labelWidth = 92.dp)
                        InfoRow("Device key", r.devicePub.toHex().take(24) + "…", mono = true, labelWidth = 92.dp)
                        InfoRow("Issuer seal", "Ed25519 signature valid under POC issuer", labelWidth = 92.dp, valueColor = LetheTeal)
                        InfoRow(
                            "Identity",
                            if (scannedIsThisDevice == true) "This is this device's ring" else "A different device's ring (verified, not adopted)",
                            labelWidth = 92.dp,
                            valueColor = if (scannedIsThisDevice == true) LetheTeal else LetheBlue
                        )
                    }
                }
            }
        }

        item(key = "payload") {
            LetheCard {
                SectionLabel(if (mode == NfcMode.WRITE) "Payload to write" else "Expected payload")
                Spacer(Modifier.height(8.dp))
                MonoBlock(currentRing.pack().toHex().chunked(64).joinToString("\n"), textColor = LetheBlue)
                Spacer(Modifier.height(8.dp))
                Text(
                    "NDEF: one MIME record · type ${Ring.NDEF_MIME_TYPE} · payload 128 bytes. No JSON, base64 or URI wrapper on the tag.",
                    style = MaterialTheme.typography.bodySmall,
                    color = LetheMuted
                )
            }
        }

        item(key = "close") {
            OutlinedButton(
                onClick = onBack,
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, LetheOutline)
            ) { Text("Close", color = LetheText) }
        }
    }
}

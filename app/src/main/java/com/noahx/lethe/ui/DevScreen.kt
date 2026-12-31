package com.noahx.lethe.ui

import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.noahx.lethe.selftest.CheckResult
import com.noahx.lethe.selftest.SuiteResult
import com.noahx.lethe.ui.theme.LetheAmber
import com.noahx.lethe.ui.theme.LetheBlue
import com.noahx.lethe.ui.theme.LetheMuted
import com.noahx.lethe.ui.theme.LetheOutline
import com.noahx.lethe.ui.theme.LetheRose
import com.noahx.lethe.ui.theme.LetheTeal
import com.noahx.lethe.ui.theme.LetheText
import java.util.Locale
import kotlin.math.abs

@Composable
fun DevScreen(ui: LetheUiState, viewModel: LetheViewModel) {
    val context = LocalContext.current
    var trustDraft by remember(ui.trustScore) { mutableStateOf(ui.trustScore.toFloat()) }
    val trustText = String.format(Locale.US, "%.2f", trustDraft)
    val skewText = if (ui.skewSeconds >= 0) "+${ui.skewSeconds}" else "${ui.skewSeconds}"

    LazyColumn(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item(key = "head") {
            Column {
                SectionLabel("Developer mode")
                Spacer(Modifier.height(5.dp))
                Text("Test bench", style = MaterialTheme.typography.headlineMedium, color = LetheText)
                Spacer(Modifier.height(6.dp))
                Text(
                    "Everything here runs on the phone, against the same core the ceremony uses. These are deterministic logic checks and local file measurements — not a formal verification, radio test or side-channel evaluation.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = LetheMuted
                )
            }
        }

        item(key = "invariants") {
            SuiteCard(
                title = "15 protocol invariants",
                subtitle = "lethe_self_test.py port · phases 1–9",
                result = ui.selfTest,
                running = ui.runningSuite == "selftest",
                anyRunning = ui.runningSuite != null,
                onRun = viewModel::runSelfTest
            )
        }
        item(key = "attacks") {
            SuiteCard(
                title = "15 attack scenarios",
                subtitle = "lethe_attacks.py port · stated threat model",
                result = ui.attackSuite,
                running = ui.runningSuite == "attacks",
                anyRunning = ui.runningSuite != null,
                onRun = viewModel::runAttackBattery
            )
        }
        item(key = "vectors") {
            SuiteCard(
                title = "Python reference vectors",
                subtitle = "Ed25519 · ring · Tap1/Tap2 · X25519 · HKDF · GCM frames · PCCP · KeySlot · JSON",
                result = ui.vectorSuite,
                running = ui.runningSuite == "vectors",
                anyRunning = ui.runningSuite != null,
                onRun = viewModel::runVectorChecks
            )
        }

        item(key = "knobs") {
            LetheCard {
                SectionLabel("Ceremony conditions · next run only")
                Spacer(Modifier.height(8.dp))
                Text(
                    "AOTBC admission score (caller-supplied)",
                    style = MaterialTheme.typography.labelLarge,
                    color = LetheText
                )
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Slider(
                        value = trustDraft,
                        onValueChange = { trustDraft = it },
                        onValueChangeFinished = { viewModel.setTrustScore(trustDraft.toDouble()) },
                        valueRange = 0f..1f,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        trustText,
                        style = MaterialTheme.typography.titleMedium.copy(fontFamily = FontFamily.Monospace),
                        color = if (trustDraft < 0.7f) LetheAmber else LetheTeal
                    )
                }
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(1.0, 0.9, 0.8, 0.7, 0.41).forEach { preset ->
                        ChoiceChip(
                            text = String.format(Locale.US, "%.2f", preset),
                            selected = abs(ui.trustScore - preset) < 0.005,
                            onClick = { viewModel.setTrustScore(preset) }
                        )
                    }
                }
                Spacer(Modifier.height(14.dp))
                Text(
                    "Sender clock skew · $skewText s",
                    style = MaterialTheme.typography.labelLarge,
                    color = LetheText
                )
                Spacer(Modifier.height(7.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(-3600L to "-1 h", -120L to "-120 s", 0L to "0", 120L to "+120 s", 3600L to "+1 h").forEach { (seconds, label) ->
                        ChoiceChip(
                            text = label,
                            selected = ui.skewSeconds == seconds,
                            onClick = { viewModel.setSkewSeconds(seconds) }
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    "The receiver's AOTBC gate is 0.70 and its freshness window is ±60 s. A score below 0.70 or a skew outside ±60 s makes Bravo reject Tap1 at phase 4 — fail-closed, with no Tap2 and no package. The score is never an HKDF input.",
                    style = MaterialTheme.typography.bodySmall,
                    color = LetheMuted,
                    lineHeight = 18.sp
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { viewModel.resetCeremonyKnobs() },
                        shape = RoundedCornerShape(13.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, LetheOutline)
                    ) { Text("Reset knobs", color = LetheText) }
                    if (ui.trustScore != 1.0 || ui.skewSeconds != 0L) {
                        StatusChip("Active for next ceremony", LetheAmber)
                    }
                }
            }
        }

        item(key = "benchmark") {
            LetheCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        SectionLabel("File-flight benchmark")
                        Spacer(Modifier.height(5.dp))
                        Text("AES-256-GCM on this phone", style = MaterialTheme.typography.titleMedium, color = LetheText)
                    }
                    Button(
                        onClick = { viewModel.runBenchmark() },
                        enabled = !ui.benchmarkRunning,
                        shape = RoundedCornerShape(13.dp)
                    ) {
                        if (ui.benchmarkRunning) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), color = LetheTeal, strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Rounded.Speed, contentDescription = null, modifier = Modifier.size(17.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Run 4 sizes")
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    "0.1, 1, 5 and 20 MiB; each is sealed, verified/opened, and hash-compared using local temp files. No radio or energy measurement.",
                    style = MaterialTheme.typography.bodySmall,
                    color = LetheMuted,
                    lineHeight = 18.sp
                )
                if (ui.benchmark.isNotEmpty()) {
                    Spacer(Modifier.height(12.dp))
                    ui.benchmark.forEach { row ->
                        Column(modifier = Modifier.padding(vertical = 5.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(row.label, style = MaterialTheme.typography.titleSmall, color = LetheText)
                                Text(
                                    "${row.chunkCount} chunks · ${formatBytes(row.ciphertextBytes)} sealed",
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                    color = LetheBlue
                                )
                            }
                            Text(
                                "seal ${row.sealMs} ms · open/verify ${row.openMs} ms · ${formatBytes(row.plaintextBytes)} plaintext",
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                color = LetheMuted
                            )
                        }
                    }
                }
            }
        }

        item(key = "log") {
            LetheCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        SectionLabel("Audit log")
                        Spacer(Modifier.height(4.dp))
                        Text("${ui.logs.size} recent event(s)", style = MaterialTheme.typography.bodySmall, color = LetheMuted)
                    }
                    TextButton(onClick = {
                        copyText(context, "Audit log", ui.logs.takeLast(200).joinToString("\n") { it.line() })
                    }) { Text("Copy", color = LetheTeal) }
                    TextButton(onClick = { viewModel.clearLogs() }) { Text("Clear", color = LetheRose) }
                }
                Spacer(Modifier.height(8.dp))
                if (ui.logs.isEmpty()) {
                    Text("No events recorded yet.", style = MaterialTheme.typography.bodySmall, color = LetheMuted)
                } else {
                    MonoBlock(
                        ui.logs.takeLast(40).joinToString("\n") { it.line() },
                        textColor = LetheMuted
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    "Logs contain protocol events and non-secret metadata only. Session keys, private keys, seeds and plaintext are never written here.",
                    style = MaterialTheme.typography.bodySmall,
                    color = LetheMuted,
                    lineHeight = 17.sp
                )
            }
        }

        item(key = "dev-foot") {
            Text(
                "Operator note: these suites are deterministic scripted checks run once per invocation — not statistical trials, radio tests, memory-safety proofs or formal verification. Paper roadmap items (TERA, CoRDe, FSKE, measured AOTBC, Tamarin) are not implemented.",
                style = MaterialTheme.typography.bodySmall,
                color = LetheMuted,
                lineHeight = 17.sp
            )
        }
    }
}

@Composable
private fun SuiteCard(
    title: String,
    subtitle: String,
    result: SuiteResult?,
    running: Boolean,
    anyRunning: Boolean,
    onRun: () -> Unit
) {
    var expanded by remember(result) { mutableStateOf(result != null) }
    LetheCard {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = LetheText)
                Spacer(Modifier.height(3.dp))
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = LetheMuted, lineHeight = 17.sp)
            }
            Spacer(Modifier.width(10.dp))
            Button(
                onClick = onRun,
                enabled = !anyRunning,
                shape = RoundedCornerShape(13.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
            ) {
                if (running) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), color = LetheTeal, strokeWidth = 2.dp)
                } else {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Run")
                }
            }
        }
        if (result != null) {
            Spacer(Modifier.height(12.dp))
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                StatusChip(
                    "${result.passed}/${result.total} passed" + if (result.failed > 0) " · ${result.failed} failed" else "",
                    if (result.ok) LetheTeal else LetheRose,
                    icon = if (result.ok) Icons.Rounded.CheckCircle else Icons.Rounded.Error
                )
                Spacer(Modifier.weight(1f))
                TextButton(onClick = { expanded = !expanded }) {
                    Text(if (expanded) "Hide details" else "Show details", color = LetheTeal)
                }
            }
            if (expanded) {
                Spacer(Modifier.height(6.dp))
                result.results.forEach { check -> CheckRow(check) }
            }
        }
    }
}

@Composable
private fun CheckRow(check: CheckResult) {
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.Top) {
        Icon(
            if (check.passed) Icons.Rounded.CheckCircle else Icons.Rounded.Error,
            contentDescription = null,
            tint = if (check.passed) LetheTeal else LetheRose,
            modifier = Modifier.padding(top = 1.dp).size(16.dp)
        )
        Spacer(Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                "${check.id.toString().padStart(2, '0')}. ${check.name}",
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium,
                color = if (check.passed) LetheText else LetheRose
            )
            if (check.detail.isNotBlank()) {
                Text(check.detail, style = MaterialTheme.typography.bodySmall, color = LetheMuted, lineHeight = 17.sp)
            }
        }
    }
}


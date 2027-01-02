package com.projectlethe.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.viewmodel.compose.viewModel
import com.projectlethe.app.data.BiometricGate
import com.projectlethe.app.data.DeviceIdentity
import com.projectlethe.app.data.PocIssuer
import com.projectlethe.app.data.ThemeMode
import com.projectlethe.app.ui.theme.LetheBlue
import com.projectlethe.app.ui.theme.LetheMuted
import com.projectlethe.app.ui.theme.LetheRose
import com.projectlethe.app.ui.theme.LetheSurfaceHigh
import com.projectlethe.app.ui.theme.LetheTeal
import com.projectlethe.app.ui.theme.LetheText
import com.projectlethe.app.ui.theme.LetheTheme

private const val ROUTE_HOME = "home"
private const val ROUTE_VAULT = "vault"
private const val ROUTE_DEVICE = "device"
private const val ROUTE_DEV = "dev"
private const val ROUTE_TRANSFER = "transfer"
private const val ROUTE_PACKAGE = "package"
private const val ROUTE_SETTINGS = "settings"

private val TABS = listOf(
    GlassNavItem(ROUTE_HOME, "Home", Icons.Rounded.Home),
    GlassNavItem(ROUTE_VAULT, "Vault", Icons.Rounded.Inventory2),
    GlassNavItem(ROUTE_DEVICE, "Device", Icons.Rounded.Fingerprint),
    GlassNavItem(ROUTE_DEV, "Developer", Icons.Rounded.BugReport)
)

@Composable
fun LetheRoot(viewModel: LetheViewModel = viewModel()) {
    val ui by viewModel.ui.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    var route by rememberSaveable { mutableStateOf(ROUTE_HOME) }
    var packageId by rememberSaveable { mutableStateOf<String?>(null) }

    // D-BIO: bind the current FragmentActivity to the ViewModel's signing gate.
    val context = LocalContext.current
    val activity = context.findActivity() as? FragmentActivity
    val view = LocalView.current
    LaunchedEffect(ui.themeMode) {
        val window = activity?.window ?: return@LaunchedEffect
        val controller = WindowCompat.getInsetsController(window, view)
        val light = ui.themeMode == ThemeMode.LIGHT
        controller.isAppearanceLightStatusBars = light
        controller.isAppearanceLightNavigationBars = light
    }
    DisposableEffect(activity) {
        viewModel.setBiometricAuthenticator(
            if (activity != null) {
                { title, subtitle -> BiometricGate.requireUserAuth(activity, title, subtitle) }
            } else {
                null
            }
        )
        onDispose { viewModel.setBiometricAuthenticator(null) }
    }

    val locked = ui.coRdeEnabled && ui.vaultLocked
    LaunchedEffect(route, ui.devEnabled, locked, packageId) {
        if (route == ROUTE_DEV && (!ui.devEnabled || locked)) route = ROUTE_HOME
        if (route == ROUTE_PACKAGE && (packageId == null || locked)) route = ROUTE_VAULT
    }
    // After a secondary-PIN unlock the reserved package was auto-decrypted;
    // show its ordinary package view (no special vault labels).
    LaunchedEffect(route, ui.coRdeEnabled, ui.vaultUnlocked, ui.vaultDuress, ui.open?.packageId) {
        if (route == ROUTE_VAULT && ui.coRdeEnabled && ui.vaultUnlocked && ui.vaultDuress) {
            val id = ui.open?.packageId
            if (!id.isNullOrBlank()) {
                packageId = id
                route = ROUTE_PACKAGE
            }
        }
    }

    val notice = ui.notice
    LaunchedEffect(notice?.id) {
        if (notice != null) {
            snackbarHostState.showSnackbar(
                message = notice.text,
                duration = if (notice.isError) SnackbarDuration.Long else SnackbarDuration.Short
            )
            viewModel.clearNotice()
        }
    }

    // The in-app viewer is the innermost surface: system back closes it first.
    BackHandler(enabled = ui.viewer != null) {
        viewModel.closeViewer()
    }
    BackHandler(enabled = route != ROUTE_HOME && ui.viewer == null) {
        if (route == ROUTE_PACKAGE) viewModel.clearOpenResult()
        route = when (route) {
            ROUTE_PACKAGE -> ROUTE_VAULT
            ROUTE_TRANSFER, ROUTE_SETTINGS -> ROUTE_HOME
            else -> ROUTE_HOME
        }
    }

    LetheTheme(themeMode = ui.themeMode) {
        LetheBackdrop {
        val fatalError = ui.fatalError
        val effectiveDevEnabled = ui.devEnabled && !locked
        when {
            ui.loading && ui.identity == null -> LoadingScreen()
            fatalError != null && (ui.identity == null || ui.ring == null) -> FatalScreen(
                message = fatalError,
                identity = ui.identity,
                factoryMode = PocIssuer.factoryMode,
                onRetry = { viewModel.retryLoad() },
                onRepairRing = { viewModel.repairRingFromFatal() },
                onImportRing = { text -> viewModel.importRing(text) },
                onReset = { viewModel.resetIdentityFromFatal() }
            )
            else -> {
                val nested = route == ROUTE_TRANSFER || route == ROUTE_PACKAGE || route == ROUTE_SETTINGS
                Scaffold(
                    containerColor = Color.Transparent,
                    topBar = {
                        LetheTopBar(
                            nested = nested,
                            home = route == ROUTE_HOME,
                            devEnabled = effectiveDevEnabled,
                            showSettings = route != ROUTE_SETTINGS,
                            onBack = {
                                if (route == ROUTE_PACKAGE) viewModel.clearOpenResult()
                                route = when (route) {
                                    ROUTE_PACKAGE -> ROUTE_VAULT
                                    else -> ROUTE_HOME
                                }
                            },
                            onSettings = { route = ROUTE_SETTINGS }
                        )
                    },
                    bottomBar = {
                        if (!nested) {
                            LetheBottomBar(
                                route = route,
                                devEnabled = effectiveDevEnabled,
                                onSelect = { selected -> route = selected }
                            )
                        }
                    },
                    snackbarHost = {
                        SnackbarHost(snackbarHostState) { data ->
                            Snackbar(
                                snackbarData = data,
                                containerColor = LetheSurfaceHigh,
                                contentColor = LetheText,
                                actionColor = LetheBlue,
                                shape = RoundedCornerShape(20.dp)
                            )
                        }
                    }
                ) { padding ->
                    Box(modifier = Modifier.fillMaxSize().padding(padding)) {
                        when (route) {
                            ROUTE_HOME -> HomeScreen(
                                ui = ui,
                                onStartTransfer = { role ->
                                    viewModel.setTransferRole(role)
                                    route = ROUTE_TRANSFER
                                },
                                onOpenVault = { route = ROUTE_VAULT },
                                onOpenPackage = { id ->
                                    packageId = id
                                    route = ROUTE_PACKAGE
                                },
                                onOpenDevice = { route = ROUTE_DEVICE }
                            )
                            ROUTE_TRANSFER -> TransferScreen(
                                ui = ui,
                                viewModel = viewModel,
                                onOpenPackage = { id ->
                                    packageId = id
                                    route = ROUTE_PACKAGE
                                }
                            )
                            ROUTE_VAULT -> VaultScreen(
                                ui = ui,
                                viewModel = viewModel,
                                onOpenPackage = { id ->
                                    packageId = id
                                    route = ROUTE_PACKAGE
                                },
                                onStartTransfer = { route = ROUTE_TRANSFER }
                            )
                            ROUTE_PACKAGE -> {
                                val id = packageId
                                if (id != null) {
                                    PackageDetailScreen(
                                        ui = ui,
                                        packageId = id,
                                        viewModel = viewModel,
                                        onViewInApp = { outcome -> viewModel.openViewer(outcome) },
                                        onBack = {
                                            viewModel.clearOpenResult()
                                            route = ROUTE_VAULT
                                        }
                                    )
                                }
                            }
                            ROUTE_DEVICE -> DeviceScreen(ui = ui, viewModel = viewModel)
                            ROUTE_DEV -> DevScreen(ui = ui, viewModel = viewModel)
                            ROUTE_SETTINGS -> SettingsScreen(ui = ui, viewModel = viewModel)
                        }
                    }
                }
                // The viewer sits above the Scaffold (and above the bottom bar).
                ui.viewer?.let { viewer ->
                    InAppViewer(
                        viewer = viewer,
                        onClose = { viewModel.closeViewer() }
                    )
                }
            }
        }
        }
    }
}

@Composable
private fun LetheTopBar(
    nested: Boolean,
    home: Boolean,
    devEnabled: Boolean,
    showSettings: Boolean,
    onBack: () -> Unit,
    onSettings: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (nested) {
            GlassIconButton(
                icon = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = "Back",
                onClick = onBack
            )
            Spacer(Modifier.width(10.dp))
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f)
        ) {
            RingMark(size = 30.dp)
            Spacer(Modifier.width(9.dp))
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "Lethe",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = LetheText
                    )
                    if (devEnabled && home) {
                        Spacer(Modifier.width(8.dp))
                        StatusChip("DEV", LetheTeal)
                    }
                }
                if (home) {
                    Text(
                        text = "A proof of forgetting",
                        style = MaterialTheme.typography.labelMedium,
                        color = LetheMuted
                    )
                }
            }
        }
        if (showSettings) {
            GlassIconButton(
                icon = Icons.Rounded.Settings,
                contentDescription = "Settings",
                onClick = onSettings,
                tint = LetheText
            )
        }
    }
}

@Composable
private fun LetheBottomBar(route: String, devEnabled: Boolean, onSelect: (String) -> Unit) {
    GlassNavBar(
        items = TABS.filter { it.route != ROUTE_DEV || devEnabled },
        selectedRoute = route,
        onSelect = onSelect,
        modifier = Modifier
            .navigationBarsPadding()
            .padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 10.dp)
    )
}

@Composable
private fun LoadingScreen() {
    Box(
        modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier.padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            RingMark(size = 132.dp)
            Spacer(Modifier.height(22.dp))
            Text(
                text = "Lethe",
                style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                color = LetheText
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "A proof of forgetting",
                style = MaterialTheme.typography.labelMedium,
                color = LetheMuted
            )
            Spacer(Modifier.height(22.dp))
            CircularProgressIndicator(color = LetheBlue, strokeWidth = 3.dp)
            Spacer(Modifier.height(14.dp))
            Text(
                text = "Opening your vault…",
                style = MaterialTheme.typography.bodyMedium,
                color = LetheMuted
            )
        }
    }
}

@Composable
private fun FatalScreen(
    message: String,
    identity: DeviceIdentity?,
    factoryMode: Boolean,
    onRetry: () -> Unit,
    onRepairRing: () -> Unit,
    onImportRing: (String) -> Unit,
    onReset: () -> Unit
) {
    val context = LocalContext.current
    var confirmReset by rememberSaveable { mutableStateOf(false) }
    var confirmRepair by rememberSaveable { mutableStateOf(false) }
    var importText by rememberSaveable { mutableStateOf("") }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(Modifier.height(8.dp))
        RingMark(size = 92.dp)
        Spacer(Modifier.height(16.dp))
        Text(
            text = "The vault couldn't open",
            style = MaterialTheme.typography.headlineMedium,
            color = LetheText,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = "Your identity is never rotated automatically. Try again first; if the problem persists, you can provision a new ring or reset the identity below.",
            style = MaterialTheme.typography.bodyMedium,
            color = LetheMuted,
            textAlign = TextAlign.Center,
            lineHeight = 21.sp
        )
        Spacer(Modifier.height(16.dp))
        LetheCard(
            containerColor = LetheRose.copy(alpha = 0.07f),
            borderColor = LetheRose.copy(alpha = 0.30f)
        ) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = LetheRose,
                lineHeight = 18.sp
            )
        }
        if (identity != null) {
            Spacer(Modifier.height(12.dp))
            LetheCard {
                SectionLabel("Device public key · 32 B")
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Give this public key to the provisioning tool to request a ring for this identity.",
                    style = MaterialTheme.typography.bodySmall,
                    color = LetheMuted,
                    lineHeight = 18.sp
                )
                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Public key",
                        style = MaterialTheme.typography.labelMedium,
                        color = LetheMuted,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = { copyText(context, "Public key", identity.publicKeyHex) }) {
                        Text("Copy", color = LetheBlue)
                    }
                }
                MonoBlock(identity.publicKeyHex.chunked(64).joinToString("\n"), textColor = LetheBlue)
            }
        }
        Spacer(Modifier.height(18.dp))
        PillButton(
            text = "Try again",
            onClick = onRetry,
            icon = Icons.Rounded.Refresh,
            modifier = Modifier.fillMaxWidth(),
            minHeight = 52.dp
        )
        if (factoryMode) {
            Spacer(Modifier.height(10.dp))
            PillButton(
                text = "Provision a new ring",
                onClick = { confirmRepair = true },
                style = PillButtonStyle.Glass,
                modifier = Modifier.fillMaxWidth(),
                minHeight = 50.dp
            )
        }
        Spacer(Modifier.height(18.dp))
        GradientRule()
        Spacer(Modifier.height(16.dp))
        SectionLabel("Import a ring", modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(6.dp))
        Text(
            text = "Paste a factory-provisioned 128-byte ring image for this device key (256 hex or base64).",
            style = MaterialTheme.typography.bodySmall,
            color = LetheMuted,
            lineHeight = 18.sp,
            modifier = Modifier.fillMaxWidth()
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
            onClick = { onImportRing(importText) },
            enabled = importText.isNotBlank(),
            style = PillButtonStyle.Glass,
            modifier = Modifier.fillMaxWidth(),
            minHeight = 48.dp
        )
        Spacer(Modifier.height(4.dp))
        TextButton(onClick = { confirmReset = true }) {
            Text("Reset identity & ring", color = LetheRose)
        }
    }
    if (confirmRepair) {
        LetheDialog(
            title = "Provision a new ring?",
            body = "This replaces the stored ring with a fresh owner ID, recovery hash and issuer signature for the same device key. Existing packages are unaffected.",
            confirmLabel = "Provision",
            onConfirm = {
                confirmRepair = false
                onRepairRing()
            },
            onDismiss = { confirmRepair = false },
            confirmColor = LetheBlue
        )
    }
    if (confirmReset) {
        LetheDialog(
            title = "Reset device identity?",
            body = if (factoryMode) {
                "This deletes the old AndroidKeyStore identity and creates a new identity and ring. Packages bound to the old device public key will no longer open. This can't be undone."
            } else {
                "This deletes the old AndroidKeyStore identity and creates a new one. You'll be shown the new public key so you can import a ring for it. Packages bound to the old key will no longer open. This can't be undone."
            },
            confirmLabel = "Reset identity",
            onConfirm = {
                confirmReset = false
                onReset()
            },
            onDismiss = { confirmReset = false },
            confirmColor = LetheRose
        )
    }
}

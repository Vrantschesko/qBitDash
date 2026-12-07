package com.qbitdash.app.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.qbitdash.app.data.AppSettings
import com.qbitdash.app.data.CardDensity
import com.qbitdash.app.data.ThemeMode
import com.qbitdash.app.model.ConnectionDiagnosticsReport
import com.qbitdash.app.model.ServerProfile
import com.qbitdash.app.service.NotificationHelper
import java.util.UUID

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SetupWizardScreen(
    initialSettings: AppSettings,
    diagnosticsRunning: Boolean,
    diagnosticsReport: ConnectionDiagnosticsReport?,
    isStandaloneGuideMode: Boolean = false,
    onCloseStandaloneGuide: () -> Unit = {},
    isPairComputerMode: Boolean = false,
    editingProfile: ServerProfile? = null,
    onCancelPairing: () -> Unit = {},
    onSavePairedComputer: (ServerProfile) -> Unit = {},
    onPairDemoNas: () -> Unit = {},
    onClearDiagnostics: () -> Unit,
    onTestConnection: (ServerProfile) -> Unit,
    onStartDemo: () -> Unit,
    onCompleteSetup: (ServerProfile, (AppSettings) -> AppSettings) -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current

    val startStep = when {
        isPairComputerMode && editingProfile != null -> 2
        isPairComputerMode || isStandaloneGuideMode -> 1
        else -> 0
    }
    var currentStep by rememberSaveable { mutableIntStateOf(startStep) }
    var accessMode by rememberSaveable { mutableIntStateOf(1) } // 1 = Anywhere in the World (Wi-Fi + 5G), 0 = Home Wi-Fi Only
    val existingServer = if (isPairComputerMode) {
        editingProfile
    } else {
        initialSettings.activeServer?.takeIf { !it.isDemo }
    }
    val draftProfileId = rememberSaveable { existingServer?.id ?: UUID.randomUUID().toString() }
    val defaultNickname = if (isPairComputerMode && editingProfile == null) {
        "Computer #${initialSettings.servers.size + 1}"
    } else {
        "My Home PC"
    }

    // Server profile form state
    var serverName by rememberSaveable { mutableStateOf(existingServer?.name ?: defaultNickname) }
    var host by rememberSaveable { mutableStateOf(existingServer?.host ?: "") }
    var portText by rememberSaveable { mutableStateOf((existingServer?.port ?: 8080).toString()) }
    var username by rememberSaveable { mutableStateOf(existingServer?.username ?: "admin") }
    var password by rememberSaveable { mutableStateOf(existingServer?.password ?: "") }
    var showPassword by rememberSaveable { mutableStateOf(false) }

    // Advanced connection state
    var showAdvancedConn by rememberSaveable { mutableStateOf(false) }
    var useHttps by rememberSaveable { mutableStateOf(existingServer?.useHttps ?: false) }
    var trustSelfSigned by rememberSaveable { mutableStateOf(existingServer?.trustSelfSignedSsl ?: false) }
    var fallbackUrl by rememberSaveable { mutableStateOf(existingServer?.fallbackUrl ?: "") }
    var basePath by rememberSaveable { mutableStateOf(existingServer?.basePath ?: "") }
    var timeoutSecs by rememberSaveable { mutableIntStateOf(existingServer?.timeoutSeconds ?: 10) }
    var customHeaderName by rememberSaveable { mutableStateOf(existingServer?.customHeaderName ?: "") }
    var customHeaderVal by rememberSaveable { mutableStateOf(existingServer?.customHeaderValue ?: "") }

    // Preferences state in Step 4
    var enableBgTray by rememberSaveable { mutableStateOf(true) }
    var autoStartBoot by rememberSaveable { mutableStateOf(initialSettings.autoStartServiceOnBoot) }
    var notifyOffline by rememberSaveable { mutableStateOf(initialSettings.notifyOnServerOffline) }
    var notifyCompleted by rememberSaveable { mutableStateOf(initialSettings.notifyOnTorrentCompleted) }
    var useBinaryUnits by rememberSaveable { mutableStateOf(initialSettings.useBinaryUnits) }
    var showSpeedInBits by rememberSaveable { mutableStateOf(initialSettings.showSpeedInBits) }
    var themeMode by rememberSaveable { mutableStateOf(initialSettings.themeMode) }
    var dynamicColors by rememberSaveable { mutableStateOf(initialSettings.useDynamicColors) }
    var amoledBlack by rememberSaveable { mutableStateOf(initialSettings.amoledPureBlack) }

    // Expandable extra tuning inside Step 4
    var showExtraSetupTuning by rememberSaveable { mutableStateOf(false) }
    var fgPollSec by rememberSaveable { mutableIntStateOf((initialSettings.foregroundPollIntervalMs / 1000L).toInt().coerceIn(1, 15)) }
    var bgPollSec by rememberSaveable { mutableIntStateOf((initialSettings.backgroundPollIntervalMs / 1000L).toInt().coerceIn(2, 60)) }
    var wifiOnlyBg by rememberSaveable { mutableStateOf(initialSettings.wifiOnlyBackgroundSync) }
    var offlineThreshold by rememberSaveable { mutableIntStateOf(initialSettings.offlineAlertFailureThreshold) }
    var cardDensity by rememberSaveable { mutableStateOf(initialSettings.cardDensity) }
    var showSpeedGraph by rememberSaveable { mutableStateOf(initialSettings.showSpeedGraph) }
    var startTorrentsPaused by rememberSaveable { mutableStateOf(initialSettings.defaultAddStartPaused) }
    var confirmDelete by rememberSaveable { mutableStateOf(initialSettings.confirmBeforeDelete) }

    val notifPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ -> }

    fun buildCurrentDraftProfile(): ServerProfile = ServerProfile(
        id = draftProfileId,
        name = serverName.ifBlank { defaultNickname },
        host = host.trim(),
        port = portText.toIntOrNull()?.coerceIn(1, 65535) ?: 8080,
        useHttps = useHttps,
        trustSelfSignedSsl = trustSelfSigned,
        basePath = basePath.trim(),
        fallbackUrl = fallbackUrl.trim(),
        username = username.trim(),
        password = password,
        timeoutSeconds = timeoutSecs,
        customHeaderName = customHeaderName.trim(),
        customHeaderValue = customHeaderVal,
        isDemo = false
    )

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding(),
        bottomBar = {
            Surface(tonalElevation = 3.dp) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (isPairComputerMode) {
                        OutlinedButton(
                            onClick = {
                                if (currentStep == 2 && editingProfile == null) {
                                    currentStep = 1
                                } else {
                                    onCancelPairing()
                                }
                            }
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text(if (currentStep == 2 && editingProfile == null) "Back" else "Cancel")
                        }
                        if (currentStep == 1) {
                            Button(onClick = { currentStep = 2 }) {
                                Text("Enter PC Address")
                                Spacer(Modifier.width(6.dp))
                                Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null)
                            }
                        } else {
                            Button(
                                enabled = host.isNotBlank(),
                                onClick = { onSavePairedComputer(buildCurrentDraftProfile()) }
                            ) {
                                Icon(Icons.Default.CheckCircle, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text(if (editingProfile != null) "Save Changes" else "Pair Computer")
                            }
                        }
                    } else if (isStandaloneGuideMode) {
                        OutlinedButton(onClick = onCloseStandaloneGuide) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Back to App")
                        }
                        if (currentStep < 2) {
                            Button(onClick = { currentStep++ }) {
                                Text("Next Section")
                                Spacer(Modifier.width(6.dp))
                                Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null)
                            }
                        } else {
                            Button(onClick = onCloseStandaloneGuide) {
                                Text("Done")
                            }
                        }
                    } else {
                        if (currentStep > 0) {
                            OutlinedButton(onClick = { currentStep-- }) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("Back")
                            }
                        } else {
                            OutlinedButton(onClick = onStartDemo) {
                                Icon(Icons.Default.PlayCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Try Demo Mode")
                            }
                        }

                        when (currentStep) {
                            0 -> Button(onClick = { currentStep = 1 }) {
                                Text("Start Guided Setup")
                                Spacer(Modifier.width(6.dp))
                                Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null)
                            }
                            1 -> Button(onClick = { currentStep = 2 }) {
                                Text("My PC Is Ready")
                                Spacer(Modifier.width(6.dp))
                                Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null)
                            }
                            2 -> Button(
                                enabled = host.isNotBlank(),
                                onClick = {
                                    if (enableBgTray &&
                                        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                        !NotificationHelper.hasNotificationPermission(context)
                                    ) {
                                        notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    }
                                    currentStep = 3
                                }
                            ) {
                                Text("Next: Preferences")
                                Spacer(Modifier.width(6.dp))
                                Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null)
                            }
                            3 -> Button(
                                onClick = {
                                    if (enableBgTray &&
                                        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                        !NotificationHelper.hasNotificationPermission(context)
                                    ) {
                                        notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    }
                                    onCompleteSetup(buildCurrentDraftProfile()) { cur ->
                                        cur.copy(
                                            backgroundServiceEnabled = enableBgTray,
                                            autoStartServiceOnBoot = autoStartBoot,
                                            notifyOnServerOffline = notifyOffline,
                                            notifyOnTorrentCompleted = notifyCompleted,
                                            useBinaryUnits = useBinaryUnits,
                                            showSpeedInBits = showSpeedInBits,
                                            themeMode = themeMode,
                                            useDynamicColors = dynamicColors,
                                            amoledPureBlack = amoledBlack,
                                            foregroundPollIntervalMs = fgPollSec * 1000L,
                                            backgroundPollIntervalMs = bgPollSec * 1000L,
                                            wifiOnlyBackgroundSync = wifiOnlyBg,
                                            offlineAlertFailureThreshold = offlineThreshold,
                                            cardDensity = cardDensity,
                                            showSpeedGraph = showSpeedGraph,
                                            defaultAddStartPaused = startTorrentsPaused,
                                            confirmBeforeDelete = confirmDelete
                                        )
                                    }
                                }
                            ) {
                                Icon(Icons.Default.CheckCircle, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text("Finish & Open Dashboard")
                            }
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (isPairComputerMode) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = if (editingProfile != null) "Edit '${editingProfile.name}'" else "Pair Another Computer",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                    if (currentStep == 1 && editingProfile == null) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            AssistChip(
                                onClick = { currentStep = 2 },
                                label = { Text("Skip Guide → Enter IP Now") }
                            )
                            AssistChip(
                                onClick = onPairDemoNas,
                                label = { Text("+ Pair Sample Demo NAS") }
                            )
                        }
                    }
                }
            } else if (!isStandaloneGuideMode) {
                val progress = (currentStep + 1) / 4f
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Setup Step ${currentStep + 1} of 4",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = when (currentStep) {
                                0 -> "Welcome"
                                1 -> "Prepare Your PC"
                                2 -> "Connect & Test"
                                else -> "Customize & Tray"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            when (currentStep) {
                0 -> WelcomeStepContent()
                1 -> PcWalkthroughStepContent(
                    accessMode = accessMode,
                    onAccessModeChange = { accessMode = it },
                    onCopyCommand = { cmd ->
                        clipboard.setText(AnnotatedString(cmd))
                    }
                )
                2 -> ConnectAndDiagnosticsStepContent(
                    accessMode = accessMode,
                    onAccessModeChange = { accessMode = it },
                    serverName = serverName,
                    onServerNameChange = { serverName = it },
                    host = host,
                    onHostChange = { host = it; onClearDiagnostics() },
                    portText = portText,
                    onPortChange = { portText = it.filter(Char::isDigit); onClearDiagnostics() },
                    username = username,
                    onUsernameChange = { username = it; onClearDiagnostics() },
                    password = password,
                    onPasswordChange = { password = it; onClearDiagnostics() },
                    showPassword = showPassword,
                    onToggleShowPassword = { showPassword = !showPassword },
                    showAdvanced = showAdvancedConn,
                    onToggleAdvanced = { showAdvancedConn = !showAdvancedConn },
                    useHttps = useHttps,
                    onUseHttpsChange = { useHttps = it; onClearDiagnostics() },
                    trustSelfSigned = trustSelfSigned,
                    onTrustSelfSignedChange = { trustSelfSigned = it; onClearDiagnostics() },
                    fallbackUrl = fallbackUrl,
                    onFallbackUrlChange = { fallbackUrl = it; onClearDiagnostics() },
                    basePath = basePath,
                    onBasePathChange = { basePath = it; onClearDiagnostics() },
                    timeoutSecs = timeoutSecs,
                    onTimeoutChange = { timeoutSecs = it },
                    customHeaderName = customHeaderName,
                    onCustomHeaderNameChange = { customHeaderName = it },
                    customHeaderVal = customHeaderVal,
                    onCustomHeaderValChange = { customHeaderVal = it },
                    diagnosticsRunning = diagnosticsRunning,
                    diagnosticsReport = diagnosticsReport,
                    onRunTest = { onTestConnection(buildCurrentDraftProfile()) }
                )
                3 -> PreferencesSetupStepContent(
                    enableBgTray = enableBgTray,
                    onEnableBgTrayChange = { enabled ->
                        enableBgTray = enabled
                        if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                            !NotificationHelper.hasNotificationPermission(context)
                        ) {
                            notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    },
                    autoStartBoot = autoStartBoot,
                    onAutoStartBootChange = { autoStartBoot = it },
                    notifyOffline = notifyOffline,
                    onNotifyOfflineChange = { notifyOffline = it },
                    notifyCompleted = notifyCompleted,
                    onNotifyCompletedChange = { notifyCompleted = it },
                    useBinaryUnits = useBinaryUnits,
                    onBinaryUnitsChange = { useBinaryUnits = it },
                    showSpeedInBits = showSpeedInBits,
                    onBitsChange = { showSpeedInBits = it },
                    themeMode = themeMode,
                    onThemeModeChange = { themeMode = it },
                    dynamicColors = dynamicColors,
                    onDynamicColorsChange = { dynamicColors = it },
                    amoledBlack = amoledBlack,
                    onAmoledBlackChange = { amoledBlack = it },
                    showExtra = showExtraSetupTuning,
                    onToggleExtra = { showExtraSetupTuning = !showExtraSetupTuning },
                    fgPollSec = fgPollSec,
                    onFgPollChange = { fgPollSec = it },
                    bgPollSec = bgPollSec,
                    onBgPollChange = { bgPollSec = it },
                    wifiOnlyBg = wifiOnlyBg,
                    onWifiOnlyChange = { wifiOnlyBg = it },
                    offlineThreshold = offlineThreshold,
                    onOfflineThresholdChange = { offlineThreshold = it },
                    cardDensity = cardDensity,
                    onCardDensityChange = { cardDensity = it },
                    showSpeedGraph = showSpeedGraph,
                    onShowSpeedGraphChange = { showSpeedGraph = it },
                    startTorrentsPaused = startTorrentsPaused,
                    onStartPausedChange = { startTorrentsPaused = it },
                    confirmDelete = confirmDelete,
                    onConfirmDeleteChange = { confirmDelete = it }
                )
            }
        }
    }
}

@Composable
private fun WelcomeStepContent() {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(
            text = "qBitDash for Android",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = "Control your desktop qBittorrent client from anywhere as if you were sitting right at your PC — with live transfer speeds in your notification tray and one-tap Magnet link downloads.",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        ElevatedCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                FeatureRow(
                    icon = Icons.Default.Speed,
                    title = "Full Desktop Control & Magnet Links",
                    desc = "Tap any magnet link or .torrent file in your phone's browser to choose save path, category, tags, or file priorities on your PC."
                )
                HorizontalDivider()
                FeatureRow(
                    icon = Icons.Default.NotificationsActive,
                    title = "Live Notification Tray & Offline Alerts",
                    desc = "See real-time ↓ Download / ↑ Upload speeds in your status shade and get notified if your PC goes offline or finishes a download."
                )
                HorizontalDivider()
                FeatureRow(
                    icon = Icons.Default.Tune,
                    title = "Easy Setup + Total Customization",
                    desc = "Smart defaults get you running in 2 minutes, while every client & remote PC qBittorrent setting remains adjustable anytime."
                )
            }
        }

        OutlinedCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "Want to explore first before configuring your PC?",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "Tap 'Try Demo Mode' below to launch an interactive simulated PC server with live speed graphs, notification tray speeds, file priority controls, and settings — or tap 'Start Guided Setup' to connect your PC.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun FeatureRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    desc: String
) {
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.Top) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(top = 2.dp)
        )
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(text = title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Text(text = desc, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PcWalkthroughStepContent(
    accessMode: Int,
    onAccessModeChange: (Int) -> Unit,
    onCopyCommand: (String) -> Unit
) {
    var showPortForwardAlternative by rememberSaveable { mutableStateOf(false) }
    val firewallCmd = "New-NetFirewallRule -DisplayName \"qBittorrent WebUI\" -Direction Inbound -LocalPort 8080 -Protocol TCP -Action Allow"

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(
            text = "Step-by-Step PC & Worldwide Setup",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = "Choose where you want to control your PC from, then follow these quick steps on your computer.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        OutlinedCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Where do you want to reach your PC from?",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(
                        selected = accessMode == 1,
                        onClick = { onAccessModeChange(1) },
                        label = { Text("Anywhere in the World (Wi-Fi + 5G)") },
                        leadingIcon = { Icon(Icons.Default.Public, contentDescription = null, modifier = Modifier.size(18.dp)) }
                    )
                    FilterChip(
                        selected = accessMode == 0,
                        onClick = { onAccessModeChange(0) },
                        label = { Text("Home Wi-Fi Only") },
                        leadingIcon = { Icon(Icons.Default.Wifi, contentDescription = null, modifier = Modifier.size(18.dp)) }
                    )
                }
            }
        }

        // Step Card 1: Enable Web UI
        ElevatedCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "1. Enable qBittorrent Web UI on PC",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "1. Open qBittorrent on your PC and click Tools → Options (Alt + O).\n" +
                        "2. Click the Web UI tab on the left.\n" +
                        "3. Check \"Web User Interface (Remote control)\" and leave IP as * and Port as 8080.\n" +
                        "4. Under Authentication, set a Username (e.g. admin) and type a strong custom Password.\n" +
                        "5. Click Apply and OK.",
                    style = MaterialTheme.typography.bodyMedium
                )
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f)
                    )
                ) {
                    Text(
                        text = "💡 Important on qBittorrent 4.6.1+ / 5.0+: Until you explicitly type and save your own password in Options → Web UI, qBittorrent uses a temporary random password shown in View → Execution Log.",
                        modifier = Modifier.padding(10.dp),
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }

        // Step Card 2: Firewall
        ElevatedCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "2. Allow Port 8080 in Windows Firewall",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "So Windows Firewall lets your phone connect to port 8080 (both on Wi-Fi and remotely), run this command once in an Administrator PowerShell window on your PC:",
                    style = MaterialTheme.typography.bodyMedium
                )
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                    shape = MaterialTheme.shapes.small
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = firewallCmd,
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = { onCopyCommand(firewallCmd) }) {
                            Icon(Icons.Default.ContentCopy, contentDescription = "Copy PowerShell command")
                        }
                    }
                }
            }
        }

        // Step Card 3: Find Home LAN IP
        ElevatedCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "3. Find Your PC's Local Wi-Fi IP Address",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "1. On your Windows PC, press Win + R, type cmd, and press Enter.\n" +
                        "2. Type ipconfig and press Enter.\n" +
                        "3. Look for \"IPv4 Address\" under Ethernet or Wi-Fi — it usually looks like 192.168.1.50 or 10.0.0.15.",
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }

        // Step Card 4: Worldwide Remote Access Walkthrough!
        if (accessMode == 1) {
            ElevatedCard(
                colors = CardDefaults.elevatedCardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "4. Connect From Anywhere in the World",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )

                    Text(
                        text = "Method A (Recommended — Free, 2 Minutes, Encrypted, Zero Router Changes): Tailscale",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "1. Install on PC: Visit tailscale.com/download on your PC, install Tailscale, and sign in (Google, Microsoft, or email).\n" +
                            "2. Install on your phone: Download \"Tailscale\" from the Google Play Store, sign in with that exact same account, and flip the switch ON.\n" +
                            "3. Copy your PC's Worldwide IP: Inside the Tailscale app on your phone, tap your PC's name to copy its permanent 100.x.y.z IP address.\n" +
                            "4. Prevent PC Sleep while away: On Windows, open Settings → System → Power & sleep and set Sleep when plugged in to \"Never\" (if your PC sleeps, it cannot respond remotely!).\n" +
                            "5. Enter on Next Screen: Put your local 192.168.x.x IP as Primary Host AND http://100.x.y.z:8080 as Worldwide Fallback URL — qBitDash uses fast Wi-Fi at home and automatically switches to Tailscale anywhere in the world!",
                        style = MaterialTheme.typography.bodyMedium
                    )

                    HorizontalDivider()

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Method B (No VPN App): Router Port Forwarding / DDNS",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = { showPortForwardAlternative = !showPortForwardAlternative }) {
                            Icon(
                                if (showPortForwardAlternative) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                contentDescription = "Show alternative worldwide method"
                            )
                        }
                    }

                    AnimatedVisibility(visible = showPortForwardAlternative) {
                        Text(
                            text = "If you prefer not running Tailscale on your phone:\n" +
                                "1. Open your home router admin page (usually 192.168.1.1) and assign a Static Local IP (DHCP reservation) to your PC.\n" +
                                "2. Create a TCP Port Forwarding rule: External Port (e.g. 58080) → Internal PC IP : Port 8080.\n" +
                                "3. Set up a free Dynamic DNS hostname (such as DuckDNS.org or No-IP) or Cloudflare Tunnel so your address stays valid even if your ISP changes your home public IP.\n" +
                                "4. Make sure you use a very strong WebUI password (and ideally HTTPS via Caddy/Nginx/Cloudflare),\n" +
                                "5. Put http://your-name.duckdns.org:58080 (or https://...) in Worldwide Fallback URL on the next screen!",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ConnectAndDiagnosticsStepContent(
    accessMode: Int,
    onAccessModeChange: (Int) -> Unit,
    serverName: String,
    onServerNameChange: (String) -> Unit,
    host: String,
    onHostChange: (String) -> Unit,
    portText: String,
    onPortChange: (String) -> Unit,
    username: String,
    onUsernameChange: (String) -> Unit,
    password: String,
    onPasswordChange: (String) -> Unit,
    showPassword: Boolean,
    onToggleShowPassword: () -> Unit,
    showAdvanced: Boolean,
    onToggleAdvanced: () -> Unit,
    useHttps: Boolean,
    onUseHttpsChange: (Boolean) -> Unit,
    trustSelfSigned: Boolean,
    onTrustSelfSignedChange: (Boolean) -> Unit,
    fallbackUrl: String,
    onFallbackUrlChange: (String) -> Unit,
    basePath: String,
    onBasePathChange: (String) -> Unit,
    timeoutSecs: Int,
    onTimeoutChange: (Int) -> Unit,
    customHeaderName: String,
    onCustomHeaderNameChange: (String) -> Unit,
    customHeaderVal: String,
    onCustomHeaderValChange: (String) -> Unit,
    diagnosticsRunning: Boolean,
    diagnosticsReport: ConnectionDiagnosticsReport?,
    onRunTest: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(
            text = "Connect to Your PC",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = "Enter your PC's address and qBittorrent Web UI credentials, then tap Test Connection to verify everything live.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(
                selected = accessMode == 1,
                onClick = { onAccessModeChange(1) },
                label = { Text("Anywhere in the World") },
                leadingIcon = { Icon(Icons.Default.Public, contentDescription = null, modifier = Modifier.size(18.dp)) }
            )
            FilterChip(
                selected = accessMode == 0,
                onClick = { onAccessModeChange(0) },
                label = { Text("Home Wi-Fi Only") },
                leadingIcon = { Icon(Icons.Default.Wifi, contentDescription = null, modifier = Modifier.size(18.dp)) }
            )
        }

        ElevatedCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = serverName,
                    onValueChange = onServerNameChange,
                    label = { Text("Server Nickname") },
                    placeholder = { Text("My Home PC") },
                    singleLine = true,
                    leadingIcon = { Icon(Icons.Default.Dns, contentDescription = null) },
                    modifier = Modifier.fillMaxWidth()
                )

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = host,
                        onValueChange = onHostChange,
                        label = { Text(if (accessMode == 1) "Home LAN IP (or Tailscale IP)" else "PC IP or Hostname") },
                        placeholder = { Text(if (accessMode == 1) "192.168.1.50 or 100.x.y.z" else "192.168.1.50") },
                        singleLine = true,
                        leadingIcon = { Icon(Icons.Default.Router, contentDescription = null) },
                        modifier = Modifier.weight(0.68f)
                    )
                    OutlinedTextField(
                        value = portText,
                        onValueChange = onPortChange,
                        label = { Text("Port") },
                        placeholder = { Text("8080") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(0.32f)
                    )
                }

                if (accessMode == 1) {
                    OutlinedTextField(
                        value = fallbackUrl,
                        onValueChange = onFallbackUrlChange,
                        label = { Text("Worldwide / Tailscale Fallback URL (Optional)") },
                        placeholder = { Text("http://100.84.12.9:8080") },
                        supportingText = {
                            Text("Put your 192.168.x.x LAN IP above + http://100.x.y.z:8080 (or DDNS URL) here for automatic Home Wi-Fi → Worldwide switching, OR just put 100.x.y.z directly above.")
                        },
                        leadingIcon = { Icon(Icons.Default.Public, contentDescription = null) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                OutlinedTextField(
                    value = username,
                    onValueChange = onUsernameChange,
                    label = { Text("WebUI Username") },
                    placeholder = { Text("admin") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = password,
                    onValueChange = onPasswordChange,
                    label = { Text("WebUI Password") },
                    singleLine = true,
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = onToggleShowPassword) {
                            Icon(
                                if (showPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = "Toggle password visibility"
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        // Collapsible Advanced Connection Options
        OutlinedCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.Security, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Column {
                            Text("Advanced Connection Options", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            Text("HTTPS, Tailscale fallback URL, reverse proxy, headers", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    IconButton(onClick = onToggleAdvanced) {
                        Icon(if (showAdvanced) Icons.Default.ExpandLess else Icons.Default.ExpandMore, contentDescription = null)
                    }
                }

                AnimatedVisibility(visible = showAdvanced) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(top = 6.dp)) {
                        HorizontalDivider()
                        SettingSwitchItem(
                            title = "Use HTTPS",
                            subtitle = "Enable if you configured SSL/TLS in qBittorrent or Nginx/Caddy",
                            checked = useHttps,
                            onCheckedChange = onUseHttpsChange
                        )
                        if (useHttps) {
                            SettingSwitchItem(
                                title = "Trust Self-Signed LAN SSL Certificates",
                                subtitle = "Allow self-signed HTTPS certificates on your private home network",
                                checked = trustSelfSigned,
                                onCheckedChange = onTrustSelfSignedChange
                            )
                        }
                        if (accessMode == 0) {
                            OutlinedTextField(
                                value = fallbackUrl,
                                onValueChange = onFallbackUrlChange,
                                label = { Text("Remote / Tailscale Fallback URL (Optional)") },
                                placeholder = { Text("http://100.84.12.9:8080") },
                                supportingText = { Text("Automatically used when your LAN IP is unreachable away from home") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        OutlinedTextField(
                            value = basePath,
                            onValueChange = onBasePathChange,
                            label = { Text("URL Base Subfolder (Optional)") },
                            placeholder = { Text("/qbittorrent") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Column {
                            Text("Connection Timeout: ${timeoutSecs}s", style = MaterialTheme.typography.bodyMedium)
                            Slider(
                                value = timeoutSecs.toFloat(),
                                onValueChange = { onTimeoutChange(it.toInt()) },
                                valueRange = 3f..30f,
                                steps = 26
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = customHeaderName,
                                onValueChange = onCustomHeaderNameChange,
                                label = { Text("Custom Header") },
                                placeholder = { Text("Authorization") },
                                singleLine = true,
                                modifier = Modifier.weight(0.45f)
                            )
                            OutlinedTextField(
                                value = customHeaderVal,
                                onValueChange = onCustomHeaderValChange,
                                label = { Text("Header Value") },
                                singleLine = true,
                                modifier = Modifier.weight(0.55f)
                            )
                        }
                    }
                }
            }
        }

        // Live 5-Step Connection Diagnostics Button & Results
        Button(
            onClick = onRunTest,
            enabled = !diagnosticsRunning && host.isNotBlank(),
            modifier = Modifier.fillMaxWidth()
        ) {
            if (diagnosticsRunning) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                Spacer(Modifier.width(10.dp))
                Text("Running 5-Step Connection Diagnostics…")
            } else {
                Text("Test Connection to PC")
            }
        }

        diagnosticsReport?.let { report ->
            ElevatedCard(
                colors = CardDefaults.elevatedCardColors(
                    containerColor = if (report.overallSuccess) {
                        MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)
                    } else {
                        MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f)
                    }
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = if (report.overallSuccess) "✅ Connected! Ready to control your PC."
                        else "⚠️ Connection Needs Attention",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    report.steps.forEach { step ->
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(
                                    imageVector = if (step.passed) Icons.Default.CheckCircle else Icons.Default.Error,
                                    contentDescription = null,
                                    tint = if (step.passed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(step.title, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                            }
                            Text(
                                text = step.detail,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(start = 26.dp)
                            )
                            step.fixHint?.let { hint ->
                                Surface(
                                    color = MaterialTheme.colorScheme.surface,
                                    shape = MaterialTheme.shapes.small,
                                    modifier = Modifier.padding(start = 26.dp, top = 2.dp)
                                ) {
                                    Text(
                                        text = hint,
                                        style = MaterialTheme.typography.bodySmall,
                                        modifier = Modifier.padding(10.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PreferencesSetupStepContent(
    enableBgTray: Boolean,
    onEnableBgTrayChange: (Boolean) -> Unit,
    autoStartBoot: Boolean,
    onAutoStartBootChange: (Boolean) -> Unit,
    notifyOffline: Boolean,
    onNotifyOfflineChange: (Boolean) -> Unit,
    notifyCompleted: Boolean,
    onNotifyCompletedChange: (Boolean) -> Unit,
    useBinaryUnits: Boolean,
    onBinaryUnitsChange: (Boolean) -> Unit,
    showSpeedInBits: Boolean,
    onBitsChange: (Boolean) -> Unit,
    themeMode: ThemeMode,
    onThemeModeChange: (ThemeMode) -> Unit,
    dynamicColors: Boolean,
    onDynamicColorsChange: (Boolean) -> Unit,
    amoledBlack: Boolean,
    onAmoledBlackChange: (Boolean) -> Unit,
    showExtra: Boolean,
    onToggleExtra: () -> Unit,
    fgPollSec: Int,
    onFgPollChange: (Int) -> Unit,
    bgPollSec: Int,
    onBgPollChange: (Int) -> Unit,
    wifiOnlyBg: Boolean,
    onWifiOnlyChange: (Boolean) -> Unit,
    offlineThreshold: Int,
    onOfflineThresholdChange: (Int) -> Unit,
    cardDensity: CardDensity,
    onCardDensityChange: (CardDensity) -> Unit,
    showSpeedGraph: Boolean,
    onShowSpeedGraphChange: (Boolean) -> Unit,
    startTorrentsPaused: Boolean,
    onStartPausedChange: (Boolean) -> Unit,
    confirmDelete: Boolean,
    onConfirmDeleteChange: (Boolean) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(
            text = "Background Monitor & Display",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = "Choose how qBitDash runs on your phone. Everything here can also be changed anytime in Settings.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        ElevatedCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Notification Tray & Alerts", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                SettingSwitchItem(
                    title = "Live Speed in Notification Tray",
                    subtitle = "Keep running in background showing real-time ↓ DL / ↑ UL speeds & Pause/Alt-Speed buttons",
                    checked = enableBgTray,
                    onCheckedChange = onEnableBgTrayChange
                )
                SettingSwitchItem(
                    title = "Alert If My PC Goes Offline",
                    subtitle = "Send a notification if qBittorrent stops responding",
                    checked = notifyOffline,
                    onCheckedChange = onNotifyOfflineChange
                )
                SettingSwitchItem(
                    title = "Alert When Torrents Finish",
                    subtitle = "Notify on your phone when a download reaches 100%",
                    checked = notifyCompleted,
                    onCheckedChange = onNotifyCompletedChange
                )
                if (enableBgTray) {
                    SettingSwitchItem(
                        title = "Auto-Resume Monitor After Phone Reboot",
                        subtitle = "Automatically restart the speed tray when your phone boots",
                        checked = autoStartBoot,
                        onCheckedChange = onAutoStartBootChange
                    )
                }
            }
        }

        ElevatedCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Appearance & Units", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ThemeMode.entries.forEach { mode ->
                        FilterChip(
                            selected = themeMode == mode,
                            onClick = { onThemeModeChange(mode) },
                            label = { Text(mode.label) }
                        )
                    }
                }
                SettingSwitchItem(
                    title = "Material You Dynamic Wallpaper Colors",
                    subtitle = "Match your phone's wallpaper color palette (Android 12+)",
                    checked = dynamicColors,
                    onCheckedChange = onDynamicColorsChange
                )
                SettingSwitchItem(
                    title = "Pure AMOLED Black Background",
                    subtitle = "True #000000 dark mode for AMOLED / OLED displays",
                    checked = amoledBlack,
                    onCheckedChange = onAmoledBlackChange
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AssistChip(
                        onClick = { onBinaryUnitsChange(true); onBitsChange(false) },
                        label = { Text(if (useBinaryUnits && !showSpeedInBits) "✓ MiB/s (qBit Default)" else "MiB/s") }
                    )
                    AssistChip(
                        onClick = { onBinaryUnitsChange(false); onBitsChange(false) },
                        label = { Text(if (!useBinaryUnits && !showSpeedInBits) "✓ MB/s (Decimal)" else "MB/s") }
                    )
                    AssistChip(
                        onClick = { onBitsChange(true) },
                        label = { Text(if (showSpeedInBits) "✓ Mbps (Bits)" else "Mbps") }
                    )
                }
            }
        }

        // Progressive disclosure for power-user setup customization
        OutlinedCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Fine-Tune Polling, Layout & Defaults (Optional)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        Text("Refresh intervals, Wi-Fi-only background sync, card density, add defaults", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton(onClick = onToggleExtra) {
                        Icon(if (showExtra) Icons.Default.ExpandLess else Icons.Default.ExpandMore, contentDescription = null)
                    }
                }
                AnimatedVisibility(visible = showExtra) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(top = 6.dp)) {
                        HorizontalDivider()
                        Text("Foreground Refresh Rate: Every ${fgPollSec}s", style = MaterialTheme.typography.bodyMedium)
                        Slider(value = fgPollSec.toFloat(), onValueChange = { onFgPollChange(it.toInt()) }, valueRange = 1f..15f, steps = 13)

                        Text("Background Tray Refresh Rate: Every ${bgPollSec}s", style = MaterialTheme.typography.bodyMedium)
                        Slider(value = bgPollSec.toFloat(), onValueChange = { onBgPollChange(it.toInt()) }, valueRange = 2f..60f, steps = 28)

                        Text("Offline Alert Retry Threshold: $offlineThreshold failed checks", style = MaterialTheme.typography.bodyMedium)
                        Slider(value = offlineThreshold.toFloat(), onValueChange = { onOfflineThresholdChange(it.toInt()) }, valueRange = 1f..10f, steps = 8)

                        SettingSwitchItem(
                            title = "Background Sync on Wi-Fi / VPN Only",
                            subtitle = "Pause background polling when on mobile data without VPN",
                            checked = wifiOnlyBg,
                            onCheckedChange = onWifiOnlyChange
                        )
                        SettingSwitchItem(
                            title = "Show Real-Time Transfer Speed Graph",
                            subtitle = "Display live DL/UL sparkline chart at top of dashboard",
                            checked = showSpeedGraph,
                            onCheckedChange = onShowSpeedGraphChange
                        )
                        SettingSwitchItem(
                            title = "Default 'Add Torrent' to Paused",
                            subtitle = "Pre-select Start Paused when opening magnet links",
                            checked = startTorrentsPaused,
                            onCheckedChange = onStartPausedChange
                        )
                        SettingSwitchItem(
                            title = "Confirm Before Deleting Torrents",
                            subtitle = "Show confirmation dialog with optional 'Delete PC files' toggle",
                            checked = confirmDelete,
                            onCheckedChange = onConfirmDeleteChange
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            CardDensity.entries.forEach { d ->
                                FilterChip(
                                    selected = cardDensity == d,
                                    onClick = { onCardDensityChange(d) },
                                    label = { Text(d.name.lowercase().replaceFirstChar { it.uppercase() }) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SettingSwitchItem(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(text = title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            Text(text = subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

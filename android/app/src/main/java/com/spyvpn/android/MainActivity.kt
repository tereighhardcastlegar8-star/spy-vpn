package com.spyvpn.android

import android.Manifest
import android.app.Activity
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.VpnService
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.AltRoute
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.LayoutDirection
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import com.spyvpn.android.model.AppLanguage
import com.spyvpn.android.model.ConnectionState
import com.spyvpn.android.service.SpyVpnService
import com.spyvpn.android.ui.screens.HomeScreen
import com.spyvpn.android.ui.screens.RoutingScreen
import com.spyvpn.android.ui.screens.ServersScreen
import com.spyvpn.android.ui.screens.SettingsScreen
import com.spyvpn.android.ui.theme.SpyColors
import com.spyvpn.android.ui.theme.SpyVpnTheme
import com.spyvpn.android.viewmodel.MainViewModel

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    private val vpnPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            SpyVpnService.start(this)
        } else {
            Toast.makeText(this, "VPN permission denied", Toast.LENGTH_SHORT).show()
        }
    }

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* optional */ }

    private val qrScannerLauncher = registerForActivityResult(ScanContract()) { result ->
        val contents = result.contents
        if (!contents.isNullOrBlank()) {
            viewModel.importFromText(contents)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestNotificationPermissionIfNeeded()
        handleIncomingIntent(intent)

        setContent {
            SpyVpnTheme {
                val settings by viewModel.settings.collectAsStateWithLifecycle()
                val uiStrings = com.spyvpn.android.util.SpyStrings.get(settings.language)
                val layoutDir = when (settings.language) {
                    AppLanguage.ARABIC -> LayoutDirection.Rtl
                    AppLanguage.RUSSIAN, AppLanguage.ENGLISH -> LayoutDirection.Ltr
                    AppLanguage.SYSTEM -> LocalLayoutDirection.current
                }

                CompositionLocalProvider(LocalLayoutDirection provides layoutDir) {
                    SpyVpnRoot(
                        viewModel = viewModel,
                        uiStrings = uiStrings,
                        onToggleVpn = ::toggleVpnConnection,
                        onImportClipboard = ::importFromClipboard,
                        onScanQr = ::launchQrScanner
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        val data = intent?.dataString ?: return
        val normalized = when {
            data.startsWith("happ://import/", true) -> data.substringAfter("happ://import/")
            data.startsWith("spyvpn://import/", true) -> data.substringAfter("spyvpn://import/")
            else -> data
        }
        viewModel.importFromText(normalized)
    }

    private fun toggleVpnConnection() {
        val currentState = viewModel.vpnStatus.value.state
        if (currentState == ConnectionState.CONNECTED ||
            currentState == ConnectionState.CONNECTING ||
            currentState == ConnectionState.RECONNECTING
        ) {
            SpyVpnService.stop(this)
            return
        }

        if (viewModel.selectedProfile.value == null) {
            Toast.makeText(
                this,
                "الرجاء استيراد أو اختيار سيرفر أولاً",
                Toast.LENGTH_SHORT
            ).show()
            return
        }

        val prepareIntent = VpnService.prepare(this)
        if (prepareIntent != null) {
            vpnPermissionLauncher.launch(prepareIntent)
        } else {
            SpyVpnService.start(this)
        }
    }

    private fun importFromClipboard() {
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        val clip = cm?.primaryClip?.getItemAt(0)?.coerceToText(this)?.toString().orEmpty()
        if (clip.isBlank()) {
            Toast.makeText(this, "Clipboard is empty", Toast.LENGTH_SHORT).show()
        } else {
            viewModel.importFromText(clip)
        }
    }

    private fun launchQrScanner() {
        val options = ScanOptions().apply {
            setDesiredBarcodeFormats(ScanOptions.QR_CODE)
            setPrompt("Scan Happ / V2Ray / Spy VPN QR Code")
            setBeepEnabled(false)
            setOrientationLocked(true)
        }
        qrScannerLauncher.launch(options)
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }
}

private data class NavTab(
    val title: String,
    val icon: ImageVector
)

@Composable
private fun SpyVpnRoot(
    viewModel: MainViewModel,
    uiStrings: com.spyvpn.android.util.UiStrings,
    onToggleVpn: () -> Unit,
    onImportClipboard: () -> Unit,
    onScanQr: () -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }

    val profiles by viewModel.profiles.collectAsStateWithLifecycle()
    val subscriptions by viewModel.subscriptions.collectAsStateWithLifecycle()
    val selectedProfileId by viewModel.selectedProfileId.collectAsStateWithLifecycle()
    val selectedProfile by viewModel.selectedProfile.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val vpnStatus by viewModel.vpnStatus.collectAsStateWithLifecycle()
    val isPinging by viewModel.isPinging.collectAsStateWithLifecycle()
    val isSyncingSubs by viewModel.isSyncingSubs.collectAsStateWithLifecycle()
    val installedApps by viewModel.installedApps.collectAsStateWithLifecycle()
    val logs by viewModel.logs.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        viewModel.toastEvents.collect { message ->
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        }
    }

    val tabs = listOf(
        NavTab(uiStrings.navHome, Icons.Rounded.Shield),
        NavTab(uiStrings.navServers, Icons.Rounded.Dns),
        NavTab(uiStrings.navRouting, Icons.AutoMirrored.Rounded.AltRoute),
        NavTab(uiStrings.navSettings, Icons.Rounded.Tune)
    )

    Scaffold(
        containerColor = SpyColors.ObsidianBg,
        bottomBar = {
            NavigationBar(containerColor = SpyColors.SlateSurface) {
                tabs.forEachIndexed { index, tab ->
                    NavigationBarItem(
                        selected = selectedTab == index,
                        onClick = { selectedTab = index },
                        icon = { Icon(tab.icon, contentDescription = null) },
                        label = { Text(tab.title) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = SpyColors.CyberCyan,
                            selectedTextColor = SpyColors.CyberCyan,
                            indicatorColor = SpyColors.CyberCyan.copy(alpha = 0.14f),
                            unselectedIconColor = SpyColors.TextMuted,
                            unselectedTextColor = SpyColors.TextMuted
                        )
                    )
                }
            }
        }
    ) { innerPadding ->
        androidx.compose.foundation.layout.Box(modifier = Modifier.padding(innerPadding)) {
            when (selectedTab) {
                0 -> HomeScreen(
                    status = vpnStatus,
                    selectedProfile = selectedProfile,
                    routingMode = settings.routingMode,
                    uiStrings = uiStrings,
                    onToggleRoutingMode = { viewModel.toggleSocialVsGlobalMode() },
                    onToggleConnection = onToggleVpn,
                    onOpenNodes = { selectedTab = 1 },
                    onImportClipboard = onImportClipboard,
                    onScanQr = onScanQr,
                    onPingSelected = { viewModel.pingAllProfiles() },
                    onSelectFastest = {
                        viewModel.selectFastestNode {
                            val st = vpnStatus.state
                            if (st == ConnectionState.CONNECTED || st == ConnectionState.RECONNECTING) {
                                SpyVpnService.reload(context)
                            } else {
                                onToggleVpn()
                            }
                        }
                    }
                )
                1 -> ServersScreen(
                    profiles = profiles,
                    subscriptions = subscriptions,
                    selectedProfileId = selectedProfileId,
                    isPinging = isPinging,
                    isSyncingSubs = isSyncingSubs,
                    onSelectProfile = { viewModel.selectProfile(it) },
                    onToggleFavorite = { viewModel.toggleFavorite(it) },
                    onDeleteProfile = { viewModel.deleteProfile(it) },
                    onPingAll = { viewModel.pingAllProfiles() },
                    onSortByLatency = { viewModel.sortByLatency() },
                    onRefreshSubs = { viewModel.refreshAllSubscriptions() },
                    onDeleteSubscription = { viewModel.deleteSubscription(it) },
                    onImportText = { viewModel.importFromText(it) },
                    onAddSubscription = { name, url -> viewModel.addSubscription(name, url) }
                )
                2 -> RoutingScreen(
                    settings = settings,
                    installedApps = installedApps,
                    onLoadApps = { viewModel.loadInstalledAppsIfNeeded() },
                    onSetRoutingMode = { viewModel.setRoutingMode(it) },
                    onSetSplitTunnelMode = { viewModel.setSplitTunnelMode(it) },
                    onTogglePackage = { viewModel.toggleSplitTunnelPackage(it) }
                )
                3 -> SettingsScreen(
                    settings = settings,
                    logs = logs,
                    uiStrings = uiStrings,
                    onUpdateSettings = { viewModel.updateSettings(it) },
                    onSetLanguage = { viewModel.setLanguage(it) },
                    onClearLogs = { viewModel.clearLogs() }
                )
            }
        }
    }
}

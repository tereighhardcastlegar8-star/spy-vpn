package com.spyvpn.android.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import com.spyvpn.android.MainActivity
import com.spyvpn.android.R
import com.spyvpn.android.data.SpyRepository
import com.spyvpn.android.model.AppSettings
import com.spyvpn.android.model.ConnectionState
import com.spyvpn.android.model.ProxyProfile
import com.spyvpn.android.model.RoutingMode
import com.spyvpn.android.model.SplitTunnelMode
import com.spyvpn.android.network.LatencyTester
import com.spyvpn.android.parser.XrayConfigBuilder
import com.spyvpn.android.util.SpyLogger
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import libv2ray.CoreCallbackHandler
import libv2ray.CoreController
import libv2ray.Libv2ray
import java.io.File

class SpyVpnService : VpnService() {

    companion object {
        const val ACTION_START = "com.spyvpn.android.action.START_VPN"
        const val ACTION_STOP = "com.spyvpn.android.action.STOP_VPN"
        const val ACTION_RELOAD = "com.spyvpn.android.action.RELOAD_VPN"
        private const val CHANNEL_ID = "spy_vpn_tunnel_channel"
        private const val NOTIFICATION_ID = 7071
        private const val TAG = "SpyVpnService"

        fun start(context: Context) {
            val intent = Intent(context, SpyVpnService::class.java).apply {
                action = ACTION_START
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun reload(context: Context) {
            val intent = Intent(context, SpyVpnService::class.java).apply {
                action = ACTION_RELOAD
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, SpyVpnService::class.java).apply {
                action = ACTION_STOP
            }
            context.startService(intent)
        }
    }

    private val exceptionHandler = CoroutineExceptionHandler { _, throwable ->
        SpyLogger.e(TAG, "Recovered from coroutine error: ${throwable.message}")
    }
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO + exceptionHandler)

    private lateinit var repository: SpyRepository
    private var coreController: CoreController? = null
    private var tunInterface: ParcelFileDescriptor? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var watchdogJob: Job? = null
    private var statsJob: Job? = null
    private var networkCallback: ConnectivityManager.NetworkCallback? = null

    @Volatile
    private var isStopping = false

    private val coreCallback = object : CoreCallbackHandler {
        override fun onEmitStatus(status: Long, msg: String?): Long {
            if (!msg.isNullOrBlank()) {
                SpyLogger.i("XrayCore", msg)
            }
            return 0L
        }

        override fun shutdown(): Long {
            SpyLogger.i("XrayCore", "Core shutdown callback")
            return 0L
        }

        override fun startup(): Long {
            SpyLogger.i("XrayCore", "Core startup callback (${Libv2ray.checkVersionX()})")
            return 0L
        }
    }

    override fun onCreate() {
        super.onCreate()
        repository = SpyRepository(applicationContext)
        createNotificationChannel()
        registerNetworkMonitor()
        SpyLogger.i(TAG, "Service initialized")
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopTunnelAndSelf()
                return START_NOT_STICKY
            }
            ACTION_RELOAD -> {
                isStopping = false
                startForegroundCompat(getString(R.string.status_reconnecting))
                serviceScope.launch {
                    connectActiveProfile()
                }
                return START_STICKY
            }
            else -> {
                isStopping = false
                startForegroundCompat(getString(R.string.status_connecting))
                serviceScope.launch {
                    connectActiveProfile()
                }
                return START_STICKY
            }
        }
    }

    override fun onRevoke() {
        SpyLogger.w(TAG, "VPN permission revoked by system")
        stopTunnelAndSelf()
        super.onRevoke()
    }

    override fun onDestroy() {
        unregisterNetworkMonitor()
        stopXrayCoreSafely()
        closeTunnelSafely()
        releaseWakeLock()
        serviceScope.cancel()
        VpnStateHolder.updateState(
            state = ConnectionState.DISCONNECTED,
            profileId = null,
            profileName = null,
            endpoint = null,
            error = VpnStateHolder.status.value.lastError
        )
        SpyLogger.i(TAG, "Service destroyed cleanly")
        super.onDestroy()
    }

    private fun ensureCoreInitialized() {
        if (coreController != null) return
        initXrayAssetsAndEnv()
        coreController = Libv2ray.newCoreController(coreCallback)
    }

    private fun initXrayAssetsAndEnv() {
        runCatching {
            val outFile = File(filesDir, "geoip-only-cn-private.dat")
            if (!outFile.exists()) {
                assets.open("geoip-only-cn-private.dat").use { input ->
                    outFile.outputStream().use { output -> input.copyTo(output) }
                }
            }
            Libv2ray.initCoreEnv(filesDir.absolutePath, "")
        }.onFailure { err ->
            SpyLogger.w(TAG, "Asset init warning: ${err.message}")
        }
    }

    private suspend fun pickBestReachableProfile(current: ProxyProfile, settings: AppSettings): ProxyProfile {
        val directPing = LatencyTester.pingTcp(current.address, current.port, timeoutMs = 2000)
        if (directPing != null) {
            SpyLogger.i(TAG, "Server ${current.name} reachable (${directPing}ms)")
            return current
        }
        if (!settings.smartAutoSwitch) return current

        SpyLogger.w(TAG, "Server ${current.name} unreachable; racing backup nodes in parallel...")
        val allProfiles = repository.profilesFlow.firstOrNull().orEmpty().filter { it.id != current.id }
        if (allProfiles.isEmpty()) return current

        val results = kotlinx.coroutines.coroutineScope {
            allProfiles.map { candidate ->
                async(Dispatchers.IO) {
                    candidate to LatencyTester.pingTcp(candidate.address, candidate.port, timeoutMs = 1500)
                }
            }.awaitAll()
        }
        val best = results.filter { it.second != null }.minByOrNull { it.second!! }
        if (best != null) {
            SpyLogger.i(TAG, "Smart Auto-Switch selected ${best.first.name} (${best.second}ms)")
            repository.setSelectedProfileId(best.first.id)
            return best.first
        }
        return current
    }

    private suspend fun connectActiveProfile() {
        if (isStopping) return
        val initialProfile = repository.getSelectedProfileSnapshot()
        val settings = repository.getSettingsSnapshot()

        if (initialProfile == null) {
            SpyLogger.w(TAG, "No profile selected; aborting connection")
            VpnStateHolder.updateState(
                ConnectionState.DISCONNECTED,
                profileId = null,
                profileName = null,
                endpoint = null,
                error = "No node selected"
            )
            stopSelf()
            return
        }

        val profile = pickBestReachableProfile(initialProfile, settings)

        VpnStateHolder.updateState(
            state = ConnectionState.CONNECTING,
            profileId = profile.id,
            profileName = profile.name,
            endpoint = "${profile.address}:${profile.port}"
        )
        SpyLogger.i(TAG, "Connecting to ${profile.name} (${profile.protocol.displayName} @ ${profile.address}:${profile.port}) [${settings.routingMode}]")

        runCatching { ensureCoreInitialized() }.onFailure { err ->
            SpyLogger.e(TAG, "Core init failed: ${err.message}")
            VpnStateHolder.updateState(
                ConnectionState.DISCONNECTED,
                profileId = profile.id,
                profileName = profile.name,
                endpoint = "${profile.address}:${profile.port}",
                error = "Core init failed: ${err.message}"
            )
            stopSelf()
            return
        }

        val established = establishTun(profile, settings)
        val tunFd = tunInterface?.fd ?: -1
        if (!established || tunFd <= 0) {
            VpnStateHolder.updateState(
                ConnectionState.DISCONNECTED,
                profileId = profile.id,
                profileName = profile.name,
                endpoint = "${profile.address}:${profile.port}",
                error = "Failed to establish TUN interface"
            )
            stopSelf()
            return
        }

        val xrayConfig = XrayConfigBuilder.build(profile, settings)
        var startError: String? = null
        val started = runCatching {
            stopXrayCoreSafely()
            coreController?.startLoop(xrayConfig, tunFd)
            true
        }.onFailure { err ->
            startError = err.message ?: err.javaClass.simpleName
            SpyLogger.e(TAG, "Xray startLoop failed: $startError")
        }.getOrDefault(false)

        if (!started || coreController?.isRunning != true) {
            closeTunnelSafely()
            VpnStateHolder.updateState(
                ConnectionState.DISCONNECTED,
                profileId = profile.id,
                profileName = profile.name,
                endpoint = "${profile.address}:${profile.port}",
                error = startError ?: "Xray core failed to start"
            )
            stopSelf()
            return
        }

        acquireWakeLock()
        VpnStateHolder.updateState(
            state = ConnectionState.CONNECTED,
            profileId = profile.id,
            profileName = profile.name,
            endpoint = "${profile.address}:${profile.port}"
        )
        val modeLabel = if (settings.routingMode == RoutingMode.SOCIAL_ONLY) "Social VPN" else "Full VPN"
        updateNotification("${profile.name} • $modeLabel")

        startTrafficMonitor()
        if (settings.autoReconnectWatchdog) {
            startWatchdog(profile, settings)
        }
    }

    @Synchronized
    private fun establishTun(profile: ProxyProfile, settings: AppSettings): Boolean {
        closeTunnelSafely()
        return runCatching {
            val builder = Builder()
                .setSession("Spy VPN - ${profile.name}")
                .setMtu(settings.mtu.coerceIn(1280, 1500))
                .addAddress("10.10.10.2", 30)
                .addDnsServer(settings.primaryDns.ifBlank { "1.1.1.1" })
                .addDnsServer(settings.secondaryDns.ifBlank { "8.8.8.8" })

            if (settings.ipv6Enabled) {
                builder.addAddress("fd00:10:10::2", 126)
                builder.addRoute("::", 0)
            }

            when (settings.routingMode) {
                RoutingMode.GLOBAL, RoutingMode.CUSTOM, RoutingMode.SOCIAL_ONLY -> {
                    builder.addRoute("0.0.0.0", 0)
                }
                RoutingMode.BYPASS_LAN -> {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        builder.addRoute("0.0.0.0", 0)
                        runCatching {
                            builder.excludeRoute(android.net.IpPrefix(java.net.InetAddress.getByName("10.0.0.0"), 8))
                            builder.excludeRoute(android.net.IpPrefix(java.net.InetAddress.getByName("172.16.0.0"), 12))
                            builder.excludeRoute(android.net.IpPrefix(java.net.InetAddress.getByName("192.168.0.0"), 16))
                        }
                    } else {
                        builder.addRoute("0.0.0.0", 0)
                    }
                }
            }

            // Exclude Spy VPN itself so Xray's outbound sockets bypass TUN (prevents routing loops)
            runCatching { builder.addDisallowedApplication(packageName) }

            if (settings.routingMode == RoutingMode.SOCIAL_ONLY && settings.splitTunnelMode == SplitTunnelMode.DISABLED) {
                // Route ONLY WhatsApp, YouTube, Facebook, Instagram, and Telegram through VPN; rest goes Direct
                var addedCount = 0
                com.spyvpn.android.model.SocialAppsPresets.androidPackages.forEach { pkg ->
                    runCatching {
                        packageManager.getPackageInfo(pkg, 0)
                        builder.addAllowedApplication(pkg)
                        addedCount++
                    }
                }
                SpyLogger.i(TAG, "Social-Only TUN active for $addedCount installed social apps")
            } else {
                when (settings.splitTunnelMode) {
                    SplitTunnelMode.BYPASS_SELECTED -> {
                        settings.splitTunnelPackages.forEach { pkg ->
                            if (pkg != packageName) {
                                runCatching { builder.addDisallowedApplication(pkg) }
                            }
                        }
                    }
                    SplitTunnelMode.ONLY_SELECTED -> {
                        settings.splitTunnelPackages.forEach { pkg ->
                            if (pkg != packageName) {
                                runCatching { builder.addAllowedApplication(pkg) }
                            }
                        }
                    }
                    SplitTunnelMode.DISABLED -> Unit
                }
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                builder.setMetered(false)
            }

            tunInterface = builder.establish()
            tunInterface != null
        }.onFailure { err ->
            SpyLogger.e(TAG, "TUN establishment error: ${err.message}")
        }.getOrDefault(false)
    }

    private fun startTrafficMonitor() {
        statsJob?.cancel()
        statsJob = serviceScope.launch {
            var totalRx = 0L
            var totalTx = 0L
            while (isActive && !isStopping) {
                delay(1000L)
                val rawStats = runCatching { coreController?.queryAllOutboundTrafficStats().orEmpty() }.getOrDefault("")
                var deltaRx = 0L
                var deltaTx = 0L
                if (rawStats.isNotBlank()) {
                    // Format: tag,direction,value;tag,direction,value;
                    rawStats.split(";").forEach { entry ->
                        val parts = entry.split(",")
                        if (parts.size == 3 && parts[0] == "proxy") {
                            val value = parts[2].toLongOrNull() ?: 0L
                            when (parts[1]) {
                                "downlink" -> deltaRx += value
                                "uplink" -> deltaTx += value
                            }
                        }
                    }
                }
                totalRx += deltaRx
                totalTx += deltaTx
                VpnStateHolder.updateTraffic(
                    rxSpeed = deltaRx,
                    txSpeed = deltaTx,
                    totalRx = totalRx,
                    totalTx = totalTx
                )
            }
        }
    }

    private fun startWatchdog(profile: ProxyProfile, settings: AppSettings) {
        watchdogJob?.cancel()
        watchdogJob = serviceScope.launch {
            var activeProfile = profile
            var consecutivePingFailures = 0
            val intervalMs = settings.watchdogIntervalSec.coerceIn(10, 60) * 1000L
            while (isActive && !isStopping) {
                delay(intervalMs)
                val running = coreController?.isRunning == true
                val pfdOk = tunInterface?.fileDescriptor?.valid() == true

                if (running && pfdOk) {
                    val latency = LatencyTester.pingTcp(activeProfile.address, activeProfile.port, timeoutMs = 3000)
                    if (latency != null) {
                        consecutivePingFailures = 0
                        continue
                    }
                    consecutivePingFailures++
                    SpyLogger.w(TAG, "Watchdog: probe ${consecutivePingFailures}/3 missed for ${activeProfile.address}")
                    if (consecutivePingFailures < 3) {
                        continue
                    }
                }

                consecutivePingFailures = 0
                SpyLogger.w(TAG, "Watchdog: connection drop confirmed (${activeProfile.address}), reconnecting...")
                VpnStateHolder.updateState(ConnectionState.RECONNECTING)
                VpnStateHolder.incrementReconnectCount()
                updateNotification(getString(R.string.status_reconnecting))
                delay(500L)
                val nextProfile = pickBestReachableProfile(activeProfile, settings)
                activeProfile = nextProfile
                stopXrayCoreSafely()
                if (establishTun(nextProfile, settings)) {
                    val fd = tunInterface?.fd ?: -1
                    val cfg = XrayConfigBuilder.build(nextProfile, settings)
                    runCatching { coreController?.startLoop(cfg, fd) }
                    if (coreController?.isRunning == true) {
                        VpnStateHolder.updateState(
                            ConnectionState.CONNECTED,
                            profileId = nextProfile.id,
                            profileName = nextProfile.name,
                            endpoint = "${nextProfile.address}:${nextProfile.port}"
                        )
                        updateNotification("${nextProfile.name} • ${nextProfile.protocol.displayName}")
                        SpyLogger.i(TAG, "Watchdog recovered tunnel (${nextProfile.name})")
                    }
                }
            }
        }
    }

    private fun registerNetworkMonitor() {
        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
        val request = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                val caps = cm.getNetworkCapabilities(network)
                val type = when {
                    caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true -> "Wi-Fi"
                    caps?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true -> "Cellular"
                    caps?.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) == true -> "Ethernet"
                    else -> "Active"
                }
                VpnStateHolder.updateNetworkType(type)
                SpyLogger.i(TAG, "Underlying network available: $type")
            }

            override fun onLost(network: Network) {
                SpyLogger.w(TAG, "Underlying network lost; watchdog monitoring")
            }
        }
        networkCallback = callback
        runCatching { cm.registerNetworkCallback(request, callback) }
    }

    private fun unregisterNetworkMonitor() {
        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
        networkCallback?.let { runCatching { cm.unregisterNetworkCallback(it) } }
        networkCallback = null
    }

    private fun stopTunnelAndSelf() {
        isStopping = true
        VpnStateHolder.updateState(ConnectionState.DISCONNECTING)
        watchdogJob?.cancel()
        statsJob?.cancel()
        stopXrayCoreSafely()
        closeTunnelSafely()
        releaseWakeLock()
        VpnStateHolder.updateState(ConnectionState.DISCONNECTED, profileId = null, profileName = null, endpoint = null)
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    @Synchronized
    private fun stopXrayCoreSafely() {
        runCatching {
            if (coreController?.isRunning == true) {
                coreController?.stopLoop()
            }
        }.onFailure { err ->
            SpyLogger.w(TAG, "stopLoop warning: ${err.message}")
        }
    }

    @Synchronized
    private fun closeTunnelSafely() {
        runCatching { tunInterface?.close() }
        tunInterface = null
    }

    private fun acquireWakeLock() {
        if (wakeLock?.isHeld == true) return
        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "SpyVPN::TunnelWakeLock").apply {
            setReferenceCounted(false)
            acquire(6 * 60 * 60 * 1000L)
        }
    }

    private fun releaseWakeLock() {
        runCatching {
            if (wakeLock?.isHeld == true) wakeLock?.release()
        }
        wakeLock = null
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Spy VPN Tunnel",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Persistent notification for Spy VPN stability"
                setShowBadge(false)
            }
            val nm = getSystemService(NotificationManager::class.java)
            nm?.createNotificationChannel(channel)
        }
    }

    private fun startForegroundCompat(contentText: String) {
        val notification = buildNotification(contentText)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun updateNotification(contentText: String) {
        val nm = getSystemService(NotificationManager::class.java)
        nm?.notify(NOTIFICATION_ID, buildNotification(contentText))
    }

    private fun buildNotification(contentText: String): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val disconnectIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, SpyVpnService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_vpn_notification)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(contentText)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openIntent)
            .addAction(0, getString(R.string.disconnect), disconnectIntent)
            .build()
    }
}

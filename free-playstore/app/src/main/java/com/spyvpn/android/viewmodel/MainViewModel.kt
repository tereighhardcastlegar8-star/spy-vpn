package com.spyvpn.android.viewmodel

import android.app.Application
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.spyvpn.android.data.SpyRepository
import com.spyvpn.android.model.AppLanguage
import com.spyvpn.android.model.AppSettings
import com.spyvpn.android.model.ProxyProfile
import com.spyvpn.android.model.RoutingMode
import com.spyvpn.android.model.SplitTunnelMode
import com.spyvpn.android.model.Subscription
import com.spyvpn.android.model.VpnRuntimeStatus
import com.spyvpn.android.network.LatencyTester
import com.spyvpn.android.network.SubscriptionFetcher
import com.spyvpn.android.parser.ProxyUriParser
import com.spyvpn.android.service.VpnStateHolder
import com.spyvpn.android.util.LogEntry
import com.spyvpn.android.util.SpyLogger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class InstalledAppInfo(
    val packageName: String,
    val label: String,
    val isSystem: Boolean
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = SpyRepository(application.applicationContext)

    val profiles: StateFlow<List<ProxyProfile>> = repository.profilesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val subscriptions: StateFlow<List<Subscription>> = repository.subscriptionsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val selectedProfileId: StateFlow<String?> = repository.selectedProfileIdFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val selectedProfile: StateFlow<ProxyProfile?> = combine(profiles, selectedProfileId) { list, id ->
        list.firstOrNull { it.id == id } ?: list.firstOrNull()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val settings: StateFlow<AppSettings> = repository.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppSettings())

    val vpnStatus: StateFlow<VpnRuntimeStatus> = VpnStateHolder.status
    val logs: StateFlow<List<LogEntry>> = SpyLogger.logs

    private val _isPinging = MutableStateFlow(false)
    val isPinging: StateFlow<Boolean> = _isPinging.asStateFlow()

    private val _isSyncingSubs = MutableStateFlow(false)
    val isSyncingSubs: StateFlow<Boolean> = _isSyncingSubs.asStateFlow()

    private val _installedApps = MutableStateFlow<List<InstalledAppInfo>>(emptyList())
    val installedApps: StateFlow<List<InstalledAppInfo>> = _installedApps.asStateFlow()

    private val _toastEvents = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val toastEvents = _toastEvents.asSharedFlow()

    init {
        viewModelScope.launch {
            syncFreeVpsServers(silent = true)
        }
    }

    fun syncFreeVpsServers(silent: Boolean = false) {
        val url = com.spyvpn.android.network.VpsConfig.DEFAULT_VPS_SUB_URL
        if (url.isBlank()) return
        viewModelScope.launch {
            if (!silent) _isSyncingSubs.value = true
            runCatching {
                val existingSub = repository.subscriptionsFlow.firstOrNull()
                    ?.firstOrNull { it.url == url }
                val targetSub = existingSub ?: Subscription(
                    name = com.spyvpn.android.network.VpsConfig.DEFAULT_VPS_SUB_NAME,
                    url = url
                )
                SubscriptionFetcher.fetch(targetSub).onSuccess { fetched ->
                    if (fetched.profiles.isNotEmpty()) {
                        val curSubs = repository.subscriptionsFlow.firstOrNull().orEmpty()
                        val updatedSubs = if (existingSub != null) {
                            curSubs.map { if (it.id == existingSub.id) fetched.subscription else it }
                        } else {
                            curSubs + fetched.subscription
                        }
                        val curProfiles = repository.profilesFlow.firstOrNull().orEmpty()
                        val updatedProfiles = curProfiles.filterNot { it.subscriptionId == targetSub.id } + fetched.profiles
                        repository.saveSubscriptions(updatedSubs)
                        repository.saveProfiles(updatedProfiles)
                        val curSelected = repository.selectedProfileIdFlow.firstOrNull()
                        if (curSelected == null || updatedProfiles.none { it.id == curSelected }) {
                            repository.setSelectedProfileId(fetched.profiles.first().id)
                        }
                        if (!silent) {
                            _toastEvents.tryEmit("Synced ${fetched.profiles.size} VPS server(s)")
                        }
                    }
                }.onFailure { err ->
                    if (!silent) _toastEvents.tryEmit("Sync VPS failed: ${err.message}")
                }
            }
            if (!silent) _isSyncingSubs.value = false
        }
    }

    fun selectProfile(profileId: String) {
        viewModelScope.launch {
            repository.setSelectedProfileId(profileId)
        }
    }

    fun toggleFavorite(profileId: String) {
        viewModelScope.launch {
            val updated = profiles.value.map {
                if (it.id == profileId) it.copy(isFavorite = !it.isFavorite) else it
            }
            repository.saveProfiles(updated)
        }
    }

    fun deleteProfile(profileId: String) {
        viewModelScope.launch {
            val updated = profiles.value.filterNot { it.id == profileId }
            repository.saveProfiles(updated)
            if (selectedProfileId.value == profileId) {
                repository.setSelectedProfileId(updated.firstOrNull()?.id)
            }
        }
    }

    fun importFromText(rawText: String) {
        viewModelScope.launch {
            val trimmed = rawText.trim()
            if (trimmed.startsWith("http://", ignoreCase = true) ||
                trimmed.startsWith("https://", ignoreCase = true)
            ) {
                addSubscription(name = "Spy Sub ${subscriptions.value.size + 1}", url = trimmed)
                return@launch
            }

            val parsed = ProxyUriParser.parseSubscriptionPayload(trimmed)
            if (parsed.isEmpty()) {
                _toastEvents.tryEmit("No valid proxy links found")
                return@launch
            }

            val merged = profiles.value + parsed
            repository.saveProfiles(merged)
            if (selectedProfileId.value == null) {
                repository.setSelectedProfileId(parsed.first().id)
            }
            SpyLogger.i("Import", "Imported ${parsed.size} node(s)")
            _toastEvents.tryEmit("Imported ${parsed.size} node(s)")
        }
    }

    fun addSubscription(name: String, url: String) {
        val cleanUrl = url.trim()
        if (!cleanUrl.startsWith("http://") && !cleanUrl.startsWith("https://")) {
            _toastEvents.tryEmit("Invalid subscription URL")
            return
        }
        viewModelScope.launch {
            _isSyncingSubs.value = true
            val newSub = Subscription(
                name = name.ifBlank { "Subscription ${subscriptions.value.size + 1}" },
                url = cleanUrl
            )
            val result = SubscriptionFetcher.fetch(newSub)
            result.onSuccess { fetched ->
                val updatedSubs = subscriptions.value + fetched.subscription
                val updatedProfiles = profiles.value + fetched.profiles
                repository.saveSubscriptions(updatedSubs)
                repository.saveProfiles(updatedProfiles)
                if (selectedProfileId.value == null) {
                    repository.setSelectedProfileId(fetched.profiles.firstOrNull()?.id)
                }
                _toastEvents.tryEmit("Added ${fetched.profiles.size} nodes from ${fetched.subscription.name}")
            }.onFailure { err ->
                _toastEvents.tryEmit("Sync failed: ${err.message}")
            }
            _isSyncingSubs.value = false
        }
    }

    fun refreshAllSubscriptions() {
        val currentSubs = subscriptions.value
        if (currentSubs.isEmpty()) {
            _toastEvents.tryEmit("No subscriptions to sync")
            return
        }
        viewModelScope.launch {
            _isSyncingSubs.value = true
            var updatedProfiles = profiles.value
            val updatedSubs = currentSubs.toMutableList()

            currentSubs.forEachIndexed { index, sub ->
                SubscriptionFetcher.fetch(sub).onSuccess { fetched ->
                    updatedSubs[index] = fetched.subscription
                    updatedProfiles = updatedProfiles.filterNot { it.subscriptionId == sub.id } + fetched.profiles
                }
            }
            repository.saveSubscriptions(updatedSubs)
            repository.saveProfiles(updatedProfiles)
            _isSyncingSubs.value = false
            _toastEvents.tryEmit("Subscriptions synced")
        }
    }

    fun deleteSubscription(subId: String) {
        viewModelScope.launch {
            val updatedSubs = subscriptions.value.filterNot { it.id == subId }
            val updatedProfiles = profiles.value.filterNot { it.subscriptionId == subId }
            repository.saveSubscriptions(updatedSubs)
            repository.saveProfiles(updatedProfiles)
            if (updatedProfiles.none { it.id == selectedProfileId.value }) {
                repository.setSelectedProfileId(updatedProfiles.firstOrNull()?.id)
            }
        }
    }

    fun pingAllProfiles() {
        val current = profiles.value
        if (current.isEmpty() || _isPinging.value) return
        viewModelScope.launch {
            _isPinging.value = true
            val map = current.associateBy { it.id }.toMutableMap()
            LatencyTester.pingAll(current) { id, latency ->
                map[id]?.let { old ->
                    map[id] = old.copy(latencyMs = latency, lastTestedAt = System.currentTimeMillis())
                }
            }
            repository.saveProfiles(current.mapNotNull { map[it.id] })
            _isPinging.value = false
        }
    }

    fun sortByLatency() {
        viewModelScope.launch {
            val sorted = profiles.value.sortedWith(
                compareByDescending<ProxyProfile> { it.isFavorite }
                    .thenBy { it.latencyMs ?: Long.MAX_VALUE }
            )
            repository.saveProfiles(sorted)
        }
    }

    fun selectFastestNode(onSelected: () -> Unit) {
        val current = profiles.value
        if (current.isEmpty() || _isPinging.value) return
        viewModelScope.launch {
            _isPinging.value = true
            val map = current.associateBy { it.id }.toMutableMap()
            LatencyTester.pingAll(current, concurrency = 12) { id, latency ->
                map[id]?.let { old ->
                    map[id] = old.copy(latencyMs = latency, lastTestedAt = System.currentTimeMillis())
                }
            }
            val updated = current.mapNotNull { map[it.id] }.sortedWith(
                compareBy<ProxyProfile> { it.latencyMs ?: Long.MAX_VALUE }
            )
            repository.saveProfiles(updated)
            val best = updated.firstOrNull { it.latencyMs != null }
            _isPinging.value = false
            if (best != null) {
                repository.setSelectedProfileId(best.id)
                _toastEvents.tryEmit("Fastest: ${best.name} (${best.latencyMs}ms)")
                onSelected()
            } else {
                _toastEvents.tryEmit("No reachable servers found")
            }
        }
    }

    fun updateSettings(transform: (AppSettings) -> AppSettings) {
        viewModelScope.launch {
            repository.saveSettings(transform(settings.value))
        }
    }

    fun setRoutingMode(mode: RoutingMode) {
        viewModelScope.launch {
            repository.saveSettings(settings.value.copy(routingMode = mode))
            val st = vpnStatus.value.state
            if (st == com.spyvpn.android.model.ConnectionState.CONNECTED ||
                st == com.spyvpn.android.model.ConnectionState.RECONNECTING
            ) {
                com.spyvpn.android.service.SpyVpnService.reload(getApplication())
            }
        }
    }

    fun toggleSocialVsGlobalMode() {
        val next = if (settings.value.routingMode == RoutingMode.SOCIAL_ONLY) {
            RoutingMode.GLOBAL
        } else {
            RoutingMode.SOCIAL_ONLY
        }
        setRoutingMode(next)
    }

    fun setSplitTunnelMode(mode: SplitTunnelMode) = updateSettings { it.copy(splitTunnelMode = mode) }
    fun setLanguage(lang: AppLanguage) = updateSettings { it.copy(language = lang) }

    fun toggleSplitTunnelPackage(pkg: String) {
        updateSettings { current ->
            val next = current.splitTunnelPackages.toMutableSet()
            if (next.contains(pkg)) next.remove(pkg) else next.add(pkg)
            current.copy(splitTunnelPackages = next)
        }
    }

    fun loadInstalledAppsIfNeeded() {
        if (_installedApps.value.isNotEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            val pm = getApplication<Application>().packageManager
            val selfPkg = getApplication<Application>().packageName
            val apps = pm.getInstalledApplications(PackageManager.GET_META_DATA)
                .filter { it.packageName != selfPkg }
                .map { info ->
                    InstalledAppInfo(
                        packageName = info.packageName,
                        label = pm.getApplicationLabel(info).toString(),
                        isSystem = (info.flags and ApplicationInfo.FLAG_SYSTEM) != 0
                    )
                }
                .sortedWith(compareBy<InstalledAppInfo> { it.isSystem }.thenBy { it.label.lowercase() })
            _installedApps.value = apps
        }
    }

    fun clearLogs() = SpyLogger.clear()
}

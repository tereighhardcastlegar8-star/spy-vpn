package com.spyvpn.android.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.spyvpn.android.model.AppSettings
import com.spyvpn.android.model.ProxyProfile
import com.spyvpn.android.model.Subscription
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.spyDataStore: DataStore<Preferences> by preferencesDataStore(name = "spy_vpn_prefs")

class SpyRepository(private val context: Context) {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private object Keys {
        val PROFILES = stringPreferencesKey("profiles_json")
        val SUBSCRIPTIONS = stringPreferencesKey("subscriptions_json")
        val SELECTED_PROFILE_ID = stringPreferencesKey("selected_profile_id")
        val SETTINGS = stringPreferencesKey("settings_json")
    }

    val profilesFlow: Flow<List<ProxyProfile>> = context.spyDataStore.data.map { prefs ->
        prefs[Keys.PROFILES]?.let { raw ->
            runCatching { json.decodeFromString<List<ProxyProfile>>(raw) }.getOrNull()
        } ?: emptyList()
    }

    val subscriptionsFlow: Flow<List<Subscription>> = context.spyDataStore.data.map { prefs ->
        prefs[Keys.SUBSCRIPTIONS]?.let { raw ->
            runCatching { json.decodeFromString<List<Subscription>>(raw) }.getOrNull()
        } ?: emptyList()
    }

    val selectedProfileIdFlow: Flow<String?> = context.spyDataStore.data.map { prefs ->
        prefs[Keys.SELECTED_PROFILE_ID]
    }

    val settingsFlow: Flow<AppSettings> = context.spyDataStore.data.map { prefs ->
        prefs[Keys.SETTINGS]?.let { raw ->
            runCatching { json.decodeFromString<AppSettings>(raw) }.getOrNull()
        } ?: AppSettings()
    }

    suspend fun saveProfiles(profiles: List<ProxyProfile>) {
        context.spyDataStore.edit { prefs ->
            prefs[Keys.PROFILES] = json.encodeToString(profiles)
        }
    }

    suspend fun saveSubscriptions(subscriptions: List<Subscription>) {
        context.spyDataStore.edit { prefs ->
            prefs[Keys.SUBSCRIPTIONS] = json.encodeToString(subscriptions)
        }
    }

    suspend fun setSelectedProfileId(id: String?) {
        context.spyDataStore.edit { prefs ->
            if (id == null) prefs.remove(Keys.SELECTED_PROFILE_ID)
            else prefs[Keys.SELECTED_PROFILE_ID] = id
        }
    }

    suspend fun saveSettings(settings: AppSettings) {
        context.spyDataStore.edit { prefs ->
            prefs[Keys.SETTINGS] = json.encodeToString(settings)
        }
    }

    suspend fun getSelectedProfileSnapshot(): ProxyProfile? {
        val id = selectedProfileIdFlow.first() ?: return profilesFlow.first().firstOrNull()
        return profilesFlow.first().firstOrNull { it.id == id }
    }

    suspend fun getSettingsSnapshot(): AppSettings = settingsFlow.first()
}

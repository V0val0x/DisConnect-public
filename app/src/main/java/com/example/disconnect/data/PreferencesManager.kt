package com.example.disconnect.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "disconnect_prefs")

class PreferencesManager(private val context: Context) {

    companion object {
        private val KEY_SERVER_IP         = stringPreferencesKey("server_ip")
        private val KEY_CHILD_ID          = stringPreferencesKey("child_id")
        private val KEY_CHILD_LIST        = stringPreferencesKey("child_list") // comma-separated IDs
        private val KEY_APP_MODE          = stringPreferencesKey("app_mode")   // "parent" | "child" | ""
        private val KEY_ONBOARDED         = booleanPreferencesKey("onboarded")
        private val KEY_MONITORING_ACTIVE = booleanPreferencesKey("monitoring_active")
        private val KEY_PARENT_PIN        = stringPreferencesKey("parent_pin") // "" = no PIN set
        private val KEY_FAMILY_DNS        = booleanPreferencesKey("family_dns") // F7

        const val DEFAULT_SERVER_IP = "10.0.2.2"
        const val DEFAULT_CHILD_ID  = "child_001"
    }

    val serverIpFlow: Flow<String> = context.dataStore.data
        .map { it[KEY_SERVER_IP] ?: DEFAULT_SERVER_IP }

    val childIdFlow: Flow<String> = context.dataStore.data
        .map { it[KEY_CHILD_ID] ?: DEFAULT_CHILD_ID }

    /** Список всех добавленных детей. Fallback на childId для обратной совместимости. */
    val childListFlow: Flow<List<String>> = context.dataStore.data.map { prefs ->
        val raw = prefs[KEY_CHILD_LIST] ?: prefs[KEY_CHILD_ID] ?: DEFAULT_CHILD_ID
        raw.split(",").map { it.trim() }.filter { it.isNotBlank() }.distinct()
    }

    val appModeFlow: Flow<String> = context.dataStore.data
        .map { it[KEY_APP_MODE] ?: "" }

    val onboardedFlow: Flow<Boolean> = context.dataStore.data
        .map { it[KEY_ONBOARDED] ?: false }

    val monitoringActiveFlow: Flow<Boolean> = context.dataStore.data
        .map { it[KEY_MONITORING_ACTIVE] ?: false }

    val parentPinFlow: Flow<String> = context.dataStore.data
        .map { it[KEY_PARENT_PIN] ?: "" }

    // F7 — Family-safe DNS toggle
    val familyDnsFlow: Flow<Boolean> = context.dataStore.data
        .map { it[KEY_FAMILY_DNS] ?: false }

    suspend fun setFamilyDns(enabled: Boolean) {
        context.dataStore.edit { it[KEY_FAMILY_DNS] = enabled }
    }

    suspend fun addChild(id: String) {
        context.dataStore.edit { prefs ->
            val current = (prefs[KEY_CHILD_LIST] ?: prefs[KEY_CHILD_ID] ?: DEFAULT_CHILD_ID)
                .split(",").map { it.trim() }.filter { it.isNotBlank() }.toMutableSet()
            current.add(id.trim())
            prefs[KEY_CHILD_LIST] = current.joinToString(",")
        }
    }

    suspend fun setParentPin(pin: String) {
        context.dataStore.edit { it[KEY_PARENT_PIN] = pin.trim() }
    }

    suspend fun setMonitoringActive(active: Boolean) {
        context.dataStore.edit { it[KEY_MONITORING_ACTIVE] = active }
    }

    suspend fun saveOnboarding(serverIp: String, childId: String, mode: String) {
        context.dataStore.edit { prefs ->
            prefs[KEY_SERVER_IP] = serverIp.trim()
            prefs[KEY_CHILD_ID]  = childId.trim()
            prefs[KEY_APP_MODE]  = mode
            prefs[KEY_ONBOARDED] = true
        }
    }

    suspend fun updateServerIp(ip: String) {
        context.dataStore.edit { it[KEY_SERVER_IP] = ip.trim() }
    }

    suspend fun clearAll() {
        context.dataStore.edit { it.clear() }
    }
}

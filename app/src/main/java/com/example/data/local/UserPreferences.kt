package com.example.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "tasklock_prefs")

class UserPreferences(private val context: Context) {
    private val themeModeKey = stringPreferencesKey("theme_mode")
    private val seenWelcomeKey = booleanPreferencesKey("seen_welcome")
    private val consentPhotoAiKey = booleanPreferencesKey("consent_photo_ai")

    val themeMode: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[themeModeKey] ?: "DARK"
    }

    val seenWelcome: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[seenWelcomeKey] ?: false
    }

    val consentPhotoAi: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[consentPhotoAiKey] ?: false
    }

    suspend fun setThemeMode(mode: String) {
        context.dataStore.edit { it[themeModeKey] = mode }
    }

    suspend fun setSeenWelcome(seen: Boolean) {
        context.dataStore.edit { it[seenWelcomeKey] = seen }
    }

    suspend fun setConsentPhotoAi(accepted: Boolean) {
        context.dataStore.edit { it[consentPhotoAiKey] = accepted }
    }
}

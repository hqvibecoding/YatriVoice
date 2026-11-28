package com.example.core

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.yatriDataStore: DataStore<Preferences> by preferencesDataStore(name = "yatriv_prefs")

class SessionPreferences(private val context: Context) {

    val isDarkTheme: Flow<Boolean> = context.yatriDataStore.data.map { prefs ->
        prefs[KEY_DARK_THEME] ?: true // Dark theme default per user preference
    }

    val preferredLanguage: Flow<String> = context.yatriDataStore.data.map { prefs ->
        prefs[KEY_LANGUAGE] ?: "en"
    }

    val lastUserId: Flow<String?> = context.yatriDataStore.data.map { prefs ->
        prefs[KEY_LAST_USER_ID]
    }

    val pendingDisplayName: Flow<String?> = context.yatriDataStore.data.map { prefs ->
        prefs[KEY_PENDING_DISPLAY_NAME]
    }

    suspend fun setDarkTheme(enabled: Boolean) {
        context.yatriDataStore.edit { it[KEY_DARK_THEME] = enabled }
    }

    suspend fun setPreferredLanguage(langCode: String) {
        context.yatriDataStore.edit { it[KEY_LANGUAGE] = langCode }
    }

    suspend fun setLastUserId(uid: String) {
        context.yatriDataStore.edit { it[KEY_LAST_USER_ID] = uid }
    }

    suspend fun savePendingDisplayName(name: String) {
        val clean = name.trim().take(80)
        if (clean.isNotBlank()) {
            context.yatriDataStore.edit { it[KEY_PENDING_DISPLAY_NAME] = clean }
        }
    }

    suspend fun clearPendingDisplayName() {
        context.yatriDataStore.edit { it.remove(KEY_PENDING_DISPLAY_NAME) }
    }

    suspend fun clearSessionCache() {
        context.yatriDataStore.edit { prefs ->
            val keepTheme = prefs[KEY_DARK_THEME] ?: true
            prefs.clear()
            prefs[KEY_DARK_THEME] = keepTheme
        }
    }

    private companion object {
        val KEY_DARK_THEME = booleanPreferencesKey("dark_theme")
        val KEY_LANGUAGE = stringPreferencesKey("preferred_language")
        val KEY_LAST_USER_ID = stringPreferencesKey("last_user_id")
        val KEY_PENDING_DISPLAY_NAME = stringPreferencesKey("pending_display_name")
    }
}

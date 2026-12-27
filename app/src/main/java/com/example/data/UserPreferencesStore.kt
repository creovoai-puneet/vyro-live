package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.vyroDataStore: DataStore<Preferences> by preferencesDataStore(name = "vyro_prefs")

data class VyroPrefs(
    val darkTheme: Boolean = true,
    val onboardingDone: Boolean = false,
    val languageCode: String = "en",
    val restrictedMode: Boolean = false,
)

class UserPreferencesStore(private val context: Context) {
    private object Keys {
        val DARK_THEME = booleanPreferencesKey("dark_theme")
        val ONBOARDING_DONE = booleanPreferencesKey("onboarding_done")
        val LANGUAGE_CODE = stringPreferencesKey("language_code")
        val RESTRICTED_MODE = booleanPreferencesKey("restricted_mode")
    }

    val prefsFlow: Flow<VyroPrefs> = context.applicationContext.vyroDataStore.data.map { p ->
        VyroPrefs(
            darkTheme = p[Keys.DARK_THEME] ?: true,
            onboardingDone = p[Keys.ONBOARDING_DONE] ?: false,
            languageCode = p[Keys.LANGUAGE_CODE] ?: "en",
            restrictedMode = p[Keys.RESTRICTED_MODE] ?: false,
        )
    }

    suspend fun setDarkTheme(enabled: Boolean) {
        context.applicationContext.vyroDataStore.edit { it[Keys.DARK_THEME] = enabled }
    }

    suspend fun setOnboardingDone(done: Boolean) {
        context.applicationContext.vyroDataStore.edit { it[Keys.ONBOARDING_DONE] = done }
    }

    suspend fun setLanguageCode(code: String) {
        val allowed = VyroConstants.LANGUAGES.any { it.code == code }
        if (!allowed) return
        context.applicationContext.vyroDataStore.edit { it[Keys.LANGUAGE_CODE] = code }
    }

    suspend fun setRestrictedMode(enabled: Boolean) {
        context.applicationContext.vyroDataStore.edit { it[Keys.RESTRICTED_MODE] = enabled }
    }
}

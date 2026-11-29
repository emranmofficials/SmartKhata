package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.localization.AppLanguage
import com.example.ui.theme.AppThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.smartKhataDataStore: DataStore<Preferences> by preferencesDataStore(name = "smartkhata_prefs")

data class AppPreferences(
    val language: AppLanguage = AppLanguage.BANGLA,
    val themeMode: AppThemeMode = AppThemeMode.LIGHT,
    val onboardingCompleted: Boolean = false,
    val lastSyncedMillis: Long = 0L,
    val lowStockAlertsEnabled: Boolean = true,
    val dueRemindersEnabled: Boolean = true
)

class PreferencesRepository(private val context: Context) {

    private object Keys {
        val LANGUAGE = stringPreferencesKey("language")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val ONBOARDING_DONE = booleanPreferencesKey("onboarding_done")
        val LAST_SYNCED_MILLIS = longPreferencesKey("last_synced_millis")
        val LOW_STOCK_ALERTS = booleanPreferencesKey("low_stock_alerts")
        val DUE_REMINDERS = booleanPreferencesKey("due_reminders")
    }

    val preferencesFlow: Flow<AppPreferences> = context.applicationContext.smartKhataDataStore.data.map { prefs ->
        val lang = if (prefs[Keys.LANGUAGE] == AppLanguage.ENGLISH.code) AppLanguage.ENGLISH else AppLanguage.BANGLA
        val theme = when (prefs[Keys.THEME_MODE]) {
            AppThemeMode.DARK.name -> AppThemeMode.DARK
            AppThemeMode.SYSTEM.name -> AppThemeMode.SYSTEM
            else -> AppThemeMode.LIGHT
        }
        AppPreferences(
            language = lang,
            themeMode = theme,
            onboardingCompleted = prefs[Keys.ONBOARDING_DONE] ?: false,
            lastSyncedMillis = prefs[Keys.LAST_SYNCED_MILLIS] ?: 0L,
            lowStockAlertsEnabled = prefs[Keys.LOW_STOCK_ALERTS] ?: true,
            dueRemindersEnabled = prefs[Keys.DUE_REMINDERS] ?: true
        )
    }

    suspend fun setLanguage(language: AppLanguage) {
        context.applicationContext.smartKhataDataStore.edit { it[Keys.LANGUAGE] = language.code }
    }

    suspend fun setThemeMode(themeMode: AppThemeMode) {
        context.applicationContext.smartKhataDataStore.edit { it[Keys.THEME_MODE] = themeMode.name }
    }

    suspend fun setOnboardingCompleted(done: Boolean) {
        context.applicationContext.smartKhataDataStore.edit { it[Keys.ONBOARDING_DONE] = done }
    }

    suspend fun setLastSyncedMillis(millis: Long) {
        context.applicationContext.smartKhataDataStore.edit { it[Keys.LAST_SYNCED_MILLIS] = millis }
    }

    suspend fun setLowStockAlertsEnabled(enabled: Boolean) {
        context.applicationContext.smartKhataDataStore.edit { it[Keys.LOW_STOCK_ALERTS] = enabled }
    }

    suspend fun setDueRemindersEnabled(enabled: Boolean) {
        context.applicationContext.smartKhataDataStore.edit { it[Keys.DUE_REMINDERS] = enabled }
    }
}

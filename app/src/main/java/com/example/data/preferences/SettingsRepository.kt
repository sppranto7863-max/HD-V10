package com.example.data.preferences

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "hd_trading_settings")

data class UserSettings(
    val activeSymbol: String = "BTCUSDT",
    val activeTimeframe: String = "1m",
    val observationTargetSeconds: Long = 120L, // 2 minutes initial minimum, up to 300s (5m)
    val autoVoiceEnabled: Boolean = true,
    val saveCapturedScreenshots: Boolean = true,
    val customWebSocketUrl: String = "",
    val overlayBadgeSizeDp: Int = 42,
    val continuousObservationMode: Boolean = true
)

class SettingsRepository(private val context: Context) {

    private object Keys {
        val ACTIVE_SYMBOL = stringPreferencesKey("active_symbol")
        val ACTIVE_TIMEFRAME = stringPreferencesKey("active_timeframe")
        val OBS_TARGET_SECONDS = longPreferencesKey("obs_target_seconds")
        val AUTO_VOICE = booleanPreferencesKey("auto_voice")
        val SAVE_SCREENSHOTS = booleanPreferencesKey("save_screenshots")
        val CUSTOM_WS_URL = stringPreferencesKey("custom_ws_url")
        val OVERLAY_BADGE_SIZE = intPreferencesKey("overlay_badge_size")
        val CONTINUOUS_OBS = booleanPreferencesKey("continuous_obs")
    }

    val settingsFlow: Flow<UserSettings> = context.dataStore.data.map { prefs ->
        UserSettings(
            activeSymbol = prefs[Keys.ACTIVE_SYMBOL] ?: "BTCUSDT",
            activeTimeframe = prefs[Keys.ACTIVE_TIMEFRAME] ?: "1m",
            observationTargetSeconds = prefs[Keys.OBS_TARGET_SECONDS] ?: 120L,
            autoVoiceEnabled = prefs[Keys.AUTO_VOICE] ?: true,
            saveCapturedScreenshots = prefs[Keys.SAVE_SCREENSHOTS] ?: true,
            customWebSocketUrl = prefs[Keys.CUSTOM_WS_URL] ?: "",
            overlayBadgeSizeDp = prefs[Keys.OVERLAY_BADGE_SIZE] ?: 42,
            continuousObservationMode = prefs[Keys.CONTINUOUS_OBS] ?: true
        )
    }

    suspend fun updateSymbol(symbol: String) {
        context.dataStore.edit { it[Keys.ACTIVE_SYMBOL] = symbol.uppercase().trim() }
    }

    suspend fun updateTimeframe(timeframe: String) {
        context.dataStore.edit { it[Keys.ACTIVE_TIMEFRAME] = timeframe.lowercase().trim() }
    }

    suspend fun updateObservationTargetSeconds(seconds: Long) {
        context.dataStore.edit { it[Keys.OBS_TARGET_SECONDS] = seconds.coerceIn(120L, 300L) }
    }

    suspend fun updateAutoVoice(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_VOICE] = enabled }
    }

    suspend fun updateSaveScreenshots(enabled: Boolean) {
        context.dataStore.edit { it[Keys.SAVE_SCREENSHOTS] = enabled }
    }

    suspend fun updateCustomWebSocketUrl(url: String) {
        context.dataStore.edit { it[Keys.CUSTOM_WS_URL] = url.trim() }
    }

    suspend fun updateOverlayBadgeSize(dp: Int) {
        context.dataStore.edit { it[Keys.OVERLAY_BADGE_SIZE] = dp.coerceIn(34, 64) }
    }

    suspend fun updateContinuousObservation(enabled: Boolean) {
        context.dataStore.edit { it[Keys.CONTINUOUS_OBS] = enabled }
    }
}

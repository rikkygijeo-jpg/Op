package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.JarvisSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.jarvisDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "jarvis_preferences"
)

class SettingsRepository(private val context: Context) {

    private object Keys {
        val HANDS_FREE_ENABLED = booleanPreferencesKey("hands_free_enabled")
        val REQUIRE_WAKE_WORD = booleanPreferencesKey("require_wake_word")
        val AUTO_SPEAK_ENABLED = booleanPreferencesKey("auto_speak_enabled")
        val SPEECH_RATE = floatPreferencesKey("speech_rate")
    }

    val settingsFlow: Flow<JarvisSettings> = context.jarvisDataStore.data.map { prefs ->
        JarvisSettings(
            handsFreeEnabled = prefs[Keys.HANDS_FREE_ENABLED] ?: true,
            requireWakeWord = prefs[Keys.REQUIRE_WAKE_WORD] ?: false,
            autoSpeakEnabled = prefs[Keys.AUTO_SPEAK_ENABLED] ?: true,
            speechRate = prefs[Keys.SPEECH_RATE] ?: 1.05f
        )
    }

    suspend fun setHandsFreeEnabled(enabled: Boolean) {
        context.jarvisDataStore.edit { it[Keys.HANDS_FREE_ENABLED] = enabled }
    }

    suspend fun setRequireWakeWord(required: Boolean) {
        context.jarvisDataStore.edit { it[Keys.REQUIRE_WAKE_WORD] = required }
    }

    suspend fun setAutoSpeakEnabled(enabled: Boolean) {
        context.jarvisDataStore.edit { it[Keys.AUTO_SPEAK_ENABLED] = enabled }
    }

    suspend fun setSpeechRate(rate: Float) {
        context.jarvisDataStore.edit { it[Keys.SPEECH_RATE] = rate.coerceIn(0.75f, 1.5f) }
    }
}

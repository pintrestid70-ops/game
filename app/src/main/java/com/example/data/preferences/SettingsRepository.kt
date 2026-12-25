package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.AppSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.sightlineDataStore: DataStore<Preferences> by preferencesDataStore(name = "sightline_settings")

class SettingsRepository(private val context: Context) {

    private object Keys {
        val BLOOD_EFFECTS = booleanPreferencesKey("blood_effects")
        val SOUND_ENABLED = booleanPreferencesKey("sound_enabled")
        val HAPTICS_ENABLED = booleanPreferencesKey("haptics_enabled")
        val SKELETON_OVERLAY = booleanPreferencesKey("skeleton_overlay")
        val SAFETY_ACCEPTED = booleanPreferencesKey("safety_accepted")
        val AIM_SENSITIVITY = floatPreferencesKey("aim_sensitivity")
    }

    val settingsFlow: Flow<AppSettings> = context.sightlineDataStore.data.map { prefs ->
        AppSettings(
            bloodEffects = prefs[Keys.BLOOD_EFFECTS] ?: true,
            soundEnabled = prefs[Keys.SOUND_ENABLED] ?: true,
            hapticsEnabled = prefs[Keys.HAPTICS_ENABLED] ?: true,
            skeletonOverlay = prefs[Keys.SKELETON_OVERLAY] ?: true,
            safetyAccepted = prefs[Keys.SAFETY_ACCEPTED] ?: false,
            aimSensitivity = (prefs[Keys.AIM_SENSITIVITY] ?: 1.0f).coerceIn(0.5f, 2.0f),
        )
    }

    suspend fun setBloodEffects(enabled: Boolean) {
        context.sightlineDataStore.edit { it[Keys.BLOOD_EFFECTS] = enabled }
    }

    suspend fun setSoundEnabled(enabled: Boolean) {
        context.sightlineDataStore.edit { it[Keys.SOUND_ENABLED] = enabled }
    }

    suspend fun setHapticsEnabled(enabled: Boolean) {
        context.sightlineDataStore.edit { it[Keys.HAPTICS_ENABLED] = enabled }
    }

    suspend fun setSkeletonOverlay(enabled: Boolean) {
        context.sightlineDataStore.edit { it[Keys.SKELETON_OVERLAY] = enabled }
    }

    suspend fun setSafetyAccepted(accepted: Boolean) {
        context.sightlineDataStore.edit { it[Keys.SAFETY_ACCEPTED] = accepted }
    }

    suspend fun setAimSensitivity(value: Float) {
        context.sightlineDataStore.edit { it[Keys.AIM_SENSITIVITY] = value.coerceIn(0.5f, 2.0f) }
    }
}

package com.duquxian.toolbox.led

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map

private val Context.ledDisplayDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "led_display_settings",
)

class LedPreferences(context: Context) {
    private val dataStore = context.applicationContext.ledDisplayDataStore

    val settings: Flow<LedDisplayConfig> = dataStore.data
        .catch { error ->
            if (error is IOException) {
                emit(emptyPreferences())
            } else {
                throw error
            }
        }
        .map { preferences ->
            LedDisplayConfig(
                motion = LedMotion.fromStorage(preferences[Keys.motion]),
                speed = LedSpeed.fromStorage(preferences[Keys.speed]),
                density = LedDensity.fromStorage(preferences[Keys.density]),
                color = LedInkColor.fromStorage(preferences[Keys.color]),
                borderEnabled = preferences[Keys.borderEnabled] ?: false,
            )
        }

    suspend fun update(config: LedDisplayConfig) {
        dataStore.edit { preferences ->
            preferences[Keys.motion] = config.motion.name
            preferences[Keys.speed] = config.speed.name
            preferences[Keys.density] = config.density.name
            preferences[Keys.color] = config.color.name
            preferences[Keys.borderEnabled] = config.borderEnabled
        }
    }

    private object Keys {
        val motion = stringPreferencesKey("led_motion")
        val speed = stringPreferencesKey("led_speed")
        val density = stringPreferencesKey("led_density")
        val color = stringPreferencesKey("led_color")
        val borderEnabled = booleanPreferencesKey("led_border_enabled")
    }
}

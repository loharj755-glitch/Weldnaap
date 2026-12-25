package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.MeasureUnit
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.weldNaapDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "weldnaap_prefs"
)

data class AppPreferences(
    val preferredUnit: MeasureUnit = MeasureUnit.FT_IN,
    val cameraHeightCm: Double = 150.0,
    val defaultDistanceCm: Double = 250.0,
    val darkTheme: Boolean = true
)

class PreferencesRepository(private val context: Context) {
    private val appContext = context.applicationContext

    private object Keys {
        val UNIT = stringPreferencesKey("preferred_unit")
        val CAMERA_HEIGHT_CM = doublePreferencesKey("camera_height_cm")
        val DEFAULT_DISTANCE_CM = doublePreferencesKey("default_distance_cm")
        val DARK_THEME = booleanPreferencesKey("dark_theme")
    }

    val preferencesFlow: Flow<AppPreferences> = appContext.weldNaapDataStore.data.map { prefs ->
        AppPreferences(
            preferredUnit = MeasureUnit.fromRaw(prefs[Keys.UNIT]),
            cameraHeightCm = (prefs[Keys.CAMERA_HEIGHT_CM] ?: 150.0).coerceIn(60.0, 220.0),
            defaultDistanceCm = (prefs[Keys.DEFAULT_DISTANCE_CM] ?: 250.0).coerceIn(30.0, 1500.0),
            darkTheme = prefs[Keys.DARK_THEME] ?: true
        )
    }

    suspend fun setPreferredUnit(unit: MeasureUnit) {
        appContext.weldNaapDataStore.edit { it[Keys.UNIT] = unit.name }
    }

    suspend fun setCameraHeightCm(heightCm: Double) {
        appContext.weldNaapDataStore.edit {
            it[Keys.CAMERA_HEIGHT_CM] = heightCm.coerceIn(60.0, 220.0)
        }
    }

    suspend fun setDefaultDistanceCm(distanceCm: Double) {
        appContext.weldNaapDataStore.edit {
            it[Keys.DEFAULT_DISTANCE_CM] = distanceCm.coerceIn(30.0, 1500.0)
        }
    }

    suspend fun setDarkTheme(dark: Boolean) {
        appContext.weldNaapDataStore.edit { it[Keys.DARK_THEME] = dark }
    }
}

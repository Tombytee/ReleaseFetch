package com.tombytee.releasefetch.ui.theme

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

val Context.themeDataStore by preferencesDataStore(name = "theme_settings")

object ThemePreferences {
    private val DARK_MODE_KEY = booleanPreferencesKey("dark_mode_enabled")

    fun isDarkModeFlow(context: Context): Flow<Boolean?> {
        return context.themeDataStore.data.map { preferences ->
            preferences[DARK_MODE_KEY]
        }
    }

    suspend fun setDarkMode(context: Context, enabled: Boolean?) {
        context.themeDataStore.edit { preferences ->
            if (enabled == null) {
                preferences.remove(DARK_MODE_KEY)
            } else {
                preferences[DARK_MODE_KEY] = enabled
            }
        }
    }
}

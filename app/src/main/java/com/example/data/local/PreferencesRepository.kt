package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.BuiltInVoidThemes
import com.example.model.VoidSettings
import com.example.model.VoidThemePreset
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray

private val Context.voidDataStore: DataStore<Preferences> by preferencesDataStore(name = "void_preferences")

class PreferencesRepository(private val context: Context) {

    private object Keys {
        val SETTINGS_JSON = stringPreferencesKey("void_settings_json")
        val CUSTOM_THEMES_JSON = stringPreferencesKey("void_custom_themes_json")
        val LAST_FOCUSED_ID = stringPreferencesKey("void_last_focused_id")
    }

    val settingsFlow: Flow<VoidSettings> = context.voidDataStore.data.map { prefs ->
        val raw = prefs[Keys.SETTINGS_JSON]
        if (raw.isNullOrBlank()) {
            BuiltInVoidThemes.AbsoluteVoid.settings
        } else {
            runCatching {
                VoidSettings.fromJsonString(raw, BuiltInVoidThemes.AbsoluteVoid.settings)
            }.getOrDefault(BuiltInVoidThemes.AbsoluteVoid.settings)
        }
    }

    val customThemesFlow: Flow<List<VoidThemePreset>> = context.voidDataStore.data.map { prefs ->
        val raw = prefs[Keys.CUSTOM_THEMES_JSON] ?: return@map emptyList()
        runCatching {
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    VoidThemePreset.fromJsonString(array.getJSONObject(i).toString())?.let { add(it) }
                }
            }
        }.getOrDefault(emptyList())
    }

    val lastFocusedIdFlow: Flow<String?> = context.voidDataStore.data.map { prefs ->
        prefs[Keys.LAST_FOCUSED_ID]?.takeIf { it.isNotBlank() }
    }

    suspend fun saveSettings(settings: VoidSettings) {
        context.voidDataStore.edit { prefs ->
            prefs[Keys.SETTINGS_JSON] = settings.toJsonString()
        }
    }

    suspend fun saveCustomThemes(themes: List<VoidThemePreset>) {
        val array = JSONArray()
        themes.filter { !it.isBuiltIn }.forEach { preset ->
            array.put(org.json.JSONObject(preset.toJsonString()))
        }
        context.voidDataStore.edit { prefs ->
            prefs[Keys.CUSTOM_THEMES_JSON] = array.toString()
        }
    }

    suspend fun saveLastFocusedId(mediaId: String?) {
        context.voidDataStore.edit { prefs ->
            if (mediaId == null) {
                prefs.remove(Keys.LAST_FOCUSED_ID)
            } else {
                prefs[Keys.LAST_FOCUSED_ID] = mediaId
            }
        }
    }
}

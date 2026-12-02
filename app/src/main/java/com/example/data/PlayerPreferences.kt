package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.PlayerColor
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "ludolink_prefs")

data class PlayerProfile(
    val name: String = "Player",
    val preferredColor: PlayerColor = PlayerColor.RED
)

class PlayerPreferences(private val context: Context) {
    private val keyName = stringPreferencesKey("player_name")
    private val keyColor = stringPreferencesKey("preferred_color")

    val profileFlow: Flow<PlayerProfile> = context.dataStore.data.map { prefs ->
        val name = prefs[keyName]?.takeIf { it.isNotBlank() } ?: "Player"
        val colorStr = prefs[keyColor]
        val color = PlayerColor.entries.firstOrNull { it.name == colorStr } ?: PlayerColor.RED
        PlayerProfile(name = name, preferredColor = color)
    }

    suspend fun saveProfile(name: String, color: PlayerColor) {
        context.dataStore.edit { prefs ->
            prefs[keyName] = name.trim().take(18).ifBlank { "Player" }
            prefs[keyColor] = color.name
        }
    }
}

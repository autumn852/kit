package dev.autumn852.kit.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dev.autumn852.kit.core.Accessory
import dev.autumn852.kit.core.Goals
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json

data class Settings(
    val onboarded: Boolean,
    val foxName: String,
    val goals: Goals,
    val hiddenAccessories: Set<Accessory>,
    val nudges: Boolean,
)

private val Context.dataStore by preferencesDataStore(name = "settings")

class SettingsStore(private val context: Context) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private object Keys {
        val onboarded = booleanPreferencesKey("onboarded")
        val foxName = stringPreferencesKey("fox_name")
        val goals = stringPreferencesKey("goals")
        val hidden = stringSetPreferencesKey("hidden_accessories")
        val nudges = booleanPreferencesKey("nudges")
    }

    val settings: Flow<Settings> = context.dataStore.data.map { p ->
        Settings(
            onboarded = p[Keys.onboarded] ?: false,
            foxName = p[Keys.foxName] ?: "Maple",
            goals = p[Keys.goals]?.let { runCatching { json.decodeFromString(Goals.serializer(), it) }.getOrNull() } ?: Goals(),
            hiddenAccessories = p[Keys.hidden].orEmpty().mapNotNull { n -> Accessory.entries.firstOrNull { it.name == n } }.toSet(),
            nudges = p[Keys.nudges] ?: false,
        )
    }

    suspend fun finishOnboarding(foxName: String, goals: Goals, nudges: Boolean) {
        context.dataStore.edit {
            it[Keys.nudges] = nudges
            it[Keys.foxName] = foxName
            it[Keys.goals] = json.encodeToString(Goals.serializer(), goals.sane())
            it[Keys.onboarded] = true
        }
    }

    suspend fun setFoxName(name: String) {
        context.dataStore.edit { it[Keys.foxName] = name }
    }

    suspend fun setGoals(goals: Goals) {
        context.dataStore.edit { it[Keys.goals] = json.encodeToString(Goals.serializer(), goals.sane()) }
    }

    suspend fun setAccessoryHidden(accessory: Accessory, hidden: Boolean) {
        context.dataStore.edit { p ->
            val now = p[Keys.hidden].orEmpty()
            p[Keys.hidden] = if (hidden) now + accessory.name else now - accessory.name
        }
    }

    suspend fun setNudges(on: Boolean) {
        context.dataStore.edit { it[Keys.nudges] = on }
    }

    suspend fun restartOnboarding() {
        context.dataStore.edit { it[Keys.onboarded] = false }
    }
}

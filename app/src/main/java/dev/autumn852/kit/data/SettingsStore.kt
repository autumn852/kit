package dev.autumn852.kit.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dev.autumn852.kit.core.Accessory
import dev.autumn852.kit.core.Activity
import dev.autumn852.kit.core.Drink
import dev.autumn852.kit.core.Goals
import dev.autumn852.kit.core.Profile
import java.time.DayOfWeek
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

data class Settings(
    val onboarded: Boolean,
    val foxName: String,
    val goals: Goals,
    val hiddenAccessories: Set<Accessory>,
    val nudges: Boolean,
    val profile: Profile,
    /** Which version of the welcome questions she has answered. Older installs get the new ones only. */
    val onboardingVersion: Int,
    /** How much of a glass each drink counts as. */
    val drinkCredits: Map<Drink, Double>,
    /** The day of the week for the walk to the lookout (weekly weigh-in). */
    val trailDay: DayOfWeek,
    /** Show only the trail on trail day, never the number on the scale. */
    val trailHideNumber: Boolean,
    /** The start of the trail week she last walked or skipped, so the invite shows once a week. */
    val trailDoneWeek: LocalDate?,
    /** Everyday activity without workouts, for the daily burn once exercise is logged. Null: the onboarding answer. */
    val baseActivity: Activity?,
    /** How much of logged exercise counts toward the day's burn. Burn estimates run high, so half by default. */
    val exerciseShare: Double,
    /** When she last said good night. It closes the day early, and the fox sleeps until morning. */
    val bedtimeMillis: Long? = null,
) {
    fun credit(drink: Drink): Double = drinkCredits[drink] ?: drink.credit

    companion object {
        /** 2 added body, goal and health questions for the calorie plan, and nudges. */
        const val CURRENT_ONBOARDING = 2
    }
}

private val Context.dataStore by preferencesDataStore(name = "settings")

class SettingsStore(private val context: Context) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private object Keys {
        val onboarded = booleanPreferencesKey("onboarded")
        val foxName = stringPreferencesKey("fox_name")
        val goals = stringPreferencesKey("goals")
        val hidden = stringSetPreferencesKey("hidden_accessories")
        val nudges = booleanPreferencesKey("nudges")
        val profile = stringPreferencesKey("profile")
        val onboardingVersion = intPreferencesKey("onboarding_version")
        val drinkCredits = stringPreferencesKey("drink_credits")
        val trailDay = intPreferencesKey("trail_day")
        val trailHide = booleanPreferencesKey("trail_hide_number")
        val trailDone = stringPreferencesKey("trail_done_week")
        val baseActivity = stringPreferencesKey("base_activity")
        val exerciseShare = androidx.datastore.preferences.core.doublePreferencesKey("exercise_share")
        val bedtime = androidx.datastore.preferences.core.longPreferencesKey("bedtime")
    }

    val settings: Flow<Settings> = context.dataStore.data.map { p ->
        Settings(
            onboarded = p[Keys.onboarded] ?: false,
            foxName = p[Keys.foxName] ?: "Maple",
            goals = p[Keys.goals]?.let { runCatching { json.decodeFromString(Goals.serializer(), it) }.getOrNull() } ?: Goals(),
            hiddenAccessories = p[Keys.hidden].orEmpty().mapNotNull { n -> Accessory.entries.firstOrNull { it.name == n } }.toSet(),
            nudges = p[Keys.nudges] ?: false,
            profile = p[Keys.profile]?.let { runCatching { json.decodeFromString(Profile.serializer(), it) }.getOrNull() } ?: Profile(),
            onboardingVersion = p[Keys.onboardingVersion] ?: 1,
            drinkCredits = p[Keys.drinkCredits]?.let { text ->
                runCatching {
                    json.decodeFromString(MapSerializer(String.serializer(), Double.serializer()), text)
                        .mapNotNull { (k, v) -> Drink.entries.firstOrNull { it.name == k }?.let { it to v } }
                        .toMap()
                }.getOrNull()
            } ?: emptyMap(),
            trailDay = p[Keys.trailDay]?.let { runCatching { DayOfWeek.of(it) }.getOrNull() } ?: DayOfWeek.SUNDAY,
            // People who asked to keep numbers out of sight get the trail without the number unless they change it.
            trailHideNumber = p[Keys.trailHide] ?: !(p[Keys.goals]?.let { runCatching { json.decodeFromString(Goals.serializer(), it) }.getOrNull() } ?: Goals()).showNumbers,
            trailDoneWeek = p[Keys.trailDone]?.let { runCatching { LocalDate.parse(it) }.getOrNull() },
            baseActivity = p[Keys.baseActivity]?.let { n -> Activity.entries.firstOrNull { it.name == n } },
            exerciseShare = p[Keys.exerciseShare] ?: 0.5,
            bedtimeMillis = p[Keys.bedtime],
        )
    }

    suspend fun setBedtime(millis: Long?) {
        context.dataStore.edit { if (millis == null) it.remove(Keys.bedtime) else it[Keys.bedtime] = millis }
    }

    suspend fun setBaseActivity(a: Activity) {
        context.dataStore.edit { it[Keys.baseActivity] = a.name }
    }

    suspend fun setExerciseShare(share: Double) {
        context.dataStore.edit { it[Keys.exerciseShare] = share.coerceIn(0.0, 1.0) }
    }

    /** Debug: forget everything stored here. */
    suspend fun clearAll() {
        context.dataStore.edit { it.clear() }
    }

    suspend fun setTrailDay(day: DayOfWeek) {
        context.dataStore.edit { it[Keys.trailDay] = day.value }
    }

    suspend fun setTrailHideNumber(hide: Boolean) {
        context.dataStore.edit { it[Keys.trailHide] = hide }
    }

    suspend fun setTrailDone(weekStart: LocalDate) {
        context.dataStore.edit { it[Keys.trailDone] = weekStart.toString() }
    }

    suspend fun finishOnboarding(foxName: String, goals: Goals, nudges: Boolean, profile: Profile) {
        context.dataStore.edit {
            it[Keys.profile] = json.encodeToString(Profile.serializer(), profile)
            it[Keys.onboardingVersion] = Settings.CURRENT_ONBOARDING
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

    suspend fun setProfile(profile: Profile) {
        context.dataStore.edit { it[Keys.profile] = json.encodeToString(Profile.serializer(), profile) }
    }

    suspend fun setDrinkCredit(drink: Drink, credit: Double) {
        context.dataStore.edit { p ->
            val serializer = MapSerializer(
                String.serializer(), Double.serializer(),
            )
            val now = p[Keys.drinkCredits]?.let { runCatching { json.decodeFromString(serializer, it) }.getOrNull() } ?: emptyMap()
            p[Keys.drinkCredits] = json.encodeToString(serializer, now + (drink.name to credit.coerceIn(0.0, 1.0)))
        }
    }

    suspend fun setNudges(on: Boolean) {
        context.dataStore.edit { it[Keys.nudges] = on }
    }

    suspend fun restartOnboarding() {
        context.dataStore.edit { it[Keys.onboarded] = false }
    }
}

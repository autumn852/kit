package dev.autumn852.kit.core

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** One kind of care. Each refills one of the fox's needs. */
enum class CareKind(val need: Need, val refill: Double, val warmth: Int) {
    MEAL(Need.FED, 50.0, 10),
    SNACK(Need.FED, 25.0, 6),
    WATER(Need.WATER, 50.0, 3),
    REST(Need.REST, 50.0, 6),
    SLEEP(Need.REST, 100.0, 6),
    MOVE(Need.PLAY, 50.0, 8),
}

enum class Need { FED, WATER, REST, PLAY }

enum class Mood { JOYFUL, CONTENT, PECKISH, THIRSTY, SLEEPY, RESTLESS, COZY }

/** Cosmetic unlocks. Warmth never goes down, so an unlock is never lost. */
enum class Accessory(val warmthNeeded: Int, val label: String) {
    SCARF(50, "Red scarf"),
    FLOWER_CROWN(150, "Flower crown"),
    BACKPACK(300, "Tiny backpack"),
    STAR_CLOAK(600, "Star cloak"),
    GOLDEN_BELL(1000, "Golden bell"),
}

/**
 * The minimum the fox engine needs to know about a logged care action. [credit] scales the refill:
 * a glass of water is 1, a can of Coke Zero counts for most of a glass.
 */
data class CareEvent(val kind: CareKind, val timeMillis: Long, val credit: Double = 1.0)

/** Drinks that count toward water. Every drink is care; some just count a little less. Credits are defaults she can change. */
enum class Drink(val label: String, val credit: Double) {
    WATER("Water", 1.0),
    DIET_SODA("Coke Zero", 0.9),
    COFFEE_TEA("Coffee or tea", 0.75),
    SPARKLING("Sparkling water", 1.0),
    OTHER("Other drink", 0.5),
}

@Serializable
data class Goals(
    val mealsPerDay: Int = 3,
    val snacks: Boolean = false,
    val waterGlasses: Int = 6,
    val restBreaks: Int = 2,
    val moveTimes: Int = 1,
    val showNumbers: Boolean = true,
    val calorieTarget: Int? = null,
    val proteinTargetG: Int? = null,
) {
    /** Keeps every goal inside sensible bounds, whoever produced it. */
    fun sane(): Goals = copy(
        mealsPerDay = mealsPerDay.coerceIn(1, 6),
        waterGlasses = waterGlasses.coerceIn(1, 16),
        restBreaks = restBreaks.coerceIn(1, 8),
        moveTimes = moveTimes.coerceIn(1, 6),
        calorieTarget = calorieTarget?.takeIf { it in 800..5000 },
        proteinTargetG = proteinTargetG?.takeIf { it in 10..400 },
    )

    fun perDay(need: Need): Int = when (need) {
        Need.FED -> mealsPerDay
        Need.WATER -> waterGlasses
        Need.REST -> restBreaks
        Need.PLAY -> moveTimes
    }

    /** Plain-words summary, for example "3 meals and snacks, 6 glasses of water, 2 breaks, 1 bit of movement". */
    fun summary(): List<String> = listOf(
        plural(mealsPerDay, "meal", "meals") + if (snacks) " and snacks" else "",
        plural(waterGlasses, "glass of water", "glasses of water"),
        plural(restBreaks, "short break", "short breaks"),
        plural(moveTimes, "bit of movement", "bits of movement"),
    )
}

internal fun plural(n: Int, one: String, many: String) = "$n ${if (n == 1) one else many}"

@Serializable
data class MealEstimate(
    @SerialName("is_food") val isFood: Boolean,
    val name: String,
    val calories: Int,
    @SerialName("protein_g") val proteinG: Int,
    @SerialName("carbs_g") val carbsG: Int,
    @SerialName("fat_g") val fatG: Int,
    val confidence: String,
)

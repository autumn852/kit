package dev.autumn852.kit.core

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.roundToInt

/**
 * A kind of movement with its MET value, from the Compendium of Physical Activities (rounded). MET is
 * how many times resting energy the activity uses.
 */
data class Exercise(val id: String, val label: String, val met: Double, val keywords: List<String>)

object Exercises {
    val all: List<Exercise> = listOf(
        Exercise("walk_dog", "Walking the dog", 3.0, listOf("walked the dog", "walking the dog", "walk the dog", "dog walk", "my dog", "the dog", "the dogs")),
        Exercise("walk_easy", "Easy walk", 2.8, listOf("stroll", "slow walk", "easy walk", "walked around", "walk around")),
        Exercise("walk", "Walk", 3.5, listOf("walk", "walked", "walking")),
        Exercise("walk_brisk", "Brisk walk", 4.3, listOf("brisk", "fast walk", "power walk")),
        Exercise("hike", "Hike", 6.0, listOf("hike", "hiked", "hiking", "trail")),
        Exercise("jog", "Jog", 7.0, listOf("jog", "jogged", "jogging")),
        Exercise("run", "Run", 9.0, listOf("run", "ran", "running")),
        Exercise("bike_easy", "Easy bike ride", 4.0, listOf("bike", "biked", "cycling", "cycled", "bicycle")),
        Exercise("bike", "Bike ride, moderate", 6.8, listOf("spin", "spinning", "peloton")),
        Exercise("swim", "Swimming", 6.0, listOf("swim", "swam", "swimming", "laps")),
        Exercise("yoga", "Yoga", 2.5, listOf("yoga")),
        Exercise("stretch", "Stretching", 2.3, listOf("stretch", "stretched", "stretching")),
        Exercise("pilates", "Pilates", 3.0, listOf("pilates")),
        Exercise("weights", "Strength training", 3.5, listOf("weights", "weight", "lifting", "lifted", "strength", "gym", "squats", "pushups", "push-ups")),
        Exercise("weights_hard", "Hard strength workout", 6.0, listOf("crossfit", "hiit", "circuit")),
        Exercise("dance", "Dancing", 5.0, listOf("dance", "danced", "dancing", "zumba")),
        Exercise("aerobics", "Workout video or aerobics", 5.0, listOf("aerobics", "workout video", "cardio", "workout")),
        Exercise("elliptical", "Elliptical", 5.0, listOf("elliptical")),
        Exercise("stairs", "Stair climbing", 8.0, listOf("stairs", "stair", "stairmaster")),
        Exercise("rowing", "Rowing machine", 7.0, listOf("row", "rowing", "rower")),
        Exercise("clean", "Cleaning the house", 3.3, listOf("clean", "cleaned", "cleaning", "vacuum", "vacuumed", "mopped", "mopping", "chores", "housework", "laundry")),
        Exercise("garden", "Gardening or yard work", 3.8, listOf("garden", "gardening", "yard", "weeding", "raked", "raking")),
        Exercise("mow", "Mowing the lawn", 5.5, listOf("mow", "mowed", "mowing", "lawn")),
        Exercise("shop", "Shopping on foot", 2.3, listOf("shop", "shopping", "groceries", "errands")),
        Exercise("play_kids", "Playing with kids or pets", 3.5, listOf("play", "played", "playing", "kids")),
        Exercise("sport", "Sports (tennis, basketball, pickleball)", 6.5, listOf("tennis", "basketball", "pickleball", "soccer", "volleyball", "badminton")),
        Exercise("other", "Something else active", 3.5, emptyList()),
    )

    fun byId(id: String): Exercise = all.firstOrNull { it.id == id } ?: all.last()

    /**
     * Calories burned beyond what the body uses at rest anyway (the resting part is already in the daily
     * burn): (MET - 1) x weight in kg x hours.
     */
    fun calories(exercise: Exercise, minutes: Int, weightKg: Double): Int =
        ((exercise.met - 1.0).coerceAtLeast(0.0) * weightKg * minutes / 60.0).roundToInt()
}

data class ExerciseGuess(val exercise: Exercise, val minutes: Int)

/** Reads "walked the dog for half an hour" without Claude. Good enough to fill the form she then checks. */
object LocalExerciseReader {
    private val number = Regex("""(\d+(?:\.\d+)?)\s*(hours?|hrs?|h\b|minutes?|mins?|m\b)""")

    fun read(text: String): ExerciseGuess {
        val t = text.lowercase()
        // Longest keyword wins, so "walked the dog" beats "walked"; on a tie the earlier, more specific entry wins.
        val match = Exercises.all
            .flatMap { e -> e.keywords.filter { k -> Regex("""\b${Regex.escape(k)}""").containsMatchIn(t) }.map { e to it.length } }
            .maxByOrNull { it.second }?.first ?: Exercises.byId("other")
        return ExerciseGuess(match, minutes(t) ?: 30)
    }

    fun minutes(t: String): Int? {
        var total = 0.0
        var found = false
        number.findAll(t).forEach { m ->
            val v = m.groupValues[1].toDouble()
            total += if (m.groupValues[2].startsWith("h")) v * 60 else v
            found = true
        }
        when {
            found -> {}
            "half an hour" in t || "half hour" in t || "30 minutes" in t -> { total = 30.0; found = true }
            "an hour and a half" in t || "hour and a half" in t -> { total = 90.0; found = true }
            "quarter of an hour" in t || "quarter hour" in t -> { total = 15.0; found = true }
            "an hour" in t || "one hour" in t -> { total = 60.0; found = true }
            "two hours" in t -> { total = 120.0; found = true }
            "a few minutes" in t || "few minutes" in t -> { total = 10.0; found = true }
        }
        return if (found) total.roundToInt().coerceIn(1, 600) else null
    }
}

/** One day's energy balance. Deficit is positive when she burned more than she ate. */
data class DayBalance(
    val date: LocalDate,
    val eaten: Int,
    val baseBurn: Int,
    val exerciseBurn: Int,
    val exerciseCounted: Int,
    val meals: Int,
) {
    val burned: Int get() = baseBurn + exerciseCounted
    val deficit: Int get() = burned - eaten
}

object Balance {
    /**
     * Daily balances from logged care. [baseBurn] is the everyday burn without workouts (maintenance at her
     * non-exercise activity level); logged exercise counts at [exerciseShare], since burn estimates run high.
     */
    fun days(
        entries: List<BalanceEntry>,
        baseBurn: Int,
        exerciseShare: Double,
        zone: ZoneId,
        days: List<LocalDate>,
    ): List<DayBalance> {
        val byDay = entries.groupBy { Instant.ofEpochMilli(it.timeMillis).atZone(zone).toLocalDate() }
        return days.map { d ->
            val list = byDay[d].orEmpty()
            val exercise = list.filter { it.kind == CareKind.MOVE }.sumOf { it.calories }
            DayBalance(
                date = d,
                eaten = list.filter { it.kind != CareKind.MOVE }.sumOf { it.calories },
                baseBurn = baseBurn,
                exerciseBurn = exercise,
                exerciseCounted = (exercise * exerciseShare).roundToInt(),
                meals = list.count { it.kind == CareKind.MEAL || it.kind == CareKind.SNACK },
            )
        }
    }
}

data class BalanceEntry(val kind: CareKind, val timeMillis: Long, val calories: Int)

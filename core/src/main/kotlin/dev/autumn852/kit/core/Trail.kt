package dev.autumn852.kit.core

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters
import kotlin.math.abs

/**
 * Trail day: once a week, on the day she picks, the fox walks to "the lookout" and invites a weigh-in
 * first. Progress along the trail comes from the smoothed weight trend, so one heavy week barely moves
 * the fox back. Skipping is fine and nothing is tallied.
 */
object Trail {
    /** 0 at the start weight, 1 at the goal. Never below 0, so a bad week doesn't send the fox home. */
    fun progress(startKg: Double, trendKg: Double, goalKg: Double?): Double {
        if (goalKg == null || startKg <= goalKg) return 0.0
        return ((startKg - trendKg) / (startKg - goalKg)).coerceIn(0.0, 1.0)
    }

    /** The date the current trail week started (the most recent trail day, today included). */
    fun weekStart(today: LocalDate, trailDay: DayOfWeek): LocalDate =
        today.with(TemporalAdjusters.previousOrSame(trailDay))

    /** True on the trail day itself, and the day after if she didn't get to it, until it's done or skipped. */
    fun isDue(nowMillis: Long, zone: ZoneId, trailDay: DayOfWeek, lastDoneWeekStart: LocalDate?): Boolean {
        val today = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
        val start = weekStart(today, trailDay)
        val withinWindow = today == start || today == start.plusDays(1)
        return withinWindow && lastDoneWeekStart != start
    }

    fun inviteLine(name: String, seed: Int): String = pick(
        listOf(
            "Trail day! {name} wants to walk to the lookout with you. Step on the scale first?",
            "{name} has the little backpack on. It's trail day! Weigh in, then we'll head out?",
            "It's our weekly walk to the lookout. {name} is wagging at the door. Weigh in first?",
        ),
        name, seed,
    )

    fun skipLine(name: String, seed: Int): String = pick(
        listOf(
            "Next week, then. The trail will wait for us. {name} isn't going anywhere.",
            "No problem at all. {name} will save the trail for next week.",
        ),
        name, seed,
    )

    /** What the fox says at the lookout. Kind whatever the scale said. */
    fun lookoutLine(name: String, weeklyChangeKg: Double?, seed: Int): String {
        val options = when {
            weeklyChangeKg == null -> listOf("First trip to the lookout! {name} marked our starting spot on the map.")
            weeklyChangeKg < -0.05 -> listOf(
                "Look how far we've come! {name} marked a new spot on the trail.",
                "Another stretch of trail behind us. {name} is so proud of you.",
            )
            abs(weeklyChangeKg) <= 0.05 -> listOf(
                "We held our ground this week. Steady counts. {name} is happy to walk with you.",
            )
            else -> listOf(
                "Some weeks the trail goes uphill, and that's okay. We keep walking together.",
                "Weight bounces around week to week. {name} cares about the long walk, and so do you.",
            )
        }
        return pick(options, name, seed)
    }

    private fun pick(options: List<String>, name: String, seed: Int) =
        options[Math.floorMod(seed, options.size)].replace("{name}", name)
}

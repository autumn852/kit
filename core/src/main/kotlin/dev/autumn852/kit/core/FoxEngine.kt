package dev.autumn852.kit.core

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

data class FoxState(
    val needs: Map<Need, Double>,
    val mood: Mood,
    val line: String,
)

/**
 * Works out how the fox feels from the care log. Nothing is stored: the meters are replayed from the
 * day's events every time, so the result is always consistent and easy to test.
 *
 * Every local day starts fresh: at midnight the meters go back to a morning baseline (rested, ready for
 * breakfast and a drink), and only that day's care fills them. Yesterday's logs stay in history and
 * count toward the week, but never make today's fox look already looked after.
 *
 * Each need drifts down only during waking hours (7 AM to 11 PM). The drift rate comes from the goal:
 * with a goal of G a day, each action refills 50 and the meter drops 50 x G / 16 per waking hour, so
 * keeping roughly to the goals keeps the fox happy.
 */
object FoxEngine {
    const val START_LEVEL = 70.0
    const val FLOOR = 10.0
    const val MAX = 100.0
    const val WAKE_START_HOUR = 7
    const val WAKE_END_HOUR = 23
    private const val WAKING_HOURS = (WAKE_END_HOUR - WAKE_START_HOUR).toDouble()

    /** How the fox wakes up each day: well rested, and ready for breakfast and a drink with her. */
    val MORNING: Map<Need, Double> = mapOf(Need.FED to 45.0, Need.WATER to 45.0, Need.REST to 90.0, Need.PLAY to 55.0)

    fun startOfDay(nowMillis: Long, zone: ZoneId, bedtimeMillis: Long? = null): Long =
        DayClock.currentDayStart(nowMillis, zone, bedtimeMillis)
    private const val BASE_REFILL = 50.0

    fun driftPerHour(need: Need, goals: Goals): Double =
        BASE_REFILL * goals.perDay(need).coerceAtLeast(1) / WAKING_HOURS

    fun needsAt(events: List<CareEvent>, goals: Goals, nowMillis: Long, zone: ZoneId, bedtimeMillis: Long? = null): Map<Need, Double> {
        val start = startOfDay(nowMillis, zone, bedtimeMillis)
        val levels = MORNING.toMutableMap()
        var t = start
        events.asSequence()
            .filter { it.timeMillis in start..nowMillis }
            .sortedBy { it.timeMillis }
            .forEach { e ->
                drift(levels, t, e.timeMillis, goals, zone)
                t = e.timeMillis
                val need = e.kind.need
                levels[need] = (levels.getValue(need) + e.kind.refill * e.credit).coerceAtMost(MAX)
            }
        drift(levels, t, nowMillis, goals, zone)
        return levels
    }

    fun isNight(nowMillis: Long, zone: ZoneId): Boolean {
        val hour = Instant.ofEpochMilli(nowMillis).atZone(zone).hour
        return hour >= WAKE_END_HOUR || hour < WAKE_START_HOUR
    }

    fun moodOf(needs: Map<Need, Double>, night: Boolean): Mood {
        if (night) return Mood.COZY
        if (needs.values.all { it >= 70.0 }) return Mood.JOYFUL
        val (lowest, level) = needs.entries.minBy { it.value }.toPair()
        if (level >= 35.0) return Mood.CONTENT
        return when (lowest) {
            Need.FED -> Mood.PECKISH
            Need.WATER -> Mood.THIRSTY
            Need.REST -> Mood.SLEEPY
            Need.PLAY -> Mood.RESTLESS
        }
    }

    fun state(
        events: List<CareEvent>,
        goals: Goals,
        foxName: String,
        nowMillis: Long,
        zone: ZoneId,
        lastEventMillis: Long? = events.maxOfOrNull { it.timeMillis },
        bedtimeMillis: Long? = null,
    ): FoxState {
        val needs = needsAt(events, goals, nowMillis, zone, bedtimeMillis)
        val asleep = DayClock.asleep(nowMillis, zone, bedtimeMillis, lastEventMillis)
        val night = isNight(nowMillis, zone) || asleep
        val mood = moodOf(needs, night)
        val day = Instant.ofEpochMilli(nowMillis).atZone(zone).dayOfYear
        val awayLong = lastEventMillis == null || nowMillis - lastEventMillis > 20L * 60 * 60 * 1000
        val nothingToday = events.none { it.timeMillis in startOfDay(nowMillis, zone, bedtimeMillis)..nowMillis }
        val line = when {
            asleep -> MoodLines.goodnight(foxName, day)
            night -> MoodLines.line(mood, foxName, day)
            awayLong -> MoodLines.welcome(foxName, lastEventMillis == null, day)
            nothingToday -> MoodLines.newDay(foxName, Instant.ofEpochMilli(nowMillis).atZone(zone).hour, day)
            else -> MoodLines.line(mood, foxName, day)
        }
        return FoxState(needs, mood, line)
    }

    fun warmth(counts: Map<CareKind, Int>): Int = counts.entries.sumOf { (k, n) -> k.warmth * n }

    fun unlocked(warmth: Int): List<Accessory> = Accessory.entries.filter { warmth >= it.warmthNeeded }

    fun nextUnlock(warmth: Int): Accessory? = Accessory.entries.firstOrNull { warmth < it.warmthNeeded }

    /** Hours inside the waking window between two instants, across any number of days. */
    internal fun wakingHoursBetween(fromMillis: Long, toMillis: Long, zone: ZoneId): Double {
        if (toMillis <= fromMillis) return 0.0
        var total = 0L
        var date: LocalDate = Instant.ofEpochMilli(fromMillis).atZone(zone).toLocalDate()
        val lastDate: LocalDate = Instant.ofEpochMilli(toMillis).atZone(zone).toLocalDate()
        while (!date.isAfter(lastDate)) {
            val wakeStart = ZonedDateTime.of(date.atTime(WAKE_START_HOUR, 0), zone).toInstant().toEpochMilli()
            val wakeEnd = ZonedDateTime.of(date.atTime(WAKE_END_HOUR, 0), zone).toInstant().toEpochMilli()
            val s = maxOf(fromMillis, wakeStart)
            val e = minOf(toMillis, wakeEnd)
            if (e > s) total += e - s
            date = date.plusDays(1)
        }
        return total / 3_600_000.0
    }

    private fun drift(levels: MutableMap<Need, Double>, from: Long, to: Long, goals: Goals, zone: ZoneId) {
        val hours = wakingHoursBetween(from, to, zone)
        if (hours <= 0.0) return
        for (need in Need.entries) {
            val current = levels.getValue(need)
            if (current <= FLOOR) continue
            levels[need] = (current - driftPerHour(need, goals) * hours).coerceAtLeast(FLOOR)
        }
    }
}

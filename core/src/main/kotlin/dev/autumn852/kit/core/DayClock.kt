package dev.autumn852.kit.core

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Where one day ends and the next begins. A day runs from 4 AM to 4 AM local time, so a midnight snack
 * still counts toward the evening it belongs to. Saying good night (bedtime) closes the day early: what
 * she logs after it belongs to the next day.
 */
object DayClock {
    const val DAY_START_HOUR = 4

    /** How long the fox stays asleep after bedtime, unless she logs something or it's daytime. */
    private val SLEEP_FOR: Duration = Duration.ofHours(10)

    /** The day an instant belongs to: the calendar date, shifted back 4 hours. */
    fun dayOf(millis: Long, zone: ZoneId): LocalDate =
        Instant.ofEpochMilli(millis).atZone(zone).minusHours(DAY_START_HOUR.toLong()).toLocalDate()

    /** When [day] starts: 4 AM on that date. */
    fun startOf(day: LocalDate, zone: ZoneId): Long =
        day.atTime(DAY_START_HOUR, 0).atZone(zone).toInstant().toEpochMilli()

    /** The start of the current day: the most recent 4 AM, or bedtime if she said good night since then. */
    fun currentDayStart(nowMillis: Long, zone: ZoneId, bedtimeMillis: Long?): Long {
        val fourAm = startOf(dayOf(nowMillis, zone), zone)
        return if (bedtimeMillis != null && bedtimeMillis in (fourAm + 1)..nowMillis) bedtimeMillis else fourAm
    }

    /** The current day's events, newest data only: nothing from before 4 AM or before bedtime. */
    fun <T> today(events: List<T>, time: (T) -> Long, nowMillis: Long, zone: ZoneId, bedtimeMillis: Long?): List<T> {
        val start = currentDayStart(nowMillis, zone, bedtimeMillis)
        return events.filter { time(it) in start..nowMillis }
    }

    /**
     * The fox is asleep after bedtime until she logs something, daytime comes (7 AM to 6 PM), or ten
     * hours pass.
     */
    fun asleep(nowMillis: Long, zone: ZoneId, bedtimeMillis: Long?, lastEventMillis: Long?): Boolean {
        if (bedtimeMillis == null || bedtimeMillis > nowMillis) return false
        if (nowMillis - bedtimeMillis > SLEEP_FOR.toMillis()) return false
        if (lastEventMillis != null && lastEventMillis > bedtimeMillis) return false
        val hour = Instant.ofEpochMilli(nowMillis).atZone(zone).hour
        val wokeUpForTheDay = hour in 7 until 18 && dayOf(nowMillis, zone) != dayOf(bedtimeMillis, zone)
        return !wokeUpForTheDay
    }
}

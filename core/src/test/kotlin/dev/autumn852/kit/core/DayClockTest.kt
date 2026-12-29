package dev.autumn852.kit.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class DayClockTest {
    private val zone = ZoneId.of("America/New_York")
    private fun at(day: Int, hour: Int, minute: Int = 0): Long =
        LocalDateTime.of(2026, 12, day, hour, minute).atZone(zone).toInstant().toEpochMilli()

    private data class Log(val kind: CareKind, val time: Long)

    /** Three days of meals, like Dawn's: by the morning of the 29th, today has nothing in it. */
    private val logs = listOf(
        Log(CareKind.MEAL, at(27, 9)), Log(CareKind.MEAL, at(27, 13)), Log(CareKind.MEAL, at(27, 19)),
        Log(CareKind.MEAL, at(28, 8)), Log(CareKind.MEAL, at(28, 12)), Log(CareKind.MEAL, at(28, 18)),
        Log(CareKind.SNACK, at(28, 23, 30)), Log(CareKind.MEAL, at(29, 1)), // a late-night bite
    )

    @Test fun firstOpenOfTheDayShowsNothingFromBefore() {
        val today = DayClock.today(logs, { it.time }, at(29, 12, 28), zone, bedtimeMillis = null)
        assertEquals(emptyList<Log>(), today)
    }

    @Test fun lateNightBitesCountTowardTheEvening() {
        assertEquals(LocalDate.of(2026, 12, 28), DayClock.dayOf(at(29, 1), zone))
        assertEquals(LocalDate.of(2026, 12, 29), DayClock.dayOf(at(29, 4), zone))
        val lateEvening = DayClock.today(logs, { it.time }, at(29, 2), zone, null)
        assertEquals(5, lateEvening.size) // the 28th's three meals, the snack and the 1 AM bite
    }

    @Test fun dayTurnsOverAt4AmWithoutBedtime() {
        assertEquals(5, DayClock.today(logs, { it.time }, at(29, 3, 59), zone, null).size)
        assertEquals(0, DayClock.today(logs, { it.time }, at(29, 4, 0), zone, null).size)
    }

    @Test fun goodNightClosesTheDayEarly() {
        val bedtime = at(28, 22)
        val after = DayClock.today(logs, { it.time }, at(28, 23, 45), zone, bedtime)
        assertEquals(listOf(Log(CareKind.SNACK, at(28, 23, 30))), after)
        // Next morning the 4 AM start is later than bedtime, so it takes over.
        assertEquals(0, DayClock.today(logs, { it.time }, at(29, 9), zone, bedtime).size)
    }

    @Test fun foxSleepsAfterBedtimeUntilMorningOrALog() {
        val bedtime = at(28, 22)
        assertTrue(DayClock.asleep(at(28, 23), zone, bedtime, lastEventMillis = at(28, 18)))
        assertTrue(DayClock.asleep(at(29, 6), zone, bedtime, lastEventMillis = at(28, 18)))
        assertFalse(DayClock.asleep(at(29, 7, 30), zone, bedtime, lastEventMillis = at(28, 18)))
        assertFalse(DayClock.asleep(at(28, 23), zone, bedtime, lastEventMillis = at(28, 22, 30)))
        assertFalse(DayClock.asleep(at(28, 23), zone, null, null))
        val state = FoxEngine.state(emptyList(), Goals(), "Vixen", at(28, 23), zone, at(28, 18), bedtimeMillis = bedtime)
        assertEquals(Mood.COZY, state.mood)
        assertTrue(state.line, state.line.contains("Vixen"))
    }

    @Test fun weeklyBalanceUsesTheSameDays() {
        val entries = logs.map { BalanceEntry(it.kind, it.time, 500) }
        val days = Balance.days(entries, 2000, 0.5, zone, listOf(LocalDate.of(2026, 12, 28), LocalDate.of(2026, 12, 29)))
        assertEquals(2500, days[0].eaten)
        assertEquals(0, days[1].eaten)
    }
}

package dev.autumn852.kit.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class TrailRecapTest {
    private val zone = ZoneId.of("America/New_York")
    private fun at(day: Int, hour: Int) = LocalDateTime.of(2026, 12, day, hour, 0).atZone(zone).toInstant().toEpochMilli()

    @Test fun progressNeverGoesBackwardsPastStart() {
        assertEquals(0.5, Trail.progress(100.0, 95.0, 90.0), 1e-9)
        assertEquals(0.0, Trail.progress(100.0, 102.0, 90.0), 1e-9)
        assertEquals(1.0, Trail.progress(100.0, 85.0, 90.0), 1e-9)
    }

    @Test fun dueOnTrailDayAndTheDayAfterUntilDone() {
        // Dec 27 2026 is a Sunday.
        assertTrue(Trail.isDue(at(27, 10), zone, DayOfWeek.SUNDAY, null))
        assertTrue(Trail.isDue(at(28, 10), zone, DayOfWeek.SUNDAY, null))
        assertFalse(Trail.isDue(at(29, 10), zone, DayOfWeek.SUNDAY, null))
        assertFalse(Trail.isDue(at(27, 10), zone, DayOfWeek.SUNDAY, LocalDate.of(2026, 12, 27)))
    }

    @Test fun recapOnlyCelebrates() {
        val events = listOf(
            RecapEvent(CareKind.MEAL, at(22, 8)), RecapEvent(CareKind.MEAL, at(22, 13)),
            RecapEvent(CareKind.WATER, at(22, 9), 0.9), RecapEvent(CareKind.WATER, at(23, 9)),
            RecapEvent(CareKind.MOVE, at(23, 17)),
        )
        val gained = WeeklyRecap.build(events, "Maple", zone, weeklyChangeKg = 0.4, hideWeight = false, trailProgress = 0.0)
        assertTrue(gained.none { it.big.contains("lb") })
        val lost = WeeklyRecap.build(events, "Maple", zone, weeklyChangeKg = -0.45, hideWeight = false, trailProgress = 0.2)
        assertTrue(lost.any { it.big == "1.0 lb" })
        val hidden = WeeklyRecap.build(events, "Maple", zone, weeklyChangeKg = -0.45, hideWeight = true, trailProgress = 0.2)
        assertTrue(hidden.none { it.big.contains("lb") })
        assertEquals("Thank you", lost.last().title)
        assertTrue(WeeklyRecap.build(emptyList(), "Maple", zone, null, false, null).size == 2)
        val moved = WeeklyRecap.build(listOf(RecapEvent(CareKind.MOVE, at(23, 17), burned = 180)), "Maple", zone, null, false, null, weeklyDeficit = -300)
        assertTrue(moved.any { it.big == "180 calories" })
        assertTrue(moved.none { it.title == "On the days you logged" })
    }
}

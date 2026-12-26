package dev.autumn852.kit.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class FoxEngineTest {
    private val zone = ZoneId.of("America/New_York")
    private fun at(day: Int, hour: Int, minute: Int = 0): Long =
        LocalDateTime.of(2026, 12, day, hour, minute).atZone(zone).toInstant().toEpochMilli()

    @Test fun wakingHoursSkipNight() {
        assertEquals(16.0, FoxEngine.wakingHoursBetween(at(10, 0), at(11, 0), zone), 0.001)
        assertEquals(0.0, FoxEngine.wakingHoursBetween(at(10, 23), at(11, 7), zone), 0.001)
        assertEquals(2.0, FoxEngine.wakingHoursBetween(at(10, 22), at(11, 8), zone), 0.001)
    }

    @Test fun neverBelowFloorAndNeverSad() {
        val needs = FoxEngine.needsAt(emptyList(), Goals(), at(12, 15), zone)
        needs.values.forEach { assertTrue(it >= FoxEngine.FLOOR) }
    }

    @Test fun keepingToGoalsKeepsFoxHappy() {
        val goals = Goals()
        val events = buildList {
            for (day in 10..12) {
                listOf(8, 13, 19).forEach { add(CareEvent(CareKind.MEAL, at(day, it))) }
                listOf(8, 10, 12, 14, 16, 18).forEach { add(CareEvent(CareKind.WATER, at(day, it, 30))) }
                listOf(11, 16).forEach { add(CareEvent(CareKind.REST, at(day, it))) }
                add(CareEvent(CareKind.MOVE, at(day, 17)))
            }
        }
        val needs = FoxEngine.needsAt(events, goals, at(12, 19, 5), zone)
        needs.forEach { (need, level) -> assertTrue("$need was $level", level >= 35.0) }
        val mood = FoxEngine.moodOf(needs, night = false)
        assertTrue(mood == Mood.JOYFUL || mood == Mood.CONTENT)
    }

    @Test fun skippedWaterMakesFoxThirstyNotSick() {
        val events = listOf(
            CareEvent(CareKind.MEAL, at(12, 8)), CareEvent(CareKind.MEAL, at(12, 12)),
            CareEvent(CareKind.REST, at(12, 11)), CareEvent(CareKind.MOVE, at(12, 12)),
        )
        val needs = FoxEngine.needsAt(events, Goals(), at(12, 14), zone)
        assertEquals(Mood.THIRSTY, FoxEngine.moodOf(needs, night = false))
    }

    @Test fun nightIsCozy() {
        assertTrue(FoxEngine.isNight(at(12, 23, 30), zone))
        assertTrue(FoxEngine.isNight(at(12, 6, 59), zone))
        assertEquals(Mood.COZY, FoxEngine.moodOf(mapOf(Need.FED to 10.0, Need.WATER to 10.0, Need.REST to 10.0, Need.PLAY to 10.0), night = true))
    }

    @Test fun warmthAndUnlocks() {
        val w = FoxEngine.warmth(mapOf(CareKind.MEAL to 3, CareKind.WATER to 10))
        assertEquals(60, w)
        assertEquals(listOf(Accessory.SCARF), FoxEngine.unlocked(w))
        assertEquals(Accessory.FLOWER_CROWN, FoxEngine.nextUnlock(w))
        assertNull(FoxEngine.nextUnlock(5000))
    }

    @Test fun welcomeLineAfterAway() {
        val s = FoxEngine.state(emptyList(), Goals(), "Maple", at(12, 10), zone)
        assertTrue(s.line.contains("Maple"))
    }
}

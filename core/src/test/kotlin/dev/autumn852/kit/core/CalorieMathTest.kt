package dev.autumn852.kit.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CalorieMathTest {
    // 40-year-old woman, 5 ft 5 in, 200 lb, lightly active, aiming for 160 lb.
    private val dawnLike = Profile(
        ageYears = 40,
        heightCm = Units.feetInchesToCm(5, 5),
        weightKg = Units.lbToKg(200.0),
        sex = Sex.FEMALE,
        activity = Activity.LIGHT,
        goalWeightKg = Units.lbToKg(160.0),
        pace = Pace.STEADY,
    )

    @Test fun mifflinStJeor() {
        // 10*90.72 + 6.25*165.1 - 5*40 - 161 = 1578.0
        assertEquals(1578.0, CalorieMath.bmr(dawnLike)!!, 1.0)
    }

    @Test fun steadyPaceIsAboutFiveHundredUnderMaintenance() {
        val plan = CalorieMath.plan(dawnLike)
        assertEquals(2170, plan.maintenance)
        assertEquals(1670, plan.target)
        assertTrue(plan.losing)
        assertEquals(1.0, plan.lbPerWeek, 0.01)
    }

    @Test fun neverBelowTheFloor() {
        val small = dawnLike.copy(heightCm = Units.feetInchesToCm(5, 0), weightKg = Units.lbToKg(140.0), goalWeightKg = Units.lbToKg(120.0), activity = Activity.SEDENTARY, pace = Pace.FASTER, ageYears = 60)
        val plan = CalorieMath.plan(small)
        assertTrue(plan.target!! >= 1200)
    }

    @Test fun healthAnswersKeepMaintenance() {
        assertFalse(CalorieMath.plan(dawnLike.copy(pregnantOrBreastfeeding = true)).losing)
        val ed = CalorieMath.plan(dawnLike.copy(eatingDisorderHistory = true))
        assertFalse(ed.losing)
        assertTrue(ed.suggestHideNumbers)
        assertEquals(ed.maintenance, ed.target)
        assertFalse(CalorieMath.plan(dawnLike.copy(ageYears = 16)).losing)
    }

    @Test fun diabetesMeansGentlePace() {
        val plan = CalorieMath.plan(dawnLike.copy(diabetesOrMeds = true))
        assertEquals(0.5, plan.lbPerWeek, 0.01)
        assertTrue(plan.notes.any { it.contains("doctor") })
    }

    @Test fun missingNumbersMeansNoTarget() {
        assertNull(CalorieMath.plan(Profile()).target)
    }

    @Test fun manualTargetIsClamped() {
        assertEquals(1200, CalorieMath.clampTarget(900, Sex.FEMALE, 2100))
        assertEquals(1500, CalorieMath.clampTarget(900, Sex.MALE, 2600))
    }

    @Test fun trendSmoothsNoise() {
        val day = 86_400_000L
        val entries = (0 until 14).map { i -> WeightEntry(i * day, 90.0 - i * 0.1 + if (i % 2 == 0) 0.8 else -0.8) }
        val points = WeightTrend.trend(entries)
        val change = WeightTrend.weeklyChangeKg(points)!!
        assertTrue("trend should go down, was $change", change < 0)
        assertTrue(points.last().trendKg in 88.0..90.5)
    }

    @Test fun forgivenessOverTarget() {
        val zone = java.time.ZoneId.of("America/New_York")
        val now = java.time.LocalDateTime.of(2026, 12, 12, 19, 0).atZone(zone).toInstant().toEpochMilli()
        val line = Forgiveness.line("Maple", now, zone, now, 10, Goals(calorieTarget = 1600), 1900, 0)
        assertTrue(line!!.isNotBlank())
        assertNull(Forgiveness.line("Maple", now, zone, now, 10, Goals(calorieTarget = 1600), 1200, 0))
    }
}

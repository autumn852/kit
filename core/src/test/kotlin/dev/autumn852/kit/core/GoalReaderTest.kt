package dev.autumn852.kit.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GoalReaderTest {
    @Test fun chips() {
        val g = LocalGoalReader.read(
            mapOf(
                Onboarding.MEALS to "3 meals and snacks",
                Onboarding.WATER to "I forget a lot",
                Onboarding.REST to "Rarely",
                Onboarding.MOVE to "Walks",
                Onboarding.NUMBERS to Onboarding.CHIP_SHOW_NUMBERS,
                Onboarding.TARGETS to Onboarding.CHIP_NO_TARGET,
            ),
        )
        assertEquals(Goals(mealsPerDay = 3, snacks = true, waterGlasses = 4, restBreaks = 1, moveTimes = 1), g)
    }

    @Test fun ownWords() {
        val g = LocalGoalReader.read(
            mapOf(
                Onboarding.MEALS to "usually two meals but I graze",
                Onboarding.WATER to "maybe 2 bottles",
                Onboarding.NUMBERS to Onboarding.CHIP_SHOW_NUMBERS,
                Onboarding.TARGETS to "around 1,800 calories and 100g protein",
            ),
        )
        assertEquals(2, g.mealsPerDay)
        assertTrue(g.snacks)
        assertEquals(4, g.waterGlasses)
        assertEquals(1800, g.calorieTarget)
        assertEquals(100, g.proteinTargetG)
    }

    @Test fun keepItSimpleIgnoresTargets() {
        val g = LocalGoalReader.read(mapOf(Onboarding.NUMBERS to Onboarding.CHIP_KEEP_SIMPLE, Onboarding.TARGETS to "2000"))
        assertFalse(g.showNumbers)
        assertNull(g.calorieTarget)
        assertFalse(Onboarding.shouldAsk(Onboarding.TARGETS, mapOf(Onboarding.NUMBERS to Onboarding.CHIP_KEEP_SIMPLE)))
    }

    @Test fun saneBounds() {
        val g = Goals(mealsPerDay = 40, waterGlasses = 0, calorieTarget = 50).sane()
        assertEquals(6, g.mealsPerDay)
        assertEquals(1, g.waterGlasses)
        assertNull(g.calorieTarget)
    }
}

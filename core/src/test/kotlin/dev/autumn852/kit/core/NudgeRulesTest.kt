package dev.autumn852.kit.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class NudgeRulesTest {
    private val zone = ZoneId.of("America/New_York")
    private fun at(day: Int, hour: Int, minute: Int = 0): Long =
        LocalDateTime.of(2026, 12, day, hour, minute).atZone(zone).toInstant().toEpochMilli()

    // Fed, rested and moved, but no water since yesterday.
    private val noWater = listOf(
        CareEvent(CareKind.MEAL, at(12, 8)), CareEvent(CareKind.MEAL, at(12, 12)),
        CareEvent(CareKind.REST, at(12, 11)), CareEvent(CareKind.MOVE, at(12, 12, 30)),
    )

    @Test fun nudgesAboutTheLowestNeed() {
        assertEquals(Need.WATER, NudgeRules.pick(noWater, Goals(), at(12, 14), zone, 0, null))
    }

    @Test fun quietAtNight() {
        assertNull(NudgeRules.pick(noWater, Goals(), at(12, 21, 30), zone, 0, null))
        assertNull(NudgeRules.pick(noWater, Goals(), at(12, 8, 30), zone, 0, null))
    }

    @Test fun atMostThreeADayAndSpacedOut() {
        assertNull(NudgeRules.pick(noWater, Goals(), at(12, 14), zone, 3, null))
        assertNull(NudgeRules.pick(noWater, Goals(), at(12, 14), zone, 1, at(12, 12)))
    }

    @Test fun neverAboutSomethingJustDone() {
        val justDrank = noWater + CareEvent(CareKind.WATER, at(12, 13, 30))
        val pick = NudgeRules.pick(justDrank, Goals(), at(12, 14), zone, 0, null)
        assert(pick != Need.WATER)
    }

    @Test fun goesQuietAfterThreeDaysAway() {
        assertNull(NudgeRules.pick(noWater, Goals(), at(16, 14), zone, 0, null))
    }

    @Test fun nudgeQuestionIsNotSentToClaudeAndIsReadLocally() {
        val answers = mapOf(Onboarding.NUDGES to Onboarding.CHIP_NUDGES_YES)
        assertEquals(true, Onboarding.wantsNudges(answers))
        assertEquals(Goals(), LocalGoalReader.read(answers))
    }
}

class DrinkCreditTest {
    @Test fun dietSodaCountsForMostOfAGlass() {
        val zone = java.time.ZoneId.of("America/New_York")
        val t = java.time.LocalDateTime.of(2026, 12, 12, 12, 0).atZone(zone).toInstant().toEpochMilli()
        val water = FoxEngine.needsAt(listOf(CareEvent(CareKind.WATER, t, Drink.WATER.credit)), Goals(), t + 1, zone).getValue(Need.WATER)
        val soda = FoxEngine.needsAt(listOf(CareEvent(CareKind.WATER, t, Drink.DIET_SODA.credit)), Goals(), t + 1, zone).getValue(Need.WATER)
        // Both start from the same drifted level, so the difference is the missing quarter of a refill.
        assertEquals(50.0 * (1 - Drink.DIET_SODA.credit), water - soda, 0.5)
    }
}

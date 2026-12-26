package dev.autumn852.kit.core

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class ExerciseTest {
    @Test fun readsActivityAndTime() {
        assertEquals(ExerciseGuess(Exercises.byId("walk_dog"), 30), LocalExerciseReader.read("Walked the dog for half an hour"))
        assertEquals(ExerciseGuess(Exercises.byId("walk_brisk"), 45), LocalExerciseReader.read("brisk walk 45 min"))
        assertEquals(ExerciseGuess(Exercises.byId("yoga"), 90), LocalExerciseReader.read("yoga for 1.5 hours"))
        assertEquals(ExerciseGuess(Exercises.byId("clean"), 80), LocalExerciseReader.read("cleaned the kitchen 1 hr 20 min"))
        assertEquals(ExerciseGuess(Exercises.byId("other"), 30), LocalExerciseReader.read("did stuff"))
    }

    @Test fun burnLeavesOutRestingEnergy() {
        // A 90 kg person walking 60 minutes at 3.5 MET: (3.5 - 1) * 90 * 1 = 225.
        assertEquals(225, Exercises.calories(Exercises.byId("walk"), 60, 90.0))
    }

    @Test fun dailyBalanceCountsHalfOfExercise() {
        val zone = ZoneId.of("America/New_York")
        fun at(h: Int) = LocalDateTime.of(2026, 12, 26, h, 0).atZone(zone).toInstant().toEpochMilli()
        val entries = listOf(
            BalanceEntry(CareKind.MEAL, at(8), 400),
            BalanceEntry(CareKind.MEAL, at(13), 600),
            BalanceEntry(CareKind.WATER, at(14), 0),
            BalanceEntry(CareKind.MOVE, at(17), 300),
        )
        val d = Balance.days(entries, baseBurn = 2000, exerciseShare = 0.5, zone = zone, days = listOf(LocalDate.of(2026, 12, 26))).single()
        assertEquals(1000, d.eaten)
        assertEquals(2150, d.burned)
        assertEquals(1150, d.deficit)
        assertEquals(2, d.meals)
    }
}

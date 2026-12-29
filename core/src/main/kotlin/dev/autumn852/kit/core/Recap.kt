package dev.autumn852.kit.core

import java.time.Instant
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale

/** One card in the weekly recap: a short title, a big number or word, and a kind line. */
data class RecapCard(val title: String, val big: String, val line: String, val count: Int? = null)

data class RecapEvent(val kind: CareKind, val timeMillis: Long, val credit: Double = 1.0, val burned: Int = 0)

/**
 * The weekly recap: only wins and gentle highlights. Misses, over-target days and weight gains never get
 * a card; a card with nothing to celebrate is simply left out.
 */
object WeeklyRecap {
    fun build(
        events: List<RecapEvent>,
        foxName: String,
        zone: ZoneId,
        weeklyChangeKg: Double?,
        hideWeight: Boolean,
        trailProgress: Double?,
        /** Calorie deficit over the days she logged her meals, or null to leave it out. */
        weeklyDeficit: Int? = null,
    ): List<RecapCard> {
        val cards = mutableListOf<RecapCard>()
        cards += RecapCard("Your week with $foxName", foxName, "Let's look back at the good stuff.")

        val meals = events.count { it.kind == CareKind.MEAL || it.kind == CareKind.SNACK }
        if (meals > 0) cards += RecapCard("This week you logged", "$meals ${if (meals == 1) "meal" else "meals"}", "Every one of them fed you both.", meals)

        val drinks = events.filter { it.kind == CareKind.WATER }.sumOf { it.credit }
        if (drinks >= 1.0) {
            val n = drinks.toInt()
            cards += RecapCard("This week you and $foxName had", "$n ${if (n == 1) "drink" else "drinks"}", "Gulp gulp. Two very happy throats.", n)
        }

        val rest = events.count { it.kind == CareKind.REST || it.kind == CareKind.SLEEP }
        val move = events.count { it.kind == CareKind.MOVE }
        if (rest + move > 0) {
            val parts = listOfNotNull(
                rest.takeIf { it > 0 }?.let { "$it ${if (it == 1) "rest" else "rests"}" },
                move.takeIf { it > 0 }?.let { "$it ${if (it == 1) "walk or stretch" else "walks and stretches"}" },
            )
            cards += RecapCard("This week you made time for", parts.joinToString(" and "), "Resting and moving are care too.", rest + move)
        }

        val burned = events.sumOf { it.burned }
        if (burned >= 50) cards += RecapCard("Moving burned about", "$burned calories", "Every step counted, for both of you.", burned)

        if (weeklyDeficit != null && weeklyDeficit >= 500) {
            cards += RecapCard("On the days you logged", "$weeklyDeficit calories", "That's the deficit we built together, one day at a time.", weeklyDeficit)
        }

        if (events.isNotEmpty()) {
            val best = events.groupBy { DayClock.dayOf(it.timeMillis, zone).dayOfWeek }.maxBy { it.value.size }
            val day = best.key.getDisplayName(TextStyle.FULL, Locale.getDefault())
            cards += RecapCard("Your coziest day was", day, "$foxName still talks about it.")
        }

        if (weeklyChangeKg != null && weeklyChangeKg < -0.05) {
            if (hideWeight) {
                cards += RecapCard("On the trail", "New spot!", "$foxName marked how far you walked together this week.")
            } else {
                val lb = "%.1f".format(Units.kgToLb(-weeklyChangeKg))
                cards += RecapCard("The trail moved", "$lb lb", "Closer to the lookout. One step at a time.")
            }
        } else if (trailProgress != null && trailProgress > 0.0) {
            val pct = (trailProgress * 100).toInt()
            if (pct > 0) cards += RecapCard("So far on the trail", "$pct%", "Of the way to your goal. Look how far you've come.", pct)
        }

        val warmth = events.sumOf { it.kind.warmth }
        if (warmth > 0) cards += RecapCard("$foxName gained", "+$warmth warmth", "That's a lot of love in one week.", warmth)

        cards += RecapCard("Thank you", "for taking care of us", "Here's to next week, together.")
        return cards
    }
}

package dev.autumn852.kit.core

/** One friendly onboarding question. Answered with a chip, or in her own words. */
data class Question(
    val id: String,
    val prompt: String,
    val chips: List<String>,
    val textHint: String = "Or tell me in your own words",
    val skippable: Boolean = false,
)

object Onboarding {
    const val MEALS = "meals"
    const val WATER = "water"
    const val REST = "rest"
    const val MOVE = "move"
    const val NUMBERS = "numbers"
    const val TARGETS = "targets"
    const val NUDGES = "nudges"

    const val CHIP_SHOW_NUMBERS = "Show me the numbers"
    const val CHIP_KEEP_SIMPLE = "Keep it simple"
    const val CHIP_NO_TARGET = "No number, just help me eat regularly"
    const val CHIP_NUDGES_YES = "Yes please"
    const val CHIP_NUDGES_NO = "No thanks"

    val nameSuggestions = listOf("Maple", "Ember", "Juniper", "Biscuit")

    /** Questions in order. [TARGETS] is only asked when she wants to see numbers. */
    fun questions(foxName: String): List<Question> = listOf(
        Question(
            MEALS,
            "On a good day, how often do you like to eat?",
            listOf("2 meals", "3 meals", "3 meals and snacks", "It's all over the place"),
        ),
        Question(
            WATER,
            "How's water going for you lately?",
            listOf("I forget a lot", "A few glasses", "Pretty good"),
        ),
        Question(
            REST,
            "Do you get to take little breaks during the day?",
            listOf("Rarely", "Sometimes", "Usually"),
        ),
        Question(
            MOVE,
            "Any kind of moving you enjoy? Walks, stretching, dancing in the kitchen, it all counts.",
            listOf("Walks", "Stretching", "Dancing", "Not much right now"),
        ),
        Question(
            NUMBERS,
            "When you log food, want to see calories and nutrients, or keep it simple with just $foxName?",
            listOf(CHIP_SHOW_NUMBERS, CHIP_KEEP_SIMPLE),
            textHint = "",
        ),
        Question(
            TARGETS,
            "Is there a daily calorie or protein number you're aiming for? It's totally fine to skip this.",
            listOf(CHIP_NO_TARGET),
            textHint = "For example: about 1800 calories",
            skippable = true,
        ),
        Question(
            NUDGES,
            "Want me to give you a gentle nudge when I'm hungry or thirsty? Never at night, and never more than three a day.",
            listOf(CHIP_NUDGES_YES, CHIP_NUDGES_NO),
            textHint = "",
        ),
    )

    fun wantsNudges(answers: Map<String, String>): Boolean = answers[NUDGES] == CHIP_NUDGES_YES

    fun shouldAsk(questionId: String, answers: Map<String, String>): Boolean =
        questionId != TARGETS || answers[NUMBERS] != CHIP_KEEP_SIMPLE
}

/**
 * Turns onboarding answers into goals without any network. Used when there's no Claude key, no
 * connection, or Claude's answer can't be used. Chips map directly; free text is read for numbers.
 */
object LocalGoalReader {
    private val numberRegex = Regex("""(\d{1,4}(?:[.,]\d+)?)""")

    fun read(answers: Map<String, String>): Goals {
        var g = Goals()
        answers[Onboarding.MEALS]?.let { a ->
            g = when (a) {
                "2 meals" -> g.copy(mealsPerDay = 2, snacks = false)
                "3 meals" -> g.copy(mealsPerDay = 3, snacks = false)
                "3 meals and snacks", "It's all over the place" -> g.copy(mealsPerDay = 3, snacks = true)
                else -> g.copy(
                    mealsPerDay = firstNumber(a)?.toInt() ?: wordNumber(a) ?: 3,
                    snacks = a.contains("snack", ignoreCase = true) || a.contains("graz", ignoreCase = true),
                )
            }
        }
        answers[Onboarding.WATER]?.let { a ->
            g = g.copy(
                waterGlasses = when (a) {
                    "I forget a lot" -> 4
                    "A few glasses" -> 6
                    "Pretty good" -> 8
                    else -> {
                        val n = firstNumber(a) ?: wordNumber(a)?.toDouble()
                        when {
                            n == null -> 6
                            a.contains("bottle", ignoreCase = true) -> (n * 2).toInt()
                            a.contains("liter", ignoreCase = true) || a.contains("litre", ignoreCase = true) -> (n * 4).toInt()
                            else -> n.toInt()
                        }
                    }
                },
            )
        }
        answers[Onboarding.REST]?.let { a ->
            g = g.copy(
                restBreaks = when (a) {
                    "Rarely" -> 1
                    "Sometimes" -> 2
                    "Usually" -> 3
                    else -> firstNumber(a)?.toInt() ?: wordNumber(a) ?: 2
                },
            )
        }
        answers[Onboarding.MOVE]?.let { a ->
            g = g.copy(moveTimes = firstNumber(a)?.toInt()?.takeIf { it <= 6 } ?: 1)
        }
        answers[Onboarding.NUMBERS]?.let { a -> g = g.copy(showNumbers = a != Onboarding.CHIP_KEEP_SIMPLE) }
        if (g.showNumbers) {
            answers[Onboarding.TARGETS]?.takeIf { it != Onboarding.CHIP_NO_TARGET }?.let { a -> g = readTargets(a, g) }
        }
        return g.sane()
    }

    internal fun readTargets(text: String, goals: Goals): Goals {
        var g = goals
        val lower = text.lowercase()
        // Look at each number with the words right after it.
        Regex("""(\d{1,2}[,.]?\d{3}|\d{2,4})\s*(k?cal\w*|g\b|grams?\b|protein)?""").findAll(lower).forEach { m ->
            val value = m.groupValues[1].replace(",", "").replace(".", "").toIntOrNull() ?: return@forEach
            val unit = m.groupValues[2]
            val after = lower.substring(m.range.last + 1).take(20)
            when {
                unit.startsWith("g") || unit.startsWith("gram") || unit == "protein" || after.trimStart().startsWith("protein") ->
                    g = g.copy(proteinTargetG = value)
                unit.contains("cal") || value >= 800 -> g = g.copy(calorieTarget = value)
            }
        }
        return g
    }

    private fun firstNumber(text: String): Double? =
        numberRegex.find(text)?.groupValues?.get(1)?.replace(",", ".")?.toDoubleOrNull()

    private fun wordNumber(text: String): Int? {
        val words = mapOf("one" to 1, "two" to 2, "three" to 3, "four" to 4, "five" to 5, "six" to 6, "seven" to 7, "eight" to 8, "ten" to 10)
        val lower = text.lowercase()
        return words.entries.firstOrNull { Regex("""\b${it.key}\b""").containsMatchIn(lower) }?.value
    }
}

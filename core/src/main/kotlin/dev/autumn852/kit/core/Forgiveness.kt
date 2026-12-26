package dev.autumn852.kit.core

import java.time.Instant
import java.time.ZoneId

/**
 * The fox's way of saying it's okay. Missed logs, quiet days and days over the calorie number all get
 * kindness and an easy next step, never a tally or a warning. There are no streaks to break.
 */
object Forgiveness {
    private val overTarget = listOf(
        "Over your number today, and that's okay. One day doesn't undo anything. {name} is proud you're still logging.",
        "Some days need more fuel. Logging it honestly is the win. Tomorrow's a fresh page.",
        "{name} doesn't count your calories, just your cuddles. We'll pick back up together tomorrow.",
        "A bigger day happens to everyone. Keep going, you're doing the hard part by showing up.",
    )
    private val freshPage = listOf(
        "Yesterday was a quiet one, and that's completely okay. Today is a fresh page.",
        "Missed a few logs yesterday? No catching up needed. Let's just do the next small thing.",
        "{name} isn't keeping score. Want to start with a glass of water together?",
        "New day, clean slate. {name} is just glad you're here.",
    )
    private val overReaction = listOf(
        "Thanks for logging it. Every honest log counts, and so do you.",
        "Logged! Over your number is okay. Tomorrow's a fresh start.",
    )

    /** A gentle card for the Fox tab, or null when nothing needs saying. */
    fun line(
        name: String,
        nowMillis: Long,
        zone: ZoneId,
        lastEventMillis: Long?,
        yesterdayCount: Int,
        goals: Goals,
        todayCalories: Int,
        seed: Int,
    ): String? {
        val target = goals.calorieTarget
        if (goals.showNumbers && target != null && todayCalories > target) return pick(overTarget, name, seed)
        val hour = Instant.ofEpochMilli(nowMillis).atZone(zone).hour
        val dailyGoal = goals.mealsPerDay + goals.waterGlasses + goals.restBreaks + goals.moveTimes
        val recentlyActive = lastEventMillis != null && nowMillis - lastEventMillis < 48L * 60 * 60 * 1000
        if (recentlyActive && hour < 15 && yesterdayCount < dailyGoal * 0.4) return pick(freshPage, name, seed)
        return null
    }

    /** Said instead of the usual reaction when a meal takes the day over the calorie number. */
    fun overTargetReaction(name: String, seed: Int): String = pick(overReaction, name, seed)

    private fun pick(options: List<String>, name: String, seed: Int) =
        options[Math.floorMod(seed, options.size)].replace("{name}", name)
}

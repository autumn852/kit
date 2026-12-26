package dev.autumn852.kit.core

import kotlinx.serialization.Serializable
import kotlin.math.roundToInt

@Serializable
enum class Sex(val label: String) { FEMALE("Female"), MALE("Male"), UNSPECIFIED("Prefer not to say") }

@Serializable
enum class Activity(val factor: Double, val label: String) {
    SEDENTARY(1.2, "Mostly sitting"),
    LIGHT(1.375, "On my feet some of the day"),
    MODERATE(1.55, "Active most days"),
    ACTIVE(1.725, "Very active"),
}

@Serializable
enum class Pace(val lbPerWeek: Double, val label: String) {
    GENTLE(0.5, "Gentle, about half a pound a week"),
    STEADY(1.0, "Steady, about a pound a week"),
    FASTER(1.5, "Faster, about a pound and a half a week"),
}

/** What the calorie plan needs to know. Kept on the phone only; never sent to Claude. */
@Serializable
data class Profile(
    val ageYears: Int? = null,
    val heightCm: Double? = null,
    val weightKg: Double? = null,
    val sex: Sex = Sex.UNSPECIFIED,
    val activity: Activity = Activity.LIGHT,
    val goalWeightKg: Double? = null,
    val pace: Pace = Pace.STEADY,
    val pregnantOrBreastfeeding: Boolean = false,
    val diabetesOrMeds: Boolean = false,
    val eatingDisorderHistory: Boolean = false,
    val doctorNote: String? = null,
)

object Units {
    private const val KG_PER_LB = 0.45359237
    fun lbToKg(lb: Double) = lb * KG_PER_LB
    fun kgToLb(kg: Double) = kg / KG_PER_LB
    fun feetInchesToCm(feet: Int, inches: Int) = (feet * 12 + inches) * 2.54
    fun cmToFeetInches(cm: Double): Pair<Int, Int> {
        val totalInches = (cm / 2.54).roundToInt()
        return totalInches / 12 to totalInches % 12
    }
    fun formatLb(kg: Double): String = "%.1f".format(kgToLb(kg))
}

data class CaloriePlan(
    /** Daily calories to aim for, or null when height, weight or age is missing. */
    val target: Int?,
    val maintenance: Int?,
    val losing: Boolean,
    val lbPerWeek: Double,
    /** Plain-words notes to show with the plan (why it's at maintenance, what was capped, and so on). */
    val notes: List<String>,
    /** True when numbers could be unhelpful (past eating struggles); she can still turn them on. */
    val suggestHideNumbers: Boolean = false,
)

/**
 * Daily calorie target: Mifflin-St Jeor resting energy times an activity factor, minus a deficit for
 * the chosen pace (500 calories a day per pound a week). The deficit never exceeds a quarter of
 * maintenance, the target never goes below a common adult floor (1200 for women, 1500 for men), and
 * several health answers keep the plan at maintenance with a pointer to a doctor instead.
 */
object CalorieMath {
    const val CAL_PER_LB_PER_WEEK = 500.0

    fun floor(sex: Sex): Int = if (sex == Sex.MALE) 1500 else 1200

    fun bmr(p: Profile): Double? {
        val w = p.weightKg ?: return null
        val h = p.heightCm ?: return null
        val a = p.ageYears ?: return null
        val sexTerm = when (p.sex) {
            Sex.MALE -> 5.0
            Sex.FEMALE -> -161.0
            Sex.UNSPECIFIED -> -78.0
        }
        return 10 * w + 6.25 * h - 5 * a + sexTerm
    }

    fun bmi(weightKg: Double, heightCm: Double): Double = weightKg / ((heightCm / 100) * (heightCm / 100))

    /** Keeps a target she types in Settings within safe bounds. */
    fun clampTarget(value: Int, sex: Sex, maintenance: Int?): Int {
        val lower = minOf(floor(sex), maintenance ?: floor(sex))
        return value.coerceIn(lower, 5000)
    }

    fun plan(p: Profile): CaloriePlan {
        val base = bmr(p)
        if (base == null) {
            return CaloriePlan(null, null, false, 0.0, listOf("Add your height, weight and age in Settings to get a daily calorie number."))
        }
        val maintenance = round10(base * p.activity.factor)
        val notes = mutableListOf<String>()
        fun maintain(note: String? = null, hide: Boolean = false): CaloriePlan {
            note?.let { notes += it }
            if (!p.doctorNote.isNullOrBlank()) notes += "Your doctor's advice comes first. You can change this number any time in Settings."
            return CaloriePlan(maintenance, maintenance, false, 0.0, notes, hide)
        }

        val age = p.ageYears ?: 0
        val weight = p.weightKg ?: 0.0
        val height = p.heightCm ?: 0.0
        if (age < 18) return maintain("Weight-loss targets are meant for adults, so this stays at maintenance.")
        if (p.pregnantOrBreastfeeding) {
            return maintain("Pregnancy and breastfeeding need extra energy, so this stays at maintenance. Your doctor or midwife can tell you what's right for you.")
        }
        if (p.eatingDisorderHistory) {
            return maintain(
                "Since you've struggled with eating before, this stays at maintenance and the focus is regular meals, because dieting can bring those struggles back. A doctor or dietitian can help set a weight goal safely.",
                hide = true,
            )
        }
        if (bmi(weight, height) < 18.5) return maintain("Your weight is already on the low side for your height, so this stays at maintenance.")
        val goal = p.goalWeightKg
        if (goal == null) return maintain("No goal weight set, so this is your maintenance number.")
        if (goal >= weight) return maintain("Your goal is at or above your current weight, so this is your maintenance number.")

        var pace = p.pace
        if (p.diabetesOrMeds && pace != Pace.GENTLE) {
            pace = Pace.GENTLE
            notes += "Because of diabetes or medicine, I picked a gentle pace. It's worth checking a calorie goal with your doctor."
        } else if (p.diabetesOrMeds) {
            notes += "With diabetes or medicine involved, it's worth checking a calorie goal with your doctor."
        }
        val deficit = minOf(pace.lbPerWeek * CAL_PER_LB_PER_WEEK, maintenance * 0.25)
        val floor = minOf(floor(p.sex), maintenance)
        var target = round10(maintenance - deficit)
        if (target < floor) {
            target = floor
            notes += "I kept this at $floor calories, a common minimum for adults, so progress may be a little slower."
        } else if (deficit < pace.lbPerWeek * CAL_PER_LB_PER_WEEK) {
            notes += "I capped the pace a little so the plan stays comfortable."
        }
        if (bmi(goal, height) < 18.5) {
            notes += "Your goal weight is below the usual healthy range for your height. You might talk it over with your doctor."
        }
        if (!p.doctorNote.isNullOrBlank()) notes += "Your doctor's advice comes first. You can change this number any time in Settings."
        val actualPace = (maintenance - target) / CAL_PER_LB_PER_WEEK
        return CaloriePlan(target, maintenance, true, actualPace, notes)
    }

    private fun round10(v: Double): Int = (v / 10.0).roundToInt() * 10
}

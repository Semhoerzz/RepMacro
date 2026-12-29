package com.macrolog.app.data

import kotlin.math.roundToInt

enum class Sex(val label: String) { FEMALE("Female"), MALE("Male"), UNSPECIFIED("Rather not say") }

enum class ActivityLevel(val label: String, val detail: String, val factor: Double) {
    SITTING("Mostly sitting", "Desk job, little exercise", 1.2),
    LIGHT("Lightly active", "Training 1 to 3 days a week, or on your feet a bit", 1.375),
    ACTIVE("Active", "Training 3 to 5 days a week", 1.55),
    VERY_ACTIVE("Very active", "Hard training most days, or a physical job", 1.725),
}

enum class Aim(val label: String, val paces: List<Double>) {
    LOSE("Lose weight", listOf(0.25, 0.5, 0.75)),
    MAINTAIN("Stay the same", listOf(0.0)),
    GAIN("Gain muscle", listOf(0.1, 0.2, 0.35)),
}

data class Profile(
    val sex: Sex? = null, val birthYear: Int? = null, val heightCm: Double? = null, val weightKg: Double? = null,
    val activity: ActivityLevel? = null, val aim: Aim? = null,
    /** 0, 1 or 2: slow, steady or fast. */
    val pace: Int = 1,
)

/** A starting point worked out from the profile, with anything the user should know about it. */
data class Plan(val goals: Goals, val maintenance: Double, val note: String?)

/**
 * Mifflin-St Jeor for energy at rest, times an activity factor, plus or minus the energy in the weekly change
 * (about 7,700 kcal per kg). Null until everything needed has been filled in.
 */
fun planFor(p: Profile, year: Int): Plan? {
    val sex = p.sex ?: return null
    val age = year - (p.birthYear ?: return null)
    val h = p.heightCm ?: return null
    val w = p.weightKg ?: return null
    val aim = p.aim ?: return null
    val rest = 10 * w + 6.25 * h - 5 * age + when (sex) { Sex.MALE -> 5; Sex.FEMALE -> -161; Sex.UNSPECIFIED -> -78 }
    val maintenance = rest * (p.activity ?: return null).factor
    val m2 = (h / 100) * (h / 100)
    val bmi = w / m2
    val held = when {
        aim == Aim.MAINTAIN -> null
        age < 18 -> "Under 18, your body is still growing, so this keeps your weight steady. A doctor or dietitian can help with other goals."
        aim == Aim.LOSE && bmi < 18.5 -> "Your weight is already low for your height, so this keeps it steady. Please talk to a doctor before trying to lose more."
        else -> null
    }
    val weekly = if (held != null) 0.0 else aim.paces[p.pace.coerceIn(aim.paces.indices)] * (if (aim == Aim.LOSE) -1 else 1)
    val floor = when (sex) { Sex.MALE -> 1500.0; Sex.FEMALE -> 1200.0; Sex.UNSPECIFIED -> 1350.0 }
    val wanted = maintenance + weekly * 7700 / 7
    // Someone small and inactive can maintain on less than the floor; only a deficit is held back.
    val kcal = if (weekly < 0) maxOf(wanted, minOf(floor, maintenance)) else wanted
    val note = held ?: if (kcal > wanted + 1) "Eating less than this makes it hard to get what your body needs, so weight will come off more slowly than you picked." else null

    val rounded = (kcal / 10).roundToInt() * 10.0
    // Protein follows body size, not body fat: above a BMI of 27 it stops rising with weight.
    val protein = minOf(1.8 * minOf(w, 27 * m2), rounded * 0.35 / 4).roundToInt().toDouble()
    val fat = (rounded * 0.28 / 9).roundToInt().toDouble()
    val carbs = ((rounded - protein * 4 - fat * 9) / 4).roundToInt().toDouble()
    return Plan(Goals(rounded, protein, carbs, fat), maintenance, note)
}

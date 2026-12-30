package com.repmacro.app.data

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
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
    /** No fixed pace: [Profile.balance] says where the weight goes. */
    RECOMP("Build muscle and lose fat", emptyList()),
    MAINTAIN("Stay the same", listOf(0.0)),
    GAIN("Gain muscle", listOf(0.1, 0.2, 0.35)),
}

data class Profile(
    val sex: Sex? = null, val birthYear: Int? = null, val heightCm: Double? = null, val weightKg: Double? = null,
    val activity: ActivityLevel? = null, val aim: Aim? = null,
    /** 0, 1 or 2: slow, steady or fast. */
    val pace: Int = 1,
    /** For [Aim.RECOMP]: from 0, mostly losing fat, to [BALANCE_MOST], mostly gaining muscle. */
    val balance: Int = BALANCE_MOST / 2,
    val goalKg: Double? = null,
    /** The weight at the time the goal weight was set. */
    val goalFromKg: Double? = null,
) {
    /** The goal weight, unless the aim is to stay the same. */
    val target: Double? get() = goalKg.takeIf { aim != null && aim != Aim.MAINTAIN }
}

const val BALANCE_MOST = 10

/** How far below or above what someone burns they eat to build muscle and lose fat at once: from 15% under to 5% over. */
fun recompShift(balance: Int) = -.15 + .20 * balance.coerceIn(0, BALANCE_MOST) / BALANCE_MOST

/** A starting point worked out from the profile, with anything the user should know about it. */
data class Plan(
    val goals: Goals, val maintenance: Double, val note: String?,
    /** What the body weight should do in a week, in kg. */
    val weekly: Double,
)

private const val KCAL_PER_KG = 7700.0
/** Below this BMI the app doesn't help to lose weight. */
private const val LOW_BMI = 18.5
/** The lowest weight that can be a goal for someone of this height, rounded up to 0.1 kg. */
fun lowestGoal(heightCm: Double) = ceil(LOW_BMI * (heightCm / 100) * (heightCm / 100) * 10) / 10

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
        (aim == Aim.LOSE || aim == Aim.RECOMP && recompShift(p.balance) < 0) && bmi < LOW_BMI -> "Your weight is already low for your height, so this keeps it steady. Please talk to a doctor before trying to lose more."
        else -> null
    }
    val weekly = when {
        held != null -> 0.0
        aim == Aim.RECOMP -> maintenance * recompShift(p.balance) * 7 / KCAL_PER_KG
        else -> aim.paces[p.pace.coerceIn(aim.paces.indices)] * (if (aim == Aim.LOSE) -1 else 1)
    }
    val floor = when (sex) { Sex.MALE -> 1500.0; Sex.FEMALE -> 1200.0; Sex.UNSPECIFIED -> 1350.0 }
    val wanted = maintenance + weekly * KCAL_PER_KG / 7
    // Someone small and inactive can maintain on less than the floor; only a deficit is held back.
    val kcal = if (weekly < 0) maxOf(wanted, minOf(floor, maintenance)) else wanted
    val note = held ?: if (kcal > wanted + 1) "Eating less than this makes it hard to get what your body needs, so weight will come off more slowly than you picked." else null

    val rounded = (kcal / 10).roundToInt() * 10.0
    // Protein follows body size, not body fat: above a BMI of 27 it stops rising with weight. Building muscle while losing fat takes the most.
    val protein = minOf((if (aim == Aim.RECOMP) 2.2 else 1.8) * minOf(w, 27 * m2), rounded * 0.35 / 4).roundToInt().toDouble()
    val fat = (rounded * 0.28 / 9).roundToInt().toDouble()
    val carbs = ((rounded - protein * 4 - fat * 9) / 4).roundToInt().toDouble()
    return Plan(Goals(rounded, protein, carbs, fat), maintenance, note, (kcal - maintenance) * 7 / KCAL_PER_KG)
}

/** Whether [kg] is at or past the goal weight, coming from [from]. */
fun reached(kg: Double, goal: Double, from: Double) = if (goal <= from) kg <= goal + .05 else kg >= goal - .05

/**
 * Weeks until the goal weight if the daily goals are followed and kept up to date, since a lighter body burns less.
 * Zero once it is reached, null when this plan doesn't lead there within [MOST_WEEKS].
 */
fun weeksToGoal(p: Profile, year: Int): Int? {
    val goal = p.target ?: return null
    var kg = p.weightKg ?: return null
    if (reached(kg, goal, p.goalFromKg ?: kg)) return 0
    val from = kg
    for (week in 1..MOST_WEEKS) {
        val weekly = planFor(p.copy(weightKg = kg), year)?.weekly ?: return null
        if (weekly == 0.0 || (weekly < 0) != (goal < from)) return null
        kg += weekly
        if (reached(kg, goal, from)) return week
    }
    return null
}
const val MOST_WEEKS = 208

/** Kilos a week over the last four weeks, from a straight line through the weigh-ins. Null until they span two weeks. */
fun trend(all: List<WeighIn>, today: LocalDate): Double? {
    val w = all.filter { it.date > today.minusDays(28) && it.date <= today }
    if (w.size < 3 || ChronoUnit.DAYS.between(w.minOf { it.date }, w.maxOf { it.date }) < 13) return null
    val x = w.map { (it.at - w[0].at) / 604_800_000.0 }
    val mx = x.average(); val my = w.map { it.kg }.average()
    return x.indices.sumOf { (x[it] - mx) * (w[it].kg - my) } / x.sumOf { (it - mx) * (it - mx) }
}

/** Weeks until the goal weight at [weekly] kilos a week, or null when that leads nowhere. */
fun weeksAt(kg: Double, goal: Double, weekly: Double): Int? =
    if (abs(weekly) < .03 || (weekly < 0) != (goal < kg)) null else ceil((goal - kg) / weekly - 1e-9).toInt().takeIf { it <= MOST_WEEKS }

/** "About 6 weeks, around 14 March" or "About 5 months, around August 2027" */
fun timeText(weeks: Int, today: LocalDate): String {
    val on = today.plusWeeks(weeks.toLong())
    // The further away, the less exact.
    val left = if (weeks < 18) "$weeks ${if (weeks == 1) "week" else "weeks"}" else "${(weeks * 7 / 30.44).roundToInt()} months"
    return "About $left, around ${on.format(DateTimeFormatter.ofPattern(if (weeks < 9) "d MMMM" else "MMMM yyyy", Locale.US))}"
}

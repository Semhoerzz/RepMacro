package com.repmacro.app.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import java.time.LocalDate
import kotlin.math.roundToInt

const val METERS_PER_MILE = 1609.344

/** A whole day. */
const val MAX_CARDIO_SECONDS = 86_400

/** Used for estimates until the user's own weight is known. */
const val TYPICAL_KG = 75.0

/**
 * Exercises where the speed says more about the effort than the kind of exercise does: miles per hour with the MET at
 * that speed, from the 2024 Adult Compendium of Physical Activities (codes 17151 to 17231, 12028 to 12132 and 01018 to 01050).
 */
enum class Pace(vararg points: Pair<Double, Double>) {
    WALK(1.5 to 2.3, 2.2 to 2.8, 2.5 to 3.0, 3.1 to 3.8, 3.7 to 4.8, 4.2 to 5.5, 4.7 to 7.0, 5.25 to 8.5),
    RUN(4.1 to 6.5, 4.55 to 7.8, 5.1 to 8.5, 5.65 to 9.0, 6.15 to 9.3, 6.7 to 10.5, 7.0 to 11.0, 7.5 to 11.8, 8.0 to 12.0, 8.6 to 12.5, 9.0 to 13.0, 10.0 to 14.8, 11.0 to 16.8, 12.0 to 18.5),
    RIDE(5.5 to 3.5, 9.4 to 5.8, 11.0 to 6.8, 13.0 to 8.0, 15.0 to 10.0, 17.5 to 12.0);

    private val points = points.toList()

    fun met(metersPerSecond: Double): Double {
        val mph = metersPerSecond * 3600 / METERS_PER_MILE
        if (mph <= points.first().first) return points.first().second
        val i = points.indexOfFirst { it.first >= mph }
        if (i < 0) return points.last().second
        val (x0, y0) = points[i - 1]
        val (x1, y1) = points[i]
        return y0 + (y1 - y0) * (mph - x0) / (x1 - x0)
    }
}

/** What makes an exercise cardio. [met] is how many times more energy it takes than resting. */
data class Cardio(val met: Double, val pace: Pace? = null) {
    /**
     * Calories on top of what the body burns at rest anyway, because the daily goal already counts those. At rest that is
     * about 1 kcal per kg an hour.
     */
    fun kcal(seconds: Int?, meters: Double?, bodyKg: Double?): Double {
        if (seconds == null || seconds <= 0) return 0.0
        val m = if (pace != null && meters != null && meters > 0) pace.met(meters / seconds) else met
        return (m - 1).coerceAtLeast(0.0) * (bodyKg ?: TYPICAL_KG) * seconds / 3600
    }
}

/** For cardio exercises the user makes. */
enum class Effort(val label: String, val met: Double) { EASY("Easy", 3.0), MODERATE("Moderate", 5.0), HARD("Hard", 8.0) }

/** What a round of this exercise burned: the number the user typed, or else an estimate. */
fun SessionExercise.kcal(s: WorkSet): Double = cardio?.let { s.kcal ?: it.kcal(s.seconds, s.meters, bodyKg) } ?: 0.0

val Workout.cardioKcal: Double get() = rawExercises.sumOf { e -> e.done.sumOf { e.exercise.kcal(it) } }
val Workout.cardioSeconds: Int get() = rawExercises.sumOf { e -> e.done.sumOf { it.seconds ?: 0 } }
val Workout.meters: Double get() = rawExercises.sumOf { e -> e.done.sumOf { it.meters ?: 0.0 } }
fun List<Workout>.cardioKcal(date: LocalDate): Double = sumOf { if (it.session.date == date) it.cardioKcal else 0.0 }

/**
 * Calories that may be eaten on top of the goal. A watch usually measures the cardio that was also logged here, so the
 * higher of the two counts and never both.
 *
 * @param active active calories from Health Connect
 */
fun Prefs.earned(active: Double?, cardio: Double): Double = maxOf(if (addBurned) active ?: 0.0 else 0.0, if (addCardio) cardio else 0.0)

/** "25" or "25.5" */
fun minutesText(seconds: Int) = trimmed(seconds / 60.0, 10)
fun distanceNumber(meters: Double, miles: Boolean) = trimmed(meters / if (miles) METERS_PER_MILE else 1000.0, 100)
fun distanceText(meters: Double, miles: Boolean) = "${distanceNumber(meters, miles)} ${if (miles) "mi" else "km"}"
fun toMeters(shown: Double, miles: Boolean) = shown * if (miles) METERS_PER_MILE else 1000.0
private fun trimmed(v: Double, parts: Int) = ((v * parts).roundToInt() / parts.toDouble()).toBigDecimal().stripTrailingZeros().toPlainString()

/** Steps on one day, with the goal of that day: raising the goal later doesn't take away what was reached. */
@Entity(tableName = "steps")
data class DaySteps(@PrimaryKey val date: LocalDate, val count: Long, val goal: Int) {
    val reached get() = goal > 0 && count >= goal
}

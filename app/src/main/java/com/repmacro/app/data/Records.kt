package com.repmacro.app.data

/** What someone can be best at in an exercise. */
enum class RecordKind(val label: String) {
    WEIGHT("Heaviest weight"), ONE_REP("Best estimated one-rep max"),
    /** Only for exercises done without weight. */
    REPS("Most reps"),
}

/** The set that holds a record. [value] is in kg, or in reps for [RecordKind.REPS]. */
data class Best(val value: Double, val set: WorkSet, val session: Session)

/** Everything someone is best at in one exercise. */
data class ExerciseBests(val key: String, val name: String, val best: Map<RecordKind, Best>) {
    /** The one to show first. */
    val top: Best get() = best[RecordKind.WEIGHT] ?: best.getValue(RecordKind.REPS)
    val latest: Session get() = best.values.maxBy { it.session.startedAt }.session
}

/** Records broken in one workout, at most one line per exercise. */
data class NewRecord(val name: String, val key: String, val kinds: List<RecordKind>, val set: WorkSet)

/** Epley's formula. Past twelve reps it says little about strength, so those sets are left out. */
fun oneRepMax(kg: Double, reps: Int): Double? = if (kg <= 0 || reps !in 1..12) null else if (reps == 1) kg else kg * (1 + reps / 30.0)

/** Rounding between kg and lb must not count as progress. */
private const val STEP = 0.05

private fun value(kind: RecordKind, s: WorkSet): Double? {
    val kg = s.weightKg ?: 0.0
    val reps = s.reps?.takeIf { it > 0 } ?: return null
    return when (kind) {
        RecordKind.WEIGHT -> kg.takeIf { it > 0 }
        RecordKind.ONE_REP -> oneRepMax(kg, reps)
        RecordKind.REPS -> reps.toDouble().takeIf { kg <= 0 }
    }
}

/**
 * Goes through finished workouts from old to new. Records follow from the workouts themselves, so correcting or
 * deleting one also corrects the records. The first time an exercise is done sets the mark to beat.
 */
class RecordBook(workouts: List<Workout> = emptyList()) {
    private val seen = workouts.mapTo(mutableSetOf()) { it.session.id.takeIf { _ -> it.session.endedAt != null } }
    /** False for a workout that was finished a moment ago and isn't in here yet. */
    operator fun contains(workout: Long) = workout in seen
    private val held = mutableMapOf<String, ExerciseBests>()
    /** Records broken, by workout id. */
    val broken = mutableMapOf<Long, List<NewRecord>>()
    /** One per exercise, the most recent records first. */
    val bests: List<ExerciseBests> get() = held.values.sortedByDescending { it.latest.startedAt }

    init {
        workouts.filter { it.session.endedAt != null }.sortedBy { it.session.startedAt }.forEach { w ->
            compare(w).takeIf { it.isNotEmpty() }?.let { broken[w.session.id] = it }
            byExercise(w).forEach { (key, sets) ->
                val before = held[key]
                val now = before?.best.orEmpty().toMutableMap()
                RecordKind.entries.forEach { k -> best(k, sets)?.let { (s, v) -> if (v > (now[k]?.value ?: 0.0) + STEP) now[k] = Best(v, s, w.session) } }
                if (now.isNotEmpty()) held[key] = ExerciseBests(key, w.rawExercises.first { it.exercise.exerciseKey == key }.exercise.name, now)
            }
        }
    }

    /** What this workout does better than everything in the book. */
    fun compare(w: Workout): List<NewRecord> = byExercise(w).mapNotNull { (key, sets) ->
        val before = held[key]?.best ?: return@mapNotNull null
        val better = RecordKind.entries.mapNotNull { k ->
            // Going from bodyweight to weights, or back, is something else rather than something better.
            val mark = before[k]?.value ?: return@mapNotNull null
            if (k == RecordKind.REPS && RecordKind.WEIGHT in before) return@mapNotNull null
            best(k, sets)?.takeIf { it.second > mark + STEP }?.let { k to it.first }
        }
        better.firstOrNull()?.let { (_, set) -> NewRecord(w.exercises.first { it.exercise.exerciseKey == key }.exercise.name, key, better.map { it.first }, set) }
    }

    private fun byExercise(w: Workout) = w.exercises.filter { it.done.isNotEmpty() }.groupBy({ it.exercise.exerciseKey }, { it.done }).mapValues { it.value.flatten() }
    private fun best(k: RecordKind, sets: List<WorkSet>) = sets.mapNotNull { s -> value(k, s)?.let { s to it } }.maxByOrNull { it.second }
}

/** Totals over a number of workouts. */
data class Lifted(val workouts: Int, val kg: Double, val sets: Int, val minutes: Long, val heaviest: Workout?)

fun lifted(workouts: List<Workout>): Lifted {
    val done = workouts.filter { it.session.endedAt != null }
    return Lifted(done.size, done.sumOf { it.volumeKg }, done.sumOf { it.setCount }, done.sumOf { it.minutes ?: 0 }, done.maxByOrNull { it.volumeKg }?.takeIf { it.volumeKg > 0 })
}

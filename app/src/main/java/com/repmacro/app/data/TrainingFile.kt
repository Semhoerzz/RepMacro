package com.repmacro.app.data

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.InputStream

/** Shown to the user as it is. */
class TransferException(message: String) : Exception(message)

/** The user's own exercises, own workouts and finished sessions, on their way to or from a file. */
data class TrainingFile(
    /** Each with the key that workouts and sessions in the same file know it by. */
    val exercises: List<Exercise> = emptyList(),
    val workouts: List<FileWorkout> = emptyList(),
    val sessions: List<FileSession> = emptyList(),
) {
    val isEmpty get() = exercises.isEmpty() && workouts.isEmpty() && sessions.isEmpty()

    /** Leaves out what wasn't chosen, but keeps the own exercises that the rest needs. */
    fun only(withExercises: Boolean, withWorkouts: Boolean, withSessions: Boolean): TrainingFile {
        val w = if (withWorkouts) workouts else emptyList()
        val s = if (withSessions) sessions else emptyList()
        val used = (w.flatMap { it.exercises }.map { it.exercise.key } + s.flatMap { it.exercises }.map { it.exercise.key }).toSet()
        return TrainingFile(exercises.filter { withExercises || it.key in used }, w, s)
    }

    fun write(): String = JSONObject()
        .put("app", APP).put("format", FORMAT)
        .put("exercises", JSONArray(exercises.map(::json)))
        .put("workouts", JSONArray(workouts.map { w ->
            JSONObject().put("name", w.name).put("exercises", JSONArray(w.exercises.map { json(it.exercise).put("sets", it.sets).put("warmUps", it.warmUps) }))
        }))
        .put("sessions", JSONArray(sessions.map { s ->
            JSONObject().put("id", s.uuid).put("name", s.name).put("start", s.startedAt).put("end", s.endedAt).put("exercises", JSONArray(s.exercises.map { e ->
                json(e.exercise).putOpt("bodyKg", e.bodyKg).put("sets", JSONArray(e.sets.map { JSONObject().putOpt("kg", it.kg).putOpt("reps", it.reps).putOpt("seconds", it.seconds).putOpt("meters", it.meters).putOpt("kcal", it.kcal).apply { if (it.warmUp) put("warmUp", true) } }))
            }))
        }))
        .toString(1)

    private fun json(x: Exercise) = JSONObject().put("key", x.key).put("name", x.name).put("equipment", x.equipment)
        .put("primary", JSONArray(x.primary.map { it.name })).put("secondary", JSONArray(x.secondary.map { it.name }))
        .putOpt("met", x.cardio?.met).putOpt("pace", x.cardio?.pace?.name)

    companion object {
        const val APP = "RepMacro"
        /** 2 since the triceps, forearms and calves have parts. Apps from before cardio skip those exercises, so it needs no new number. */
        const val FORMAT = 2
        private const val MAX_BYTES = 30_000_000
        private const val NOT_OURS = "That isn't an exercise file from RepMacro."

        fun read(from: InputStream, now: Long = System.currentTimeMillis()): TrainingFile {
            val bytes = java.io.ByteArrayOutputStream()
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val n = from.read(buffer)
                if (n < 0) break
                bytes.write(buffer, 0, n)
                if (bytes.size() > MAX_BYTES) throw TransferException("That file is too big to be an exercise file.")
            }
            return parse(bytes.toByteArray().decodeToString().removePrefix("\uFEFF"), now)
        }

        /** Anyone can edit the file, so everything in it is checked. */
        fun parse(text: String, now: Long = System.currentTimeMillis()): TrainingFile = try {
            val o = JSONObject(text)
            if (o.optString("app") != APP) throw TransferException(NOT_OURS)
            if (o.optInt("format") > FORMAT) throw TransferException("That file is from a newer version of RepMacro. Update the app first.")
            TrainingFile(
                o.each("exercises").mapNotNull(::exercise).distinctBy { it.key },
                o.each("workouts").map { w ->
                    FileWorkout(w.name(), w.each("exercises").mapNotNull { e ->
                        exercise(e)?.let { FilePlanned(it, e.optInt("sets", 3).coerceIn(1, MAX_SETS), e.optInt("warmUps").coerceIn(0, MAX_WARM_UPS)) }
                    })
                }.filter { it.name.isNotEmpty() || it.exercises.isNotEmpty() },
                o.each("sessions").mapNotNull { s ->
                    val start = s.optLong("start")
                    val end = s.optLong("end")
                    val id = s.optString("id")
                    val done = s.each("exercises").mapNotNull { e -> exercise(e)?.let { FileDone(it, e.each("sets").mapNotNull { o -> set(o, it.cardio != null) }, e.amount("bodyKg", 500.0)) } }.filter { it.sets.isNotEmpty() }
                    if (!ID.matches(id) || start < 946_684_800_000 || end < start || end > now + 86_400_000 || done.isEmpty()) null
                    else FileSession(id, s.name().ifEmpty { "Workout" }, start, end, done)
                }.distinctBy { it.uuid },
            )
        } catch (e: JSONException) {
            throw TransferException(NOT_OURS)
        }

        private val ID = Regex(WORKOUT_PREFIX + "[0-9a-fA-F-]{36}")
        private fun JSONObject.each(k: String): List<JSONObject> = optJSONArray(k).let { a -> (0 until (a?.length() ?: 0)).mapNotNull { a!!.optJSONObject(it) } }
        private fun JSONObject.name() = optString("name").replace(Regex("\\s+"), " ").trim().take(100)
        private fun JSONObject.muscles(k: String) = optJSONArray(k).let { a -> (0 until (a?.length() ?: 0)).map { i -> a!!.optString(i) } }.let(Muscle::read)
        private fun exercise(o: JSONObject): Exercise? {
            val name = o.name().ifEmpty { return null }
            val cardio = o.amount("met", 25.0)?.takeIf { it >= 1 }?.let { m -> Cardio(m, Pace.entries.find { it.name == o.optString("pace") }) }
            val primary = o.muscles("primary").ifEmpty { if (cardio == null) return null else emptyList() }
            return Exercise(o.optString("key").take(200).ifEmpty { gone(name) }, name, o.optString("equipment").trim().take(60), primary, o.muscles("secondary") - primary.toSet(), cardio = cardio)
        }
        private fun JSONObject.amount(k: String, max: Double) = optDouble(k).takeIf { it.isFinite() && it > 0 && it <= max }
        private fun set(o: JSONObject, cardio: Boolean): FileSet? {
            if (cardio) return FileSet(null, null, false, o.optInt("seconds").takeIf { it in 1..MAX_CARDIO_SECONDS }, o.amount("meters", 1e6), o.amount("kcal", 20_000.0)).takeIf { it.seconds != null || it.kcal != null }
            val reps = o.optInt("reps", -1).takeIf { it in 0..10_000 } ?: return null
            return FileSet(o.optDouble("kg").takeIf { it.isFinite() && it in 0.0..10_000.0 }, reps, o.optBoolean("warmUp"))
        }

        /** Stands in for an own exercise that has since been deleted, so that its history still belongs together. */
        internal fun gone(name: String) = "gone-" + name.lowercase()
    }
}

data class FilePlanned(val exercise: Exercise, val sets: Int, val warmUps: Int)
data class FileWorkout(val name: String, val exercises: List<FilePlanned>)
data class FileSet(val kg: Double?, val reps: Int?, val warmUp: Boolean, val seconds: Int? = null, val meters: Double? = null, val kcal: Double? = null)
data class FileDone(val exercise: Exercise, val sets: List<FileSet>, val bodyKg: Double? = null)
data class FileSession(val uuid: String, val name: String, val startedAt: Long, val endedAt: Long, val exercises: List<FileDone>)

/** How much of a file is new here. */
data class Added(val exercises: Int, val workouts: Int, val sessions: Int) {
    val none get() = exercises == 0 && workouts == 0 && sessions == 0
}

/** Everything the user made or did. */
fun trainingFile(own: List<CustomExercise>, routines: List<MyWorkout>, workouts: List<Workout>): TrainingFile {
    val exercises = own.map { it.toExercise() }
    val known = exercises.associateBy { it.key }
    fun x(key: String, name: String, primary: List<Muscle>, secondary: List<Muscle>, cardio: Cardio?) =
        Exercise(if (key.startsWith(OWN) && key !in known) TrainingFile.gone(name) else key, name, known[key]?.equipment.orEmpty(), primary, secondary, cardio = cardio)
    return TrainingFile(
        exercises,
        routines.map { r -> FileWorkout(r.routine.name, r.exercises.map { FilePlanned(x(it.exerciseKey, it.name, it.primaryMuscles, it.secondaryMuscles, it.cardio), it.sets, it.warmUps) }) },
        workouts.filter { it.session.endedAt != null }.map { w ->
            FileSession(w.session.uuid, w.session.name, w.session.startedAt, w.session.endedAt!!, w.exercises.map { e ->
                FileDone(x(e.exercise.exerciseKey, e.exercise.name, e.exercise.primaryMuscles, e.exercise.secondaryMuscles, e.exercise.cardio), e.sets.filter { it.done && it.filled }.map { FileSet(it.weightKg, it.reps, it.warmUp, it.seconds, it.meters, it.kcal) }, e.exercise.bodyKg)
            }.filter { it.sets.isNotEmpty() })
        }.filter { it.exercises.isNotEmpty() },
    )
}

/**
 * What of a file isn't here yet. Own exercises are numbered differently on every phone, so they are matched by name and
 * equipment; sessions have an id that stays the same everywhere.
 */
class ImportPlan(file: TrainingFile, own: List<CustomExercise>, routines: List<MyWorkout>, sessions: Set<String>) {
    private fun id(name: String, equipment: String) = name.lowercase() to equipment.lowercase()
    private val here = own.associateBy({ id(it.name, it.equipment) }, { "$OWN${it.id}" })
    /** Keys in the file of exercises that are already here. */
    val known: Map<String, String> = file.exercises.mapNotNull { x -> here[id(x.name, x.equipment)]?.let { x.key to it } }.toMap()
    val exercises: List<Exercise> = file.exercises.filter { it.key !in known }.distinctBy { id(it.name, it.equipment) }
    /** For own exercises listed twice in the file. */
    val twins: Map<String, String> = file.exercises.filter { it.key !in known }.associate { x -> x.key to exercises.first { id(it.name, it.equipment) == id(x.name, x.equipment) }.key }

    private fun shape(name: String, e: List<Triple<String, Int, Int>>) = name.lowercase() to e
    private val mine = routines.map { r -> shape(r.routine.name, r.exercises.map { Triple(it.exerciseKey, it.sets, it.warmUps) }) }.toSet()
    val workouts: List<FileWorkout> = file.workouts.distinct().filter { w -> shape(w.name, w.exercises.map { Triple(key(it.exercise, emptyMap()), it.sets, it.warmUps) }) !in mine }
    val sessions: List<FileSession> = file.sessions.filter { it.uuid !in sessions }
    val added get() = Added(exercises.size, workouts.size, sessions.size)

    /** The key an exercise has on this phone. [new] has the numbers given to exercises that were just added. */
    fun key(x: Exercise, new: Map<String, String>): String =
        known[x.key] ?: twins[x.key]?.let(new::get) ?: if (x.key.startsWith(OWN)) TrainingFile.gone(x.name) else x.key
}

package com.repmacro.app.data

import android.content.Context
import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID
import kotlin.math.ceil

enum class MuscleGroup(val label: String) {
    CHEST("Chest"), BACK("Back"), SHOULDERS("Shoulders"), ARMS("Arms"), LEGS("Legs"), CORE("Core")
}

/** What people call one muscle. Most are drawn, counted and trained in parts, see [Muscle]. */
enum class WholeMuscle(val label: String, val group: MuscleGroup) {
    CHEST("Chest", MuscleGroup.CHEST),
    LATS("Lats", MuscleGroup.BACK), UPPER_BACK("Upper back", MuscleGroup.BACK), TRAPS("Traps", MuscleGroup.BACK), LOWER_BACK("Lower back", MuscleGroup.BACK),
    FRONT_DELTS("Front delts", MuscleGroup.SHOULDERS), SIDE_DELTS("Side delts", MuscleGroup.SHOULDERS), REAR_DELTS("Rear delts", MuscleGroup.SHOULDERS),
    BICEPS("Biceps", MuscleGroup.ARMS), BRACHIALIS("Brachialis", MuscleGroup.ARMS), TRICEPS("Triceps", MuscleGroup.ARMS), FOREARMS("Forearms", MuscleGroup.ARMS),
    QUADS("Quads", MuscleGroup.LEGS), HAMSTRINGS("Hamstrings", MuscleGroup.LEGS), GLUTES("Glutes", MuscleGroup.LEGS), CALVES("Calves", MuscleGroup.LEGS), ADDUCTORS("Adductors", MuscleGroup.LEGS),
    ABS("Abs", MuscleGroup.CORE), OBLIQUES("Obliques", MuscleGroup.CORE);

    val parts: List<Muscle> by lazy { Muscle.entries.filter { it.whole == this } }
}

/** A muscle, or one head or part of it when other exercises train that than the rest. The names are stored, so they can't change. */
enum class Muscle(val whole: WholeMuscle, val label: String = whole.label, /** What to call it next to its other parts. */ val part: String = label) {
    CHEST_UPPER(WholeMuscle.CHEST, "Upper chest", "Upper"), CHEST_MID(WholeMuscle.CHEST, "Middle chest", "Middle"), CHEST_LOWER(WholeMuscle.CHEST, "Lower chest", "Lower"),
    LATS(WholeMuscle.LATS), UPPER_BACK(WholeMuscle.UPPER_BACK),
    TRAPS_UPPER(WholeMuscle.TRAPS, "Upper traps", "Upper"), TRAPS_MID(WholeMuscle.TRAPS, "Middle traps", "Middle"), TRAPS_LOWER(WholeMuscle.TRAPS, "Lower traps", "Lower"),
    LOWER_BACK(WholeMuscle.LOWER_BACK),
    FRONT_DELTS(WholeMuscle.FRONT_DELTS), SIDE_DELTS(WholeMuscle.SIDE_DELTS), REAR_DELTS(WholeMuscle.REAR_DELTS),
    BICEPS_LONG(WholeMuscle.BICEPS, "Biceps, long head", "Long head"), BICEPS_SHORT(WholeMuscle.BICEPS, "Biceps, short head", "Short head"),
    BRACHIALIS(WholeMuscle.BRACHIALIS),
    TRICEPS_LONG(WholeMuscle.TRICEPS, "Triceps, long head", "Long head"), TRICEPS_LATERAL(WholeMuscle.TRICEPS, "Triceps, lateral head", "Lateral head"),
    TRICEPS_MEDIAL(WholeMuscle.TRICEPS, "Triceps, medial head", "Medial head"),
    FOREARMS_INNER(WholeMuscle.FOREARMS, "Inner forearms", "Inner"), FOREARMS_OUTER(WholeMuscle.FOREARMS, "Outer forearms", "Outer"),
    /** Rectus femoris, vastus lateralis and vastus medialis. The fourth one lies hidden under the first. */
    QUADS_MIDDLE(WholeMuscle.QUADS, "Middle quads", "Middle"), QUADS_OUTER(WholeMuscle.QUADS, "Outer quads", "Outer"), QUADS_INNER(WholeMuscle.QUADS, "Inner quads", "Inner"),
    /** Biceps femoris, and semitendinosus with semimembranosus. */
    HAMSTRINGS_OUTER(WholeMuscle.HAMSTRINGS, "Outer hamstrings", "Outer"), HAMSTRINGS_INNER(WholeMuscle.HAMSTRINGS, "Inner hamstrings", "Inner"),
    GLUTES_MAX(WholeMuscle.GLUTES, "Glute max", "Max"), GLUTES_MED(WholeMuscle.GLUTES, "Glute med", "Med"),
    /** The two heads of the gastrocnemius, and the soleus. */
    CALVES_OUTER(WholeMuscle.CALVES, "Calves, outer head", "Outer head"), CALVES_INNER(WholeMuscle.CALVES, "Calves, inner head", "Inner head"), CALVES_LOWER(WholeMuscle.CALVES, "Lower calves", "Lower"),
    ADDUCTORS(WholeMuscle.ADDUCTORS),
    ABS_UPPER(WholeMuscle.ABS, "Upper abs", "Upper"), ABS_LOWER(WholeMuscle.ABS, "Lower abs", "Lower"), OBLIQUES(WholeMuscle.OBLIQUES);

    val group get() = whole.group

    companion object {
        /** Also reads whole muscles, from before the app knew their parts. People's own exercises and saved files can still have those. */
        fun read(names: List<String>): List<Muscle> = names.flatMap { n ->
            entries.find { it.name == n }?.let(::listOf) ?: if (n == "CALVES_UPPER") listOf(CALVES_OUTER, CALVES_INNER) else WholeMuscle.entries.find { it.name == n }?.parts.orEmpty()
        }.distinct()

        /** Names them briefly: a muscle with all its parts by its own name, and several parts of one muscle together. */
        fun names(list: List<Muscle>): String = list.groupBy { it.whole }.entries.joinToString { (whole, some) ->
            if (some.size == whole.parts.size) whole.label else if (some.size == 1 && !some[0].label.startsWith(whole.label)) some[0].label
            else "${whole.label} (${some.joinToString(" and ") { it.part.lowercase() }.replace(" head and ", " and ")})"
        }
    }
}

/** Weekly set targets: a common rule of thumb, not a prescription. */
object Volume {
    const val GROWTH = 6
    const val HIGH = 13
    const val MAX = 16
    /** A set trains its main muscles fully and its helpers by half. */
    const val HELPER = 0.5

    enum class Zone(val label: String) { NONE("Not trained"), LOW("Building up"), GROWTH("Growth zone"), HIGH("High volume") }

    fun zone(sets: Double) = when {
        sets <= 0 -> Zone.NONE
        sets < GROWTH -> Zone.LOW
        sets < HIGH -> Zone.GROWTH
        else -> Zone.HIGH
    }

    fun status(sets: Double): String = when (zone(sets)) {
        Zone.NONE, Zone.LOW -> ceil(GROWTH - sets).toInt().let { "$it ${if (it == 1) "set" else "sets"} to Growth zone" }
        else -> zone(sets).label
    }
}

data class Exercise(
    val key: String, val name: String, val equipment: String,
    val primary: List<Muscle>, val secondary: List<Muscle>, val common: Boolean = false,
    /** Other names to find it by. */
    val alsoCalled: String = "",
    /** Null for strength exercises. */
    val cardio: Cardio? = null,
) {
    val own get() = key.startsWith(OWN)
    internal val words: List<String> by lazy { tokens("$name $equipment") }
    internal val allWords: List<String> by lazy { words + tokens(alsoCalled) }
}

/** Starts the key of every exercise the user made. */
const val OWN = "custom-"

@Entity(tableName = "exercises")
data class CustomExercise(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String, val equipment: String, val primaryMuscles: List<Muscle>, val secondaryMuscles: List<Muscle>,
    @Embedded val cardio: Cardio? = null,
) {
    fun toExercise() = Exercise("$OWN$id", name, equipment, primaryMuscles, secondaryMuscles, cardio = cardio)
}

/** One workout. It is still going while endedAt is null. */
@Entity(tableName = "sessions", indices = [Index("startedAt")])
data class Session(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val uuid: String = WORKOUT_PREFIX + UUID.randomUUID(),
    val name: String,
    val startedAt: Long,
    val endedAt: Long? = null,
    val updatedAt: Long,
    val dirty: Boolean = true,
) {
    val date: LocalDate get() = java.time.Instant.ofEpochMilli(startedAt).atZone(ZoneId.systemDefault()).toLocalDate()
}

/** Tells workouts from meals in the list of records waiting to be deleted from Health Connect. */
const val WORKOUT_PREFIX = "workout-"

@Entity(
    tableName = "session_exercises", indices = [Index("sessionId")],
    foreignKeys = [ForeignKey(Session::class, ["id"], ["sessionId"], onDelete = ForeignKey.CASCADE)],
)
data class SessionExercise(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: Long, val position: Int, val exerciseKey: String, val name: String,
    val primaryMuscles: List<Muscle>, val secondaryMuscles: List<Muscle>,
    @Embedded val cardio: Cardio? = null,
    /** What the user weighed at the time, for cardio. Losing weight later must not change what was burned then. */
    val bodyKg: Double? = null,
)

@Entity(
    tableName = "sets", indices = [Index("exerciseId")],
    foreignKeys = [ForeignKey(SessionExercise::class, ["id"], ["exerciseId"], onDelete = ForeignKey.CASCADE)],
)
data class WorkSet(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val exerciseId: Long, val position: Int,
    /** Null for bodyweight. */
    val weightKg: Double? = null,
    val reps: Int? = null,
    val done: Boolean = false,
    /** Lighter sets to get ready. They don't count toward anything. */
    @ColumnInfo(defaultValue = "0") val warmUp: Boolean = false,
    // Cardio has these in place of weight and reps.
    val seconds: Int? = null,
    val meters: Double? = null,
    /** Only when the user typed it, for example from a watch. Otherwise it is estimated. */
    val kcal: Double? = null,
) {
    /** False for a row that was left blank. */
    val filled get() = reps != null || seconds != null || kcal != null
}

data class ExerciseWithSets(
    @Embedded val exercise: SessionExercise,
    @Relation(parentColumn = "id", entityColumn = "exerciseId") val rawSets: List<WorkSet>,
) {
    val sets: List<WorkSet> get() = rawSets.sortedBy { it.position }
    /** What counts: finished sets without the warm-up. */
    val done: List<WorkSet> get() = sets.filter { it.done && !it.warmUp }
    val warmUps: Int get() = rawSets.count { it.warmUp }
}

data class Workout(
    @Embedded val session: Session,
    @Relation(entity = SessionExercise::class, parentColumn = "id", entityColumn = "sessionId") val rawExercises: List<ExerciseWithSets>,
) {
    val exercises: List<ExerciseWithSets> get() = rawExercises.sortedBy { it.exercise.position }
    /** Sets of strength exercises. */
    val setCount: Int get() = rawExercises.sumOf { if (it.exercise.cardio == null) it.done.size else 0 }
    /** Whether anything was done at all, strength or cardio. */
    val trained: Boolean get() = rawExercises.any { it.done.isNotEmpty() }
    val volumeKg: Double get() = rawExercises.sumOf { e -> e.done.sumOf { (it.weightKg ?: 0.0) * (it.reps ?: 0) } }
    val minutes: Long? get() = session.endedAt?.let { (it - session.startedAt) / 60_000 }
}

/** A workout the user made in advance, ready to start. */
@Entity(tableName = "routines")
data class Routine(@PrimaryKey(autoGenerate = true) val id: Long = 0, val name: String = "") {
    val title: String get() = name.ifBlank { "My workout" }
}

@Entity(
    tableName = "routine_exercises", indices = [Index("routineId")],
    foreignKeys = [ForeignKey(Routine::class, ["id"], ["routineId"], onDelete = ForeignKey.CASCADE)],
)
data class RoutineExercise(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val routineId: Long, val position: Int, val exerciseKey: String, val name: String,
    val primaryMuscles: List<Muscle>, val secondaryMuscles: List<Muscle>,
    val sets: Int,
    /** On top of [sets]. */
    @ColumnInfo(defaultValue = "0") val warmUps: Int = 0,
    @Embedded val cardio: Cardio? = null,
)

/** An exercise to start a session with, and how many empty rows it gets. */
class Planned(val exercise: SessionExercise, val sets: Int, val warmUps: Int)

data class MyWorkout(
    @Embedded val routine: Routine,
    @Relation(parentColumn = "id", entityColumn = "routineId") val rawExercises: List<RoutineExercise>,
) {
    val exercises: List<RoutineExercise> get() = rawExercises.sortedBy { it.position }
    val setCount: Int get() = rawExercises.sumOf { if (it.cardio == null) it.sets else 0 }
}

const val MAX_SETS = 10
const val MAX_WARM_UPS = 5

/** Sets per muscle, counting helpers by half. */
fun muscleSets(workouts: List<Workout>): Map<Muscle, Double> {
    val m = mutableMapOf<Muscle, Double>()
    for (e in workouts.flatMap { it.rawExercises }) {
        val n = e.done.size
        if (n == 0) continue
        e.exercise.primaryMuscles.forEach { m[it] = (m[it] ?: 0.0) + n }
        e.exercise.secondaryMuscles.forEach { m[it] = (m[it] ?: 0.0) + n * Volume.HELPER }
    }
    return m
}

fun List<Workout>.lastDays(days: Int, today: LocalDate = LocalDate.now()) =
    filter { it.session.date > today.minusDays(days.toLong()) && it.session.date <= today }

/** What was lifted the last time this exercise was done, warm-up included, not counting the given session. */
fun List<Workout>.previousSets(exerciseKey: String, before: Session): List<WorkSet> =
    filter { it.session.id != before.id && it.session.endedAt != null && it.session.startedAt < before.startedAt }
        .sortedByDescending { it.session.startedAt }
        .firstNotNullOfOrNull { w -> w.exercises.firstOrNull { it.exercise.exerciseKey == exerciseKey && it.done.isNotEmpty() }?.sets?.filter { it.done } }
        .orEmpty()

/** Muscles that did the work themselves rather than only helping. */
fun mainMuscles(workouts: List<Workout>): Set<Muscle> =
    workouts.flatMap { it.rawExercises }.filter { it.done.isNotEmpty() }.flatMap { it.exercise.primaryMuscles }.toSet()

/** Bundled list of exercises: free-exercise-db (public domain) and RepMacro's own additions. */
class ExerciseLibrary(private val context: Context) {
    private val builtIn: List<Exercise> by lazy {
        context.assets.open("exercises.tsv").bufferedReader().useLines { it.mapNotNull(::parseExercise).toList() }
    }

    /** The bundled exercises with these keys. */
    suspend fun withKeys(keys: Set<String>): List<Exercise> = withContext(Dispatchers.IO) { builtIn.filter { it.key in keys } }

    suspend fun search(query: String, custom: List<Exercise>, group: MuscleGroup?, cardio: Boolean = false): List<Exercise> = withContext(Dispatchers.IO) {
        searchExercises(custom + builtIn, query, group, cardio)
    }
}

fun parseExercise(line: String): Exercise? {
    val c = line.split('\t')
    if (c.size < 6) return null
    fun muscles(s: String) = s.split(',').filter { it.isNotEmpty() }.map(Muscle::valueOf)
    return Exercise(c[0], c[1], c[2], muscles(c[3]), muscles(c[4]), c[5] == "1", c.getOrElse(6) { "" }, c.getOrNull(7)?.toDoubleOrNull()?.let { m -> Cardio(m, Pace.entries.find { it.name == c.getOrNull(8) }) })
}

/** Either everything, one muscle group, or only [cardio]. */
fun searchExercises(all: List<Exercise>, query: String, group: MuscleGroup?, cardio: Boolean = false): List<Exercise> {
    val pool = if (cardio) all.filter { it.cardio != null } else if (group == null) all else all.filter { e -> e.primary.any { it.group == group } }
    val q = tokens(query)
    fun lead(e: Exercise) = if (e.own) 0 else if (e.common) 1 else 2
    if (q.isEmpty()) return pool.sortedWith(compareBy({ lead(it) }, { it.name }))
    return pool.mapNotNull { e -> (score(e.words, q) ?: score(e.allWords, q))?.let { (if (e.common) it - 25 else it) to e } }
        .sortedWith(compareBy({ it.first }, { it.second.name.length })).map { it.second }
}

const val LB = 0.45359237
fun kgTo(kg: Double, pounds: Boolean) = if (pounds) kg / LB else kg
fun toKg(v: Double, pounds: Boolean) = if (pounds) v * LB else v

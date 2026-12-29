package com.repmacro.app.data

import com.repmacro.app.health.Health
import com.repmacro.app.health.HealthStatus
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

class Repo(
    val dao: MacroDao,
    val training: TrainingDao,
    private val usda: Usda,
    private val off: OpenFoodFacts,
    private val health: Health,
    val settings: SettingsStore,
) {
    private val syncLock = Mutex()

    // --- finding foods ---

    suspend fun prepareSearch() = usda.preload()

    suspend fun searchLocal(query: String): Pair<List<Food>, List<FoodInfo>> {
        val q = tokens(query)
        if (q.isEmpty()) return emptyList<Food>() to emptyList()
        val mine = dao.allFoods()
            .mapNotNull { f -> score(tokens("${f.info.name} ${f.info.brand}").ifEmpty { return@mapNotNull null }, q)?.let { it to f } }
            .sortedWith(compareBy({ -it.second.lastUsed }, { it.first })).take(15).map { it.second }
        val seen = mine.filter { it.info.source == Source.USDA }.map { it.info.code }.toSet()
        return mine to usda.search(query).filter { it.code !in seen }
    }

    /** Workouts remember the muscles of their exercises. This brings them in line when the bundled list has been corrected. */
    suspend fun correctMuscles(library: ExerciseLibrary) = training.setMuscles(library.withKeys(training.usedExercises().toSet()))

    /** Finds pictures for what was logged before the app had them. Without a connection the rest waits for the next start. */
    suspend fun addMissingPictures() {
        val (packaged, basic) = dao.withoutPicture().partition { it.source == Source.OFF }
        basic.forEach { dao.setPicture(it, usda.picture(it.code).orEmpty()) }
        try {
            packaged.take(50).forEach { dao.setPicture(it, off.photo(it.code)) }
        } catch (e: FoodLookupException) { }
    }

    suspend fun searchOnline(query: String): List<FoodInfo> = off.search(query)

    /** The user's own version of a barcode always beats the public one. Null when nobody knows it. */
    suspend fun lookupBarcode(code: String): Food? {
        dao.foodByCode(code, Source.CUSTOM)?.let { return it }
        return try {
            off.byBarcode(code)?.let { asFood(it) }
        } catch (e: FoodLookupException) {
            dao.foodByCode(code, Source.OFF) ?: throw e
        }
    }

    /** Adds what we remember about a food (star, last amount) to a search result. */
    suspend fun asFood(info: FoodInfo): Food {
        val known = if (info.code.isBlank()) null else dao.foodByCode(info.code, info.source)
        return known?.copy(info = info) ?: Food(info = info)
    }

    suspend fun saveFood(food: Food): Food =
        if (food.id == 0L) food.copy(id = dao.insert(food)) else food.also { dao.update(it) }

    // --- diary ---

    suspend fun log(food: Food, amount: Double, unit: Portion, meal: Meal, date: LocalDate) {
        val now = System.currentTimeMillis()
        dao.insert(
            Entry(
                date = date, meal = meal, eatenAt = eatenAt(date, meal), updatedAt = now, info = food.info,
                amount = amount, unit = unit.label, quantity = amount * unit.size,
            )
        )
        if (food.info.source != Source.QUICK) {
            saveFood(food.copy(lastUsed = now, lastAmount = amount, lastUnit = unit.label))
        }
    }

    suspend fun edit(entry: Entry, amount: Double, unit: Portion, meal: Meal) {
        dao.update(
            entry.copy(
                amount = amount, unit = unit.label, quantity = amount * unit.size, meal = meal,
                eatenAt = if (meal == entry.meal) entry.eatenAt else eatenAt(entry.date, meal),
                updatedAt = nextVersion(entry), dirty = true,
            )
        )
    }

    suspend fun remove(entry: Entry) = dao.remove(entry)

    /** A fresh version number, so Health Connect accepts it even if the record was already deleted there. */
    suspend fun restore(entry: Entry) = dao.restore(entry.copy(updatedAt = nextVersion(entry), dirty = true))

    /** Returns how many entries were copied. */
    suspend fun copyMeal(from: LocalDate, to: LocalDate, meal: Meal): Int {
        val now = System.currentTimeMillis()
        val copies = dao.entriesOn(from, meal).map {
            it.copy(
                id = 0, uuid = java.util.UUID.randomUUID().toString(), date = to,
                eatenAt = eatenAt(to, meal), updatedAt = now, dirty = true,
            )
        }
        dao.insertAll(copies)
        return copies.size
    }

    // --- training ---

    suspend fun trainingFile() = trainingFile(training.ownExercises(), training.allRoutines(), training.finished())

    /** Continues the workout already in progress, if there is one. */
    suspend fun startWorkout(copyOf: Workout? = null): Long {
        return startWorkout(copyOf?.session?.name ?: defaultWorkoutName(), copyOf?.exercises.orEmpty().map { Planned(it.exercise, it.done.size, it.warmUps) })
    }

    suspend fun startWorkout(from: MyWorkout): Long = startWorkout(
        from.routine.title,
        from.exercises.map { Planned(SessionExercise(0, 0, it.position, it.exerciseKey, it.name, it.primaryMuscles, it.secondaryMuscles), it.sets, it.warmUps) },
    )

    private suspend fun startWorkout(name: String, exercises: List<Planned>): Long {
        training.active()?.let { return it.id }
        val now = System.currentTimeMillis()
        return training.start(Session(name = name, startedAt = now, updatedAt = now), exercises)
    }

    suspend fun addToRoutine(id: Long, x: Exercise, sets: Int) {
        val w = training.routine(id) ?: return
        val position = (w.rawExercises.maxOfOrNull { it.position } ?: -1) + 1
        training.insert(RoutineExercise(0, id, position, x.key, x.name, x.primary, x.secondary, sets.coerceIn(1, MAX_SETS)))
    }

    /** A whole own workout at once: exercises with their sets and warm-up sets. */
    suspend fun addRoutine(name: String, exercises: List<Triple<Exercise, Int, Int>>) = training.addRoutine(
        name, exercises.mapIndexed { i, (x, sets, warmUps) -> RoutineExercise(0, 0, i, x.key, x.name, x.primary, x.secondary, sets.coerceIn(1, MAX_SETS), warmUps.coerceIn(0, MAX_WARM_UPS)) },
    )

    suspend fun moveInRoutine(e: RoutineExercise, by: Int) {
        val list = training.routine(e.routineId)?.exercises.orEmpty().toMutableList()
        val from = list.indexOfFirst { it.id == e.id }
        val to = from + by
        if (from < 0 || to !in list.indices) return
        list.add(to, list.removeAt(from))
        training.updateRoutineExercises(list.mapIndexed { i, x -> x.copy(position = i) })
    }

    suspend fun addExercise(sessionId: Long, x: Exercise, sets: Int) {
        val w = training.workout(sessionId) ?: return
        val position = (w.rawExercises.maxOfOrNull { it.exercise.position } ?: -1) + 1
        val row = training.insert(SessionExercise(0, sessionId, position, x.key, x.name, x.primary, x.secondary))
        training.insertSets(List(sets.coerceIn(1, MAX_SETS)) { WorkSet(exerciseId = row, position = it) })
        touch(w.session)
    }

    suspend fun addSet(e: ExerciseWithSets) {
        training.insert(WorkSet(exerciseId = e.exercise.id, position = (e.rawSets.maxOfOrNull { it.position } ?: -1) + 1))
    }

    suspend fun saveSet(s: WorkSet) {
        training.fillSet(s.id, s.weightKg, s.reps, s.done, s.warmUp)
        // Remembers when training last happened, in case Finish is only tapped hours later.
        if (s.done) training.sessionOf(s.exerciseId)?.let { if (it.endedAt == null) touch(it) }
    }

    suspend fun moveExercise(w: Workout, e: ExerciseWithSets, by: Int) {
        val list = w.exercises.map { it.exercise }.toMutableList()
        val from = list.indexOfFirst { it.id == e.exercise.id }
        val to = from + by
        if (from < 0 || to !in list.indices) return
        list.add(to, list.removeAt(from))
        training.update(list.mapIndexed { i, x -> x.copy(position = i) })
    }

    /** Numbers typed but not ticked still count; rows left blank are dropped. False when nothing was done. */
    suspend fun finishWorkout(id: Long): Boolean {
        val w = training.workout(id) ?: return false
        val all = w.rawExercises.flatMap { it.rawSets }
        if (all.none { it.reps != null }) return false
        training.updateSets(all.filter { it.reps != null }.map { it.copy(done = true) })
        all.filter { it.reps == null }.forEach { training.deleteSet(it.id) }
        w.rawExercises.filter { e -> e.rawSets.none { it.reps != null } }.forEach { training.deleteExercise(it.exercise.id) }
        val now = System.currentTimeMillis()
        val ended = if (now - w.session.updatedAt > FORGOTTEN_MS) maxOf(w.session.updatedAt, w.session.startedAt) else now
        training.update(w.session.copy(endedAt = w.session.endedAt ?: ended, updatedAt = maxOf(now, w.session.updatedAt + 1), dirty = true))
        return true
    }

    suspend fun updateSession(s: Session) = touch(s)

    suspend fun removeWorkout(s: Session) {
        training.deleteSession(s.id)
        if (s.endedAt != null) dao.insertDeleted(Deleted(s.uuid))
    }

    suspend fun restoreWorkout(w: Workout) {
        dao.clearDeleted(listOf(w.session.uuid))
        training.insert(w.session.copy(updatedAt = maxOf(System.currentTimeMillis(), w.session.updatedAt + 1), dirty = true))
        w.rawExercises.forEach { training.insert(it.exercise); training.insertSets(it.rawSets) }
    }

    private suspend fun touch(s: Session) =
        training.update(s.copy(updatedAt = maxOf(System.currentTimeMillis(), s.updatedAt + 1), dirty = true))

    private fun nextVersion(e: Entry) = maxOf(System.currentTimeMillis(), e.updatedAt + 1)

    // --- Health Connect ---

    /** Sends every change that has not reached Health Connect yet. Safe to call often. */
    suspend fun sync() = syncLock.withLock {
        if (!settings.prefs.value.healthSync || health.status != HealthStatus.READY) return@withLock
        val granted = health.granted()
        if (Health.WRITE !in granted) return@withLock
        val (goneWorkouts, goneMeals) = dao.deletedUuids().partition { it.startsWith(WORKOUT_PREFIX) }
        if (goneMeals.isNotEmpty()) {
            health.delete(goneMeals)
            dao.clearDeleted(goneMeals)
        }
        // Planned meals wait until their day arrives.
        val today = LocalDate.now()
        val dirty = dao.dirtyEntries(today).map { e ->
            // A planned time may still be ahead of the clock; records cannot end in the future.
            e.copy(eatenAt = minOf(e.eatenAt, System.currentTimeMillis()))
        }
        if (dirty.isNotEmpty()) {
            health.write(dirty)
            dirty.forEach { dao.markSynced(it.uuid, it.updatedAt) }
        }
        // Added in 2.0, so people who connected earlier may not have allowed it yet.
        if (Health.WRITE_WORKOUTS !in granted) return@withLock
        if (goneWorkouts.isNotEmpty()) {
            health.deleteWorkouts(goneWorkouts)
            dao.clearDeleted(goneWorkouts)
        }
        val sessions = training.dirtySessions()
        if (sessions.isNotEmpty()) {
            health.writeWorkouts(sessions)
            sessions.forEach { training.markSynced(it.uuid, it.updatedAt) }
        }
    }
}

private const val FORGOTTEN_MS = 60 * 60_000L

/** Now for today's current meal; otherwise the usual hour of that meal on that day. */
fun eatenAt(
    date: LocalDate, meal: Meal,
    now: Instant = Instant.now(), zone: ZoneId = ZoneId.systemDefault(),
): Long {
    val local = now.atZone(zone)
    if (date == local.toLocalDate() && Meal.forHour(local.hour) == meal) return now.toEpochMilli()
    val usual = date.atTime(LocalTime.of(meal.hour, 0)).atZone(zone).toInstant()
    return if (date == local.toLocalDate()) minOf(usual, now).toEpochMilli() else usual.toEpochMilli()
}

fun defaultWorkoutName(hour: Int = LocalTime.now().hour) = when (hour) {
    in 4..11 -> "Morning workout"
    in 12..16 -> "Afternoon workout"
    else -> "Evening workout"
}

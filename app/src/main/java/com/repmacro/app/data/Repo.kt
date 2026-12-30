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
    val body: BodyDao,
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
        if (food.info.source != Source.QUICK && food.info.source != Source.MEAL) {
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

    // --- the user's own meals ---

    suspend fun newMeal(): Long = dao.insert(SavedMeal(lastUsed = System.currentTimeMillis()))

    /** Keeps what was eaten at [meal] as a meal to log again. Null when nothing was. */
    suspend fun saveAsMeal(date: LocalDate, meal: Meal): Long? {
        val items = dao.entriesOn(date, meal).mapIndexed { i, e -> Ingredient(0, 0, i, e.info, e.amount, e.unit, e.quantity) }
        return if (items.isEmpty()) null else dao.addMeal(SavedMeal(lastUsed = System.currentTimeMillis()), items)
    }

    suspend fun addToMeal(id: Long, food: Food, amount: Double, unit: Portion) {
        val m = dao.savedMeal(id) ?: return
        dao.insert(Ingredient(0, id, (m.rawItems.maxOfOrNull { it.position } ?: -1) + 1, food.info, amount, unit.label, amount * unit.size))
        if (food.info.source != Source.QUICK) saveFood(food.copy(lastUsed = System.currentTimeMillis(), lastAmount = amount, lastUnit = unit.label))
    }

    suspend fun logMeal(m: MyMeal, servings: Double, meal: Meal, date: LocalDate) {
        log(Food(info = m.toFood()), servings, Units.optionsFor(Base.SERVING, emptyList()).first(), meal, date)
        dao.useMeal(m.meal.id, System.currentTimeMillis())
    }

    // --- training ---

    suspend fun trainingFile() = trainingFile(training.ownExercises(), training.allRoutines(), training.finished())

    /** Continues the workout already in progress, if there is one. */
    suspend fun startWorkout(copyOf: Workout? = null): Long {
        return startWorkout(copyOf?.session?.name ?: defaultWorkoutName(), copyOf?.exercises.orEmpty().map { Planned(it.exercise, it.done.size, it.warmUps) })
    }

    suspend fun startWorkout(from: MyWorkout): Long = startWorkout(
        from.routine.title,
        from.exercises.map { Planned(SessionExercise(0, 0, it.position, it.exerciseKey, it.name, it.primaryMuscles, it.secondaryMuscles, it.cardio), it.sets, it.warmUps) },
    )

    private val bodyKg get() = settings.prefs.value.profile.weightKg

    private suspend fun startWorkout(name: String, exercises: List<Planned>): Long {
        training.active()?.let { return it.id }
        val now = System.currentTimeMillis()
        return training.start(Session(name = name, startedAt = now, updatedAt = now), exercises.map { p -> Planned(p.exercise.copy(bodyKg = if (p.exercise.cardio == null) null else bodyKg), p.sets, p.warmUps) })
    }

    suspend fun addToRoutine(id: Long, x: Exercise, sets: Int) {
        val w = training.routine(id) ?: return
        val position = (w.rawExercises.maxOfOrNull { it.position } ?: -1) + 1
        training.insert(RoutineExercise(0, id, position, x.key, x.name, x.primary, x.secondary, sets.coerceIn(1, MAX_SETS), cardio = x.cardio))
    }

    /** A whole own workout at once: exercises with their sets and warm-up sets. */
    suspend fun addRoutine(name: String, exercises: List<Triple<Exercise, Int, Int>>) = training.addRoutine(
        name, exercises.mapIndexed { i, (x, sets, warmUps) -> RoutineExercise(0, 0, i, x.key, x.name, x.primary, x.secondary, sets.coerceIn(1, MAX_SETS), if (x.cardio == null) warmUps.coerceIn(0, MAX_WARM_UPS) else 0, x.cardio) },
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
        val row = training.insert(SessionExercise(0, sessionId, position, x.key, x.name, x.primary, x.secondary, x.cardio, if (x.cardio == null) null else bodyKg))
        training.insertSets(List(sets.coerceIn(1, MAX_SETS)) { WorkSet(exerciseId = row, position = it) })
        touch(w.session)
    }

    suspend fun addSet(e: ExerciseWithSets) {
        training.insert(WorkSet(exerciseId = e.exercise.id, position = (e.rawSets.maxOfOrNull { it.position } ?: -1) + 1))
    }

    suspend fun saveSet(s: WorkSet) {
        training.fillSet(s.id, s.weightKg, s.reps, s.done, s.warmUp, s.seconds, s.meters, s.kcal)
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
        if (all.none { it.filled }) return false
        training.updateSets(all.filter { it.filled }.map { it.copy(done = true) })
        all.filter { !it.filled }.forEach { training.deleteSet(it.id) }
        w.rawExercises.filter { e -> e.rawSets.none { it.filled } }.forEach { training.deleteExercise(it.exercise.id) }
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

    /** Sends every change that has not reached Health Connect yet, and fetches weigh-ins. Safe to call often. */
    suspend fun sync() = syncLock.withLock {
        if (!settings.prefs.value.healthSync || health.status != HealthStatus.READY) return@withLock
        val granted = health.granted()
        val gone = dao.deletedUuids()
        // Each of these was added at some point, so people who connected earlier may not have allowed all of them.
        if (Health.WRITE in granted) syncMeals(gone.filter { !it.startsWith(WORKOUT_PREFIX) && !it.startsWith(WEIGH_PREFIX) })
        if (Health.WRITE_WORKOUTS in granted) syncWorkouts(gone.filter { it.startsWith(WORKOUT_PREFIX) })
        if (Health.WRITE_WEIGHT in granted) syncWeighIns(gone.filter { it.startsWith(WEIGH_PREFIX) }, Health.WRITE_FAT in granted)
        if (Health.READ_WEIGHT in granted) fetchWeighIns(granted)
    }

    private suspend fun syncMeals(gone: List<String>) {
        if (gone.isNotEmpty()) {
            health.delete(gone)
            dao.clearDeleted(gone)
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
    }

    private suspend fun syncWorkouts(gone: List<String>) {
        if (gone.isNotEmpty()) {
            health.deleteWorkouts(gone)
            dao.clearDeleted(gone)
        }
        val done = training.dirtyWorkouts()
        if (done.isNotEmpty()) {
            health.writeWorkouts(done)
            done.forEach { training.markSynced(it.session.uuid, it.session.updatedAt) }
        }
    }

    private suspend fun syncWeighIns(gone: List<String>, fat: Boolean) {
        if (gone.isNotEmpty()) {
            health.deleteWeighIns(gone, fat)
            dao.clearDeleted(gone)
        }
        val dirty = body.dirty()
        if (dirty.isNotEmpty()) {
            health.writeWeighIns(dirty, fat)
            dirty.forEach { body.markSynced(it.uuid, it.updatedAt) }
        }
    }

    /** What other apps know, such as the one that came with a scale. */
    private suspend fun fetchWeighIns(granted: Set<String>) {
        val to = System.currentTimeMillis()
        // Health Connect only shares what is at most 30 days old when it was first allowed.
        val from = to - 29 * 86_400_000L
        if (takeWeighIns(health.weighIns(from, to, granted), from, to)) followWeight()
    }

    /** True when something changed. [found] is everything other apps have between the two times. */
    internal suspend fun takeWeighIns(found: List<WeighIn>, from: Long, to: Long): Boolean {
        val known = body.between(from, to)
        var changed = false
        val ids = found.map { it.uuid }.toSet()
        // Deleted in the other app.
        known.filter { it.imported && it.uuid !in ids }.forEach { body.delete(it.id); changed = true }
        for (w in found) {
            if (w.kg !in BODY_KG || known.any { it.uuid == w.uuid }) continue
            // The same moment on the same scale, heard by this app and by the scale's own.
            if (body.between(w.at - SAME_MOMENT, w.at + SAME_MOMENT).any { kotlin.math.abs(it.kg - w.kg) < .15 }) continue
            if (body.insertNew(w) > 0) changed = true
        }
        return changed
    }

    // --- body ---

    suspend fun saveWeighIn(w: WeighIn) {
        val stamped = w.copy(updatedAt = maxOf(System.currentTimeMillis(), w.updatedAt + 1), dirty = true)
        if (w.id == 0L) body.insert(stamped) else body.update(stamped)
        followWeight()
    }

    suspend fun removeWeighIn(w: WeighIn) {
        if (w.imported) body.hide(w.id, true)
        else { body.delete(w.id); dao.insertDeleted(Deleted(w.uuid)) }
        followWeight()
    }

    suspend fun restoreWeighIn(w: WeighIn) {
        if (w.imported) body.hide(w.id, false)
        else {
            dao.clearDeleted(listOf(w.uuid))
            body.insert(w.copy(updatedAt = maxOf(System.currentTimeMillis(), w.updatedAt + 1), dirty = true))
        }
        followWeight()
    }

    /** Suggested goals and the assistant go by the newest weight. */
    private suspend fun followWeight() {
        val kg = body.latest()?.kg ?: return
        if (settings.prefs.value.profile.weightKg != kg) settings.update { it.copy(profile = it.profile.copy(weightKg = kg)) }
    }
}

private const val SAME_MOMENT = 5 * 60_000L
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

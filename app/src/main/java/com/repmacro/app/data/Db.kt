package com.repmacro.app.data

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.room.Update
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate
import java.util.UUID

/** Everything needed to work out macros for any amount of a food. */
data class FoodInfo(
    val name: String,
    val brand: String = "",
    val source: Source,
    /** Barcode for Open Food Facts, NDB number for USDA, barcode or blank for custom foods. */
    val code: String = "",
    val base: Base = Base.GRAM,
    @Embedded val per100: Nutrients,
    val portions: List<Portion> = emptyList(),
    /** See [Pictures]. Blank when there is none, null while nobody looked. */
    val image: String? = null,
) {
    val units: List<Portion> get() = Units.optionsFor(base, portions)
}

data class FoodCode(val code: String, val source: Source)

/** A food the user logged, starred or created. */
@Entity(tableName = "foods", indices = [Index("code"), Index("lastUsed")])
data class Food(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @Embedded val info: FoodInfo,
    val favorite: Boolean = false,
    val lastUsed: Long = 0,
    val lastAmount: Double? = null,
    val lastUnit: String? = null,
)

/** A diary line. Keeps its own copy of the food so later corrections do not rewrite history. */
@Entity(tableName = "entries", indices = [Index("date"), Index("dirty")])
data class Entry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val uuid: String = UUID.randomUUID().toString(),
    val date: LocalDate,
    val meal: Meal,
    val eatenAt: Long,
    val updatedAt: Long,
    @Embedded val info: FoodInfo,
    val amount: Double,
    val unit: String,
    /** amount x unit, in base units. */
    val quantity: Double,
    /** Not yet written to Health Connect in its current form. */
    val dirty: Boolean = true,
) {
    val nutrients: Nutrients get() = info.per100 * (quantity / 100.0)
}

/** Removed from the diary but maybe still in Health Connect. */
@Entity(tableName = "deleted")
data class Deleted(@PrimaryKey val uuid: String)

class Converters {
    @TypeConverter fun date(v: LocalDate): String = v.toString()
    @TypeConverter fun date(v: String): LocalDate = LocalDate.parse(v)
    @TypeConverter fun muscles(v: List<Muscle>): String = v.joinToString(",") { it.name }
    @TypeConverter fun muscles(v: String): List<Muscle> = Muscle.read(v.split(','))
    @TypeConverter fun portions(v: List<Portion>): String = v.joinToString("\n") {
        it.label.replace('\n', ' ').replace('|', '/') + "|" + it.size
    }
    @TypeConverter fun portions(v: String): List<Portion> = parsePortions(v, "\n")
}

fun parsePortions(v: String, sep: String): List<Portion> = v.split(sep).mapNotNull {
    val i = it.lastIndexOf('|')
    val size = if (i > 0) it.substring(i + 1).toDoubleOrNull() else null
    if (size != null && size > 0) Portion(it.substring(0, i), size) else null
}

@Dao
interface MacroDao {
    @Query("SELECT * FROM entries WHERE date = :date ORDER BY eatenAt, id")
    fun entriesOn(date: LocalDate): Flow<List<Entry>>

    @Query("SELECT * FROM entries WHERE date = :date AND meal = :meal ORDER BY eatenAt, id")
    suspend fun entriesOn(date: LocalDate, meal: Meal): List<Entry>

    @Query("SELECT DISTINCT date FROM entries ORDER BY date") fun foodDays(): Flow<List<LocalDate>>
    /** For every food, the first day it was logged. */
    @Query("SELECT MIN(date) FROM entries GROUP BY name") fun newFoods(): Flow<List<LocalDate>>

    @Query("SELECT * FROM entries WHERE date BETWEEN :from AND :to")
    fun entriesBetween(from: LocalDate, to: LocalDate): Flow<List<Entry>>

    @Query("SELECT * FROM entries WHERE date = :date") suspend fun allOn(date: LocalDate): List<Entry>

    @Query("SELECT * FROM entries WHERE dirty = 1 AND date <= :upTo")
    suspend fun dirtyEntries(upTo: LocalDate): List<Entry>

    @Insert suspend fun insert(entry: Entry): Long
    @Insert suspend fun insertAll(entries: List<Entry>)
    @Update suspend fun update(entry: Entry)

    @Query("DELETE FROM entries WHERE id = :id") suspend fun deleteEntry(id: Long)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertDeleted(d: Deleted)
    @Query("DELETE FROM deleted WHERE uuid IN (:uuids)") suspend fun clearDeleted(uuids: List<String>)
    @Query("SELECT uuid FROM deleted") suspend fun deletedUuids(): List<String>

    /** Only clears the flag if the entry was not edited while it was being uploaded. */
    @Query("UPDATE entries SET dirty = 0 WHERE uuid = :uuid AND updatedAt = :version")
    suspend fun markSynced(uuid: String, version: Long)

    @Query("UPDATE entries SET dirty = 1") suspend fun markAllDirty()

    @Transaction
    suspend fun remove(entry: Entry) {
        deleteEntry(entry.id)
        insertDeleted(Deleted(entry.uuid))
    }

    @Transaction
    suspend fun restore(entry: Entry) {
        clearDeleted(listOf(entry.uuid))
        insert(entry)
    }

    @Query("SELECT * FROM foods WHERE favorite = 1 OR lastUsed > 0 ORDER BY favorite DESC, lastUsed DESC LIMIT 60")
    fun recentFoods(): Flow<List<Food>>

    /** Foods from before the app had pictures. */
    @Query("SELECT code, source FROM (SELECT code, source, image, lastUsed AS at FROM foods UNION ALL SELECT code, source, image, eatenAt AS at FROM entries) WHERE image IS NULL AND code != '' AND source IN ('USDA', 'OFF') GROUP BY code, source ORDER BY MAX(at) DESC")
    suspend fun withoutPicture(): List<FoodCode>
    @Query("UPDATE foods SET image = :image WHERE code = :code AND source = :source AND image IS NULL") suspend fun setFoodPicture(code: String, source: Source, image: String)
    @Query("UPDATE entries SET image = :image WHERE code = :code AND source = :source AND image IS NULL") suspend fun setEntryPicture(code: String, source: Source, image: String)
    @Query("UPDATE ingredients SET image = :image WHERE code = :code AND source = :source AND image IS NULL") suspend fun setIngredientPicture(code: String, source: Source, image: String)
    @Transaction
    suspend fun setPicture(food: FoodCode, image: String) {
        setFoodPicture(food.code, food.source, image)
        setEntryPicture(food.code, food.source, image)
        setIngredientPicture(food.code, food.source, image)
    }

    @Transaction @Query("SELECT * FROM saved_meals WHERE name != '' OR id IN (SELECT mealId FROM ingredients) ORDER BY lastUsed DESC, id DESC") fun savedMeals(): Flow<List<MyMeal>>
    @Transaction @Query("SELECT * FROM saved_meals WHERE id = :id") fun watchMeal(id: Long): Flow<MyMeal?>
    @Transaction @Query("SELECT * FROM saved_meals WHERE id = :id") suspend fun savedMeal(id: Long): MyMeal?
    @Insert suspend fun insert(m: SavedMeal): Long
    @Query("UPDATE saved_meals SET name = :name WHERE id = :id") suspend fun nameMeal(id: Long, name: String)
    @Query("UPDATE saved_meals SET servings = MIN($MAX_SERVINGS, MAX(1, servings + :by)) WHERE id = :id") suspend fun changeServings(id: Long, by: Int)
    @Query("UPDATE saved_meals SET lastUsed = :now WHERE id = :id") suspend fun useMeal(id: Long, now: Long)
    @Query("DELETE FROM saved_meals WHERE id = :id") suspend fun deleteMeal(id: Long)
    /** Opened, but nothing was ever entered. */
    @Query("DELETE FROM saved_meals WHERE name = '' AND id NOT IN (SELECT mealId FROM ingredients)") suspend fun deleteBlankMeals()
    @Insert suspend fun insert(i: Ingredient): Long
    @Insert suspend fun insertIngredients(i: List<Ingredient>)
    @Query("UPDATE ingredients SET amount = :amount, unit = :unit, quantity = :quantity WHERE id = :id") suspend fun measure(id: Long, amount: Double, unit: String, quantity: Double)
    @Query("DELETE FROM ingredients WHERE id = :id") suspend fun deleteIngredient(id: Long)
    @Transaction
    suspend fun addMeal(m: SavedMeal, items: List<Ingredient>): Long { val id = insert(m); insertIngredients(items.map { it.copy(mealId = id) }); return id }
    @Transaction
    suspend fun restoreMeal(m: MyMeal) { insert(m.meal); insertIngredients(m.rawItems) }

    @Query("SELECT * FROM foods") suspend fun allFoods(): List<Food>

    @Query("SELECT * FROM foods WHERE code = :code AND source = :source LIMIT 1")
    suspend fun foodByCode(code: String, source: Source): Food?

    @Query("SELECT * FROM foods WHERE id = :id") suspend fun food(id: Long): Food?
    @Insert suspend fun insert(food: Food): Long
    @Update suspend fun update(food: Food)
    @Query("DELETE FROM foods WHERE id = :id") suspend fun deleteFood(id: Long)
}

@Dao
interface TrainingDao {
    /** A new session with these exercises, each with a number of empty sets. All at once, so it never shows up half filled. */
    @Transaction
    suspend fun start(s: Session, exercises: List<Planned>): Long {
        val id = insert(s)
        exercises.forEach { p ->
            val row = insert(p.exercise.copy(id = 0, sessionId = id))
            insertSets(List(p.warmUps + maxOf(p.sets, 1)) { WorkSet(exerciseId = row, position = it, warmUp = it < p.warmUps) })
        }
        return id
    }

    @Transaction @Query("SELECT * FROM routines ORDER BY id") fun routines(): Flow<List<MyWorkout>>
    @Transaction @Query("SELECT * FROM routines WHERE id = :id") suspend fun routine(id: Long): MyWorkout?
    @Insert suspend fun insert(r: Routine): Long
    @Query("UPDATE routines SET name = :name WHERE id = :id") suspend fun nameRoutine(id: Long, name: String)
    @Query("DELETE FROM routines WHERE id = :id") suspend fun deleteRoutine(id: Long)
    /** Opened, but nothing was ever entered. */
    @Query("DELETE FROM routines WHERE name = '' AND id NOT IN (SELECT routineId FROM routine_exercises)") suspend fun deleteBlankRoutines()
    @Insert suspend fun insert(e: RoutineExercise): Long
    @Insert suspend fun insertRoutineExercises(e: List<RoutineExercise>)
    @Update suspend fun updateRoutineExercises(e: List<RoutineExercise>)
    @Query("UPDATE routine_exercises SET sets = MIN($MAX_SETS, MAX(1, sets + :by)) WHERE id = :id") suspend fun changeSets(id: Long, by: Int)
    @Query("UPDATE routine_exercises SET warmUps = MIN($MAX_WARM_UPS, MAX(0, warmUps + :by)) WHERE id = :id") suspend fun changeWarmUps(id: Long, by: Int)
    @Query("DELETE FROM routine_exercises WHERE id = :id") suspend fun deleteRoutineExercise(id: Long)
    @Transaction
    suspend fun addRoutine(name: String, exercises: List<RoutineExercise>) { val id = insert(Routine(name = name)); insertRoutineExercises(exercises.map { it.copy(routineId = id) }) }
    @Transaction
    suspend fun restoreRoutine(w: MyWorkout) { insert(w.routine); insertRoutineExercises(w.rawExercises) }

    @Transaction @Query("SELECT * FROM sessions ORDER BY startedAt DESC, id DESC")
    fun workouts(): Flow<List<Workout>>

    @Transaction @Query("SELECT * FROM sessions WHERE id = :id") suspend fun workout(id: Long): Workout?
    @Transaction @Query("SELECT * FROM sessions WHERE endedAt IS NOT NULL ORDER BY startedAt DESC LIMIT 30")
    suspend fun recent(): List<Workout>
    @Query("SELECT * FROM sessions WHERE endedAt IS NULL ORDER BY startedAt DESC LIMIT 1") suspend fun active(): Session?
    @Transaction @Query("SELECT * FROM sessions WHERE endedAt IS NOT NULL AND dirty = 1") suspend fun dirtyWorkouts(): List<Workout>
    @Query("UPDATE sessions SET dirty = 0 WHERE uuid = :uuid AND updatedAt = :version") suspend fun markSynced(uuid: String, version: Long)
    @Query("UPDATE sessions SET dirty = 1") suspend fun markAllDirty()
    @Query("DELETE FROM sessions WHERE id = :id") suspend fun deleteSession(id: Long)
    @Insert suspend fun insert(s: Session): Long
    @Update suspend fun update(s: Session)

    @Insert suspend fun insert(e: SessionExercise): Long
    @Update suspend fun update(e: List<SessionExercise>)
    @Query("DELETE FROM session_exercises WHERE id = :id") suspend fun deleteExercise(id: Long)

    @Insert suspend fun insert(s: WorkSet): Long
    @Insert suspend fun insertSets(s: List<WorkSet>)
    /** Leaves the position alone, which may have changed since the row was shown. */
    @Query("UPDATE sets SET weightKg = :weightKg, reps = :reps, done = :done, warmUp = :warmUp, seconds = :seconds, meters = :meters, kcal = :kcal WHERE id = :id")
    suspend fun fillSet(id: Long, weightKg: Double?, reps: Int?, done: Boolean, warmUp: Boolean, seconds: Int?, meters: Double?, kcal: Double?)
    @Query("SELECT * FROM sets WHERE exerciseId = :exerciseId ORDER BY position") suspend fun setsOf(exerciseId: Long): List<WorkSet>
    /** After the warm-up sets already at the top. */
    @Transaction
    suspend fun addWarmUp(exerciseId: Long) {
        val sets = setsOf(exerciseId)
        val at = sets.takeWhile { it.warmUp }.size
        updateSets(sets.mapIndexed { i, s -> s.copy(position = if (i < at) i else i + 1) })
        insert(WorkSet(exerciseId = exerciseId, position = at, warmUp = true))
    }
    @Update suspend fun update(s: WorkSet)
    @Update suspend fun updateSets(s: List<WorkSet>)
    @Query("DELETE FROM sets WHERE id = :id") suspend fun deleteSet(id: Long)

    @Query("SELECT * FROM exercises ORDER BY name") fun customExercises(): Flow<List<CustomExercise>>
    @Insert suspend fun insert(e: CustomExercise): Long
    @Delete suspend fun delete(e: CustomExercise)
    @Update suspend fun update(e: CustomExercise)
    @Query("UPDATE session_exercises SET name = :name, primaryMuscles = :main, secondaryMuscles = :helpers, met = :met WHERE exerciseKey = :key")
    suspend fun correctInSessions(key: String, name: String, main: List<Muscle>, helpers: List<Muscle>, met: Double?)
    @Query("UPDATE routine_exercises SET name = :name, primaryMuscles = :main, secondaryMuscles = :helpers, met = :met WHERE exerciseKey = :key")
    suspend fun correctInRoutines(key: String, name: String, main: List<Muscle>, helpers: List<Muscle>, met: Double?)
    /** Corrects an own exercise, also where it was already used. It can't go from strength to cardio or back, because their sets differ. */
    @Transaction
    suspend fun correct(e: CustomExercise) {
        val key = e.toExercise().key
        update(e)
        correctInSessions(key, e.name, e.primaryMuscles, e.secondaryMuscles, e.cardio?.met); correctInRoutines(key, e.name, e.primaryMuscles, e.secondaryMuscles, e.cardio?.met)
    }
    @Query("SELECT * FROM exercises ORDER BY id") suspend fun ownExercises(): List<CustomExercise>
    @Transaction @Query("SELECT * FROM routines ORDER BY id") suspend fun allRoutines(): List<MyWorkout>
    @Transaction @Query("SELECT * FROM sessions WHERE endedAt IS NOT NULL ORDER BY startedAt") suspend fun finished(): List<Workout>
    @Query("SELECT uuid FROM sessions") suspend fun sessionUuids(): List<String>
    /** Would make Health Connect forget a session that has just come back. */
    @Query("DELETE FROM deleted WHERE uuid = :uuid") suspend fun keepInHealth(uuid: String)

    suspend fun compare(f: TrainingFile) = ImportPlan(f, ownExercises(), allRoutines(), sessionUuids().toSet())

    /** Adds what isn't here yet, all or nothing. */
    @Transaction
    suspend fun add(f: TrainingFile, now: Long): Added {
        val plan = compare(f)
        val new = plan.exercises.associate { it.key to "$OWN${insert(CustomExercise(0, it.name, it.equipment, it.primary, it.secondary, it.cardio))}" }
        plan.workouts.forEach { w ->
            val id = insert(Routine(name = w.name))
            insertRoutineExercises(w.exercises.mapIndexed { i, e -> e.exercise.let { RoutineExercise(0, id, i, plan.key(it, new), it.name, it.primary, it.secondary, e.sets, if (it.cardio == null) e.warmUps else 0, it.cardio) } })
        }
        plan.sessions.forEach { s ->
            keepInHealth(s.uuid)
            val id = insert(Session(uuid = s.uuid, name = s.name, startedAt = s.startedAt, endedAt = s.endedAt, updatedAt = now))
            s.exercises.forEachIndexed { i, e ->
                val row = insert(e.exercise.let { SessionExercise(0, id, i, plan.key(it, new), it.name, it.primary, it.secondary, it.cardio, e.bodyKg) })
                insertSets(e.sets.mapIndexed { n, x -> WorkSet(exerciseId = row, position = n, weightKg = x.kg, reps = x.reps, done = true, warmUp = x.warmUp, seconds = x.seconds, meters = x.meters, kcal = x.kcal) })
            }
        }
        return plan.added
    }

    @Query("SELECT * FROM steps ORDER BY date") fun steps(): Flow<List<DaySteps>>
    @Query("SELECT * FROM steps WHERE date >= :from") suspend fun stepsSince(from: LocalDate): List<DaySteps>
    @Upsert suspend fun save(steps: List<DaySteps>)
    @Query("UPDATE steps SET goal = :goal WHERE date = :date AND goal != :goal") suspend fun setStepGoal(date: LocalDate, goal: Int)
    /** Days from before keep the goal they had. */
    @Transaction
    suspend fun saveSteps(found: Map<LocalDate, Long>, goal: Int, today: LocalDate) {
        val known = stepsSince(found.keys.minOrNull() ?: return).associateBy { it.date }
        val new = found.map { (d, n) -> DaySteps(d, n, if (d == today) goal else known[d]?.goal ?: goal) }.filter { it != known[it.date] }
        if (new.isNotEmpty()) save(new)
    }

    @Query("SELECT exerciseKey FROM session_exercises UNION SELECT exerciseKey FROM routine_exercises") suspend fun usedExercises(): List<String>
    @Query("UPDATE session_exercises SET primaryMuscles = :main, secondaryMuscles = :helpers WHERE exerciseKey = :key AND (primaryMuscles != :main OR secondaryMuscles != :helpers)")
    suspend fun setSessionMuscles(key: String, main: String, helpers: String)
    @Query("UPDATE routine_exercises SET primaryMuscles = :main, secondaryMuscles = :helpers WHERE exerciseKey = :key AND (primaryMuscles != :main OR secondaryMuscles != :helpers)")
    suspend fun setRoutineMuscles(key: String, main: String, helpers: String)
    @Transaction
    suspend fun setMuscles(all: List<Exercise>) = all.forEach { x ->
        fun text(m: List<Muscle>) = m.joinToString(",") { it.name }
        setSessionMuscles(x.key, text(x.primary), text(x.secondary)); setRoutineMuscles(x.key, text(x.primary), text(x.secondary))
    }

    @Query("SELECT s.* FROM sessions s JOIN session_exercises e ON e.sessionId = s.id WHERE e.id = :exerciseId") suspend fun sessionOf(exerciseId: Long): Session?
}

@Database(
    entities = [
        Food::class, Entry::class, Deleted::class,
        Session::class, SessionExercise::class, WorkSet::class, CustomExercise::class,
        Routine::class, RoutineExercise::class, WeighIn::class, DaySteps::class, SavedMeal::class, Ingredient::class,
    ],
    version = 8, exportSchema = true, autoMigrations = [AutoMigration(1, 2), AutoMigration(2, 3), AutoMigration(3, 4), AutoMigration(4, 5), AutoMigration(5, 6), AutoMigration(6, 7), AutoMigration(7, 8)],
)
@TypeConverters(Converters::class)
abstract class MacroDb : RoomDatabase() {
    abstract fun dao(): MacroDao
    abstract fun training(): TrainingDao
    abstract fun body(): BodyDao

    companion object {
        /** The file keeps its first name, because people's data is in it. */
        fun open(context: Context) =
            Room.databaseBuilder(context, MacroDb::class.java, "macrolog.db").build()
    }
}

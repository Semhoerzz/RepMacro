package com.repmacro.app.health

import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.ActiveCaloriesBurnedRecord
import androidx.health.connect.client.records.BodyFatRecord
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.MealType
import androidx.health.connect.client.records.NutritionRecord
import androidx.health.connect.client.records.Record
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.records.WeightRecord
import androidx.health.connect.client.records.metadata.Metadata
import androidx.health.connect.client.request.AggregateGroupByPeriodRequest
import androidx.health.connect.client.request.AggregateRequest
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import androidx.health.connect.client.units.Energy
import androidx.health.connect.client.units.Mass
import androidx.health.connect.client.units.Percentage
import com.repmacro.app.data.Entry
import com.repmacro.app.data.Meal
import com.repmacro.app.data.IMPORT_PREFIX
import com.repmacro.app.data.Session
import com.repmacro.app.data.WeighIn
import com.repmacro.app.data.Workout
import java.time.Instant
import java.time.LocalDate
import java.time.Period
import java.time.ZoneId
import kotlin.math.abs
import kotlin.reflect.KClass

data class Activity(val steps: Long?, val activeKcal: Double?)

enum class HealthStatus { UNAVAILABLE, NEEDS_INSTALL, READY }

/**
 * Health Connect is the shared store that Samsung Health and Google Health sync with,
 * so writing here is what lets food show up in either of them.
 */
class Health(private val context: Context) {
    val status: HealthStatus
        get() = when (HealthConnectClient.getSdkStatus(context)) {
            HealthConnectClient.SDK_AVAILABLE -> HealthStatus.READY
            HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED -> HealthStatus.NEEDS_INSTALL
            else -> HealthStatus.UNAVAILABLE
        }

    private val client by lazy { HealthConnectClient.getOrCreate(context) }

    suspend fun granted(): Set<String> =
        if (status == HealthStatus.READY) client.permissionController.getGrantedPermissions() else emptySet()

    /** Inserting with the same client id and a newer version replaces the earlier record. */
    suspend fun write(entries: List<Entry>) {
        entries.chunked(200).forEach { chunk -> client.insertRecords(chunk.map { it.toRecord() }) }
    }

    suspend fun delete(uuids: List<String>) {
        uuids.chunked(200).forEach { client.deleteRecords(NutritionRecord::class, emptyList(), it) }
    }

    suspend fun writeWorkouts(all: List<Workout>) {
        all.chunked(200).forEach { chunk -> client.insertRecords(chunk.map { it.session.toRecord(type = it.healthType()) }) }
    }

    suspend fun deleteWorkouts(uuids: List<String>) {
        uuids.chunked(200).forEach { client.deleteRecords(ExerciseSessionRecord::class, emptyList(), it) }
    }

    suspend fun writeWeighIns(all: List<WeighIn>, fat: Boolean) {
        all.chunked(100).forEach { chunk -> client.insertRecords(chunk.map { it.toRecord() } + if (fat) chunk.mapNotNull { it.toFatRecord() } else emptyList()) }
        // A share that was taken out again.
        val without = all.filter { it.fat == null }.map { it.uuid }
        if (fat && without.isNotEmpty()) without.chunked(200).forEach { client.deleteRecords(BodyFatRecord::class, emptyList(), it) }
    }

    suspend fun deleteWeighIns(uuids: List<String>, fat: Boolean) = uuids.chunked(200).forEach {
        client.deleteRecords(WeightRecord::class, emptyList(), it)
        if (fat) client.deleteRecords(BodyFatRecord::class, emptyList(), it)
    }

    /** What other apps wrote. */
    suspend fun weighIns(from: Long, to: Long, granted: Set<String>): List<WeighIn> {
        val range = TimeRangeFilter.between(Instant.ofEpochMilli(from), Instant.ofEpochMilli(to))
        val fats = if (READ_FAT in granted) all(BodyFatRecord::class, range) else emptyList()
        return all(WeightRecord::class, range).filter { it.metadata.dataOrigin.packageName != context.packageName }.map { r ->
            val from = r.metadata.dataOrigin.packageName
            val fat = fats.filter { it.metadata.dataOrigin.packageName == from }.minByOrNull { abs(it.time.toEpochMilli() - r.time.toEpochMilli()) }?.takeIf { abs(it.time.toEpochMilli() - r.time.toEpochMilli()) < 5 * 60_000 }
            WeighIn(uuid = IMPORT_PREFIX + r.metadata.id, at = r.time.toEpochMilli(), kg = r.weight.inKilograms, fat = fat?.percentage?.value, source = appName(from), dirty = false)
        }
    }

    private suspend fun <T : Record> all(type: KClass<T>, range: TimeRangeFilter): List<T> {
        val out = mutableListOf<T>()
        var page: String? = null
        do {
            val r = client.readRecords(ReadRecordsRequest(type, range, pageToken = page))
            out += r.records
            page = r.pageToken?.takeIf { it.isNotEmpty() }
        } while (page != null)
        return out
    }

    /** Android doesn't always let one app see the name of another. */
    private fun appName(id: String) = runCatching { context.packageManager.run { getApplicationLabel(getApplicationInfo(id, 0)).toString() } }.getOrDefault("Health Connect")

    /** Steps for each day that has any. */
    suspend fun stepsByDay(from: LocalDate, to: LocalDate, granted: Set<String>): Map<LocalDate, Long> {
        if (READ_STEPS !in granted) return emptyMap()
        return client.aggregateGroupByPeriod(
            AggregateGroupByPeriodRequest(
                setOf(StepsRecord.COUNT_TOTAL),
                TimeRangeFilter.between(from.atStartOfDay(), to.plusDays(1).atStartOfDay()), Period.ofDays(1),
            )
        ).mapNotNull { b -> b.result[StepsRecord.COUNT_TOTAL]?.let { b.startTime.toLocalDate() to it } }.toMap()
    }

    suspend fun activity(date: LocalDate, granted: Set<String>): Activity? {
        val metrics = buildSet {
            if (READ_STEPS in granted) add(StepsRecord.COUNT_TOTAL)
            if (READ_ACTIVE in granted) add(ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL)
        }
        if (metrics.isEmpty()) return null
        val r = client.aggregate(
            AggregateRequest(metrics, TimeRangeFilter.between(date.atStartOfDay(), date.plusDays(1).atStartOfDay()))
        )
        return Activity(
            r[StepsRecord.COUNT_TOTAL],
            r[ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL]?.inKilocalories,
        )
    }

    companion object {
        val WRITE = HealthPermission.getWritePermission(NutritionRecord::class)
        val READ_STEPS = HealthPermission.getReadPermission(StepsRecord::class)
        val READ_ACTIVE = HealthPermission.getReadPermission(ActiveCaloriesBurnedRecord::class)
        val WRITE_WORKOUTS = HealthPermission.getWritePermission(ExerciseSessionRecord::class)
        val WRITE_WEIGHT = HealthPermission.getWritePermission(WeightRecord::class)
        val WRITE_FAT = HealthPermission.getWritePermission(BodyFatRecord::class)
        val READ_WEIGHT = HealthPermission.getReadPermission(WeightRecord::class)
        val READ_FAT = HealthPermission.getReadPermission(BodyFatRecord::class)
        val PERMISSIONS = setOf(WRITE, WRITE_WORKOUTS, READ_STEPS, READ_ACTIVE, WRITE_WEIGHT, WRITE_FAT, READ_WEIGHT, READ_FAT)
    }
}

private fun WeighIn.meta() = Metadata.manualEntry(clientRecordId = uuid, clientRecordVersion = updatedAt)

fun WeighIn.toRecord(zone: ZoneId = ZoneId.systemDefault()) = Instant.ofEpochMilli(at).let { WeightRecord(it, zone.rules.getOffset(it), Mass.kilograms(kg), meta()) }

fun WeighIn.toFatRecord(zone: ZoneId = ZoneId.systemDefault()) = fat?.let { f -> Instant.ofEpochMilli(at).let { BodyFatRecord(it, zone.rules.getOffset(it), Percentage(f.coerceIn(0.0, 100.0)), meta()) } }

/** Cardio on its own goes by its own name. The calories aren't sent, because a watch would often have counted them already. */
fun Workout.healthType(): Int {
    val done = rawExercises.filter { it.done.isNotEmpty() }.map { it.exercise }
    if (done.isEmpty() || done.any { it.cardio == null }) return ExerciseSessionRecord.EXERCISE_TYPE_STRENGTH_TRAINING
    return done.map { cardioTypes[it.exerciseKey] ?: ExerciseSessionRecord.EXERCISE_TYPE_OTHER_WORKOUT }.distinct().singleOrNull() ?: ExerciseSessionRecord.EXERCISE_TYPE_OTHER_WORKOUT
}

private val cardioTypes = buildMap {
    fun put(type: Int, vararg keys: String) = keys.forEach { put("rm-$it", type) }
    put(ExerciseSessionRecord.EXERCISE_TYPE_WALKING, "walking", "brisk-walking", "treadmill-walk", "incline-treadmill-walk", "steep-incline-treadmill-walk", "nordic-walking", "walking-the-dog")
    put(ExerciseSessionRecord.EXERCISE_TYPE_HIKING, "hiking", "hiking-with-a-backpack")
    put(ExerciseSessionRecord.EXERCISE_TYPE_RUNNING, "jogging", "running", "cross-country-running")
    put(ExerciseSessionRecord.EXERCISE_TYPE_RUNNING_TREADMILL, "treadmill-run")
    put(ExerciseSessionRecord.EXERCISE_TYPE_BIKING, "cycling", "mountain-biking")
    put(ExerciseSessionRecord.EXERCISE_TYPE_BIKING_STATIONARY, "stationary-bike", "spinning-class")
    put(ExerciseSessionRecord.EXERCISE_TYPE_ROWING_MACHINE, "rowing-machine", "rowing-machine-hard")
    put(ExerciseSessionRecord.EXERCISE_TYPE_ELLIPTICAL, "elliptical", "elliptical-hard")
    put(ExerciseSessionRecord.EXERCISE_TYPE_STAIR_CLIMBING_MACHINE, "stair-climber")
    put(ExerciseSessionRecord.EXERCISE_TYPE_STAIR_CLIMBING, "climbing-stairs", "running-up-stairs")
    put(ExerciseSessionRecord.EXERCISE_TYPE_SWIMMING_POOL, "swimming-easy-laps", "swimming-fast-laps", "swimming-breaststroke")
    put(ExerciseSessionRecord.EXERCISE_TYPE_HIGH_INTENSITY_INTERVAL_TRAINING, "hiit", "hiit-all-out")
    put(ExerciseSessionRecord.EXERCISE_TYPE_BOXING, "punching-bag", "boxing-sparring")
}

fun Session.toRecord(zone: ZoneId = ZoneId.systemDefault(), type: Int = ExerciseSessionRecord.EXERCISE_TYPE_STRENGTH_TRAINING): ExerciseSessionRecord {
    val start = Instant.ofEpochMilli(startedAt)
    // The record needs a non-empty interval.
    val end = maxOf(Instant.ofEpochMilli(endedAt ?: startedAt), start.plusSeconds(1))
    return ExerciseSessionRecord(
        startTime = start,
        startZoneOffset = zone.rules.getOffset(start),
        endTime = end,
        endZoneOffset = zone.rules.getOffset(end),
        metadata = Metadata.manualEntry(clientRecordId = uuid, clientRecordVersion = updatedAt),
        exerciseType = type,
        title = name,
    )
}

fun Entry.toRecord(zone: ZoneId = ZoneId.systemDefault()): NutritionRecord {
    // The record needs a non-empty interval that has already ended.
    val end = Instant.ofEpochMilli(eatenAt)
    val start = end.minusSeconds(60)
    val n = nutrients
    // Health Connect rejects out-of-range values, and one bad record would fail the whole batch.
    fun grams(v: Double) = Mass.grams(v.coerceIn(0.0, 100_000.0))
    return NutritionRecord(
        startTime = start,
        startZoneOffset = zone.rules.getOffset(start),
        endTime = end,
        endZoneOffset = zone.rules.getOffset(end),
        metadata = Metadata.manualEntry(clientRecordId = uuid, clientRecordVersion = updatedAt),
        name = listOf(info.name, info.brand).filter { it.isNotBlank() }.joinToString(", "),
        mealType = when (meal) {
            Meal.BREAKFAST -> MealType.MEAL_TYPE_BREAKFAST
            Meal.LUNCH -> MealType.MEAL_TYPE_LUNCH
            Meal.DINNER -> MealType.MEAL_TYPE_DINNER
            Meal.SNACK -> MealType.MEAL_TYPE_SNACK
        },
        energy = Energy.kilocalories(n.kcal.coerceIn(0.0, 100_000.0)),
        protein = grams(n.protein),
        totalCarbohydrate = grams(n.carbs),
        totalFat = grams(n.fat),
        dietaryFiber = n.fiber?.let(::grams),
        sugar = n.sugar?.let(::grams),
        saturatedFat = n.satFat?.let(::grams),
        sodium = n.sodiumMg?.let { grams(it / 1000) },
    )
}

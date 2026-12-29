package com.repmacro.app.health

import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.ActiveCaloriesBurnedRecord
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.MealType
import androidx.health.connect.client.records.NutritionRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.records.metadata.Metadata
import androidx.health.connect.client.request.AggregateGroupByPeriodRequest
import androidx.health.connect.client.request.AggregateRequest
import androidx.health.connect.client.time.TimeRangeFilter
import androidx.health.connect.client.units.Energy
import androidx.health.connect.client.units.Mass
import com.repmacro.app.data.Entry
import com.repmacro.app.data.Meal
import com.repmacro.app.data.Session
import java.time.Instant
import java.time.LocalDate
import java.time.Period
import java.time.ZoneId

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

    suspend fun writeWorkouts(sessions: List<Session>) {
        sessions.chunked(200).forEach { chunk -> client.insertRecords(chunk.map { it.toRecord() }) }
    }

    suspend fun deleteWorkouts(uuids: List<String>) {
        uuids.chunked(200).forEach { client.deleteRecords(ExerciseSessionRecord::class, emptyList(), it) }
    }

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
        val PERMISSIONS = setOf(WRITE, WRITE_WORKOUTS, READ_STEPS, READ_ACTIVE)
    }
}

fun Session.toRecord(zone: ZoneId = ZoneId.systemDefault()): ExerciseSessionRecord {
    val start = Instant.ofEpochMilli(startedAt)
    // The record needs a non-empty interval.
    val end = maxOf(Instant.ofEpochMilli(endedAt ?: startedAt), start.plusSeconds(1))
    return ExerciseSessionRecord(
        startTime = start,
        startZoneOffset = zone.rules.getOffset(start),
        endTime = end,
        endZoneOffset = zone.rules.getOffset(end),
        metadata = Metadata.manualEntry(clientRecordId = uuid, clientRecordVersion = updatedAt),
        exerciseType = ExerciseSessionRecord.EXERCISE_TYPE_STRENGTH_TRAINING,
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

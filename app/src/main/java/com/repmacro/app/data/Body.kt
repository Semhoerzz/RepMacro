package com.repmacro.app.data

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID
import kotlin.math.roundToInt

/** Starts the uuid of weigh-ins, to tell them from meals and workouts in Health Connect. */
const val WEIGH_PREFIX = "weigh-"
/** Starts the uuid of weigh-ins that came from another app through Health Connect. */
const val IMPORT_PREFIX = "hc-"

@Entity(tableName = "weigh_ins", indices = [Index("at"), Index("uuid", unique = true)])
data class WeighIn(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val uuid: String = WEIGH_PREFIX + UUID.randomUUID(),
    val at: Long,
    val kg: Double,
    /** Shares of the body weight in percent. */
    val fat: Double? = null, val water: Double? = null, val muscle: Double? = null,
    /** The scale or app it came from. Blank when typed in. */
    val source: String = "",
    val updatedAt: Long = System.currentTimeMillis(),
    val dirty: Boolean = true,
    /** Deleted here, but still in the other app. Kept so it doesn't come back. */
    @ColumnInfo(defaultValue = "0") val hidden: Boolean = false,
) {
    val date: LocalDate get() = Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()).toLocalDate()
    val imported get() = uuid.startsWith(IMPORT_PREFIX)
}

@Dao
interface BodyDao {
    /** Newest first. */
    @Query("SELECT * FROM weigh_ins WHERE hidden = 0 ORDER BY at DESC, id DESC") fun weighIns(): Flow<List<WeighIn>>
    @Query("SELECT * FROM weigh_ins WHERE hidden = 0 ORDER BY at DESC, id DESC LIMIT 1") suspend fun latest(): WeighIn?
    @Query("SELECT * FROM weigh_ins WHERE at BETWEEN :from AND :to") suspend fun between(from: Long, to: Long): List<WeighIn>
    @Insert suspend fun insert(w: WeighIn): Long
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertNew(w: WeighIn): Long
    @Update suspend fun update(w: WeighIn)
    @Query("DELETE FROM weigh_ins WHERE id = :id") suspend fun delete(id: Long)
    @Query("UPDATE weigh_ins SET hidden = :hidden WHERE id = :id") suspend fun hide(id: Long, hidden: Boolean)
    @Query("SELECT * FROM weigh_ins WHERE dirty = 1 AND uuid LIKE '$WEIGH_PREFIX%'") suspend fun dirty(): List<WeighIn>
    @Query("UPDATE weigh_ins SET dirty = 0 WHERE uuid = :uuid AND updatedAt = :version") suspend fun markSynced(uuid: String, version: Long)
    @Query("UPDATE weigh_ins SET dirty = 1") suspend fun markAllDirty()
}

/** Weights a person can have; anything else is a typo or a suitcase. */
val BODY_KG = 20.0..350.0

/** What a scale measured. Impedances are in ohms; scales with a handle send ten instead of one. */
data class Reading(
    val kg: Double, val ohm: Double? = null, val limbs: List<Double>? = null,
    val fat: Double? = null, val water: Double? = null, val at: Long? = null,
)

data class Composition(val fat: Double, val water: Double, val muscle: Double)

/** Adds what the impedance says about the body, when the scale didn't work that out itself. */
fun Reading.toWeighIn(p: Profile, source: String, now: Long): WeighIn {
    val c = composition(this, p, Instant.ofEpochMilli(at ?: now).atZone(ZoneId.systemDefault()).year)
    fun tenth(v: Double?) = v?.let { (it * 10).roundToInt() / 10.0 }
    return WeighIn(
        at = at ?: now, kg = (kg * 100).roundToInt() / 100.0, source = source, updatedAt = now,
        fat = tenth(fat ?: c?.fat), water = tenth(water ?: c?.water.takeIf { fat == null }), muscle = tenth(c?.muscle.takeIf { fat == null }),
    )
}

/** Null without a usable impedance, or when the profile lacks what the formula needs. */
fun composition(r: Reading, p: Profile, year: Int): Composition? {
    val cm = p.heightCm ?: return null
    r.limbs?.let { return handleComposition(cm.toInt(), r.kg, it) }
    val ohm = r.ohm?.takeIf { it in 200.0..1200.0 } ?: return null
    val age = year - (p.birthYear ?: return null)
    if (p.sex == null || age < 12) return null
    return when (p.sex) {
        Sex.MALE -> footComposition(true, age, cm, r.kg, ohm)
        Sex.FEMALE -> footComposition(false, age, cm, r.kg, ohm)
        Sex.UNSPECIFIED -> {
            val a = footComposition(true, age, cm, r.kg, ohm); val b = footComposition(false, age, cm, r.kg, ohm)
            Composition((a.fat + b.fat) / 2, (a.water + b.water) / 2, (a.muscle + b.muscle) / 2)
        }
    }.takeIf { it.fat in 3.0..65.0 && it.water in 25.0..80.0 && it.muscle in 10.0..70.0 }
}

/**
 * Published formulas, chosen by openScale (StandardImpedanceLib): fat-free mass and water by Sun and others (2003),
 * skeletal muscle by Janssen and others (2000).
 */
private fun footComposition(male: Boolean, age: Int, cm: Double, kg: Double, ohm: Double): Composition {
    val h = cm * cm / ohm
    val lean = if (male) -10.68 + .65 * h + .26 * kg + .02 * ohm else -9.53 + .69 * h + .17 * kg + .02 * ohm
    val water = .99513 * if (male) 1.2 + .45 * h + .18 * kg else 3.75 + .45 * h + .11 * kg
    val muscle = .401 * h + (if (male) 3.825 else 0.0) - .071 * age + 5.102
    return Composition((1 - lean / kg) * 100, water / kg * 100, muscle / kg * 100)
}

/**
 * For scales with a handle, which measure ten impedances. The same sums as the Fitdays app, as openScale worked them out
 * (Wla25BodyComposition), including its way of rounding halves, which happens in single precision.
 */
private fun handleComposition(cm: Int, rawKg: Double, z: List<Double>): Composition? {
    if (z.size != 10 || z[0] < 1 || z[5] < 1 || listOf(1, 2, 3, 4, 6, 7, 8, 9).any { z[it] < 100 }) return null
    fun round1(value: Double): Double {
        val v = value.toFloat()
        val tenths = (v % 1f) * 10f
        return ((if (tenths % 1f > .5f) tenths + 1f else tenths).toInt() / 10f + v.toInt()).toDouble()
    }
    val kg = round1(rawKg)
    val trunk = z[0] * .826
    val other = if (z[5] <= z[0]) z[5] * .826 else trunk - 3
    val fatKg = kg * -.138 + cm * .164 + round1(kg * 10000 / (cm * cm)) * 2.657 + z[2] * -.053 + z[1] * -.000491 + trunk * -.03 + z[4] * -.127 +
        z[3] * -.052 + z[7] * .07 + z[6] * .019 + other * .439 + z[9] * .153 + z[8] * .07 - 88.052
    val percent = (fatKg / kg * 100).coerceIn(3.0, 60.0)
    val lean = kg - round1(percent / 100 * kg)
    return Composition(round1(percent), round1(lean * .733 / kg * 100), round1((lean * .733 * .834 - 2.627) / kg * 100))
}

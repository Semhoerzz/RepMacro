package com.repmacro.app.data

import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/** Null means "the source does not say", which is different from zero. */
data class Nutrients(
    val kcal: Double = 0.0,
    val protein: Double = 0.0,
    val carbs: Double = 0.0,
    val fat: Double = 0.0,
    val fiber: Double? = null,
    val sugar: Double? = null,
    val satFat: Double? = null,
    val sodiumMg: Double? = null,
) {
    operator fun times(k: Double) = Nutrients(
        kcal * k, protein * k, carbs * k, fat * k,
        fiber?.times(k), sugar?.times(k), satFat?.times(k), sodiumMg?.times(k),
    )

    operator fun plus(o: Nutrients) = Nutrients(
        kcal + o.kcal, protein + o.protein, carbs + o.carbs, fat + o.fat,
        add(fiber, o.fiber), add(sugar, o.sugar), add(satFat, o.satFat), add(sodiumMg, o.sodiumMg),
    )

    private fun add(a: Double?, b: Double?) = if (a == null && b == null) null else (a ?: 0.0) + (b ?: 0.0)
}

fun Iterable<Nutrients>.total() = fold(Nutrients()) { a, b -> a + b }

/** One named household measure and its weight/volume in the food's base unit. */
data class Portion(val label: String, val size: Double)

/**
 * What a food's nutrition is measured against. Nutrients are always stored per 100 base units.
 * SERVING is for foods with no known weight: one serving counts as 100 units.
 */
enum class Base(val symbol: String) { GRAM("g"), ML("ml"), SERVING("serving") }

enum class Source(val label: String) {
    OFF("Open Food Facts"), USDA("USDA"), CUSTOM("My food"), QUICK("Quick add"), MEAL("My meal")
}

enum class Meal(val label: String, val hour: Int) {
    BREAKFAST("Breakfast", 8), LUNCH("Lunch", 13), DINNER("Dinner", 19), SNACK("Snacks", 16);

    companion object {
        fun forHour(h: Int) = when (h) {
            in 4..10 -> BREAKFAST
            in 11..14 -> LUNCH
            in 17..21 -> DINNER
            else -> SNACK
        }
    }
}

object Units {
    private val mass = listOf(
        Portion("g", 1.0), Portion("oz", 28.349523), Portion("lb", 453.59237), Portion("kg", 1000.0),
    )
    private val volume = listOf(
        Portion("ml", 1.0), Portion("fl oz", 29.5735), Portion("cup (240 ml)", 240.0),
        Portion("tbsp (15 ml)", 15.0), Portion("tsp (5 ml)", 5.0), Portion("litre", 1000.0),
    )

    /** Weights and volumes are never converted into each other: that needs a density nobody gave us. */
    fun optionsFor(base: Base, portions: List<Portion>, m: Measures = Measures.METRIC): List<Portion> = when (base) {
        Base.GRAM -> portions + if (m.foodOunces) mass.sortedBy { it.label != "oz" } else mass
        Base.ML -> portions + if (m.drinkOunces) volume.sortedBy { it.label != "fl oz" } else volume
        Base.SERVING -> listOf(Portion("serving", 100.0))
    }.distinctBy { it.label }

    /** Free-typing units start at 100, countable ones at 1. */
    fun defaultAmount(unit: Portion) = if (unit.label == "g" || unit.label == "ml") 100.0 else 1.0

    fun quickAmounts(unit: Portion) = when (unit.label) {
        "g", "ml" -> listOf(50.0, 100.0, 150.0, 200.0, 250.0)
        "oz" -> listOf(1.0, 2.0, 4.0, 6.0, 8.0)
        "fl oz" -> listOf(4.0, 8.0, 12.0, 16.0, 20.0)
        else -> listOf(0.5, 1.0, 1.5, 2.0, 3.0)
    }
}

/** Reads "1.5", "1,5", "1/2" and "1 1/2". Null when it is not a usable positive amount. */
fun parseAmount(text: String): Double? {
    val parts = text.trim().replace(',', '.').split(Regex("\\s+"))
    if (parts.size > 2) return null
    var sum = 0.0
    for ((i, p) in parts.withIndex()) {
        val frac = p.split('/')
        sum += when {
            frac.size == 1 && (parts.size == 1 || i == 0) -> p.toDoubleOrNull() ?: return null
            frac.size == 2 -> {
                val n = frac[0].toDoubleOrNull() ?: return null
                val d = frac[1].toDoubleOrNull() ?: return null
                if (d == 0.0) return null
                n / d
            }
            else -> return null
        }
    }
    return sum.takeIf { it.isFinite() && it > 0 && it <= 100_000 }
}

/** Nutrition fields may be zero; blank is null. */
fun parseNutrient(text: String): Double? =
    text.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() && it in 0.0..100_000.0 }

fun fmt(v: Double): String {
    val r = (v * 100).roundToInt() / 100.0
    return if (abs(r - r.roundToInt()) < 1e-9) r.roundToInt().toString()
    else String.format(Locale.US, "%.2f", r).trimEnd('0').trimEnd('.')
}

fun fmtInt(v: Double): String = String.format(Locale.US, "%,d", v.roundToInt())

/** Grams of a macro: one decimal below 10, whole numbers above. */
fun fmtG(v: Double): String =
    if (v < 10) String.format(Locale.US, "%.1f", v).removeSuffix(".0") else v.roundToInt().toString()

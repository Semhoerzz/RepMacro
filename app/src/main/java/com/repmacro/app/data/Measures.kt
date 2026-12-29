package com.repmacro.app.data

import kotlin.math.roundToInt

const val KJ = 4.184
const val OZ = 28.349523
const val FL_OZ = 29.5735
const val CM_PER_INCH = 2.54

enum class BodyUnit(val symbol: String) { KG("kg"), LB("lb"), STONE("st") }

/** How numbers are shown and typed. Everything is stored in kcal, grams, millilitres, kilograms and centimetres. */
data class Measures(
    val kilojoules: Boolean = false,
    val foodOunces: Boolean = false,
    val drinkOunces: Boolean = false,
    /** Weights in the gym. */
    val pounds: Boolean = false,
    val body: BodyUnit = BodyUnit.KG,
    val feet: Boolean = false,
) {
    val energyUnit get() = if (kilojoules) "kJ" else "kcal"
    val energyName get() = if (kilojoules) "Energy" else "Calories"
    fun energy(kcal: Double) = if (kilojoules) kcal * KJ else kcal
    fun toKcal(shown: Double) = if (kilojoules) shown / KJ else shown
    /** "1,840 kcal" */
    fun energyText(kcal: Double) = "${fmtInt(energy(kcal))} $energyUnit"

    /** "150 g" or "5.3 oz" */
    fun quantityText(q: Double, base: Base) = when {
        base == Base.GRAM && foodOunces -> "${fmt((q / OZ * 10).roundToInt() / 10.0)} oz"
        base == Base.ML && drinkOunces -> "${fmt((q / FL_OZ * 10).roundToInt() / 10.0)} fl oz"
        else -> "${fmt(q)} ${base.symbol}"
    }

    /** What an unlogged food is quoted per: 100 g, 100 ml, 1 oz or 1 fl oz. */
    fun reference(base: Base): Pair<Double, String> = when {
        base == Base.SERVING -> 100.0 to "1 serving"
        base == Base.GRAM && foodOunces -> OZ to "1 oz"
        base == Base.ML && drinkOunces -> FL_OZ to "1 fl oz"
        else -> 100.0 to "100 ${base.symbol}"
    }

    fun bodyText(kg: Double) = when (body) {
        BodyUnit.KG -> "${fmt((kg * 10).roundToInt() / 10.0)} kg"
        BodyUnit.LB -> "${fmtInt(kg / LB)} lb"
        BodyUnit.STONE -> (kg / LB).roundToInt().let { "${it / 14} st ${it % 14} lb" }
    }

    /** One decimal in every unit, as on a bathroom scale. Stone is counted in pounds here. */
    fun bodyNumber(kg: Double) = ((if (body == BodyUnit.KG) kg else kg / LB) * 10).roundToInt() / 10.0
    fun bodyKg(shown: Double) = if (body == BodyUnit.KG) shown else shown * LB
    fun weighText(kg: Double) = bodyNumber(kg).let { v -> if (body == BodyUnit.STONE) "${(v / 14).toInt()} st ${fmt((v % 14 * 10).roundToInt() / 10.0)} lb" else "${fmt(v)} ${body.symbol}" }
    fun changeSigned(kg: Double) = ((if (body == BodyUnit.KG) kg else kg / LB) * 10).roundToInt().let { v ->
        (if (v > 0) "+" else if (v < 0) "\u2212" else "") + fmt(kotlin.math.abs(v) / 10.0) + if (body == BodyUnit.KG) " kg" else " lb"
    }

    /** A weekly change is small, so it keeps two decimals. Stone users count changes in pounds. */
    fun changeText(kg: Double) = if (body == BodyUnit.KG) "${fmt(kg)} kg" else "${fmt((kg / LB * 10).roundToInt() / 10.0)} lb"

    companion object {
        val METRIC = Measures()
        val IMPERIAL = Measures(foodOunces = true, drinkOunces = true, pounds = true, body = BodyUnit.LB, feet = true)
    }
}

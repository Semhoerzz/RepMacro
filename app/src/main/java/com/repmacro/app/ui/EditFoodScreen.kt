package com.repmacro.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.repmacro.app.data.Base
import com.repmacro.app.data.Food
import com.repmacro.app.data.FoodInfo
import com.repmacro.app.data.Meal
import com.repmacro.app.data.Nutrients
import com.repmacro.app.data.Portion
import com.repmacro.app.data.Source
import com.repmacro.app.data.Units
import com.repmacro.app.data.fmt
import com.repmacro.app.data.fmtInt
import com.repmacro.app.data.parseAmount
import com.repmacro.app.data.parseNutrient
import kotlin.math.abs

private enum class Per(val label: String) { G100("100 g"), ML100("100 ml"), SERVING("1 serving") }

/** Turns label values into per-100 values. servingSize is only needed when the label is per serving. */
fun buildFood(
    name: String, brand: String, code: String, perServing: Boolean, base: Base, servingSize: Double?,
    values: Nutrients, extraPortions: List<Portion> = emptyList(),
): FoodInfo {
    // "Per serving" without a weight can only ever be counted in servings.
    val realBase = if (perServing && servingSize == null) Base.SERVING else base
    val factor = if (perServing && servingSize != null) 100.0 / servingSize else 1.0
    val serving = if (servingSize != null) listOf(Portion("serving (${fmt(servingSize)} ${realBase.symbol})", servingSize)) else emptyList()
    return FoodInfo(
        name = name.trim(), brand = brand.trim(), source = Source.CUSTOM, code = code, base = realBase,
        per100 = values * factor, portions = if (realBase == Base.SERVING) emptyList() else serving + extraPortions,
    )
}

@Composable
fun EditFoodScreen(food: Food?, barcode: String, onSave: (Food) -> Unit, onBack: () -> Unit) {
    val old = food?.info
    val measures = LocalMeasures.current
    fun s(v: Double?) = v?.let(::fmt) ?: ""
    var name by rememberSaveable { mutableStateOf(old?.name ?: "") }
    var brand by rememberSaveable { mutableStateOf(old?.brand ?: "") }
    var per by rememberSaveable {
        mutableStateOf(when (old?.base) { Base.ML -> Per.ML100; Base.SERVING -> Per.SERVING; else -> Per.G100 })
    }
    var servingInMl by rememberSaveable { mutableStateOf(old?.base == Base.ML) }
    val oldServing = old?.portions?.firstOrNull { it.label.startsWith("serving") }
    var serving by rememberSaveable { mutableStateOf(s(oldServing?.size)) }
    var kcal by rememberSaveable { mutableStateOf(s(old?.per100?.kcal?.let(measures::energy))) }
    var protein by rememberSaveable { mutableStateOf(s(old?.per100?.protein)) }
    var carbs by rememberSaveable { mutableStateOf(s(old?.per100?.carbs)) }
    var fat by rememberSaveable { mutableStateOf(s(old?.per100?.fat)) }
    var fiber by rememberSaveable { mutableStateOf(s(old?.per100?.fiber)) }
    var sugar by rememberSaveable { mutableStateOf(s(old?.per100?.sugar)) }
    var satFat by rememberSaveable { mutableStateOf(s(old?.per100?.satFat)) }
    var sodium by rememberSaveable { mutableStateOf(s(old?.per100?.sodiumMg)) }
    var tried by rememberSaveable { mutableStateOf(false) }

    val required = listOf(parseNutrient(kcal)?.let(measures::toKcal)) + listOf(protein, carbs, fat).map(::parseNutrient)
    val servingSize = parseAmount(serving)
    val servingBad = serving.isNotBlank() && servingSize == null
    fun need(v: String) = if (tried && parseNutrient(v) == null) "Needed" else null
    fun optionalBad(v: String) = if (v.isNotBlank() && parseNutrient(v) == null) "Check this" else null
    val optionals = listOf(fiber, sugar, satFat, sodium)

    fun save() {
        tried = true
        if (name.isBlank() || required.any { it == null } || servingBad || optionals.any { optionalBad(it) != null }) return
        val base = when (per) { Per.G100 -> Base.GRAM; Per.ML100 -> Base.ML; Per.SERVING -> if (servingInMl) Base.ML else Base.GRAM }
        val info = buildFood(
            name, brand, old?.code?.takeIf { old.source != Source.USDA } ?: barcode, per == Per.SERVING, base, servingSize,
            Nutrients(
                required[0]!!, required[1]!!, required[2]!!, required[3]!!,
                parseNutrient(fiber), parseNutrient(sugar), parseNutrient(satFat), parseNutrient(sodium),
            ),
            if (old != null && old.base == base) old.portions.filter { it != oldServing } else emptyList(),
        )
        // Correcting a database food makes the user's own copy; editing one of theirs updates it.
        onSave(if (old?.source == Source.CUSTOM) food.copy(info = info.copy(image = old.image), lastAmount = null, lastUnit = null) else Food(info = info.copy(image = old?.image)))
    }

    Column(Modifier.fillMaxSize().imePadding()) {
        BackBar(if (old == null) "New food" else "Edit food", onBack)
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val textKeys = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Next)
            TextField(
                name, { name = it.take(120) }, Modifier.fillMaxWidth(), label = { Text("Name") }, singleLine = true, shape = FieldShape, colors = fieldColors(),
                isError = tried && name.isBlank(), supportingText = if (tried && name.isBlank()) { { Text("Give it a name") } } else null,
                keyboardOptions = textKeys,
            )
            TextField(brand, { brand = it.take(80) }, Modifier.fillMaxWidth(), label = { Text("Brand (optional)") }, singleLine = true, shape = FieldShape, colors = fieldColors(), keyboardOptions = textKeys)
            Text("The values below are for", Modifier.padding(top = 8.dp), style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Per.entries.forEach { p -> Pill(p.label, per == p) { per = p } }
            }
            NumberField(
                if (per == Per.SERVING) "One serving weighs (optional)" else "Serving size (optional)", serving, { serving = it },
                suffix = if (per == Per.ML100 || (per == Per.SERVING && servingInMl)) "ml" else "g", error = if (servingBad) "Check this" else null,
            )
            if (per == Per.SERVING) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Pill("Grams", !servingInMl) { servingInMl = false }
                    Pill("Millilitres", servingInMl) { servingInMl = true }
                }
                if (serving.isBlank()) Text(
                    "Add the weight if you want to log this food in grams too.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text("Nutrition", Modifier.padding(top = 8.dp), style = MaterialTheme.typography.titleMedium)
            Pair2(
                { NumberField(measures.energyName, kcal, { kcal = it }, it, measures.energyUnit, need(kcal)) },
                { NumberField("Protein", protein, { protein = it }, it, "g", need(protein)) },
            )
            Pair2(
                { NumberField("Carbs", carbs, { carbs = it }, it, "g", need(carbs)) },
                { NumberField("Fat", fat, { fat = it }, it, "g", need(fat)) },
            )
            if (required.all { it != null }) {
                val expected = required[1]!! * 4 + required[2]!! * 4 + required[3]!! * 9
                if (abs(expected - required[0]!!) > maxOf(40.0, required[0]!! * 0.25)) Text(
                    "These macros add up to about ${measures.energyText(expected)}. Worth a second look at the label.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text("Optional", Modifier.padding(top = 8.dp), style = MaterialTheme.typography.titleMedium)
            Pair2(
                { NumberField("Fiber", fiber, { fiber = it }, it, "g", optionalBad(fiber)) },
                { NumberField("Sugar", sugar, { sugar = it }, it, "g", optionalBad(sugar)) },
            )
            Pair2(
                { NumberField("Saturated fat", satFat, { satFat = it }, it, "g", optionalBad(satFat)) },
                { NumberField("Sodium", sodium, { sodium = it }, it, "mg", optionalBad(sodium), last = true, onDone = ::save) },
            )
        }
        Button(::save, Modifier.fillMaxWidth().padding(16.dp)) { Text("Save and choose amount") }
    }
}

@Composable
fun Pair2(a: @Composable (Modifier) -> Unit, b: @Composable (Modifier) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { a(Modifier.weight(1f)); b(Modifier.weight(1f)) }
}

/** Log bare numbers, for when there is no food to look up. */
@Composable
fun QuickAddScreen(startMeal: Meal, intoMeal: Boolean, onSave: (Food, Portion, Meal) -> Unit, onBack: () -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    var kcal by rememberSaveable { mutableStateOf("") }
    var protein by rememberSaveable { mutableStateOf("") }
    var carbs by rememberSaveable { mutableStateOf("") }
    var fat by rememberSaveable { mutableStateOf("") }
    var meal by rememberSaveable { mutableStateOf(startMeal) }
    val measures = LocalMeasures.current
    val v = listOf(kcal, protein, carbs, fat)
    val bad = v.any { it.isNotBlank() && parseNutrient(it) == null }
    val p = parseNutrient(protein) ?: 0.0
    val c = parseNutrient(carbs) ?: 0.0
    val f = parseNutrient(fat) ?: 0.0
    val fromMacros = p * 4 + c * 4 + f * 9
    val energy = parseNutrient(kcal)?.let(measures::toKcal) ?: fromMacros
    val ready = !bad && (energy > 0 || p + c + f > 0)
    fun save() {
        if (!ready) return
        val info = FoodInfo(name.trim().ifEmpty { "Quick add" }, source = Source.QUICK, base = Base.SERVING, per100 = Nutrients(energy, p, c, f))
        onSave(Food(info = info), Units.optionsFor(Base.SERVING, emptyList()).first(), meal)
    }
    Column(Modifier.fillMaxSize().imePadding()) {
        BackBar("Quick add", onBack)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            TextField(
                name, { name = it.take(120) }, Modifier.fillMaxWidth(), label = { Text("Name (optional)") }, singleLine = true, shape = FieldShape, colors = fieldColors(),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Next),
            )
            NumberField(if (kcal.isBlank() && fromMacros > 0) "${measures.energyName} (${fmtInt(measures.energy(fromMacros))} from macros)" else measures.energyName, kcal, { kcal = it }, suffix = measures.energyUnit)
            Trio(
                { m -> NumberField("Protein", protein, { protein = it }, m, "g") },
                { m -> NumberField("Carbs", carbs, { carbs = it }, m, "g") },
                { m -> NumberField("Fat", fat, { fat = it }, m, "g", last = true, onDone = ::save) },
            )
            if (!intoMeal) MealChips(meal, { meal = it })
        }
        Button(::save, Modifier.fillMaxWidth().padding(16.dp), enabled = ready) { Text(if (intoMeal) "Add to your meal" else "Add to ${meal.label.lowercase()}") }
    }
}

package com.repmacro.app.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.repmacro.app.App
import com.repmacro.app.data.Base
import com.repmacro.app.data.Entry
import com.repmacro.app.data.Food
import com.repmacro.app.data.Meal
import com.repmacro.app.data.Nutrients
import com.repmacro.app.data.PictureCredit
import com.repmacro.app.data.Pictures
import com.repmacro.app.data.Portion
import com.repmacro.app.data.Source
import com.repmacro.app.data.Units
import com.repmacro.app.data.fmt
import com.repmacro.app.data.fmtInt
import com.repmacro.app.data.parseAmount

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AmountScreen(
    food: Food, startMeal: Meal, entry: Entry?,
    /** Goes into, or is already [inMeal], one of the user's own meals. */
    intoMeal: Boolean, inMeal: Boolean,
    onSave: (Food, Double, Portion, Meal) -> Unit, onDelete: () -> Unit,
    onStar: (Food, (Food) -> Unit) -> Unit, onCorrect: (Food) -> Unit, onForget: (Food) -> Unit, onBack: () -> Unit,
) {
    var current by remember { mutableStateOf(food) }
    val info = current.info
    val measures = LocalMeasures.current
    val pictures = (LocalContext.current.applicationContext as App).pictures
    val units = Units.optionsFor(info.base, info.portions, measures)
    // An entry remembers its own unit; a food remembers the last one used.
    val startUnit = units.find { it.label == (entry?.unit ?: food.lastUnit) } ?: units.first()
    val startAmount = entry?.amount ?: food.lastAmount?.takeIf { food.lastUnit == startUnit.label } ?: Units.defaultAmount(startUnit)

    var unitLabel by rememberSaveable { mutableStateOf(startUnit.label) }
    val unit = units.find { it.label == unitLabel } ?: units.first()
    var text by rememberSaveable { mutableStateOf(fmt(startAmount)) }
    var meal by rememberSaveable { mutableStateOf(startMeal) }
    var menu by remember { mutableStateOf(false) }
    var unitsOpen by remember { mutableStateOf(false) }
    val amount = parseAmount(text)
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    fun save() { amount?.let { onSave(current, it, unit, meal) } }

    Column(Modifier.fillMaxSize().imePadding()) {
        BackBar(if (inMeal) "Change amount" else if (entry == null) "Add food" else "Edit entry", onBack) {
            if (entry == null && !inMeal) {
                IconButton(onClick = { onStar(current) { current = it } }) {
                    if (current.favorite) Icon(Icons.Filled.Star, "Remove star")
                    else Icon(Icons.Filled.Star, "Star this food", tint = MaterialTheme.colorScheme.outline)
                }
                IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, "More") }
                DropdownMenu(menu, { menu = false }) {
                    DropdownMenuItem(
                        { Text(if (info.source == Source.CUSTOM) "Edit this food" else "Correct the nutrition facts") },
                        onClick = { menu = false; onCorrect(current) },
                    )
                    if (current.id != 0L) DropdownMenuItem({ Text("Remove from your foods") }, onClick = { menu = false; onForget(current) })
                }
            }
        }
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(Modifier.padding(horizontal = 4.dp), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                if (!info.image.isNullOrEmpty()) FoodPicture(Pictures.large(info.image), 88.dp)
                Column(Modifier.weight(1f)) {
                    Text(info.name, style = MaterialTheme.typography.headlineSmall)
                    Text(listOf(info.brand, info.source.label).filter { it.isNotBlank() }.joinToString(", "), color = muted)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top) {
                NumberField(
                    "Amount", text, { text = it }, Modifier.weight(0.4f),
                    error = if (text.isNotBlank() && amount == null) "Check this" else null, last = true, onDone = ::save,
                )
                ExposedDropdownMenuBox(unitsOpen, { unitsOpen = it }, Modifier.weight(0.6f)) {
                    TextField(
                        unit.label, {}, Modifier.menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable).fillMaxWidth(),
                        readOnly = true, singleLine = true, shape = FieldShape, colors = fieldColors(), label = { Text("Unit") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(unitsOpen) },
                    )
                    ExposedDropdownMenu(unitsOpen, { unitsOpen = false }) {
                        units.forEach { u ->
                            DropdownMenuItem(
                                text = {
                                    Column {
                                        Text(u.label)
                                        if (u in info.portions && info.base != Base.SERVING) {
                                            Text(measures.quantityText(u.size, info.base), style = MaterialTheme.typography.bodySmall, color = muted)
                                        }
                                    }
                                },
                                onClick = {
                                    if (u.label != unit.label) text = fmt(Units.defaultAmount(u))
                                    unitLabel = u.label
                                    unitsOpen = false
                                },
                            )
                        }
                    }
                }
            }
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val quick = Units.quickAmounts(unit)
                quick.forEach { q -> Pill(fmt(q), amount == q) { text = fmt(q) } }
            }
            val quantity = (amount ?: 0.0) * unit.size
            val n = info.per100 * (quantity / 100)
            NutritionPanel(n, if (info.base == Base.SERVING) "" else "in ${measures.quantityText(quantity, info.base)}")
            if (!intoMeal) MealChips(meal, { meal = it })
            val credit by produceState<PictureCredit?>(null, info.image) { value = pictures.credit(info.image) }
            credit?.let { Text("Photo: ${it.author}, ${it.terms}", Modifier.padding(start = 4.dp, end = 4.dp, bottom = 4.dp), style = MaterialTheme.typography.bodySmall, color = muted) }
        }
        Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            if (entry != null || inMeal) TextButton(onDelete) { Text(if (inMeal) "Remove" else "Delete", color = MaterialTheme.colorScheme.error) }
            Button(::save, Modifier.weight(1f), enabled = amount != null) {
                Text(if (entry != null || inMeal) "Save changes" else if (intoMeal) "Add to your meal" else "Add to ${meal.label.lowercase()}")
            }
        }
    }
}

/** Energy in big, the macros and what else is known. [behind] follows the unit, like "in 150 g". */
@Composable
fun NutritionPanel(n: Nutrients, behind: String) {
    val measures = LocalMeasures.current
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Panel {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(fmtInt(measures.energy(n.kcal)), Modifier.alignByBaseline(), style = MaterialTheme.typography.displayMedium)
                Text("${measures.energyUnit} $behind".trim(), Modifier.alignByBaseline(), style = MaterialTheme.typography.titleMedium, color = muted)
            }
            MacroRow(n)
            val minor = minorLine(n)
            if (minor.isNotEmpty()) Text(minor, style = MaterialTheme.typography.bodySmall, color = muted)
        }
    }
}

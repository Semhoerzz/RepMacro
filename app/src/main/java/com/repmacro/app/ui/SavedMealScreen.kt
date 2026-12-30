package com.repmacro.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.repmacro.app.data.Ingredient
import com.repmacro.app.data.MAX_SERVINGS
import com.repmacro.app.data.Meal
import com.repmacro.app.data.MyMeal
import com.repmacro.app.data.fmt
import com.repmacro.app.data.parseAmount

/** The pictures of what's in it: one, two overlapping, or four in a square. */
@Composable
fun MealPicture(m: MyMeal, size: Dp) {
    val images = m.images
    Box(Modifier.size(size)) {
        when (images.size) {
            0, 1 -> FoodPicture(images.firstOrNull(), size)
            2, 3 -> { FoodPicture(images[1], size * .64f, Modifier.align(Alignment.BottomEnd)); FoodPicture(images[0], size * .64f) }
            else -> images.take(4).zip(listOf(Alignment.TopStart, Alignment.TopEnd, Alignment.BottomStart, Alignment.BottomEnd)).forEach { (image, at) ->
                FoodPicture(image, size * .48f, Modifier.align(at))
            }
        }
    }
}

/** Tapping it shows what's in it; the plus logs one serving right away. */
@Composable
fun MealRow(m: MyMeal, to: Meal, onOpen: () -> Unit, onLog: () -> Unit) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onOpen).padding(start = 4.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        MealPicture(m, 48.dp)
        Column(Modifier.weight(1f)) {
            Text(m.meal.title, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text("${LocalMeasures.current.energyText(m.perServing.kcal)}   ${macroLine(m.perServing)}", style = MaterialTheme.typography.bodySmall, color = muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (m.rawItems.isNotEmpty()) FilledTonalIconButton(onLog) { Icon(Icons.Filled.Add, "Add ${m.meal.title} to ${to.label.lowercase()}") }
    }
}

/** One of the user's own meals. Every change is saved right away. */
@Composable
fun SavedMealScreen(
    m: MyMeal, onName: (String) -> Unit, onAdd: () -> Unit, onItem: (Ingredient) -> Unit, onRemoveItem: (Ingredient) -> Unit,
    onServings: (Int) -> Unit, onDelete: () -> Unit, onBack: () -> Unit,
) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val measures = LocalMeasures.current
    var name by rememberSaveable { mutableStateOf(m.meal.name) }
    var menu by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().imePadding()) {
        BackBar("My meal", onBack) {
            Button(onBack, contentPadding = PaddingValues(horizontal = 18.dp)) { Text("Done") }
            Box {
                IconButton({ menu = true }) { Icon(Icons.Filled.MoreVert, "Meal options") }
                DropdownMenu(menu, { menu = false }) { DropdownMenuItem({ Text("Remove meal") }, { menu = false; onDelete() }) }
            }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            TextField(
                name, { name = it.take(60); onName(name.trim()) }, Modifier.fillMaxWidth(), label = { Text("Name") }, placeholder = { Text("Chicken bowl, chili, ...") },
                singleLine = true, shape = FieldShape, colors = fieldColors(), keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            )
            if (m.rawItems.isEmpty()) Text("Add everything that goes in it. The calories and macros are added up for you.", Modifier.padding(horizontal = 4.dp, vertical = 8.dp), color = muted)
            else Panel {
                m.items.forEachIndexed { i, x ->
                    if (i > 0) HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
                    Row(
                        Modifier.fillMaxWidth().clickable(onClickLabel = "Change amount") { onItem(x) }.padding(start = 16.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        FoodPicture(x.info.image, 40.dp)
                        Column(Modifier.weight(1f)) {
                            Text(x.info.name, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text("${amountText(x.amount, x.unit)}, ${measures.energyText(x.nutrients.kcal)}", style = MaterialTheme.typography.bodySmall, color = muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        IconButton({ onRemoveItem(x) }) { Icon(Icons.Filled.Clear, "Remove ${x.info.name}", tint = muted) }
                    }
                }
            }
            OutlinedButton(onAdd, Modifier.fillMaxWidth().heightIn(min = 50.dp)) { Text("Add food") }
            if (m.rawItems.isNotEmpty()) {
                Panel {
                    Column(Modifier.padding(start = 20.dp, end = 12.dp, top = 12.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, itemVerticalAlignment = Alignment.CenterVertically) {
                            Text("All of this makes", style = MaterialTheme.typography.titleMedium)
                            Stepper(count(m.meal.servings, "serving"), m.meal.servings, 1..MAX_SERVINGS, "One serving less", "One more serving", onServings)
                        }
                        Text("For something you cook for several days or people. You then log only what you eat.", style = MaterialTheme.typography.bodySmall, color = muted)
                    }
                }
                NutritionPanel(m.perServing, if (m.meal.servings == 1) "" else "per serving")
            }
        }
    }
}

/** Logs one of the user's own meals. Amounts changed here count for this one time. */
@Composable
fun LogMealScreen(m: MyMeal, startMeal: Meal, onLog: (MyMeal, Double, Meal) -> Unit, onEdit: () -> Unit, onDelete: () -> Unit, onBack: () -> Unit) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val items = m.items
    var servings by rememberSaveable { mutableStateOf("1") }
    var meal by rememberSaveable { mutableStateOf(startMeal) }
    var amounts by rememberSaveable(m.rawItems) { mutableStateOf(items.map { fmt(it.amount) }) }
    var menu by remember { mutableStateOf(false) }
    fun leftOut(t: String) = t.isBlank() || t.trim().replace(',', '.').toDoubleOrNull() == 0.0
    val bad = amounts.any { !leftOut(it) && parseAmount(it) == null }
    // What wasn't touched keeps its exact amount, not the rounded one in the field.
    val now = m.copy(rawItems = items.zip(amounts).mapNotNull { (x, t) -> if (t == fmt(x.amount)) x else if (leftOut(t)) null else parseAmount(t)?.let(x::of) })
    val n = parseAmount(servings)
    val ready = n != null && !bad && now.rawItems.isNotEmpty()
    fun log() { if (ready) onLog(now, n!!, meal) }
    Column(Modifier.fillMaxSize().imePadding()) {
        BackBar("Add meal", onBack) {
            IconButton({ menu = true }) { Icon(Icons.Filled.MoreVert, "Meal options") }
            DropdownMenu(menu, { menu = false }) {
                DropdownMenuItem({ Text("Edit meal") }, { menu = false; onEdit() })
                DropdownMenuItem({ Text("Remove meal") }, { menu = false; onDelete() })
            }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(Modifier.padding(horizontal = 4.dp), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                MealPicture(m, 72.dp)
                Column(Modifier.weight(1f)) {
                    Text(m.meal.title, style = MaterialTheme.typography.headlineSmall)
                    if (m.meal.servings > 1) Text("Makes ${m.meal.servings} servings", color = muted)
                }
            }
            NumberField("Servings", servings, { servings = it }, error = if (servings.isNotBlank() && n == null) "Check this" else null, last = true, onDone = ::log)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { listOf(.5, 1.0, 1.5, 2.0, 3.0).forEach { q -> Pill(fmt(q), n == q) { servings = fmt(q) } } }
            NutritionPanel(now.perServing * (n ?: 0.0), "")
            MealChips(meal, { meal = it })
            if (items.isNotEmpty()) Column {
                SectionTitle(if (m.meal.servings == 1) "What's in it" else "What's in all ${m.meal.servings} servings")
                Panel {
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                        items.forEachIndexed { i, x ->
                            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Column(Modifier.weight(1f)) {
                                    Text(x.info.name, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    Text(if (leftOut(amounts[i])) "Left out" else x.unit, style = MaterialTheme.typography.bodySmall, color = muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                NumberField("Amount", amounts[i], { t -> amounts = amounts.toMutableList().also { it[i] = t } }, Modifier.width(120.dp).semantics { contentDescription = "Amount of ${x.info.name}" },
                                    error = if (!leftOut(amounts[i]) && parseAmount(amounts[i]) == null) "Check this" else null, last = i == items.lastIndex)
                            }
                        }
                    }
                }
                Text("Changes here only count this time. Empty an amount to leave something out.", Modifier.padding(start = 4.dp, end = 4.dp, top = 8.dp), style = MaterialTheme.typography.bodySmall, color = muted)
            }
        }
        Button(::log, Modifier.fillMaxWidth().padding(16.dp), enabled = ready) { Text("Add to ${meal.label.lowercase()}") }
    }
}

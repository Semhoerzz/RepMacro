package com.repmacro.app.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import com.repmacro.app.data.earned
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.repmacro.app.data.Entry
import com.repmacro.app.data.Meal
import com.repmacro.app.data.Nutrients
import com.repmacro.app.data.Prefs
import com.repmacro.app.data.Source
import com.repmacro.app.data.fmt
import com.repmacro.app.data.fmtInt
import com.repmacro.app.data.total
import com.repmacro.app.health.Activity
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

fun dayName(d: LocalDate, today: LocalDate = LocalDate.now()): String = when (d) {
    today -> "Today"
    today.minusDays(1) -> "Yesterday"
    today.plusDays(1) -> "Tomorrow"
    else -> d.format(DateTimeFormatter.ofPattern(if (d.year == today.year) "EEE d MMM" else "d MMM yyyy"))
}

/** "150 g" but "2 × 1 cup" when the unit already carries a number. */
fun amountText(amount: Double, unit: String) =
    if (unit.first().isDigit()) (if (amount == 1.0) unit else "${fmt(amount)} × $unit") else "${fmt(amount)} $unit"

@Composable
fun DiaryScreen(
    date: LocalDate, entries: List<Entry>?, prefs: Prefs, activity: Activity?, cardio: Double,
    onDate: (LocalDate) -> Unit, onAdd: (Meal) -> Unit, onEntry: (Entry) -> Unit, onCopy: (Meal) -> Unit, onSaveMeal: (Meal) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxSize()) {
        DateBar(date, onDate)
        if (entries == null) return@Column
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item { Summary(entries.map { it.nutrients }.total(), prefs, activity, cardio) }
            items(listOf(Meal.BREAKFAST, Meal.LUNCH, Meal.DINNER, Meal.SNACK), key = { it.name }) { meal ->
                MealPanel(meal, entries.filter { it.meal == meal }, onAdd, onEntry, onCopy, onSaveMeal)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DateBar(date: LocalDate, onDate: (LocalDate) -> Unit) {
    var picking by remember { mutableStateOf(false) }
    val today = LocalDate.now()
    // Seven days ending today, or the week around an older or later day.
    val last = if (date <= today && date > today.minusDays(7)) today else date.plusDays(3)
    Column(Modifier.padding(horizontal = 16.dp)) {
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                dayName(date), Modifier.weight(1f).clip(CircleShape).clickable(onClickLabel = "Pick a date") { picking = true }.padding(start = 4.dp, top = 6.dp, bottom = 6.dp),
                style = MaterialTheme.typography.headlineSmall,
            )
            IconButton(onClick = { onDate(date.minusDays(1)) }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Previous day") }
            IconButton(onClick = { onDate(date.plusDays(1)) }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Next day") }
        }
        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            (6 downTo 0).map { last.minusDays(it.toLong()) }.forEach { d ->
                val on = d == date
                val back by animateColorAsState(if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerLowest, label = "day")
                Column(
                    Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(back)
                        .selectable(on) { onDate(d) }.padding(vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(d.format(DateTimeFormatter.ofPattern("EEEEE")), style = MaterialTheme.typography.labelSmall, color = if (on) MaterialTheme.colorScheme.onPrimary.copy(alpha = .75f) else MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("${d.dayOfMonth}", style = MaterialTheme.typography.titleSmall, color = if (on) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface)
                }
            }
        }
    }
    if (picking) {
        val state = rememberDatePickerState(date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
        DatePickerDialog(
            onDismissRequest = { picking = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { onDate(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) }
                    picking = false
                }) { Text("Go to day") }
            },
            dismissButton = { TextButton(onClick = { picking = false }) { Text("Cancel") } },
        ) { DatePicker(state) }
    }
}

@Composable
private fun Summary(n: Nutrients, prefs: Prefs, activity: Activity?, cardio: Double) {
    val g = prefs.goals
    val units = LocalMeasures.current
    val burned = prefs.earned(activity?.activeKcal, cardio)
    val budget = g.kcal + burned
    val left = budget - n.kcal
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Panel {
        Column(Modifier.padding(20.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RollingText(fmtInt(units.energy(kotlin.math.abs(left))), Modifier.alignByBaseline(), MaterialTheme.typography.displayMedium)
                Text(units.energyUnit + if (left >= 0) " left" else " over", Modifier.alignByBaseline(), style = MaterialTheme.typography.titleMedium, color = muted)
            }
            Spacer(Modifier.height(16.dp))
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                NutrientMeter(units.energyName, n.kcal, budget, "energy", Hue.calories)
                NutrientMeter("Protein", n.protein, g.protein, "g", Hue.protein)
                NutrientMeter("Fat", n.fat, g.fat, "g", Hue.fat)
                NutrientMeter("Carbs", n.carbs, g.carbs, "g", Hue.carbs)
            }
            if (burned >= .5) {
                Spacer(Modifier.height(12.dp))
                Text("Your budget includes ${units.energyText(burned)} ${if (prefs.addCardio && burned == cardio) "from cardio" else "burned"}.", style = MaterialTheme.typography.bodySmall, color = muted)
            }
            val minor = minorLine(n)
            if (minor.isNotEmpty()) {
                Spacer(Modifier.height(16.dp))
                Text(minor, style = MaterialTheme.typography.bodySmall, color = muted)
            }
            val moved = listOfNotNull(
                activity?.steps?.let { "${fmtInt(it.toDouble())} of ${fmtInt(prefs.stepGoal.toDouble())} steps" },
                activity?.activeKcal?.let { "${units.energyText(it)} active" },
            )
            if (moved.isNotEmpty()) {
                Spacer(Modifier.height(16.dp))
                HorizontalDivider()
                Spacer(Modifier.height(12.dp))
                Text(moved.joinToString("   "), style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Composable
private fun MealPanel(meal: Meal, entries: List<Entry>, onAdd: (Meal) -> Unit, onEntry: (Entry) -> Unit, onCopy: (Meal) -> Unit, onSaveMeal: (Meal) -> Unit) {
    var menu by remember { mutableStateOf(false) }
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val sum = entries.map { it.nutrients }.total()
    Panel(Modifier.animateContentSize()) {
        Row(Modifier.padding(start = 20.dp, end = 4.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
                Text(meal.label, style = MaterialTheme.typography.titleMedium)
                if (entries.isNotEmpty()) {
                    Text("${LocalMeasures.current.energyText(sum.kcal)}   ${macroLine(sum)}", style = MaterialTheme.typography.bodySmall, color = muted)
                }
            }
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, "${meal.label} options", tint = muted) }
                DropdownMenu(menu, { menu = false }) {
                    DropdownMenuItem({ Text("Copy from the day before") }, onClick = { menu = false; onCopy(meal) })
                    if (entries.isNotEmpty()) DropdownMenuItem({ Text("Save to My meals") }, onClick = { menu = false; onSaveMeal(meal) })
                }
            }
            IconButton(onClick = { onAdd(meal) }) { Icon(Icons.Filled.Add, "Add to ${meal.label.lowercase()}") }
        }
        entries.forEach { e ->
            HorizontalDivider(Modifier.padding(horizontal = 20.dp), color = MaterialTheme.colorScheme.outlineVariant)
            Row(
                Modifier.fillMaxWidth().clickable(onClickLabel = "Edit") { onEntry(e) }.padding(horizontal = 20.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FoodPicture(e.info.image, 40.dp)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(e.info.name, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    val sub = listOf(e.info.brand, if (e.info.source == Source.QUICK) "" else amountText(e.amount, e.unit))
                        .filter { it.isNotBlank() }.joinToString(", ")
                    if (sub.isNotEmpty()) Text(sub, style = MaterialTheme.typography.bodySmall, color = muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Spacer(Modifier.width(16.dp))
                Text(fmtInt(LocalMeasures.current.energy(e.nutrients.kcal)), style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
}

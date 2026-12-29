package com.macrolog.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.macrolog.app.data.Entry
import com.macrolog.app.data.Goals
import com.macrolog.app.data.Measures
import com.macrolog.app.data.Nutrients
import com.macrolog.app.data.fmtInt
import com.macrolog.app.data.total
import java.time.LocalDate
import java.time.format.DateTimeFormatter

enum class Range(val label: String, val days: Int, val weekly: Boolean = false) {
    WEEK("1W", 7), MONTH("1M", 30), QUARTER("3M", 91, true), YEAR("1Y", 364, true)
}

/** A stretch of days shown as one bar. The average covers logged days only. */
data class Bucket(val from: LocalDate, val to: LocalDate, val average: Nutrients?)

fun buckets(byDay: Map<LocalDate, Nutrients>, range: Range, today: LocalDate): List<Bucket> {
    val size = if (range.weekly) 7 else 1
    return (range.days / size - 1 downTo 0).map { i ->
        val to = today.minusDays(i.toLong() * size)
        val from = to.minusDays(size - 1L)
        val days = (0 until size).mapNotNull { byDay[from.plusDays(it.toLong())] }
        Bucket(from, to, if (days.isEmpty()) null else days.total() * (1.0 / days.size))
    }
}

enum class Nutrient(val label: String, val of: (Nutrients) -> Double, val goal: (Goals) -> Double) {
    CALORIES("Calories", { it.kcal }, { it.kcal }), PROTEIN("Protein", { it.protein }, { it.protein }),
    FAT("Fat", { it.fat }, { it.fat }), CARBS("Carbs", { it.carbs }, { it.carbs });

    val color get() = when (this) { CALORIES -> Hue.calories; PROTEIN -> Hue.protein; FAT -> Hue.fat; CARBS -> Hue.carbs }
    fun name(m: Measures) = if (this == CALORIES) m.energyName else label
    fun unit(m: Measures) = if (this == CALORIES) m.energyUnit else "g"
    /** The stored value in the unit it is shown in. */
    fun shown(v: Double, m: Measures) = if (this == CALORIES) m.energy(v) else v
}

private val dMMM = DateTimeFormatter.ofPattern("d MMM")

@Composable
fun CaloriesScreen(
    nutrient: Nutrient, onNutrient: (Nutrient) -> Unit, range: Range, onRange: (Range) -> Unit, entries: List<Entry>?, goals: Goals, onOpenDay: (LocalDate) -> Unit, onBack: () -> Unit,
    today: LocalDate = LocalDate.now(),
) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val measures = LocalMeasures.current
    val unit = nutrient.unit(measures)
    val goal = nutrient.shown(nutrient.goal(goals), measures)
    fun value(n: Nutrients) = nutrient.shown(nutrient.of(n), measures)
    val from = today.minusDays(range.days - 1L)
    val byDay = remember(entries, range) { entries.orEmpty().filter { it.date in from..today }.groupBy { it.date }.mapValues { (_, l) -> l.map { it.nutrients }.total() } }
    val all = buckets(byDay, range, today)
    var selected by remember(range) { mutableStateOf<Int?>(null) }
    val pick = selected?.let { all.getOrNull(it) }
    val shown = if (pick != null) pick.average else if (byDay.isEmpty()) null else byDay.values.total() * (1.0 / byDay.size)

    Column(Modifier.fillMaxSize()) {
        BackBar("Nutrition", onBack)
        if (entries == null) return@Column
        LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp)) {
            item {
                Pills(Nutrient.entries, nutrient, { it.name(measures) }, onNutrient, Modifier.padding(bottom = 8.dp))
                Panel {
                    Column(Modifier.padding(18.dp)) {
                        Row {
                            @Composable fun stat(label: String, value: String) = Column(Modifier.weight(1f)) {
                                Text(label, style = MaterialTheme.typography.bodyMedium, color = muted)
                                Row {
                                    Text(value, Modifier.alignByBaseline(), style = MaterialTheme.typography.displaySmall, maxLines = 1)
                                    Text(" $unit", Modifier.alignByBaseline(), color = muted)
                                }
                            }
                            stat(if (pick != null && !range.weekly) "Eaten" else "Daily average", fmtInt(shown?.let(::value) ?: 0.0))
                            stat("Difference", if (shown == null) "0" else signed(value(shown) - goal))
                        }
                        val a = pick?.from ?: from
                        val b = pick?.to ?: today
                        Text(if (a == b) a.format(dMMM) else "${a.format(dMMM)} – ${b.format(dMMM)}", style = MaterialTheme.typography.titleSmall, color = muted)
                        Spacer(Modifier.height(16.dp))
                        BarChart(
                            all.map { Bar(it.to.format(if (range == Range.WEEK) DateTimeFormatter.ofPattern("EEE") else dMMM), it.average?.let(::value)) },
                            nutrient.color, goal, selected, "${nutrient.name(measures)} for the last ${range.days} days. The same numbers are listed below.",
                            { selected = if (selected == it) null else it }, Modifier.height(230.dp),
                        )
                        Text(
                            "Dashed line: ${fmtInt(goal)} $unit goal." + if (range.weekly) " Each bar is a week's daily average." else "",
                            Modifier.padding(top = 10.dp, bottom = 14.dp), style = MaterialTheme.typography.bodySmall, color = muted,
                        )
                        Segments(Range.entries, range, { it.label }, onRange, Modifier.fillMaxWidth())
                    }
                }
            }
            item { SectionTitle("Macros by day") }
            if (byDay.isEmpty()) item { Text("Nothing logged in this period.", Modifier.padding(4.dp), color = muted) }
            items(byDay.keys.sortedDescending(), key = { it.toString() }) { d ->
                val n = byDay.getValue(d)
                Column(Modifier.fillMaxWidth().clickable { onOpenDay(d) }.padding(horizontal = 4.dp, vertical = 10.dp)) {
                    Row {
                        Text(dayName(d, today), Modifier.weight(1f).alignByBaseline(), style = MaterialTheme.typography.titleSmall)
                        val s = macroShares(n)
                        Text(
                            measures.energyText(n.kcal) + (s?.let { "   ${it.first}% P  ${it.second}% F  ${it.third}% C" } ?: ""),
                            Modifier.alignByBaseline(), style = MaterialTheme.typography.bodyMedium, color = muted,
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    MacroSplitBar(n)
                }
            }
        }
    }
}

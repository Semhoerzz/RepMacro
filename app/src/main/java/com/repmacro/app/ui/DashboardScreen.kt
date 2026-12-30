package com.repmacro.app.ui

import com.repmacro.app.data.earned
import com.repmacro.app.data.cardioKcal
import com.repmacro.app.data.cardioSeconds
import com.repmacro.app.data.minutesText
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.repmacro.app.R
import com.repmacro.app.data.Entry
import com.repmacro.app.data.Meal
import com.repmacro.app.data.Module
import com.repmacro.app.data.Muscle
import com.repmacro.app.data.Nutrients
import com.repmacro.app.data.Prefs
import com.repmacro.app.data.Style
import com.repmacro.app.data.Volume
import com.repmacro.app.data.Widget
import com.repmacro.app.data.Workout
import com.repmacro.app.data.fmt
import com.repmacro.app.data.fmtG
import com.repmacro.app.data.fmtInt
import com.repmacro.app.data.kgTo
import com.repmacro.app.data.lastDays
import com.repmacro.app.data.muscleSets
import com.repmacro.app.data.rowsOf
import com.repmacro.app.data.streak
import com.repmacro.app.data.total
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import kotlin.math.abs
import kotlin.math.roundToInt

private val dayLetter = DateTimeFormatter.ofPattern("EEEEE")
private val dayShort = DateTimeFormatter.ofPattern("EEE")
private val dayMonth = DateTimeFormatter.ofPattern("d MMM")

/** Everything the cards draw from. */
class DashData(
    entries: List<Entry>, val workouts: List<Workout>, val prefs: Prefs, val steps: Map<LocalDate, Long>?, burned: Double, val today: LocalDate,
) {
    val byDay: Map<LocalDate, Nutrients> = entries.groupBy { it.date }.mapValues { (_, l) -> l.map { it.nutrients }.total() }
    val now = byDay[today] ?: Nutrients()
    /** Today's calorie budget, with cardio and burned calories when those count. */
    val budget = prefs.goals.kcal + prefs.earned(burned, workouts.cardioKcal(today))
    val trained: Set<LocalDate> = workouts.filter { it.trained }.map { it.session.date }.toSet()
    fun last(n: Int) = (n - 1 downTo 0).map { today.minusDays(it.toLong()) }
}

class DashActions(
    val onOpen: (Module) -> Unit, val onLogFood: (Meal) -> Unit, val onWorkout: () -> Unit,
)

@Composable
fun DashboardScreen(
    entries: List<Entry>, workouts: List<Workout>, prefs: Prefs, steps: Map<LocalDate, Long>?, burned: Double,
    actions: DashActions, onAssistant: () -> Unit, onReminders: () -> Unit, onCustomize: () -> Unit, news: @Composable () -> Unit = {},
    modifier: Modifier = Modifier, today: LocalDate = LocalDate.now(),
) {
    val data = remember(entries, workouts, prefs, steps, burned, today) { DashData(entries, workouts, prefs, steps, burned, today) }
    // Two columns stop working once the screen is small for the size of the text.
    val oneColumn = LocalConfiguration.current.screenWidthDp / LocalDensity.current.fontScale < 300
    val rows = remember(prefs.modules, oneColumn) { rowsOf(if (oneColumn) prefs.modules.map { it.copy(wide = true) } else prefs.modules) }
    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
        ScreenTitle("Dashboard", today.format(DateTimeFormatter.ofPattern("EEEE d MMMM"))) {
            IconButton(onAssistant) { Icon(painterResource(R.drawable.ic_assistant), "Assistant") }
            IconButton(onCustomize) { Icon(painterResource(R.drawable.ic_tune), "Customize dashboard") }
            IconButton(onReminders) { Icon(painterResource(R.drawable.ic_bell), "Reminders") }
        }
        Spacer(Modifier.height(8.dp))
        news()
        if (rows.isEmpty()) Panel {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Your dashboard is empty. Add the graphs and shortcuts you want to see here.")
                Button(onCustomize) { Text("Add cards") }
            }
        }
        rows.forEachIndexed { i, row ->
            val heading = row[0].widget == Widget.HEADING
            if (i > 0 && !heading && rows[i - 1][0].widget != Widget.HEADING) Spacer(Modifier.height(12.dp))
            Row(Modifier.appear(i), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                row.forEach { Box(Modifier.weight(1f)) { ModuleCard(it, data, actions) } }
                if (!row[0].wide && row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
        if (rows.isNotEmpty()) TextButton(onCustomize, Modifier.align(Alignment.CenterHorizontally).padding(top = 12.dp)) {
            Text("Customize dashboard", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(16.dp))
    }
}

fun signed(v: Double) = when {
    v >= 0.5 -> "+${fmtInt(v)}"
    v <= -0.5 -> "−${fmtInt(-v)}"
    else -> "0"
}

/** One day-by-day series with the words that go around it. */
private class Trend(
    val values: List<Double?>, val color: Color, val goal: Double?, val value: String, val unit: String,
    /** What the Number style says below its big number. */
    val extra: String, val stats: List<Pair<String, String>>,
)

@Composable
private fun nutrientTrend(x: Nutrient, days: Int, d: DashData): Trend {
    val m = LocalMeasures.current
    val v = d.last(days).map { day -> d.byDay[day]?.let { x.shown(x.of(it), m) } }
    val goal = x.shown(x.goal(d.prefs.goals), m)
    val avg = v.filterNotNull().ifEmpty { null }?.average()
    return Trend(
        v, x.color, goal, fmtInt(avg ?: 0.0), "${x.unit(m)} a day", avg?.let { "${signed(it - goal)} vs goal" } ?: "Nothing logged",
        listOf("Average" to (avg?.let(::fmtInt) ?: "None yet"), "Goal" to "${fmtInt(goal)} ${x.unit(m)}", "Difference" to (avg?.let { signed(it - goal) } ?: "None yet")),
    )
}

@Composable
private fun volumeTrend(days: Int, d: DashData): Trend {
    val pounds = d.prefs.pounds
    val unit = if (pounds) "lb" else "kg"
    val v = d.last(days).map { day -> d.workouts.filter { it.session.date == day }.sumOf { it.volumeKg }.takeIf { it > 0 }?.let { kgTo(it, pounds) } }
    val trained = d.last(days).count { it in d.trained }
    return Trend(
        v, Hue.training, null, fmtInt(v.sumOf { it ?: 0.0 }), "$unit lifted", count(trained, "day") + " trained",
        listOf("Total $unit" to fmtInt(v.sumOf { it ?: 0.0 }), "Best day" to fmtInt(v.maxOf { it ?: 0.0 }), "Days trained" to "$trained"),
    )
}

@Composable
private fun stepsTrend(days: Int, d: DashData): Trend {
    val v = d.last(days).map { d.steps?.get(it)?.toDouble() }
    val goal = d.prefs.stepGoal.toDouble()
    val avg = v.filterNotNull().ifEmpty { null }?.average() ?: 0.0
    return Trend(
        v, Hue.training, goal, fmtInt(v.last() ?: 0.0), "of ${fmtInt(goal)} today", "${fmtInt(avg)} a day",
        listOf("Today" to fmtInt(v.last() ?: 0.0), "Goal" to fmtInt(goal), "Average" to fmtInt(avg)),
    )
}

/** Card pictures share one height, so neighbours line up. */
@Composable
private fun artHeight(wide: Boolean) = (if (wide) 120.dp else 68.dp) * LocalDensity.current.fontScale.coerceIn(1f, 1.6f)

@Composable
private fun CardFrame(title: String, sub: String, onClick: (() -> Unit)?, footer: (@Composable () -> Unit)?, art: @Composable () -> Unit) {
    Panel(onClick = onClick) {
        Column(Modifier.padding(14.dp).then(if (onClick != null) Modifier else Modifier.semantics(mergeDescendants = true) {})) {
            Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(12.dp))
            art()
            if (footer != null) {
                HorizontalDivider(Modifier.padding(top = 12.dp, bottom = 8.dp), color = MaterialTheme.colorScheme.outlineVariant)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) { footer() }
                    if (onClick != null) Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null)
                }
            }
        }
    }
}

@Composable
private fun ValueLine(value: String, unit: String) = Row {
    Text(value, Modifier.alignByBaseline(), style = MaterialTheme.typography.titleMedium, maxLines = 1)
    Text(" $unit", Modifier.alignByBaseline(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

@Composable
private fun BigNumber(value: String, unit: String, modifier: Modifier) = Column(modifier, verticalArrangement = Arrangement.Center) {
    Text(value, style = MaterialTheme.typography.displaySmall, maxLines = 1)
    Text(unit, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

@Composable
private fun Stats(stats: List<Pair<String, String>>) = Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    stats.forEach { (label, value) ->
        Column(Modifier.weight(1f)) {
            FitText(value, style = MaterialTheme.typography.titleMedium)
            FitText(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun TrendCard(m: Module, title: String, d: DashData, t: Trend, onClick: (() -> Unit)?) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val art = Modifier.fillMaxWidth().height(artHeight(m.wide && m.style != Style.NUMBER))
    CardFrame(
        title, "Last ${m.days} days", onClick,
        footer = {
            if (m.style == Style.NUMBER) Text(t.extra, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            else if (m.wide) Stats(t.stats) else ValueLine(t.value, t.unit)
        },
    ) {
        when (m.style) {
            Style.NUMBER -> BigNumber(t.value, t.unit, art)
            Style.LINE -> MiniLine(if (m.widget == Widget.VOLUME) t.values.map { it ?: 0.0 } else t.values, t.color, art, t.goal)
            else -> MiniBars(t.values, t.color, art, t.goal)
        }
        if (m.wide && m.style != Style.NUMBER) Row(Modifier.padding(top = 6.dp)) {
            Text(d.today.minusDays(m.days - 1L).format(dayMonth), Modifier.weight(1f), style = MaterialTheme.typography.labelMedium, color = muted)
            Text("Today", style = MaterialTheme.typography.labelMedium, color = muted)
        }
    }
}

@Composable
fun ModuleCard(m: Module, d: DashData, actions: DashActions) {
    val open = { actions.onOpen(m) }
    val art = Modifier.fillMaxWidth().height(artHeight(m.wide && m.style != Style.NUMBER))
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val measures = LocalMeasures.current
    when (m.widget) {
        Widget.HEADING -> SectionTitle(m.title.ifBlank { "Heading" })
        Widget.ACTIONS -> Shortcuts(d, actions)
        Widget.WEEK -> WeeklyNutrition(d, open)
        Widget.TODAY -> TodayCard(m, d, open)
        Widget.CALORIES -> TrendCard(m, if (measures.kilojoules) "Energy" else "Calories", d, nutrientTrend(Nutrient.CALORIES, m.days, d), open)
        Widget.PROTEIN -> TrendCard(m, "Protein", d, nutrientTrend(Nutrient.PROTEIN, m.days, d), open)
        Widget.FAT -> TrendCard(m, "Fat", d, nutrientTrend(Nutrient.FAT, m.days, d), open)
        Widget.CARBS -> TrendCard(m, "Carbs", d, nutrientTrend(Nutrient.CARBS, m.days, d), open)
        Widget.VOLUME -> TrendCard(m, "Training volume", d, volumeTrend(m.days, d), open)
        Widget.STEPS ->
            if (d.steps == null) CardFrame("Steps", "From Health Connect", open, { Text("Connect", style = MaterialTheme.typography.titleMedium) }) {
                Text("See steps from Samsung Health or your watch.", art, style = MaterialTheme.typography.bodySmall, color = muted)
            } else TrendCard(m, "Steps", d, stepsTrend(m.days, d), null)
        Widget.MACROS -> MacrosCard(m, d, open)
        Widget.MUSCLES -> {
            val sets = remember(d) { muscleSets(d.workouts.lastDays(7, d.today)) }
            val color = { x: Muscle -> Hue.zone(Volume.zone(sets[x] ?: 0.0)) }
            val good = sets.values.count { it >= Volume.GROWTH }
            CardFrame(
                "Muscles", "Last 7 days", open,
                { if (m.style == Style.NUMBER) ValueLine("${sets.values.count { it > 0 }}", "trained at all") else ValueLine("$good", "of ${Muscle.entries.size} on track") },
            ) {
                when (m.style) {
                    Style.NUMBER -> BigNumber("$good", "of ${Muscle.entries.size} on track", art)
                    Style.LIST -> {
                        val top = sets.entries.filter { it.value > 0 }.sortedByDescending { it.value }
                        Lines(top.map { Triple(Hue.zone(Volume.zone(it.value)), it.key.label, fmt(it.value)) }, m.wide, "No sets yet", art)
                    }
                    else -> Row(art, horizontalArrangement = Arrangement.spacedBy(if (m.wide) 36.dp else 20.dp, Alignment.CenterHorizontally)) {
                        BodyMap(Side.FRONT, color, Modifier.fillMaxHeight()); BodyMap(Side.BACK, color, Modifier.fillMaxHeight())
                    }
                }
            }
        }
        Widget.LAST_WORKOUT -> {
            val w = d.workouts.firstOrNull { it.session.endedAt != null }
            if (w == null) CardFrame("Last workout", "Nothing yet", open, { Text("Start one", style = MaterialTheme.typography.titleMedium) }) {
                Text("Your latest workout shows up here.", art, style = MaterialTheme.typography.bodySmall, color = muted)
            } else CardFrame(
                "Last workout", "${dayName(w.session.date, d.today)}, ${w.session.name}", open,
                { if (m.wide) Text(workoutLine(w, d.prefs.pounds), style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis) else if (w.setCount == 0 && w.cardioSeconds > 0) ValueLine(minutesText(w.cardioSeconds), "min of cardio") else ValueLine("${w.setCount}", if (w.setCount == 1) "set" else "sets") },
            ) {
                if (m.style == Style.NUMBER) BigNumber(w.minutes?.let(::durationText) ?: "0 min", count(w.exercises.size, "exercise"), art)
                else Lines(w.exercises.map { Triple(null, it.exercise.name, if (it.exercise.cardio == null) "${it.done.size}" else it.done.sumOf { s -> s.seconds ?: 0 }.let { s -> if (s > 0) "${minutesText(s)} min" else "" }) }, m.wide, "No exercises", art)
            }
        }
        Widget.FOOD_HABIT -> Habit(m, "Food logging", "days logged", d.byDay.keys, Hue.calories, d, open)
        Widget.WORKOUT_HABIT -> Habit(m, "Workouts", "days trained", d.trained, Hue.training, d, open)
    }
}

/** A few "name ... number" lines, as many as fit. */
@Composable
private fun Lines(items: List<Triple<Color?, String, String>>, wide: Boolean, empty: String, modifier: Modifier) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (items.isEmpty()) Text(empty, style = MaterialTheme.typography.bodySmall, color = muted)
        items.take(if (wide) 5 else 3).forEach { (dot, name, value) ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (dot != null) Dot(dot)
                Text(name, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(value, style = MaterialTheme.typography.labelLarge, maxLines = 1)
            }
        }
    }
}

@Composable
private fun Habit(m: Module, title: String, what: String, days: Set<LocalDate>, color: Color, d: DashData, onClick: () -> Unit) {
    val on = d.last(30).map { it in days }
    val run = streak(days, d.today)
    CardFrame(title, "Last 30 days", onClick, { ValueLine("${on.count { it }}/30", if (m.wide) what else "days") }) {
        val art = Modifier.fillMaxWidth().height(artHeight(false))
        if (m.style == Style.NUMBER) BigNumber("$run", if (run == 1) "day in a row" else "days in a row", art)
        else Box(art, contentAlignment = Alignment.Center) { HabitGrid(on, color, perRow = if (m.wide) 15 else 10) }
    }
}

@Composable
private fun Shortcuts(d: DashData, actions: DashActions) {
    val meal = remember { Meal.forHour(LocalTime.now().hour) }
    val running = d.workouts.any { it.session.endedAt == null }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Button({ actions.onLogFood(meal) }, Modifier.weight(1f).height(52.dp)) { FitText("Log ${meal.label.lowercase()}") }
        FilledTonalButton(actions.onWorkout, Modifier.weight(1f).height(52.dp)) { FitText(if (running) "Go to workout" else "Start workout") }
    }
}

@Composable
private fun TodayCard(m: Module, d: DashData, onClick: () -> Unit) {
    val g = d.prefs.goals
    val n = d.now
    val u = LocalMeasures.current
    val left = d.budget - n.kcal
    val word = if (left >= 0) "left" else "over"
    val amount = fmtInt(u.energy(abs(left)))
    val share = if (d.budget > 0) (n.kcal / d.budget).toFloat() else 0f
    val ring = listOf(share.coerceIn(0f, 1f) to Hue.calories)
    val macros = listOf(Triple("Protein", n.protein to g.protein, Hue.protein), Triple("Fat", n.fat to g.fat, Hue.fat), Triple("Carbs", n.carbs to g.carbs, Hue.carbs))
    val height = artHeight(m.wide && m.style != Style.NUMBER)
    if (m.wide && m.style != Style.NUMBER) CardFrame("Today", "${fmtInt(u.energy(n.kcal))} of ${u.energyText(d.budget)}", onClick, null) {
        if (m.style == Style.RING) BoxWithConstraints {
            val circle = @Composable { Ring(ring, Modifier.height(height)) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(amount, style = MaterialTheme.typography.titleLarge, maxLines = 1)
                    Text("${u.energyUnit} $word", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                }
            } }
            val meters = @Composable { macros.forEach { (label, v, c) -> NutrientMeter(label, v.first, v.second, "g", c) } }
            // Side by side only while the names and numbers still fit next to the ring.
            if (maxWidth / LocalDensity.current.fontScale >= 270.dp) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                circle()
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) { meters() }
            } else Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally) { circle(); meters() }
        } else Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            NutrientMeter(u.energyName, n.kcal, d.budget, "energy", Hue.calories)
            macros.forEach { (label, v, c) -> NutrientMeter(label, v.first, v.second, "g", c) }
        }
        return@CardFrame
    } else CardFrame(
        "Today", if (m.style == Style.METERS) "So far" else "Left to eat", onClick,
        { if (m.style == Style.NUMBER) Text("of ${u.energyText(d.budget)}", style = MaterialTheme.typography.bodyMedium, maxLines = 1) else ValueLine(amount, "${u.energyUnit} $word") },
    ) {
        val art = Modifier.fillMaxWidth().height(height)
        when (m.style) {
            Style.NUMBER -> BigNumber(amount, "${u.energyUnit} $word", art)
            Style.RING -> RingAndWords(art, { Ring(ring, it) { Text("${(share * 100).roundToInt()}%", style = MaterialTheme.typography.labelMedium, maxLines = 1) } }) {
                Column(Modifier.weight(1f)) {
                    macros.forEach { (label, v, c) -> SmallLine(c, label.take(1), "${fmtG(abs(v.second - v.first)).let { if (v.first > v.second) "−$it" else it }} g") }
                }
            }
            else -> Column(art, verticalArrangement = Arrangement.SpaceBetween) {
                (listOf(Triple(u.energyUnit, n.kcal to d.budget, Hue.calories)) + macros).forEach { (label, v, c) ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(label, Modifier.width(44.dp * LocalDensity.current.fontScale), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                        Box(Modifier.weight(1f)) { Meter(v.first, v.second, c, Modifier.height(12.dp)) }
                    }
                }
            }
        }
    }
}

/** On the smallest phones a half-width card only has room for the ring. */
@Composable
private fun RingAndWords(modifier: Modifier, ring: @Composable (Modifier) -> Unit, words: @Composable RowScope.() -> Unit) = BoxWithConstraints(modifier) {
    val roomy = maxWidth / LocalDensity.current.fontScale >= 126.dp
    val tall = maxHeight > 100.dp
    Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(if (tall) 28.dp else 10.dp, Alignment.CenterHorizontally)) {
        ring(if (roomy && !tall) Modifier.fillMaxHeight(.82f) else Modifier.fillMaxHeight())
        if (roomy) words()
    }
}

@Composable
private fun SmallLine(c: Color, label: String, value: String) = Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
    Dot(c)
    Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
    Text(value, style = MaterialTheme.typography.bodySmall, maxLines = 1)
}

@Composable
private fun MacrosCard(m: Module, d: DashData, onClick: () -> Unit) {
    val s = macroShares(d.now)
    val art = Modifier.fillMaxWidth().height(artHeight(m.wide && m.style != Style.NUMBER))
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    CardFrame(
        "Macros", if (m.style == Style.SPLIT) (if (m.wide) "Last 5 days" else "Last 3 days") else "Share of today's energy", onClick,
        { if (m.style == Style.NUMBER) ValueLine("${s?.third ?: 0}%", "carbs, ${s?.second ?: 0}% fat") else ValueLine("${s?.first ?: 0}%", "protein today") },
    ) {
        when (m.style) {
            Style.NUMBER -> BigNumber("${s?.first ?: 0}%", "protein", art)
            Style.RING -> {
                val parts = listOf(Triple("Protein", s?.first, Hue.protein), Triple("Fat", s?.second, Hue.fat), Triple("Carbs", s?.third, Hue.carbs))
                RingAndWords(art, { Ring(parts.map { (it.second ?: 0) / 100f to it.third }, it) }) { Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(if (m.wide) 8.dp else 0.dp)) {
                    parts.forEach { (label, v, c) -> SmallLine(c, if (m.wide) label else label.take(1), "${v ?: 0}%") }
                } }
            }
            else -> Column(art, verticalArrangement = Arrangement.SpaceBetween) {
                (0 until if (m.wide) 5 else 3).forEach { i ->
                    val day = d.today.minusDays(i.toLong())
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        FitText(day.format(dayShort), Modifier.width(36.dp), style = MaterialTheme.typography.labelSmall, color = muted)
                        MacroSplitBar(d.byDay[day] ?: Nutrients())
                    }
                }
            }
        }
    }
}

@Composable
private fun WeeklyNutrition(d: DashData, onClick: () -> Unit) {
    val days = d.last(7)
    val g = d.prefs.goals
    val u = LocalMeasures.current
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val scale = LocalDensity.current.fontScale.coerceIn(1f, 1.6f)
    Panel(Modifier.height(292.dp * scale), onClick) {
        Column(Modifier.padding(18.dp)) {
            Row {
                Text("Weekly nutrition", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                Text("Left today", style = MaterialTheme.typography.bodyMedium, color = muted)
            }
            Spacer(Modifier.height(12.dp))
            @Composable
            fun line(x: Nutrient, goal: Double, now: Double, unit: String) {
                val left = now - x.of(d.now)
                Row(Modifier.weight(1f).padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                    WeekCells(days.map { day -> d.byDay[day]?.let(x.of) }, goal, x.color, Modifier.weight(1f).fillMaxHeight())
                    Column(Modifier.width(78.dp * scale), horizontalAlignment = Alignment.End) {
                        val v = abs(left)
                        Text(if (x == Nutrient.CALORIES) fmtInt(u.energy(v)) else "${fmtG(v)} g", style = MaterialTheme.typography.titleMedium, maxLines = 1)
                        Text(if (left < 0) "$unit over" else unit, style = MaterialTheme.typography.labelSmall, color = muted, maxLines = 1)
                    }
                }
            }
            line(Nutrient.CALORIES, g.kcal, d.budget, u.energyUnit)
            line(Nutrient.PROTEIN, g.protein, g.protein, "protein")
            line(Nutrient.FAT, g.fat, g.fat, "fat")
            line(Nutrient.CARBS, g.carbs, g.carbs, "carbs")
            Row(Modifier.padding(top = 6.dp)) {
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    days.forEach { day ->
                        FitText(day.format(dayLetter), Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.labelMedium, color = if (day == d.today) MaterialTheme.colorScheme.onSurface else muted)
                    }
                }
                Spacer(Modifier.width(78.dp * scale))
            }
        }
    }
}

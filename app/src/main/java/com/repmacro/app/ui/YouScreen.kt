package com.repmacro.app.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.drawscope.clipRect
import kotlin.math.abs
import com.repmacro.app.data.cardioKcal
import com.repmacro.app.data.cardioSeconds
import com.repmacro.app.data.minutesText
import com.repmacro.app.data.distanceText
import com.repmacro.app.data.meters
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.TextButton
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.heading
import com.repmacro.app.data.Badge
import com.repmacro.app.data.BadgeBook
import com.repmacro.app.data.BadgeGroup
import com.repmacro.app.data.Block
import com.repmacro.app.data.Figure
import com.repmacro.app.data.MAX_PINS
import com.repmacro.app.data.Me
import com.repmacro.app.data.weekStreak
import java.time.DayOfWeek
import java.time.temporal.TemporalAdjusters
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.repmacro.app.R
import com.repmacro.app.data.CM_PER_INCH
import com.repmacro.app.data.Entry
import com.repmacro.app.data.ExerciseBests
import com.repmacro.app.data.Measures
import com.repmacro.app.data.NewRecord
import com.repmacro.app.data.Nutrients
import com.repmacro.app.data.Prefs
import com.repmacro.app.data.RecordBook
import com.repmacro.app.data.RecordKind
import com.repmacro.app.data.WeighIn
import com.repmacro.app.data.WorkSet
import com.repmacro.app.data.Workout
import com.repmacro.app.data.fmt
import com.repmacro.app.data.fmtInt
import com.repmacro.app.data.kgTo
import com.repmacro.app.data.lifted
import com.repmacro.app.data.streak
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

private val SHORT = DateTimeFormatter.ofPattern("d MMM", Locale.US)

/** "4,250 kg" */
fun liftedText(kg: Double, pounds: Boolean) = "${fmtInt(kgTo(kg, pounds))} ${if (pounds) "lb" else "kg"}"

/** "80 kg × 5" */
fun recordText(s: WorkSet, pounds: Boolean) = if ((s.weightKg ?: 0.0) <= 0) count(s.reps ?: 0, "rep") else "${weightText(s.weightKg!!, pounds)} ${if (pounds) "lb" else "kg"} × ${s.reps}"

fun heightText(cm: Double, feet: Boolean) = if (feet) (cm / CM_PER_INCH).roundToInt().let { "${it / 12} ft ${it % 12} in" } else "${fmt((cm * 10).roundToInt() / 10.0)} cm"

fun bmi(kg: Double, cm: Double) = kg / (cm / 100 * (cm / 100))

/** One number with what it is. */
@Composable
fun Stat(label: String, value: String, modifier: Modifier = Modifier) = Column(modifier.semantics(mergeDescendants = true) {}) {
    Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Text(value, style = MaterialTheme.typography.titleMedium)
}

/** Two next to each other, or one below the other with large text. */
@Composable
fun StatGrid(stats: List<Pair<String, String>>, modifier: Modifier = Modifier) = BoxWithConstraints(modifier.fillMaxWidth()) {
    val two = maxWidth / LocalDensity.current.fontScale >= 260.dp
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        stats.chunked(if (two) 2 else 1).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                row.forEach { (l, v) -> Stat(l, v, Modifier.weight(1f)) }
                if (two && row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

/** The body weight over time. The scale starts near the lowest value, because a body never weighs nothing. */
@Composable
fun WeightChart(all: List<WeighIn>, m: Measures, modifier: Modifier = Modifier, goalKg: Double? = null) {
    val points = remember(all) { all.sortedBy { it.at } }
    if (points.size < 2) return
    var picked by remember(points) { mutableStateOf<Int?>(null) }
    val measurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.labelMedium.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
    val color = MaterialTheme.colorScheme.primary
    val surface = MaterialTheme.colorScheme.surfaceContainerLowest
    val grid = MaterialTheme.colorScheme.outlineVariant
    fun shown(w: WeighIn) = m.bodyNumber(w.kg)
    // A goal far away would press the line flat, so it only shows once it is near.
    val goal = goalKg?.let(m::bodyNumber)?.takeIf { g -> points.any { abs(it.kg - goalKg) <= 10 } && g > 0 }
    val low = minOf(points.minOf(::shown), goal ?: Double.MAX_VALUE); val high = maxOf(points.maxOf(::shown), goal ?: 0.0)
    val t = filling(1f, tween(900, easing = FastOutSlowInEasing))
    // At least a few kilos high, so that a glass of water doesn't look like a drama.
    val pad = maxOf(0.0, (4.0 - (high - low)) / 2)
    val step = axisStep(high - low + 2 * pad, 3)
    val bottom = floor((low - pad) / step) * step
    val top = ceil((high + pad) / step) * step
    val from = points.first().at; val span = (points.last().at - from).coerceAtLeast(1)
    val p = points[picked ?: points.lastIndex]
    Column(modifier) {
        Text("${dayName(p.date)}   ${m.weighText(p.kg)}" + (if (goal != null) "   Dashed: your goal" else ""), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        val density = LocalDensity.current
        val axis = remember(top, style, density) { measurer.measure(fmt(top), style).size.width + with(density) { 12.dp.toPx() } }
        Canvas(
            Modifier.fillMaxWidth().height(170.dp).padding(top = 8.dp)
                .semantics { contentDescription = "Weight from ${m.weighText(points.first().kg)} on ${dayName(points.first().date)} to ${m.weighText(points.last().kg)} on ${dayName(points.last().date)}" + (goal?.let { ". Goal: ${m.weighText(goalKg)}" } ?: "") }
                .pointerInput(points, axis) {
                    detectTapGestures { t -> val at = from + (t.x / (size.width - axis)).coerceIn(0f, 1f) * span; picked = points.indices.minBy { kotlin.math.abs(points[it].at - at.toLong()) } }
                },
        ) {
            val r = 4.dp.toPx()
            val right = size.width - axis - 2 * r
            val end = size.height - 22.dp.toPx()
            fun x(w: WeighIn) = r + ((w.at - from).toDouble() / span * right).toFloat()
            fun y(v: Double) = (end - (v - bottom) / (top - bottom) * (end - 8.dp.toPx())).toFloat()
            var g = bottom
            while (g <= top + 1e-6) {
                drawLine(grid, Offset(0f, y(g)), Offset(size.width - axis, y(g)), 1.dp.toPx())
                val t = measurer.measure(fmt(g), style)
                drawText(t, topLeft = Offset(size.width - t.size.width, y(g) - t.size.height / 2f))
                g += step
            }
            val line = Path()
            points.forEachIndexed { i, w -> if (i == 0) line.moveTo(x(w), y(shown(w))) else line.lineTo(x(w), y(shown(w))) }
            if (goal != null) goalLine(y(goal), size.width - axis)
            clipRect(right = size.width * t.value) {
                drawPath(line, color, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                if (points.size <= 12) points.forEach { drawCircle(color, r * .7f, Offset(x(it), y(shown(it)))) }
            }
            if (t.value == 1f) Offset(x(p), y(shown(p))).let { drawCircle(surface, r * 1.5f, it); drawCircle(color, r, it) }
            val a = measurer.measure(points.first().date.format(SHORT), style); val b = measurer.measure(points.last().date.format(SHORT), style)
            drawText(a, topLeft = Offset(0f, size.height - a.size.height))
            if (points.first().date != points.last().date && a.size.width + b.size.width + 4 * r < size.width - axis) drawText(b, topLeft = Offset(size.width - axis - b.size.width, size.height - b.size.height))
        }
    }
}

private enum class Period(val label: String, val days: Long) { MONTH("30 days", 30), QUARTER("90 days", 90), YEAR("1 year", 364) }

/** A card of the profile. Its title is on it, so that the page's background can be anything. */
@Composable
private fun BlockCard(title: String, action: String? = null, onAction: () -> Unit = {}, content: @Composable ColumnScope.() -> Unit) = Panel {
    Column(Modifier.padding(start = 18.dp, end = 18.dp, top = 6.dp, bottom = 18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(title, Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleMedium)
            if (action != null) TextButton(onAction, Modifier.offset(x = 12.dp)) { Text(action, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        content()
    }
}

/** Everything the profile shows. Null while loading. */
class ProfileData(val weighIns: List<WeighIn>, val workouts: List<Workout>, val records: RecordBook, val badges: BadgeBook, val year: List<Entry>)

class ProfileActions(
    val onEditProfile: () -> Unit = {}, val onInfo: () -> Unit = {}, val onWeight: () -> Unit = {}, val onAddWeight: () -> Unit = {}, val onScale: () -> Unit = {},
    val onRecords: () -> Unit = {}, val onBadges: (BadgeGroup?) -> Unit = {}, val onPin: (String) -> Unit = {}, val onOpen: (Long) -> Unit = {},
    val onRemind: () -> Unit = {},
)

@Composable
fun YouScreen(prefs: Prefs, d: ProfileData?, act: ProfileActions, list: LazyListState = rememberLazyListState(), today: LocalDate = LocalDate.now()) {
    val me = prefs.me
    var badge by remember { mutableStateOf<String?>(null) }
    CompositionLocalProvider(LocalPanelAlpha provides if (me.backgroundPicture != null) .9f else LocalPanelAlpha.current) { LazyColumn(Modifier.fillMaxSize(), list, contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // Waiting for everything keeps the page from jumping.
        if (d == null) return@LazyColumn
        val kg = d.weighIns.firstOrNull()?.kg ?: prefs.profile.weightKg
        item(key = "top") {
            val done = remember(d) { d.workouts.filter { it.session.endedAt != null } }
            val all = remember(d) { lifted(d.workouts) }
            val figures = me.figures.map { f ->
                f.label to when (f) {
                    Figure.WORKOUTS -> fmtInt(all.workouts.toDouble())
                    Figure.LIFTED -> liftedShort(all.kg, prefs.pounds)
                    Figure.WEEKS -> "${weekStreak(done.map { it.session.date }, today)}"
                    Figure.BADGES -> "${d.badges.earned.size}"
                    Figure.RECORDS -> fmtInt(d.records.broken.values.sumOf { it.size }.toDouble())
                    Figure.TIME -> if (all.minutes < 60) "${all.minutes} min" else "${fmtInt(all.minutes / 60.0)} h"
                    Figure.FOOD_DAYS -> "${streak(d.year.map { it.date }.toSet(), today)}"
                    Figure.WEIGHT -> kg?.let(prefs.measures::weighText) ?: "–"
                }
            }
            val since = done.minByOrNull { it.session.startedAt }?.let { "Training since ${it.session.date.format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.US))}" }
            ProfileHeader(me, figures, since, act.onEditProfile)
        }
        me.blocks.filter { it.on }.forEach { b ->
            item(key = b.block.name) {
                when (b.block) {
                    Block.BADGES -> BadgesBlock(d.badges, me, { act.onBadges(null) }) { badge = it }
                    Block.CALENDAR -> CalendarBlock(d.workouts, today)
                    Block.MUSCLES -> MusclesBlock(d.badges) { act.onBadges(BadgeGroup.MUSCLES) }
                    Block.RECORDS -> BlockCard("Personal records", if (d.records.bests.size > 4) "All" else null, act.onRecords) {
                        if (d.records.bests.isEmpty()) Text("Your best sets show up here once you finish a workout.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        else d.records.bests.take(4).forEach { RecordRow(it, prefs.pounds, today) }
                    }
                    Block.TRAINING -> TrainingBlock(d.workouts, prefs.pounds, today, act.onOpen)
                    Block.FOOD -> FoodBlock(d.year, prefs.measures, today)
                    Block.WEIGHT -> WeightBlock(d.weighIns, kg, prefs, act, today)
                    Block.INFO -> InfoBlock(prefs, kg, today, act.onInfo)
                }
            }
        }
    } }
    d?.badges?.all?.find { it.id == badge }?.let { b -> BadgeDialog(b, b.id in me.pins, { act.onPin(b.id) }, { badge = null }, today) }
}

/** Short enough to fit three in a row: "1.2M kg". */
fun liftedShort(kg: Double, pounds: Boolean): String {
    val v = kgTo(kg, pounds); val unit = if (pounds) "lb" else "kg"
    return when { v >= 999_950 -> "${fmt((v / 100_000).roundToInt() / 10.0)}M $unit"; v >= 100_000 -> "${(v / 1000).roundToInt()}k $unit"; else -> "${fmtInt(v)} $unit" }
}

/** Pinned badges first, then the latest. */
private fun shownBadges(b: BadgeBook, me: Me): List<Badge> {
    val pinned = me.pins.mapNotNull { id -> b.all.find { it.id == id && it.level > 0 } }
    return (pinned + b.earned.filter { it !in pinned }).take(MAX_PINS)
}

@Composable
private fun BadgesBlock(b: BadgeBook, me: Me, onAll: () -> Unit, onPick: (String) -> Unit) = BlockCard("Badges", "All", onAll) {
    val shown = remember(b, me.pins) { shownBadges(b, me) }
    val next = remember(b) { b.nearest.take(2) }
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    if (shown.isEmpty()) Text("Finish a workout to earn your first badge.", color = muted) else BadgeRows(shown, { onPick(it.id) })
    if (next.isNotEmpty()) {
        Text("Almost there", style = MaterialTheme.typography.labelLarge, color = muted)
        next.forEach { n -> NextBadge(n) { onPick(n.id) } }
    }
}

private const val CALENDAR_WEEKS = 20

/** A column for every week, Monday at the top. */
@Composable
private fun CalendarBlock(workouts: List<Workout>, today: LocalDate) = BlockCard("Training calendar") {
    val start = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).minusWeeks(CALENDAR_WEEKS - 1L)
    val days = remember(workouts, start) { workouts.filter { it.session.endedAt != null && it.session.date in start..today }.map { it.session.date }.toSet() }
    val on = Hue.training; val off = Hue.inset; val line = Hue.outline
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val text = "${count(days.size, "day")} trained in the last $CALENDAR_WEEKS weeks"
    Text(text, style = MaterialTheme.typography.bodyMedium)
    Canvas(Modifier.fillMaxWidth().aspectRatio(CALENDAR_WEEKS / 7f)) {
        val cell = size.width / CALENDAR_WEEKS; val gap = 3.dp.toPx(); val side = cell - gap
        for (w in 0 until CALENDAR_WEEKS) for (d in 0..6) {
            val date = start.plusDays(w * 7L + d)
            if (date > today) continue
            val at = Offset(w * cell + gap / 2, d * cell + gap / 2)
            drawRoundRect(if (date in days) on else off, at, Size(side, side), CornerRadius(3.dp.toPx()))
            if (line != null && date in days) drawRoundRect(line, at, Size(side, side), CornerRadius(3.dp.toPx()), style = Stroke(1.dp.toPx()))
        }
    }
    Row {
        Text(start.format(SHORT), Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = muted)
        Text("This week", style = MaterialTheme.typography.bodySmall, color = muted)
    }
}

@Composable
private fun MusclesBlock(b: BadgeBook, onAll: () -> Unit) = BlockCard("Top muscles", "All", onAll) {
    val top = remember(b) { b.byMuscle.take(5) }
    if (top.isEmpty()) Text("The muscles that moved the most weight show up here.", color = MaterialTheme.colorScheme.onSurfaceVariant)
    top.forEach { m ->
        Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(40.dp).clip(MaterialTheme.shapes.small).background(MaterialTheme.colorScheme.surfaceContainerHigh)) { MuscleIcon(m.muscle!!.parts, Hue.training) }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(m.name, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                    Text(m.amount(m.value), style = MaterialTheme.typography.bodyMedium)
                }
                Bar(m.value / top.first().value, Hue.training)
            }
        }
    }
}

@Composable
private fun InfoBlock(prefs: Prefs, kg: Double?, today: LocalDate, onEdit: () -> Unit) = BlockCard("Personal info", "Edit", onEdit) {
    val p = prefs.profile
    val facts = listOfNotNull(
        p.birthYear?.let { "Age" to "${today.year - it}" }, p.sex?.let { "Sex" to it.label },
        p.heightCm?.let { "Height" to heightText(it, prefs.measures.feet) }, kg?.let { "Weight" to prefs.measures.weighText(it) },
        p.activity?.let { "Activity" to it.label }, p.aim?.let { "Aim" to it.label },
    )
    if (facts.isEmpty()) Text("Add your age, height and weight to get suggested goals, your BMI and body fat from a scale.", color = MaterialTheme.colorScheme.onSurfaceVariant)
    else StatGrid(facts)
}

@Composable
private fun WeightBlock(weighIns: List<WeighIn>, kg: Double?, prefs: Prefs, act: ProfileActions, today: LocalDate) = BlockCard("Weight", if (weighIns.isEmpty()) null else "All weigh-ins", act.onWeight) {
    val m = prefs.measures
    if (kg == null) Text("Weigh yourself now and then to see where it is going.", color = MaterialTheme.colorScheme.onSurfaceVariant)
    else {
        val month = weighIns.filter { it.date >= today.minusDays(30) }
        StatGrid(listOfNotNull(
            "Now" to m.weighText(kg),
            if (month.size > 1) "Last 30 days" to m.changeSigned(month.first().kg - month.last().kg) else null,
            prefs.profile.heightCm?.let { "BMI" to fmt((bmi(kg, it) * 10).roundToInt() / 10.0) },
            weighIns.firstOrNull { it.fat != null }?.let { "Body fat" to "${fmt(it.fat!!)}%" },
        ))
        WeightChart(weighIns.filter { it.date >= today.minusDays(90) }, m, goalKg = prefs.profile.target)
        GoalStatus(prefs, weighIns, act.onInfo, act.onRemind, today)
    }
    WeighButtons(act.onAddWeight, act.onScale)
}

@Composable
private fun TrainingBlock(workouts: List<Workout>, pounds: Boolean, today: LocalDate, onOpen: (Long) -> Unit) = BlockCard("Training statistics") {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    var period by rememberSaveable { mutableStateOf(Period.MONTH) }
    var bar by rememberSaveable(period) { mutableStateOf<Int?>(null) }
    val since = today.minusDays(period.days - 1)
    val done = remember(workouts, period, today) { workouts.filter { it.session.endedAt != null && it.session.date >= since } }
    val sum = remember(done) { lifted(done) }
    val all = remember(workouts) { lifted(workouts) }
    Segments(Period.entries, period, { it.label }, { period = it }, Modifier.fillMaxWidth())
    val bars = remember(done, period, today) { volumeBars(done, period, today, pounds) }
    if (sum.kg > 0) {
        Column {
            Text("Total weight lifted", style = MaterialTheme.typography.bodySmall, color = muted)
            Text(liftedText(sum.kg, pounds), style = MaterialTheme.typography.headlineSmall)
            val unit = if (pounds) "lb" else "kg"
            Text(
                bar?.let(bars::getOrNull)?.let { "${if (period == Period.YEAR) it.label else "Week from ${it.label}"}: ${fmtInt(it.value ?: 0.0)} $unit" } ?: if (period == Period.YEAR) "Per month" else "Per week",
                style = MaterialTheme.typography.bodySmall, color = muted,
            )
        }
        BarChart(bars, Hue.training, null, bar, "Weight lifted ${if (period == Period.YEAR) "per month" else "per week"}: " + bars.joinToString { "${it.label} ${fmtInt(it.value ?: 0.0)}" }, { bar = if (bar == it) null else it }, Modifier.height(150.dp))
    }
    StatGrid(listOfNotNull(
        "Workouts" to fmtInt(sum.workouts.toDouble()), "Sets" to fmtInt(sum.sets.toDouble()),
        "Time trained" to durationText(sum.minutes),
        if (sum.workouts > 0 && sum.kg > 0) "Lifted per workout" to liftedText(sum.kg / sum.workouts, pounds) else null,
        done.sumOf { it.cardioSeconds }.takeIf { it > 0 }?.let { "Cardio" to durationText(it / 60L) }, done.sumOf { it.cardioKcal }.takeIf { it >= .5 }?.let { "Burned with cardio" to LocalMeasures.current.energyText(it) },
    ))
    sum.heaviest?.let { w ->
        Column(Modifier.fillMaxWidth().clickable { onOpen(w.session.id) }) {
            Text("Heaviest workout", style = MaterialTheme.typography.bodySmall, color = muted)
            Text(liftedText(w.volumeKg, pounds), style = MaterialTheme.typography.titleMedium)
            Text("${w.session.name}, ${dayName(w.session.date, today)}", style = MaterialTheme.typography.bodySmall, color = muted)
        }
    }
    if (all.workouts > sum.workouts) Text("All time: ${count(all.workouts, "workout")}, ${liftedText(all.kg, pounds)} lifted in ${durationText(all.minutes)}.", style = MaterialTheme.typography.bodyMedium, color = muted)
}

@Composable
private fun FoodBlock(year: List<Entry>, m: Measures, today: LocalDate) = BlockCard("Food statistics") {
    val days = remember(year, today) { year.filter { it.date in today.minusDays(29)..today }.groupBy { it.date }.mapValues { (_, e) -> e.fold(Nutrients()) { a, x -> a + x.nutrients } } }
    val row = remember(year, today) { streak(year.map { it.date }.toSet(), today) }
    Text("Last 30 days", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    StatGrid(listOfNotNull(
        "Days with food logged" to "${days.size}", "Days in a row" to "$row",
        if (days.isEmpty()) null else "${m.energyName} per day" to m.energyText(days.values.sumOf { it.kcal } / days.size),
        if (days.isEmpty()) null else "Protein per day" to "${fmtInt(days.values.sumOf { it.protein } / days.size)} g",
    ))
}

@Composable
fun WeighButtons(onAdd: () -> Unit, onScale: () -> Unit) = BoxWithConstraints {
    val beside = maxWidth / LocalDensity.current.fontScale >= 280.dp
    if (beside) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Button(onAdd, Modifier.weight(1f).heightIn(min = 48.dp)) { Text("Add weight") }
        OutlinedButton(onScale, Modifier.weight(1f).heightIn(min = 48.dp)) { Text("Use a scale") }
    } else Column {
        Button(onAdd, Modifier.fillMaxWidth()) { Text("Add weight") }
        OutlinedButton(onScale, Modifier.fillMaxWidth()) { Text("Use a scale") }
    }
}

/** Weeks counted back from today, or months for a whole year. */
private fun volumeBars(done: List<Workout>, period: Period, today: LocalDate, pounds: Boolean): List<Bar> {
    fun sum(w: List<Workout>?) = kgTo(w.orEmpty().sumOf { it.volumeKg }, pounds)
    if (period == Period.YEAR) {
        val by = done.groupBy { it.session.date.withDayOfMonth(1) }
        return (11 downTo 0).map { today.withDayOfMonth(1).minusMonths(it.toLong()) }.map { Bar(it.format(DateTimeFormatter.ofPattern("MMM", Locale.US)), sum(by[it])) }
    }
    val by = done.groupBy { ChronoUnit.DAYS.between(it.session.date, today) / 7 }
    return ((period.days - 1) / 7 downTo 0).map { Bar(today.minusDays(it * 7 + 6).format(SHORT), sum(by[it])) }
}

@Composable
private fun RecordRow(b: ExerciseBests, pounds: Boolean, today: LocalDate, modifier: Modifier = Modifier) = Column(modifier.fillMaxWidth().semantics(mergeDescendants = true) {}) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Text(b.name, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
    Text(recordText(b.top.set, pounds), style = MaterialTheme.typography.titleMedium)
    Text(
        listOfNotNull(b.best[RecordKind.ONE_REP]?.let { "One-rep max about ${liftedText(it.value, pounds)}" }, dayName(b.top.session.date, today)).joinToString("   "),
        style = MaterialTheme.typography.bodySmall, color = muted,
    )
}

@Composable
fun RecordsScreen(records: RecordBook?, pounds: Boolean, onBack: () -> Unit, today: LocalDate = LocalDate.now()) = Column(Modifier.fillMaxSize()) {
    BackBar("Personal records", onBack)
    LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        items(records?.bests.orEmpty().sortedBy { it.name.lowercase() }, key = { it.key }) { Panel { RecordRow(it, pounds, today, Modifier.padding(horizontal = 18.dp, vertical = 14.dp)) } }
        item {
            Text(
                "Shown is the heaviest set of each exercise, or the most reps without weight. The one-rep max is estimated with Epley's formula from sets of up to 12 reps. Warm-up sets don't count. Changing or deleting a workout also corrects its records.",
                Modifier.padding(horizontal = 4.dp, vertical = 6.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** "New record" with what it was, for next to a set or below a workout. */
@Composable
fun RecordLine(r: NewRecord, pounds: Boolean, modifier: Modifier = Modifier, withName: Boolean = false) = Row(modifier.semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
    Icon(painterResource(R.drawable.ic_trophy), null, Modifier.size(20.dp), tint = Hue.training)
    Column {
        Text(if (withName) r.name else "New record: ${recordText(r.set, pounds)}", style = MaterialTheme.typography.titleSmall)
        Text((if (withName) "${recordText(r.set, pounds)}   " else "") + r.kinds.first().label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** What a finished workout amounted to. */
@Composable
fun WorkoutSummary(w: Workout, records: List<NewRecord>, badges: List<Pair<Badge, Int>>, pounds: Boolean, modifier: Modifier = Modifier) = Panel(modifier) {
    Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (w.volumeKg > 0) Column {
            Text("Total weight lifted", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(liftedText(w.volumeKg, pounds), style = MaterialTheme.typography.headlineSmall)
        }
        StatGrid(listOfNotNull(
            if (w.setCount > 0 || w.cardioSeconds == 0) "Sets" to "${w.setCount}" else null, w.minutes?.let { "Time" to durationText(it) },
            w.cardioSeconds.takeIf { it > 0 }?.let { "Cardio" to "${minutesText(it)} min" }, w.meters.takeIf { it > 0 }?.let { "Distance" to distanceText(it, LocalMeasures.current.feet) },
            w.cardioKcal.takeIf { it >= .5 }?.let { "Burned with cardio" to LocalMeasures.current.energyText(it) },
        ))
        if (records.isNotEmpty()) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Text(count(records.size, "new record"), style = MaterialTheme.typography.titleMedium)
            records.forEach { RecordLine(it, pounds, withName = true) }
        }
        if (badges.isNotEmpty()) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Text(count(badges.size, "new badge"), style = MaterialTheme.typography.titleMedium)
            badges.take(3).forEach { (b, level) ->
                Row(Modifier.semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Medal(b, 44.dp, Modifier.pop(), level)
                    Column {
                        Text(b.name, style = MaterialTheme.typography.titleSmall)
                        Text(listOfNotNull(b.amount(b.steps[level - 1]), b.names.getOrNull(level - 1)).joinToString("   "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            // The first workout earns a handful at once.
            if (badges.size > 3) Text("And ${badges.size - 3} more: ${badges.drop(3).joinToString { it.first.name }}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

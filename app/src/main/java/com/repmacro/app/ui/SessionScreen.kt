package com.repmacro.app.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.ui.graphics.graphicsLayer
import com.repmacro.app.data.SessionExercise
import com.repmacro.app.data.TYPICAL_KG
import com.repmacro.app.data.MAX_CARDIO_SECONDS
import com.repmacro.app.data.minutesText
import com.repmacro.app.data.distanceNumber
import com.repmacro.app.data.toMeters
import com.repmacro.app.data.cardioSeconds
import kotlin.math.roundToInt
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.repmacro.app.data.NewRecord
import com.repmacro.app.data.BadgeBook
import com.repmacro.app.data.RecordBook
import com.repmacro.app.data.ExerciseWithSets
import com.repmacro.app.data.Session
import com.repmacro.app.data.WorkSet
import com.repmacro.app.data.Workout
import com.repmacro.app.data.kgTo
import com.repmacro.app.data.parseNutrient
import com.repmacro.app.data.previousSets
import com.repmacro.app.data.toKg
import com.repmacro.app.notify.Rest
import kotlinx.coroutines.delay
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit

/** Two decimals at most, because plates come in 1.25 steps. */
fun weightText(kg: Double, pounds: Boolean): String =
    BigDecimal(kgTo(kg, pounds)).setScale(2, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()

fun setText(s: WorkSet, pounds: Boolean) = if (s.weightKg == null) "${s.reps} reps" else "${weightText(s.weightKg, pounds)} × ${s.reps}"

fun clock(seconds: Long) = if (seconds >= 3600) "%d:%02d:%02d".format(seconds / 3600, seconds / 60 % 60, seconds % 60) else "%d:%02d".format(seconds / 60, seconds % 60)

@Composable
fun SessionScreen(
    w: Workout, all: List<Workout>, records: RecordBook?, badges: BadgeBook?, pounds: Boolean, rest: Rest?,
    onSet: (WorkSet, Boolean) -> Unit, onAddSet: (ExerciseWithSets) -> Unit, onAddWarmUp: (ExerciseWithSets) -> Unit, onRemoveSet: (WorkSet) -> Unit,
    onAddExercise: () -> Unit, onMove: (ExerciseWithSets, Int) -> Unit, onRemoveExercise: (ExerciseWithSets) -> Unit,
    onEdit: () -> Unit, onFinish: () -> Unit, onDelete: () -> Unit, onRest: (Int?) -> Unit, onBack: () -> Unit,
) {
    val active = w.session.endedAt == null
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(active) { while (active) { now = System.currentTimeMillis(); delay(1000 - now % 1000) } }
    var menu by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().imePadding()) {
        BackBar(w.session.name, onBack) {
            Button(onFinish, contentPadding = PaddingValues(horizontal = 18.dp)) { Text(if (active) "Finish" else "Done") }
            Box {
                IconButton({ menu = true }) { Icon(Icons.Filled.MoreVert, "Workout options") }
                DropdownMenu(menu, { menu = false }) {
                    DropdownMenuItem({ Text(if (active) "Rename" else "Edit name, date and length") }, { menu = false; onEdit() })
                    DropdownMenuItem({ Text(if (active) "Discard workout" else "Delete workout") }, { menu = false; onDelete() })
                }
            }
        }
        Text(
            if (active) "${clock(maxOf(0, now - w.session.startedAt) / 1000)}   ${doneText(w)}" + if (w.volumeKg > 0) "   ${liftedText(w.volumeKg, pounds)}" else "" else dayName(w.session.date),
            Modifier.padding(start = 20.dp, bottom = 10.dp), color = muted,
        )
        val exercises = w.exercises
        val broken = remember(w, records) { (if (active) records?.compare(w) else records?.broken?.get(w.session.id)).orEmpty().associateBy { it.key } }
        val reorder = rememberReorder(exercises.map { it.exercise.id })
        val move = { id: Long, by: Int -> exercises.find { it.exercise.id == id }?.let { onMove(it, by) }; Unit }
        LazyColumn(Modifier.weight(1f), reorder.list, contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (!active) item { WorkoutSummary(w, broken.values.toList(), badges?.earnedIn(w.session.id).orEmpty(), pounds) }
            items(reorder.order, key = { it }) { id ->
                val e = exercises.find { it.exercise.id == id } ?: return@items
                val previous = remember(e.exercise.exerciseKey, all.size) { all.previousSets(e.exercise.exerciseKey, w.session) }
                DragRow(reorder, id) {
                    ExercisePanel(e, previous, broken[e.exercise.exerciseKey], pounds, active, id == reorder.order.first(), id == reorder.order.last(), onSet, onAddSet, onAddWarmUp, onRemoveSet, onMove, onRemoveExercise) { DragBar(reorder, id, e.exercise.name, move) }
                }
            }
            item {
                if (exercises.isEmpty()) Text("Add your first exercise, then fill in weight and reps for each set, or minutes for cardio.", Modifier.padding(horizontal = 4.dp, vertical = 12.dp), color = muted)
                OutlinedButton(onAddExercise, Modifier.fillMaxWidth().height(50.dp)) { Text("Add exercise") }
            }
        }
        if (active && rest != null) RestBar(rest, now, onRest)
    }
}

@Composable
private fun RestBar(rest: Rest, now: Long, onRest: (Int?) -> Unit) {
    val left = (rest.endsAt - now + 999) / 1000
    val haptics = LocalHapticFeedback.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(rest.endsAt, left <= 0) {
        // Closing the bar also clears the notification, so wait until someone is looking.
        if (left <= 0) lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            delay(8000)
            onRest(null)
        }
    }
    Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerHigh)) {
        LinearProgressIndicator({ (left.toFloat() / rest.total).coerceIn(0f, 1f) }, Modifier.fillMaxWidth(), color = Hue.training, trackColor = Hue.inset, drawStopIndicator = {})
        Row(Modifier.padding(start = 20.dp, end = 8.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(if (left > 0) "Rest ${clock(left)}" else "Rest's over", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            if (left > 0) {
                TextButton({ onRest(-15) }) { Text("−15 s") }
                TextButton({ onRest(15) }) { Text("+15 s") }
            }
            TextButton({ onRest(null) }) { Text(if (left > 0) "Skip" else "Close") }
        }
    }
}

@Composable
private fun ExercisePanel(
    e: ExerciseWithSets, previous: List<WorkSet>, record: NewRecord?, pounds: Boolean, active: Boolean, first: Boolean, last: Boolean,
    onSet: (WorkSet, Boolean) -> Unit, onAddSet: (ExerciseWithSets) -> Unit, onAddWarmUp: (ExerciseWithSets) -> Unit, onRemoveSet: (WorkSet) -> Unit,
    onMove: (ExerciseWithSets, Int) -> Unit, onRemove: (ExerciseWithSets) -> Unit, dragBar: @Composable BoxScope.() -> Unit,
) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    var menu by remember { mutableStateOf(false) }
    val cardio = e.exercise.cardio != null
    // One exercise has nowhere to go.
    val movable = !first || !last
    Panel { Box {
        Column(Modifier.padding(start = if (movable) DragBarWidth + 10.dp else 14.dp, end = if (movable) 10.dp else 14.dp, top = 12.dp, bottom = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ExerciseIcon(e.exercise.primaryMuscles, cardio, 44.dp, Hue.inset)
                Column(Modifier.weight(1f)) {
                    Text(e.exercise.name, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(muscleLine(e.exercise.primaryMuscles, e.exercise.secondaryMuscles), style = MaterialTheme.typography.bodySmall, color = muted, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                Box {
                    IconButton({ menu = true }) { Icon(Icons.Filled.MoreVert, "Options for ${e.exercise.name}") }
                    DropdownMenu(menu, { menu = false }) {
                        if (!first) DropdownMenuItem({ Text("Move up") }, { menu = false; onMove(e, -1) })
                        if (!last) DropdownMenuItem({ Text("Move down") }, { menu = false; onMove(e, 1) })
                        e.sets.lastOrNull()?.let { s -> DropdownMenuItem({ Text(if (cardio) "Remove last round" else "Remove last set") }, { menu = false; onRemoveSet(s) }) }
                        DropdownMenuItem({ Text("Remove exercise") }, { menu = false; onRemove(e) })
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            if (cardio) CardioRows(e, previous, active, onSet, onRemoveSet) else BoxWithConstraints {
                // The faint numbers inside the fields say the same thing when there is no room for the column.
                val showPrevious = maxWidth / LocalDensity.current.fontScale >= 270.dp
                Column {
                    Row(Modifier.padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        @Composable fun head(t: String, m: Modifier) = Text(t, m, textAlign = TextAlign.Center, style = MaterialTheme.typography.labelMedium, color = muted, maxLines = 1)
                        head("Set", Modifier.width(34.dp))
                        if (showPrevious) head("Previous", Modifier.weight(1.1f))
                        head(if (pounds) "lb" else "kg", Modifier.weight(1f))
                        head("Reps", Modifier.weight(.8f))
                        if (active) Spacer(Modifier.width(44.dp))
                    }
                    e.sets.forEachIndexed { i, s ->
                        androidx.compose.runtime.key(s.id, pounds) {
                            // Warm-up sets are numbered and compared among themselves.
                            val above = e.sets.take(i).filter { it.warmUp == s.warmUp }
                            val last = previous.filter { it.warmUp == s.warmUp }.getOrNull(above.size)
                            SetRow(above.size + 1, s, last, last ?: above.lastOrNull { it.reps != null }, pounds, active, showPrevious, e.exercise.name, onSet) { onRemoveSet(s) }
                        }
                    }
                }
            }
            if (record != null) RecordLine(record, pounds, Modifier.padding(top = 8.dp, start = 4.dp))
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                if (!cardio) TextButton({ onAddWarmUp(e) }) { Text("Add warm-up") }
                TextButton({ onAddSet(e) }) { Text(if (cardio) "Add round" else "Add set") }
            }
        }
        if (movable) dragBar()
    } }
}

@Composable
private fun SetRow(
    n: Int, set: WorkSet, previous: WorkSet?, hint: WorkSet?, pounds: Boolean, active: Boolean, showPrevious: Boolean, exercise: String,
    onSet: (WorkSet, Boolean) -> Unit, onRemove: () -> Unit,
) {
    // The row owns its text while it is on screen; the database only follows.
    var weight by remember { mutableStateOf(set.weightKg?.let { weightText(it, pounds) } ?: "") }
    var reps by remember { mutableStateOf(set.reps?.toString() ?: "") }
    var done by remember { mutableStateOf(set.done) }
    val focus = remember { FocusRequester() }
    val what = if (set.warmUp) "warm-up $n" else "set $n"
    fun save(ticked: Boolean = false, warmUp: Boolean = set.warmUp) {
        val r = reps.toIntOrNull()?.takeIf { it > 0 }
        // While training a set counts once it is ticked; in a finished workout, as soon as it has reps.
        if (!active) done = r != null
        if (r == null) done = false
        onSet(set.copy(weightKg = weight.takeIf { it.isNotBlank() }?.let(::parseNutrient)?.let { toKg(it, pounds) }, reps = r, done = done, warmUp = warmUp), ticked)
    }
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(if (done && active) Hue.carbs.copy(alpha = .14f) else Color.Transparent).padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        SetNumber(if (set.warmUp) "W" else "$n", set.warmUp, what, exercise) { close ->
            DropdownMenuItem({ Text(if (set.warmUp) "Count as a normal set" else "Make it a warm-up set") }, { close(); save(warmUp = !set.warmUp) })
            DropdownMenuItem({ Text("Remove $what") }, { close(); onRemove() })
        }
        if (showPrevious) Text(
            previous?.let { setText(it, pounds) } ?: "–", Modifier.weight(1.1f), textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        CellField(weight, hint?.weightKg?.let { weightText(it, pounds) } ?: "", "Weight, $what of $exercise", KeyboardType.Decimal, Modifier.weight(1f)) { v ->
            weight = v.replace(',', '.').filter { it.isDigit() || it == '.' }.take(7); save()
        }
        CellField(reps, hint?.reps?.toString() ?: "", "Reps, $what of $exercise", KeyboardType.Number, Modifier.weight(.8f).focusRequester(focus)) { v ->
            reps = v.filter(Char::isDigit).take(4); save()
        }
        if (active) Tick(done, what, exercise) { on ->
            if (on && reps.isBlank() && hint?.reps != null) {
                reps = hint.reps.toString()
                if (weight.isBlank()) weight = hint.weightKg?.let { weightText(it, pounds) } ?: ""
            }
            if (on && (reps.toIntOrNull() ?: 0) <= 0) focus.requestFocus() else { done = on; save(ticked = on) }
        }
    }
}

@Composable
private fun SetNumber(text: String, faint: Boolean, what: String, exercise: String, options: @Composable (close: () -> Unit) -> Unit) = Box {
    var menu by remember { mutableStateOf(false) }
    Box(
        Modifier.size(34.dp).clip(CircleShape).clickable(onClickLabel = "Set options") { menu = true }.semantics { contentDescription = "${what.replaceFirstChar(Char::uppercase)} of $exercise" },
        contentAlignment = Alignment.Center,
    ) { Text(text, style = MaterialTheme.typography.titleSmall, color = if (faint) MaterialTheme.colorScheme.onSurfaceVariant else Color.Unspecified) }
    DropdownMenu(menu, { menu = false }) { options { menu = false } }
}

@Composable
private fun Tick(done: Boolean, what: String, exercise: String, onTick: (Boolean) -> Unit) = Box(
    Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).toggleable(done, role = Role.Checkbox, onValueChange = onTick).semantics { contentDescription = "${what.replaceFirstChar(Char::uppercase)} of $exercise done" },
    contentAlignment = Alignment.Center,
) {
    // Ticking something off should feel like something: a small jump, only when it is done just now.
    val jump = remember { Animatable(1f) }
    val before = remember { booleanArrayOf(done) }
    LaunchedEffect(done) { if (done && !before[0]) { jump.snapTo(.7f); jump.animateTo(1f, spring(.35f, Spring.StiffnessMedium)) }; before[0] = done }
    val back by animateColorAsState(if (done) Hue.carbs else Hue.inset, label = "tick")
    Box(Modifier.size(30.dp).graphicsLayer { scaleX = jump.value; scaleY = jump.value }.background(back, RoundedCornerShape(9.dp)), contentAlignment = Alignment.Center) {
        Icon(Icons.Filled.Check, null, Modifier.size(20.dp), tint = if (done) (if (Hue.carbs.luminance() > .35f) Color.Black else Color.White) else MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Minutes, distance and calories. The faint calories are the estimate, which counts until someone types their own number. */
@Composable
private fun CardioRows(e: ExerciseWithSets, previous: List<WorkSet>, active: Boolean, onSet: (WorkSet, Boolean) -> Unit, onRemoveSet: (WorkSet) -> Unit) = Column {
    val m = LocalMeasures.current
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Row(Modifier.padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        @Composable fun head(t: String, mod: Modifier) = Text(t, mod, textAlign = TextAlign.Center, style = MaterialTheme.typography.labelMedium, color = muted, maxLines = 1)
        head("", Modifier.width(34.dp))
        head("Minutes", Modifier.weight(1f)); head(if (m.feet) "Miles" else "km", Modifier.weight(1f)); head(m.energyUnit, Modifier.weight(1f))
        if (active) Spacer(Modifier.width(44.dp))
    }
    e.sets.forEachIndexed { i, s ->
        androidx.compose.runtime.key(s.id, m.feet, m.kilojoules) {
            CardioRow(i + 1, e.exercise, s, previous.getOrNull(i) ?: e.sets.take(i).lastOrNull { it.filled }, active, onSet) { onRemoveSet(s) }
        }
    }
    Text(
        "Faint calories are an estimate for ${m.bodyText(e.exercise.bodyKg ?: TYPICAL_KG)}" + (if (e.exercise.bodyKg == null) ", because your weight wasn't filled in" else "") + ". Type your own number if a watch or machine gives one.",
        Modifier.padding(start = 4.dp, end = 4.dp, top = 6.dp), style = MaterialTheme.typography.bodySmall, color = muted,
    )
}

@Composable
private fun CardioRow(n: Int, e: SessionExercise, set: WorkSet, hint: WorkSet?, active: Boolean, onSet: (WorkSet, Boolean) -> Unit, onRemove: () -> Unit) {
    val m = LocalMeasures.current
    var minutes by remember { mutableStateOf(set.seconds?.let(::minutesText) ?: "") }
    var distance by remember { mutableStateOf(set.meters?.let { distanceNumber(it, m.feet) } ?: "") }
    var kcal by remember { mutableStateOf(set.kcal?.let { "${m.energy(it).roundToInt()}" } ?: "") }
    var done by remember { mutableStateOf(set.done) }
    val focus = remember { FocusRequester() }
    fun number(v: String) = v.takeIf { it.isNotBlank() }?.let(::parseNutrient)?.takeIf { it > 0 }
    fun row(): WorkSet {
        // Typed numbers that say the same as what is stored keep the exact value, so that switching units changes nothing.
        val seconds = if (minutes == set.seconds?.let(::minutesText)) set.seconds else number(minutes)?.let { (it * 60).roundToInt().coerceIn(1, MAX_CARDIO_SECONDS) }
        val meters = if (distance == set.meters?.let { distanceNumber(it, m.feet) }) set.meters else number(distance)?.let { toMeters(it, m.feet) }
        val own = if (kcal == set.kcal?.let { "${m.energy(it).roundToInt()}" }) set.kcal else number(kcal)?.let(m::toKcal)
        return set.copy(seconds = seconds, meters = meters, kcal = own)
    }
    fun save(ticked: Boolean = false) {
        val r = row()
        if (!active) done = r.filled
        if (!r.filled) done = false
        onSet(r.copy(done = done), ticked)
    }
    val now = row()
    // Before anything is typed, the estimate is the one for last time's numbers.
    val estimate = e.cardio?.let { c -> if (now.seconds != null || hint == null) c.kcal(now.seconds, now.meters, e.bodyKg) else c.kcal(hint.seconds, hint.meters, e.bodyKg) }?.takeIf { it > 0 }
    val exercise = e.name
    val what = "round $n"
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(if (done && active) Hue.carbs.copy(alpha = .14f) else Color.Transparent).padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        SetNumber("$n", false, what, exercise) { close -> DropdownMenuItem({ Text("Remove $what") }, { close(); onRemove() }) }
        fun typed(v: String) = v.replace(',', '.').filter { it.isDigit() || it == '.' }.take(6)
        CellField(minutes, hint?.seconds?.let(::minutesText) ?: "", "Minutes, $what of $exercise", KeyboardType.Decimal, Modifier.weight(1f).focusRequester(focus)) { minutes = typed(it); save() }
        CellField(distance, if (now.seconds == null) hint?.meters?.let { distanceNumber(it, m.feet) } ?: "" else "", "Distance, $what of $exercise", KeyboardType.Decimal, Modifier.weight(1f)) { distance = typed(it); save() }
        CellField(kcal, estimate?.let { "${m.energy(it).roundToInt()}" } ?: "", "Calories, $what of $exercise", KeyboardType.Number, Modifier.weight(1f)) { v -> kcal = v.filter(Char::isDigit).take(5); save() }
        if (active) Tick(done, what, exercise) { on ->
            if (on && !row().filled && hint?.seconds != null) {
                minutes = minutesText(hint.seconds)
                if (distance.isBlank()) distance = hint.meters?.let { distanceNumber(it, m.feet) } ?: ""
            }
            if (on && !row().filled) focus.requestFocus() else { done = on; save(ticked = on) }
        }
    }
}

@Composable
private fun CellField(value: String, hint: String, label: String, keyboard: KeyboardType, modifier: Modifier, onChange: (String) -> Unit) {
    val style = MaterialTheme.typography.titleMedium.copy(textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurface)
    BasicTextField(
        value, onChange, modifier.semantics { contentDescription = label }, textStyle = style, singleLine = true, cursorBrush = SolidColor(MaterialTheme.colorScheme.onSurface),
        keyboardOptions = KeyboardOptions(keyboardType = keyboard, imeAction = ImeAction.Next),
        decorationBox = { field ->
            Box(Modifier.fillMaxWidth().background(Hue.inset, RoundedCornerShape(10.dp)).padding(vertical = 10.dp, horizontal = 4.dp), contentAlignment = Alignment.Center) {
                if (value.isEmpty()) Text(hint, style = style, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = .8f), maxLines = 1)
                field()
            }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditSessionScreen(s: Session, onBack: () -> Unit, onSave: (Session) -> Unit) {
    var name by remember { mutableStateOf(s.name) }
    var date by remember { mutableStateOf(s.date) }
    var minutes by remember { mutableStateOf(s.endedAt?.let { "${(it - s.startedAt) / 60_000}" } ?: "") }
    var picking by remember { mutableStateOf(false) }
    val length = minutes.toLongOrNull()?.takeIf { it in 1..1440 }
    fun save() {
        // Moving to another day keeps the time of day.
        val shift = ChronoUnit.DAYS.between(s.date, date)
        val start = Instant.ofEpochMilli(s.startedAt).atZone(ZoneId.systemDefault()).plusDays(shift).toInstant().toEpochMilli()
        // Saving without touching the length must not round it.
        val ms = s.endedAt?.let { old -> if (length == null || length == (old - s.startedAt) / 60_000) old - s.startedAt else length * 60_000 }
        onSave(s.copy(name = name.trim(), startedAt = start, endedAt = ms?.let { start + it }))
    }
    Column(Modifier.fillMaxSize().imePadding()) {
        BackBar(if (s.endedAt == null) "Rename workout" else "Edit workout", onBack)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            TextField(name, { name = it.take(60) }, Modifier.fillMaxWidth(), label = { Text("Name") }, singleLine = true, shape = FieldShape, colors = fieldColors())
            if (s.endedAt != null) {
                NumberField("Length", minutes, { v -> minutes = v.filter(Char::isDigit) }, suffix = "min", error = if (length == null && minutes != "0") "Enter 1 to 1440 minutes" else null, last = true)
                Panel(onClick = { picking = true }) {
                    Row(Modifier.padding(18.dp)) {
                        Text("Date", Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(dayName(date), style = MaterialTheme.typography.titleSmall)
                    }
                }
            }
        }
        // A workout shorter than a minute shows 0, which is fine as long as it isn't edited.
        val untouched = s.endedAt != null && minutes == "${(s.endedAt - s.startedAt) / 60_000}"
        Button(::save, Modifier.fillMaxWidth().padding(16.dp).height(50.dp), enabled = name.isNotBlank() && (s.endedAt == null || length != null || untouched)) { Text("Save") }
    }
    if (picking) {
        val state = rememberDatePickerState(date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
        DatePickerDialog(
            { picking = false },
            confirmButton = {
                TextButton({
                    state.selectedDateMillis?.let { date = minOf(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate(), LocalDate.now()) }
                    picking = false
                }) { Text("Choose") }
            },
            dismissButton = { TextButton({ picking = false }) { Text("Cancel") } },
        ) { DatePicker(state) }
    }
}

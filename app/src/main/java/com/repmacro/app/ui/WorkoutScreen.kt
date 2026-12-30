package com.repmacro.app.ui

import com.repmacro.app.data.cardioKcal
import com.repmacro.app.data.cardioSeconds
import com.repmacro.app.data.minutesText
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.size
import com.repmacro.app.data.RecordBook
import com.repmacro.app.R
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.repmacro.app.data.CustomExercise
import com.repmacro.app.data.Muscle
import com.repmacro.app.data.MyWorkout
import com.repmacro.app.data.Volume
import com.repmacro.app.data.Workout
import com.repmacro.app.data.fmtInt
import com.repmacro.app.data.kgTo
import com.repmacro.app.data.lastDays
import com.repmacro.app.data.muscleSets

fun count(n: Int, one: String, many: String = one + "s") = "$n ${if (n == 1) one else many}"

fun durationText(minutes: Long) = if (minutes < 60) "$minutes min" else "${minutes / 60} h ${minutes % 60} min"

/** "3 sets, 25 min of cardio done" */
fun doneText(w: Workout) = listOfNotNull(
    count(w.setCount, "set").takeIf { w.setCount > 0 || w.cardioSeconds == 0 }, w.cardioSeconds.takeIf { it > 0 }?.let { "${minutesText(it)} min of cardio" },
).joinToString() + " done"

@Composable
fun workoutLine(w: Workout, pounds: Boolean) = listOfNotNull(
    w.minutes?.let(::durationText),
    count(w.setCount, "set").takeIf { w.setCount > 0 || w.cardioSeconds == 0 },
    w.cardioKcal.takeIf { it >= .5 }?.let { "${LocalMeasures.current.energyText(it)} from cardio" },
    w.volumeKg.takeIf { it > 0 }?.let { "${liftedText(it, pounds)} lifted" },
).joinToString("   ")

@Composable
fun WorkoutScreen(
    workouts: List<Workout>?, records: RecordBook?, pounds: Boolean, routines: List<MyWorkout>?, onStartRoutine: (MyWorkout) -> Unit, onEditRoutine: (MyWorkout) -> Unit, onNewRoutine: () -> Unit,
    onStart: () -> Unit, onOpen: (Workout) -> Unit, onRepeat: (Workout) -> Unit, onMuscles: () -> Unit, onTransfer: () -> Unit,
    ownExercises: List<CustomExercise>?, onExercises: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { ScreenTitle("Workout") }
        if (workouts == null || routines == null || ownExercises == null) return@LazyColumn
        val active = workouts.firstOrNull { it.session.endedAt == null }
        item {
            if (active == null) Button(onStart, Modifier.fillMaxWidth().heightIn(min = 54.dp)) { Text(if (routines.isEmpty()) "Start workout" else "Start an empty workout", style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center) }
            else Panel {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("In progress", style = MaterialTheme.typography.bodyMedium, color = muted)
                    Text(active.session.name, style = MaterialTheme.typography.titleLarge)
                    Text("${count(active.exercises.size, "exercise")}, ${doneText(active)}", color = muted)
                    Button({ onOpen(active) }, Modifier.fillMaxWidth().padding(top = 10.dp)) { Text("Continue workout") }
                }
            }
        }
        item { SectionTitle("My workouts", action = "Import or export", onAction = onTransfer) }
        items(routines, key = { "mine-${it.routine.id}" }) { r ->
            Panel(onClick = { onEditRoutine(r) }) {
                Row(Modifier.padding(start = 18.dp, end = 14.dp, top = 14.dp, bottom = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text(r.routine.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(
                            if (r.exercises.isEmpty()) "No exercises yet" else r.exercises.joinToString { it.name },
                            style = MaterialTheme.typography.bodySmall, color = muted, maxLines = 2, overflow = TextOverflow.Ellipsis,
                        )
                        if (r.exercises.isNotEmpty()) Text(listOfNotNull(count(r.exercises.size, "exercise"), r.setCount.takeIf { it > 0 }?.let { count(it, "set") }).joinToString("   "), style = MaterialTheme.typography.bodySmall, color = muted)
                    }
                    if (r.exercises.isEmpty()) TextButton({ onEditRoutine(r) }) { Text("Edit") }
                    else FilledTonalButton({ onStartRoutine(r) }, Modifier.semantics { contentDescription = "Start ${r.routine.title}" }) { Text("Start") }
                }
            }
        }
        item {
            if (routines.isEmpty()) Text("Put together a workout once, then start it with one tap.", Modifier.padding(start = 4.dp, end = 4.dp, bottom = 12.dp), color = muted)
            OutlinedButton(onNewRoutine, Modifier.fillMaxWidth().heightIn(min = 50.dp)) { Text("Make your own workout", textAlign = TextAlign.Center) }
        }
        item {
            Panel(onClick = onExercises) {
                Row(Modifier.padding(start = 18.dp, end = 14.dp, top = 14.dp, bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("My exercises", style = MaterialTheme.typography.titleMedium)
                        Text(if (ownExercises.isEmpty()) "Add your own strength or cardio exercises" else ownExercises.joinToString { it.name }, style = MaterialTheme.typography.bodySmall, color = muted, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null)
                }
            }
        }
        item {
            val sets = remember(workouts) { muscleSets(workouts.lastDays(7)) }
            val color = { m: Muscle -> Hue.zone(Volume.zone(sets[m] ?: 0.0)) }
            Panel(onClick = onMuscles) {
                Column(Modifier.padding(18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Muscles", style = MaterialTheme.typography.titleMedium)
                            Text("Last 7 days", style = MaterialTheme.typography.bodySmall, color = muted)
                        }
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null)
                    }
                    Row(Modifier.fillMaxWidth().height(210.dp).padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(36.dp, Alignment.CenterHorizontally)) {
                        BodyMap(Side.FRONT, color, Modifier.fillMaxHeight())
                        BodyMap(Side.BACK, color, Modifier.fillMaxHeight())
                    }
                    ZoneLegend()
                }
            }
        }
        val past = workouts.filter { it.session.endedAt != null }
        item { SectionTitle("Sessions") }
        if (past.isEmpty()) item { Text("Finished workouts show up here, ready to repeat.", Modifier.padding(horizontal = 4.dp), color = muted) }
        items(past, key = { it.session.id }) { w ->
            Panel(onClick = { onOpen(w) }) {
                Column(Modifier.padding(start = 18.dp, end = 10.dp, top = 14.dp, bottom = 14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(w.session.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${dayName(w.session.date)}   ${workoutLine(w, pounds)}", style = MaterialTheme.typography.bodySmall, color = muted)
                            records?.broken?.get(w.session.id)?.let { n ->
                                Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Icon(painterResource(R.drawable.ic_trophy), null, Modifier.size(16.dp), tint = Hue.training)
                                    Text(count(n.size, "new record"), style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                        TextButton({ onRepeat(w) }) { Text("Repeat") }
                    }
                    Spacer(Modifier.height(8.dp))
                    w.exercises.take(4).forEach { e ->
                        Text(if (e.done.isEmpty()) "Warm-up: ${e.exercise.name}" else "${e.done.size} × ${e.exercise.name}", style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    if (w.exercises.size > 4) Text("${w.exercises.size - 4} more", style = MaterialTheme.typography.bodyMedium, color = muted)
                }
            }
        }
    }
}

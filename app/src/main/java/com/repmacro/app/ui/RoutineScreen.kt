package com.repmacro.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.repmacro.app.data.MAX_SETS
import com.repmacro.app.data.MAX_WARM_UPS
import com.repmacro.app.data.MyWorkout
import com.repmacro.app.data.RoutineExercise

/** One of the user's own workouts. Every change is saved right away. */
@Composable
fun RoutineScreen(
    r: MyWorkout, onName: (String) -> Unit, onAdd: () -> Unit, onSets: (RoutineExercise, Int) -> Unit, onWarmUps: (RoutineExercise, Int) -> Unit, onMove: (RoutineExercise, Int) -> Unit,
    onRemove: (RoutineExercise) -> Unit, onDelete: () -> Unit, onBack: () -> Unit,
) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    var name by rememberSaveable { mutableStateOf(r.routine.name) }
    var menu by remember { mutableStateOf(false) }
    val list = r.exercises
    Column(Modifier.fillMaxSize().imePadding()) {
        BackBar("Edit", onBack) {
            Button(onBack, contentPadding = PaddingValues(horizontal = 18.dp)) { Text("Done") }
            Box {
                IconButton({ menu = true }) { Icon(Icons.Filled.MoreVert, "Workout options") }
                DropdownMenu(menu, { menu = false }) { DropdownMenuItem({ Text("Remove workout") }, { menu = false; onDelete() }) }
            }
        }
        val reorder = rememberReorder(list.map { it.id })
        val move = { id: Long, by: Int -> list.find { it.id == id }?.let { onMove(it, by) }; Unit }
        LazyColumn(Modifier.weight(1f), reorder.list, contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                TextField(
                    name, { name = it.take(60); onName(name.trim()) }, Modifier.fillMaxWidth(), label = { Text("Name") }, placeholder = { Text("Push day, legs, ...") },
                    singleLine = true, shape = FieldShape, colors = fieldColors(),
                )
            }
            items(reorder.order, key = { it }) { id ->
                val e = list.find { it.id == id } ?: return@items
                DragRow(reorder, id) { RoutineRow(e, id == reorder.order.first(), id == reorder.order.last(), onSets, onWarmUps, onMove, onRemove) { DragBar(reorder, id, e.name, move) } }
            }
            item {
                if (list.isEmpty()) Text("Add the exercises you want to do. You fill in weight and reps when you start the workout.", Modifier.padding(horizontal = 4.dp, vertical = 12.dp), color = muted)
                OutlinedButton(onAdd, Modifier.fillMaxWidth().heightIn(min = 50.dp)) { Text("Add exercise") }
            }
        }
    }
}

@Composable
private fun RoutineRow(e: RoutineExercise, first: Boolean, last: Boolean, onSets: (RoutineExercise, Int) -> Unit, onWarmUps: (RoutineExercise, Int) -> Unit, onMove: (RoutineExercise, Int) -> Unit, onRemove: (RoutineExercise) -> Unit, dragBar: @Composable BoxScope.() -> Unit) {
    val movable = !first || !last
    var menu by remember { mutableStateOf(false) }
    Panel { Box {
        Column(Modifier.padding(start = if (movable) DragBarWidth + 10.dp else 14.dp, end = 6.dp, top = 12.dp, bottom = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                e.primaryMuscles.firstOrNull()?.let {
                    MuscleIcon(it, Hue.training, Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(Hue.inset))
                }
                Column(Modifier.weight(1f)) {
                    Text(e.name, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(
                        muscleLine(e.primaryMuscles, e.secondaryMuscles), style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
                Box {
                    IconButton({ menu = true }) { Icon(Icons.Filled.MoreVert, "Options for ${e.name}") }
                    DropdownMenu(menu, { menu = false }) {
                        if (!first) DropdownMenuItem({ Text("Move up") }, { menu = false; onMove(e, -1) })
                        if (!last) DropdownMenuItem({ Text("Move down") }, { menu = false; onMove(e, 1) })
                        DropdownMenuItem({ Text("Remove exercise") }, { menu = false; onRemove(e) })
                    }
                }
            }
            FlowRow(Modifier.fillMaxWidth().padding(top = 6.dp, end = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Stepper(if (e.warmUps == 0) "No warm-up" else "${e.warmUps} warm-up", e.warmUps, 0..MAX_WARM_UPS, "One warm-up set less of ${e.name}", "One more warm-up set of ${e.name}") { onWarmUps(e, it) }
                Stepper(count(e.sets, "set"), e.sets, 1..MAX_SETS, "One set less of ${e.name}", "One more set of ${e.name}") { onSets(e, it) }
            }
        }
        if (movable) dragBar()
    } }
}

@Composable
private fun Stepper(text: String, value: Int, range: IntRange, less: String, more: String, onChange: (Int) -> Unit) = Row(verticalAlignment = Alignment.CenterVertically) {
    FilledTonalIconButton({ onChange(-1) }, enabled = value > range.first) {
        Text("−", Modifier.clearAndSetSemantics { contentDescription = less }, style = MaterialTheme.typography.titleLarge)
    }
    Text(text, Modifier.widthIn(min = 64.dp).padding(horizontal = 4.dp), textAlign = TextAlign.Center, style = MaterialTheme.typography.titleSmall)
    FilledTonalIconButton({ onChange(1) }, enabled = value < range.last) { Icon(Icons.Filled.Add, more) }
}

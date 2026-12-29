package com.macrolog.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import com.macrolog.app.data.MAX_SETS
import com.macrolog.app.data.MyWorkout
import com.macrolog.app.data.RoutineExercise

/** One of the user's own workouts. Every change is saved right away. */
@Composable
fun RoutineScreen(
    r: MyWorkout, onName: (String) -> Unit, onAdd: () -> Unit, onSets: (RoutineExercise, Int) -> Unit, onMove: (RoutineExercise, Int) -> Unit,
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
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                TextField(
                    name, { name = it.take(60); onName(name.trim()) }, Modifier.fillMaxWidth(), label = { Text("Name") }, placeholder = { Text("Push day, legs, ...") },
                    singleLine = true, shape = FieldShape, colors = fieldColors(),
                )
            }
            items(list, key = { it.id }) { e ->
                RoutineRow(e, e == list.first(), e == list.last(), onSets, onMove, onRemove)
            }
            item {
                if (list.isEmpty()) Text("Add the exercises you want to do. You fill in weight and reps when you start the workout.", Modifier.padding(horizontal = 4.dp, vertical = 12.dp), color = muted)
                OutlinedButton(onAdd, Modifier.fillMaxWidth().heightIn(min = 50.dp)) { Text("Add exercise") }
            }
        }
    }
}

@Composable
private fun RoutineRow(e: RoutineExercise, first: Boolean, last: Boolean, onSets: (RoutineExercise, Int) -> Unit, onMove: (RoutineExercise, Int) -> Unit, onRemove: (RoutineExercise) -> Unit) {
    var menu by remember { mutableStateOf(false) }
    Panel {
        Column(Modifier.padding(start = 14.dp, end = 6.dp, top = 12.dp, bottom = 10.dp)) {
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
            Row(Modifier.fillMaxWidth().padding(top = 6.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End)) {
                FilledTonalIconButton({ onSets(e, -1) }, enabled = e.sets > 1) {
                    Text("−", Modifier.clearAndSetSemantics { contentDescription = "One set less of ${e.name}" }, style = MaterialTheme.typography.titleLarge)
                }
                Text(count(e.sets, "set"), Modifier.widthIn(min = 64.dp), textAlign = TextAlign.Center, style = MaterialTheme.typography.titleSmall)
                FilledTonalIconButton({ onSets(e, 1) }, enabled = e.sets < MAX_SETS) { Icon(Icons.Filled.Add, "One more set of ${e.name}") }
            }
        }
    }
}

package com.repmacro.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.repmacro.app.data.CustomExercise
import com.repmacro.app.data.Exercise
import com.repmacro.app.data.Muscle
import com.repmacro.app.data.MuscleGroup

fun muscleLine(primary: List<Muscle>, secondary: List<Muscle>) =
    primary.joinToString { it.label } + if (secondary.isEmpty()) "" else ", helped by " + secondary.joinToString { it.label.lowercase() }

@Composable
fun ExercisePicker(
    query: String, group: MuscleGroup?, found: List<Exercise>?, onQuery: (String) -> Unit, onGroup: (MuscleGroup?) -> Unit,
    onPick: (Exercise) -> Unit, onCreate: () -> Unit, onForget: (Exercise) -> Unit, onBack: () -> Unit,
) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Column(Modifier.fillMaxSize().imePadding()) {
        BackBar("Add exercise", onBack)
        TextField(
            query, onQuery, Modifier.fillMaxWidth().padding(horizontal = 16.dp), placeholder = { Text("Search exercises") },
            leadingIcon = { Icon(Icons.Filled.Search, null) },
            trailingIcon = if (query.isEmpty()) null else ({ IconButton({ onQuery("") }) { Icon(Icons.Filled.Clear, "Clear") } }),
            singleLine = true, shape = FieldShape, colors = fieldColors(),
        )
        Pills(listOf(null) + MuscleGroup.entries, group, { it?.label ?: "All muscles" }, onGroup, Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
        val list = rememberLazyListState()
        // New results always start at the top.
        LaunchedEffect(found) { list.scrollToItem(0) }
        LazyColumn(state = list, contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp)) {
            if (found == null) return@LazyColumn
            items(found, key = { it.key }) { x ->
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable { onPick(x) }.padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    MuscleIcon(x.primary.first(), Hue.training, Modifier.size(50.dp).clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.surfaceContainerLowest))
                    Column(Modifier.weight(1f)) {
                        Text(x.name, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(
                            listOf(x.primary.joinToString { it.label }, x.equipment).filter { it.isNotBlank() }.joinToString("   "),
                            style = MaterialTheme.typography.bodySmall, color = muted, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (x.key.startsWith("custom-")) IconButton({ onForget(x) }) { Icon(Icons.Filled.Delete, "Remove ${x.name} from the list") }
                }
            }
            item {
                if (found.isEmpty()) Text("No exercise matches. You can add your own.", Modifier.padding(vertical = 12.dp), color = muted)
                OutlinedButton(onCreate, Modifier.fillMaxWidth().padding(top = 8.dp)) { Text("Create your own exercise") }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NewExerciseScreen(startName: String, onSave: (CustomExercise) -> Unit, onBack: () -> Unit) {
    var name by remember { mutableStateOf(startName) }
    var main by remember { mutableStateOf(emptyList<Muscle>()) }
    var helpers by remember { mutableStateOf(emptyList<Muscle>()) }
    Column(Modifier.fillMaxSize().imePadding()) {
        BackBar("New exercise", onBack)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            TextField(name, { name = it.take(80) }, Modifier.fillMaxWidth(), label = { Text("Name") }, singleLine = true, shape = FieldShape, colors = fieldColors())
            SectionTitle("Mainly works")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Muscle.entries.forEach { m -> Pill(m.label, m in main) { main = if (m in main) main - m else main + m; helpers = helpers - m } }
            }
            SectionTitle("Also helps (optional)")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Muscle.entries.filter { it !in main }.forEach { m -> Pill(m.label, m in helpers) { helpers = if (m in helpers) helpers - m else helpers + m } }
            }
        }
        Button(
            { onSave(CustomExercise(name = name.trim(), equipment = "", primaryMuscles = main, secondaryMuscles = helpers)) },
            Modifier.fillMaxWidth().padding(16.dp).height(50.dp), enabled = name.isNotBlank() && main.isNotEmpty(),
        ) { Text("Save and add") }
    }
}

package com.repmacro.app.ui

import com.repmacro.app.data.Cardio
import com.repmacro.app.data.Effort
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Star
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

/** The parts of its main muscle that it trains, or a heart for cardio. */
@Composable
fun ExerciseIcon(primary: List<Muscle>, cardio: Boolean, size: Dp, background: Color) {
    val m = Modifier.size(size).clip(RoundedCornerShape(size * .28f)).background(background)
    val muscle = primary.firstOrNull()
    if (cardio || muscle == null) Box(m, contentAlignment = Alignment.Center) { Icon(if (cardio) Icons.Filled.Favorite else Icons.Filled.Star, null, Modifier.size(size * .5f), tint = Hue.training) }
    else MuscleIcon(primary.filter { it.whole == muscle.whole }, Hue.training, m)
}

fun muscleLine(primary: List<Muscle>, secondary: List<Muscle>) =
    if (primary.isEmpty()) "Cardio" else Muscle.names(primary) + if (secondary.isEmpty()) "" else ", helped by " + Muscle.names(secondary).lowercase()

@Composable
fun ExercisePicker(
    query: String, group: MuscleGroup?, cardio: Boolean, found: List<Exercise>?, onQuery: (String) -> Unit, onFilter: (MuscleGroup?, cardio: Boolean) -> Unit,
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
        val filters = listOf(null to false) + MuscleGroup.entries.map { it to false } + (null to true)
        Pills(filters, group to cardio, { (g, c) -> if (c) "Cardio" else g?.label ?: "All" }, { (g, c) -> onFilter(g, c) }, Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
        val list = rememberLazyListState()
        // New results always start at the top.
        LaunchedEffect(found) { list.scrollToItem(0) }
        LazyColumn(state = list, contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp)) {
            if (found == null) return@LazyColumn
            // At the top: nobody scrolls past a thousand exercises to find it.
            item {
                if (found.isEmpty()) Text("No exercise matches. You can add your own.", Modifier.padding(vertical = 12.dp), color = muted)
                OutlinedButton(onCreate, Modifier.fillMaxWidth().padding(bottom = 6.dp)) { Text(if (cardio) "Create your own cardio exercise" else "Create your own exercise") }
            }
            items(found, key = { it.key }) { x ->
                ExerciseRow(x, { onPick(x) }, { onForget(x) })
            }
        }
    }
}

@Composable
private fun ExerciseRow(x: Exercise, onClick: () -> Unit, onForget: () -> Unit) = Row(
    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick).padding(vertical = 8.dp),
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
) {
    ExerciseIcon(x.primary, x.cardio != null, 50.dp, MaterialTheme.colorScheme.surfaceContainerLowest)
    Column(Modifier.weight(1f)) {
        Text(x.name, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(
            listOf(if (x.cardio != null) "Cardio" else Muscle.names(x.primary), x.equipment).filter { it.isNotBlank() }.joinToString("   "),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }
    if (x.own) IconButton(onForget) { Icon(Icons.Filled.Delete, "Remove ${x.name} from the list") }
}

@Composable
fun MyExercisesScreen(own: List<CustomExercise>?, onEdit: (CustomExercise) -> Unit, onNew: () -> Unit, onForget: (Exercise) -> Unit, onBack: () -> Unit) = Column(Modifier.fillMaxSize()) {
    BackBar("My exercises", onBack)
    LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 12.dp)) {
        if (own == null) return@LazyColumn
        item {
            Text(
                if (own.isEmpty()) "Your own strength and cardio exercises show up here." else "Tap one to change it. When you add an exercise to a workout, these come first.",
                Modifier.padding(horizontal = 4.dp, vertical = 8.dp), color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        items(own, key = { it.id }) { c -> val x = c.toExercise(); ExerciseRow(x, { onEdit(c) }, { onForget(x) }) }
    }
    Button(onNew, Modifier.fillMaxWidth().padding(16.dp).height(50.dp)) { Text("Add your own exercise") }
}

/** Picks whole muscles. The ones that have parts then show those, all chosen to begin with. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MusclePicker(chosen: List<Muscle>, from: List<Muscle>, onChange: (List<Muscle>) -> Unit) {
    fun set(all: List<Muscle>, on: Boolean) = onChange(Muscle.entries.filter { if (it in all) on else it in chosen })
    val wholes = from.groupBy { it.whole }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        wholes.forEach { (w, parts) -> val on = parts.any { it in chosen }; Pill(w.label, on) { set(parts, !on) } }
    }
    wholes.filter { (w, parts) -> w.parts.size > 1 && parts.any { it in chosen } }.forEach { (w, parts) ->
        Text("Which part of the ${w.label.lowercase()}?", Modifier.padding(start = 4.dp, top = 8.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { parts.forEach { m -> Pill(m.part, m in chosen) { set(listOf(m), m !in chosen) } } }
    }
}

@Composable
fun NewExerciseScreen(startName: String, startCardio: Boolean, edit: CustomExercise?, save: String, onSave: (CustomExercise) -> Unit, onBack: () -> Unit) {
    var name by remember { mutableStateOf(edit?.name ?: startName) }
    var equipment by remember { mutableStateOf(edit?.equipment.orEmpty()) }
    var main by remember { mutableStateOf(edit?.primaryMuscles.orEmpty()) }
    var helpers by remember { mutableStateOf(edit?.secondaryMuscles.orEmpty()) }
    var cardio by remember { mutableStateOf(if (edit == null) startCardio else edit.cardio != null) }
    // One from someone else's file can be in between these. It then stays as it is until another is chosen.
    var effort by remember { mutableStateOf(if (edit?.cardio == null) Effort.MODERATE else Effort.entries.find { it.met == edit.cardio.met }) }
    Column(Modifier.fillMaxSize().imePadding()) {
        BackBar(if (edit == null) "New exercise" else "Edit exercise", onBack)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            TextField(name, { name = it.take(80) }, Modifier.fillMaxWidth(), label = { Text("Name") }, singleLine = true, shape = FieldShape, colors = fieldColors())
            TextField(equipment, { equipment = it.take(60) }, Modifier.fillMaxWidth().padding(top = 12.dp), label = { Text("Equipment (optional)") }, singleLine = true, shape = FieldShape, colors = fieldColors())
            if (edit == null) Segments(listOf(false, true), cardio, { if (it) "Cardio" else "Strength" }, { cardio = it }, Modifier.fillMaxWidth().padding(top = 16.dp))
            if (cardio) {
                SectionTitle("How hard is it?")
                Pills<Effort?>(Effort.entries, effort, { it!!.label }, { effort = it })
                Text(
                    "This is used to estimate the calories. Easy is like a walk, moderate like steady rowing, hard like a slow run. You can always type the calories yourself.",
                    Modifier.padding(horizontal = 4.dp, vertical = 12.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                return@Column
            }
            SectionTitle("Mainly works")
            MusclePicker(main, Muscle.entries) { main = it; helpers = helpers - it.toSet() }
            SectionTitle("Also helps (optional)")
            MusclePicker(helpers, Muscle.entries - main.toSet()) { helpers = it }
        }
        Button(
            {
                val c = if (!cardio) null else effort?.let { edit?.cardio?.copy(met = it.met) ?: Cardio(it.met) } ?: edit?.cardio
                onSave(CustomExercise(edit?.id ?: 0, name.trim(), equipment.trim(), if (cardio) emptyList() else main, if (cardio) emptyList() else helpers, c))
            },
            Modifier.fillMaxWidth().padding(16.dp).height(50.dp), enabled = name.isNotBlank() && (cardio || main.isNotEmpty()),
        ) { Text(save) }
    }
}

package com.repmacro.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.repmacro.app.data.Added
import com.repmacro.app.data.TrainingFile
import java.time.LocalDate

fun exportName(day: LocalDate = LocalDate.now()) = "RepMacro-workouts-$day.json"

fun addedText(a: Added) = listOfNotNull(
    a.exercises.takeIf { it > 0 }?.let { count(it, "exercise") },
    a.workouts.takeIf { it > 0 }?.let { count(it, "workout") },
    a.sessions.takeIf { it > 0 }?.let { count(it, "past session") },
).joinToString().ifEmpty { "nothing new" }

/** Own exercises, own workouts and past sessions, to a file and back. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TransferScreen(
    mine: TrainingFile?, picked: Pair<TrainingFile, Added>?,
    onSave: (TrainingFile) -> Unit, onShare: (TrainingFile) -> Unit, onPick: () -> Unit, onImport: (TrainingFile) -> Unit, onForget: () -> Unit, onBack: () -> Unit,
) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    var exercises by rememberSaveable { mutableStateOf(true) }
    var workouts by rememberSaveable { mutableStateOf(true) }
    var sessions by rememberSaveable { mutableStateOf(true) }
    Column(Modifier.fillMaxSize()) {
        BackBar("Import or export", onBack)
        Column(Modifier.verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 24.dp)) {
            SectionTitle("Import")
            Panel {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (picked == null) {
                        Text("Pick a file that was exported from RepMacro, on this phone or another one.")
                        Button(onPick) { Text("Choose a file") }
                    } else {
                        val (file, new) = picked
                        Text(if (new.none) "Everything in this file is already here" else "New in this file: ${addedText(new)}", style = MaterialTheme.typography.titleMedium)
                        val old = Added(file.exercises.size - new.exercises, file.workouts.size - new.workouts, file.sessions.size - new.sessions)
                        if (!new.none && !old.none) Text("Already here, so left out: ${addedText(old)}", color = muted)
                        if (new.sessions > 0) Text("Past sessions count in your history and muscle overview. If the file is someone else's, you may not want them.", style = MaterialTheme.typography.bodySmall, color = muted)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (!new.none) Button({ onImport(file) }) { Text(if (new.sessions > 0 && new.exercises + new.workouts > 0) "Import all" else "Import") }
                            if (new.sessions > 0 && new.exercises + new.workouts > 0) OutlinedButton({ onImport(file.only(true, true, false)) }) { Text("Without past sessions") }
                            TextButton(onForget) { Text(if (new.none) "OK" else "Cancel") }
                        }
                    }
                }
            }
            SectionTitle("Export")
            Panel {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (mine == null) return@Column
                    if (mine.isEmpty) return@Column Text("Nothing to export yet. Exercises and workouts you make show up here.", color = muted)
                    if (mine.exercises.isNotEmpty()) Toggle("My exercises", count(mine.exercises.size, "exercise"), exercises) { exercises = it }
                    if (mine.workouts.isNotEmpty()) Toggle("My workouts", count(mine.workouts.size, "workout"), workouts) { workouts = it }
                    if (mine.sessions.isNotEmpty()) Toggle("Past sessions", "${count(mine.sessions.size, "session")} with weights and reps", sessions) { sessions = it }
                    val file = mine.only(exercises, workouts, sessions)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button({ onSave(file) }, enabled = !file.isEmpty) { Text("Save to a file") }
                        OutlinedButton({ onShare(file) }, enabled = !file.isEmpty) { Text("Share") }
                    }
                }
            }
            Text(
                "Exercises you made come along when an exported workout uses them. Importing never changes or removes anything you already have.",
                Modifier.padding(start = 4.dp, end = 4.dp, top = 12.dp), style = MaterialTheme.typography.bodySmall, color = muted,
            )
        }
    }
}

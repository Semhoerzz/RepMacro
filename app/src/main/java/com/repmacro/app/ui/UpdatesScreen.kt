package com.repmacro.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.repmacro.app.data.Release
import com.repmacro.app.data.UpdateState
import java.util.Locale

/** One line for Settings. */
fun updateLine(version: String, s: UpdateState) = if (s.found != null) "Version ${s.found.version} is available" else "Version $version"

/** What's new and the button to get it. [onLater] is null where the card can't be put away. */
@Composable
fun UpdatePanel(r: Release, s: UpdateState, onUpdate: () -> Unit, onLater: (() -> Unit)?, modifier: Modifier = Modifier) = Panel(modifier) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("RepMacro ${r.version} is available", style = MaterialTheme.typography.titleMedium)
        if (r.notes.isNotEmpty()) Text(r.notes.joinToString("\n") { "•  $it" }, style = MaterialTheme.typography.bodyMedium, color = muted)
        if (s.problem != null) Text(s.problem, color = MaterialTheme.colorScheme.error)
        if (s.progress != null) {
            Text("Downloading, ${(s.progress * 100).toInt()}%", style = MaterialTheme.typography.bodyMedium)
            LinearProgressIndicator({ s.progress }, Modifier.fillMaxWidth())
        } else FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onUpdate) { Text(if (s.ready) "Install" else "Update (${String.format(Locale.getDefault(), "%.1f", r.size / 1e6)} MB)") }
            if (onLater != null) TextButton(onLater) { Text("Later") }
        }
    }
}

@Composable
fun UpdatesScreen(version: String, s: UpdateState, auto: Boolean, onAuto: (Boolean) -> Unit, onCheck: () -> Unit, onUpdate: () -> Unit, onBack: () -> Unit) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Column(Modifier.fillMaxSize()) {
        BackBar("App updates", onBack)
        Column(Modifier.verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (s.found != null) UpdatePanel(s.found, s, onUpdate, null)
            Panel {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("You have version $version", style = MaterialTheme.typography.titleMedium)
                    when {
                        s.checking -> Text("Checking…", color = muted)
                        s.found != null -> {}
                        s.problem != null -> Text(s.problem, color = MaterialTheme.colorScheme.error)
                        s.checked -> Text("That's the newest one.", color = muted)
                    }
                    OutlinedButton(onCheck, enabled = !s.checking && s.progress == null) { Text("Check now") }
                }
            }
            Panel { Column(Modifier.padding(18.dp)) { Toggle("Check automatically", "Once a day, when you open the app.", auto, onAuto) } }
            Text(
                "Updating keeps your diary, workouts and settings. Android asks you to confirm, and the first time also whether RepMacro may install apps.\n\n" +
                    "Checking only reads a public page on GitHub. Nothing about you is sent.",
                Modifier.padding(horizontal = 4.dp), style = MaterialTheme.typography.bodySmall, color = muted,
            )
        }
    }
}

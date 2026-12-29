package com.macrolog.app.ui

import android.os.Build
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.macrolog.app.data.Prefs
import com.macrolog.app.data.Reminder
import com.macrolog.app.data.ReminderPref
import com.macrolog.app.notify.LiveWorkout
import java.time.DayOfWeek
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RemindersScreen(
    prefs: Prefs, allowed: Boolean, onWorkout: (Boolean) -> Unit, onChange: (Reminder, ReminderPref) -> Unit, onDays: (Set<DayOfWeek>) -> Unit,
    onAllow: () -> Unit, onLive: () -> Unit, onBack: () -> Unit,
) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val is24 = android.text.format.DateFormat.is24HourFormat(LocalContext.current)
    var picking by remember { mutableStateOf<Reminder?>(null) }
    Column(Modifier.fillMaxSize()) {
        BackBar("Notifications", onBack)
        Column(Modifier.verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (!allowed && (prefs.liveWorkout || prefs.reminders.values.any { it.on })) Panel {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Android is blocking notifications from MacroLog, so nothing on this page can show up.")
                    Button(onAllow) { Text("Allow notifications") }
                }
            }
            Panel {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Toggle("Workout in progress", "Time, next set and rest countdown while you train, also on the lock screen.", prefs.liveWorkout, onWorkout)
                    if (prefs.liveWorkout && LiveWorkout.supported) {
                        val blocked = LiveWorkout.blocked(LocalContext.current)
                        // Samsung keeps a list of apps; the switch for all others is in its developer options.
                        if (Build.MANUFACTURER.equals("samsung", true)) Text(
                            "For the Now Bar pop-up, Samsung also needs this once: Settings > About phone > Software information, tap Build number seven times, " +
                                "then Settings > Developer options > Live notifications for all apps.",
                            style = MaterialTheme.typography.bodySmall, color = muted,
                        )
                        if (blocked) {
                            Text("Live notifications are switched off for MacroLog.", style = MaterialTheme.typography.bodySmall, color = muted)
                            OutlinedButton(onLive) { Text("Open settings") }
                        }
                    }
                }
            }
            Text("Reminders", Modifier.padding(start = 4.dp, top = 8.dp), style = MaterialTheme.typography.titleMedium)
            Panel {
                Reminder.entries.forEach { r ->
                    val p = prefs.reminders.getValue(r)
                    Row(Modifier.padding(horizontal = 18.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(r.label, style = MaterialTheme.typography.titleSmall)
                            Text(r.detail, style = MaterialTheme.typography.bodySmall, color = muted)
                        }
                        val time = LocalTime.of(p.minute / 60, p.minute % 60).format(DateTimeFormatter.ofPattern(if (is24) "HH:mm" else "h:mm a"))
                        TextButton({ picking = r }) { Text(time, color = if (p.on) MaterialTheme.colorScheme.onSurface else muted) }
                        SlideSwitch(p.on, { onChange(r, p.copy(on = it)) }, Modifier.semantics { contentDescription = "${r.label} reminder" })
                    }
                    if (r == Reminder.WORKOUT && p.on) Column(Modifier.padding(start = 18.dp, end = 18.dp, bottom = 14.dp)) {
                        Text("Training days", Modifier.padding(bottom = 4.dp), style = MaterialTheme.typography.bodySmall, color = muted)
                        MultiPills(DayOfWeek.entries, prefs.trainingDays, { it.getDisplayName(TextStyle.SHORT, Locale.getDefault()) }) { d ->
                            onDays(if (d in prefs.trainingDays) prefs.trainingDays - d else prefs.trainingDays + d)
                        }
                    }
                    if (r != Reminder.entries.last()) HorizontalDivider(Modifier.padding(horizontal = 18.dp), color = MaterialTheme.colorScheme.outlineVariant)
                }
            }
            Text(
                "The rest timer also sends a notification if you leave the app between sets. Its length is in Settings.\n\n" +
                    "If reminders stop arriving on a Samsung phone, add MacroLog to Settings > Battery > Background usage limits > Never sleeping apps.",
                Modifier.padding(horizontal = 4.dp), style = MaterialTheme.typography.bodySmall, color = muted,
            )
        }
    }
    picking?.let { r ->
        val p = prefs.reminders.getValue(r)
        val state = rememberTimePickerState(p.minute / 60, p.minute % 60, is24)
        AlertDialog(
            { picking = null }, title = { Text(r.label) }, text = { TimeInput(state) },
            confirmButton = { TextButton({ onChange(r, p.copy(minute = state.hour * 60 + state.minute)); picking = null }) { Text("Set time") } },
            dismissButton = { TextButton({ picking = null }) { Text("Cancel") } },
        )
    }
}

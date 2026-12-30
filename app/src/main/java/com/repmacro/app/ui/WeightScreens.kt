package com.repmacro.app.ui

import com.repmacro.app.data.Prefs
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.repmacro.app.data.BODY_KG
import com.repmacro.app.data.BodyUnit
import com.repmacro.app.data.Measures
import com.repmacro.app.data.Profile
import com.repmacro.app.data.Reading
import com.repmacro.app.data.WeighIn
import com.repmacro.app.data.fmt
import com.repmacro.app.data.parseNutrient
import com.repmacro.app.data.toWeighIn
import com.repmacro.app.scale.ScaleProblem
import com.repmacro.app.scale.ScaleState
import com.repmacro.app.scale.ScaleStep
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit

@Composable
fun WeightScreen(
    weighIns: List<WeighIn>?, prefs: Prefs, onAdd: () -> Unit, onScale: () -> Unit, onOpen: (WeighIn) -> Unit, onGoal: () -> Unit, onRemind: () -> Unit, onBack: () -> Unit,
) = Column(Modifier.fillMaxSize()) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val m = prefs.measures
    BackBar("Weight", onBack)
    LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        val all = weighIns.orEmpty()
        if (all.size > 1) item { Panel { WeightChart(all, m, Modifier.padding(18.dp), prefs.profile.target) } }
        item { WeighButtons(onAdd, onScale) }
        if (weighIns != null) item { Panel { Column(Modifier.padding(18.dp)) { GoalStatus(prefs, all, onGoal, onRemind) } } }
        if (weighIns != null && all.isEmpty()) item { Text("No weigh-ins yet.", Modifier.padding(4.dp), color = muted) }
        items(all.indices.toList(), key = { all[it].id }) { i ->
            val w = all[i]
            Panel(Modifier.animateItem(), onClick = { onOpen(w) }) {
                Row(Modifier.padding(horizontal = 18.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(dayName(w.date), style = MaterialTheme.typography.titleSmall)
                        listOfNotNull(w.fat?.let { "${fmt(it)}% fat" }, w.source.ifBlank { null }).takeIf { it.isNotEmpty() }?.let { Text(it.joinToString("   "), style = MaterialTheme.typography.bodySmall, color = muted) }
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(m.weighText(w.kg), style = MaterialTheme.typography.titleMedium)
                        all.getOrNull(i + 1)?.let { Text(m.changeSigned(w.kg - it.kg), style = MaterialTheme.typography.bodySmall, color = muted) }
                    }
                }
            }
        }
    }
}

/** Typing in a weigh-in, or changing one. What came from another app can only be looked at or removed. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WeighInScreen(w: WeighIn?, suggestion: Double?, m: Measures, onSave: (WeighIn) -> Unit, onDelete: (WeighIn) -> Unit, onBack: () -> Unit) {
    val stone = m.body == BodyUnit.STONE
    val start = w?.kg?.let(m::bodyNumber)
    val faint = suggestion?.let(m::bodyNumber)
    // Stone keeps the pounds apart.
    var a by remember { mutableStateOf(start?.let { if (stone) "${(it / 14).toInt()}" else fmt(it) } ?: "") }
    var b by remember { mutableStateOf(start?.let { if (stone) fmt(tenth(it % 14)) else null } ?: "") }
    var fat by remember { mutableStateOf(w?.fat?.let(::fmt) ?: "") }
    var date by remember { mutableStateOf(w?.date ?: LocalDate.now()) }
    var picking by remember { mutableStateOf(false) }
    val shown = if (stone) parseNutrient(a)?.let { it * 14 + (parseNutrient(b) ?: 0.0) } else parseNutrient(a)
    // Saving without touching the number must not round it.
    val kg = (if (w != null && shown == start?.let { if (stone) (it / 14).toInt() * 14 + tenth(it % 14) else it }) w.kg else shown?.let(m::bodyKg))?.takeIf { it in BODY_KG }
    val share = parseNutrient(fat)
    val badFat = fat.isNotBlank() && (share == null || share !in 2.0..75.0)
    val locked = w?.imported == true
    fun save() {
        if (kg == null || badFat) return
        val zone = ZoneId.systemDefault()
        val at = if (w == null && date == LocalDate.now()) System.currentTimeMillis()
        else if (w != null) Instant.ofEpochMilli(w.at).atZone(zone).plusDays(ChronoUnit.DAYS.between(w.date, date)).toInstant().toEpochMilli()
        else date.atTime(8, 0).atZone(zone).toInstant().toEpochMilli()
        // Shares that belonged to another weight no longer fit.
        onSave((w ?: WeighIn(at = at, kg = kg)).let { it.copy(at = minOf(at, System.currentTimeMillis()), kg = kg, fat = share, water = it.water.takeIf { _ -> kg == w?.kg }, muscle = it.muscle.takeIf { _ -> kg == w?.kg }) })
    }
    Column(Modifier.fillMaxSize().imePadding()) {
        BackBar(if (w == null) "Add weight" else "Weigh-in", onBack) { if (w != null) TextButton({ onDelete(w) }) { Text("Delete") } }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            if (locked) Panel { StatGrid(listOfNotNull("Weight" to m.weighText(w.kg), "Date" to dayName(w.date), w.fat?.let { "Body fat" to "${fmt(it)}%" }, "From" to w.source), Modifier.padding(18.dp)) }
            else {
                val bad = if (a.length >= 2 && kg == null) "Check the weight" else null
                val hint = faint?.let { "Last time ${m.weighText(suggestion)}" }
                if (stone) Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    NumberField("Weight", a, { a = it }, Modifier.weight(1f), "st", bad); NumberField("Pounds", b, { b = it }, Modifier.weight(1f), "lb")
                } else NumberField("Weight", a, { a = it }, suffix = m.body.symbol, error = bad)
                if (hint != null && w == null) Text(hint, Modifier.padding(horizontal = 4.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                NumberField("Body fat (optional)", fat, { fat = it }, suffix = "%", error = if (badFat && fat.length > 1) "Use 2 to 75" else null, last = true, onDone = ::save)
                Panel(onClick = { picking = true }) {
                    Row(Modifier.padding(18.dp)) {
                        Text("Date", Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(dayName(date), style = MaterialTheme.typography.titleSmall)
                    }
                }
            }
            listOfNotNull(w?.water?.let { "Water" to "${fmt(it)}%" }, w?.muscle?.let { "Muscle" to "${fmt(it)}%" }).takeIf { it.isNotEmpty() }?.let { Panel { StatGrid(it, Modifier.padding(18.dp)) } }
            if (w != null && !locked && w.source.isNotBlank()) Text("Measured by ${w.source}", Modifier.padding(horizontal = 4.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (!locked) Button(::save, Modifier.fillMaxWidth().padding(16.dp).heightIn(min = 50.dp), enabled = kg != null && !badFat) { Text("Save") }
    }
    if (picking) {
        val state = rememberDatePickerState(date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
        DatePickerDialog(
            { picking = false },
            confirmButton = { TextButton({ state.selectedDateMillis?.let { date = minOf(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate(), LocalDate.now()) }; picking = false }) { Text("Choose") } },
            dismissButton = { TextButton({ picking = false }) { Text("Cancel") } },
        ) { DatePicker(state) }
    }
}

private fun tenth(v: Double) = Math.round(v * 10) / 10.0

@Composable
fun ScaleScreen(
    s: ScaleState, p: Profile, m: Measures, onStart: () -> Unit, onStop: () -> Unit, onAllow: () -> Unit, onSettings: (ScaleProblem) -> Unit,
    onSave: (WeighIn) -> Unit, onKeep: (WeighIn) -> Unit, onProfile: () -> Unit, onBack: () -> Unit,
) = Column(Modifier.fillMaxSize()) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    DisposableEffect(Unit) { onStart(); onDispose { onStop() } }
    val name = s.name.ifBlank { "Bluetooth scale" }
    BackBar("Weigh in", onBack)
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Panel {
            Column(Modifier.fillMaxWidth().padding(24.dp).semantics { liveRegion = LiveRegionMode.Polite }, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                @Composable fun say(title: String, text: String?) {
                    Text(title, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
                    if (text != null) Text(text, color = muted, textAlign = TextAlign.Center)
                }
                val r = s.result
                when {
                    r != null -> {
                        Text(m.weighText(r.kg), style = MaterialTheme.typography.displaySmall)
                        val w = remember(r, p) { r.toWeighIn(p, name, System.currentTimeMillis()) }
                        val parts = listOfNotNull(w.fat?.let { "Body fat" to "${fmt(it)}%" }, w.water?.let { "Water" to "${fmt(it)}%" }, w.muscle?.let { "Muscle" to "${fmt(it)}%" })
                        if (parts.isNotEmpty()) StatGrid(parts)
                        else if (!s.complete && s.step != ScaleStep.IDLE) Text("Stay on the scale a little longer if it also measures body fat.", color = muted, textAlign = TextAlign.Center)
                        else if (r.ohm != null || r.limbs != null) {
                            if (p.heightCm == null || p.birthYear == null || p.sex == null) { Text("For body fat, the app needs your age, sex and height.", color = muted, textAlign = TextAlign.Center); TextButton(onProfile) { Text("Add personal info") } }
                        }
                        Text("From $name", style = MaterialTheme.typography.bodySmall, color = muted)
                    }
                    s.problem != null -> {
                        when (s.problem) {
                            ScaleProblem.NO_BLUETOOTH -> say("No Bluetooth here", "This device can't connect to scales. You can type in your weight instead.")
                            ScaleProblem.NOT_ALLOWED -> say("Connect your scale", if (android.os.Build.VERSION.SDK_INT >= 31) "To find your scale, the app has to be allowed to see devices nearby." else "Android only lets an app find Bluetooth devices together with your location. The app doesn't use or store where you are.")
                            ScaleProblem.OFF -> say("Bluetooth is off", "Turn it on to find your scale.")
                            ScaleProblem.LOCATION_OFF -> say("Location is off", "This version of Android only finds Bluetooth devices while location is on. The app doesn't use or store where you are.")
                            ScaleProblem.FAILED -> say("Couldn't start looking", "Turn Bluetooth off and on, then try again.")
                        }
                        when (s.problem) {
                            ScaleProblem.NOT_ALLOWED -> Button(onAllow) { Text("Continue") }
                            ScaleProblem.OFF, ScaleProblem.LOCATION_OFF -> { Button({ onSettings(s.problem) }) { Text("Turn on") }; TextButton(onStart) { Text("Try again") } }
                            ScaleProblem.FAILED -> Button(onStart) { Text("Try again") }
                            ScaleProblem.NO_BLUETOOTH -> {}
                        }
                    }
                    s.step == ScaleStep.IDLE -> { say("Not looking for a scale", null); Button(onStart) { Text("Look again") } }
                    s.live != null -> { Text(m.weighText(s.live), style = MaterialTheme.typography.displaySmall, color = muted); Text("Stand still", color = muted) }
                    s.step == ScaleStep.CONNECTING -> say("Connecting to $name", "Stay on the scale.")
                    s.step == ScaleStep.WEIGHING -> say("Connected to $name", "Step on the scale with bare feet.")
                    else -> say("Looking for your scale", "Step on it with bare feet, so it wakes up. Close its own app first: a scale talks to one app at a time.")
                }
                if (s.step != ScaleStep.IDLE && !s.complete) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 4.dp), color = MaterialTheme.colorScheme.primary, trackColor = Hue.inset)
            }
        }
        if (s.stored.isNotEmpty()) Panel {
            Column(Modifier.padding(start = 18.dp, end = 10.dp, top = 14.dp, bottom = 8.dp)) {
                Text("Kept by the scale", style = MaterialTheme.typography.titleMedium)
                Text("Earlier weigh-ins, maybe of someone else too.", style = MaterialTheme.typography.bodySmall, color = muted)
                var kept by remember { mutableStateOf(emptySet<Reading>()) }
                s.stored.sortedByDescending { it.at }.take(10).forEach { r ->
                    val w = remember(r, p) { r.toWeighIn(p, name, System.currentTimeMillis()) }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("${dayName(w.date)}   ${m.weighText(w.kg)}", Modifier.weight(1f))
                        TextButton({ kept = kept + r; onKeep(w) }, enabled = r !in kept) { Text(if (r in kept) "Added" else "Add") }
                    }
                }
            }
        }
        if (s.result == null) Text(
            "Made for scales that use the Fitdays app and for many from Renpho, Xiaomi and OKOK, or that follow the Bluetooth standard.\n\n" +
                "Scale not found? If its own app can share with Health Connect, connect that under Settings, and its weigh-ins show up here too.",
            Modifier.padding(horizontal = 4.dp), style = MaterialTheme.typography.bodySmall, color = muted,
        ) else if (s.result.ohm != null || s.result.limbs != null) Text(
            "Body fat, water and muscle are estimates from how your body conducts a tiny current. Watch the trend rather than a single number, and don't use this with a pacemaker.",
            Modifier.padding(horizontal = 4.dp), style = MaterialTheme.typography.bodySmall, color = muted,
        )
    }
    s.result?.let { r ->
        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Button({ onSave(r.toWeighIn(p, name, System.currentTimeMillis())) }, Modifier.fillMaxWidth().heightIn(min = 50.dp), enabled = r.kg in BODY_KG) { Text("Save") }
            OutlinedButton(onStart, Modifier.fillMaxWidth()) { Text("Weigh again") }
        }
    }
}

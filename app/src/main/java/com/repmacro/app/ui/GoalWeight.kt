package com.repmacro.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.repmacro.app.data.Aim
import com.repmacro.app.data.BALANCE_MOST
import com.repmacro.app.data.BODY_KG
import com.repmacro.app.data.BodyUnit
import com.repmacro.app.data.Measures
import com.repmacro.app.data.Prefs
import com.repmacro.app.data.Profile
import com.repmacro.app.data.Reminder
import com.repmacro.app.data.ReminderPref
import com.repmacro.app.data.WeighIn
import com.repmacro.app.data.fmt
import com.repmacro.app.data.lowestGoal
import com.repmacro.app.data.parseNutrient
import com.repmacro.app.data.planFor
import com.repmacro.app.data.reached
import com.repmacro.app.data.recompShift
import com.repmacro.app.data.timeText
import com.repmacro.app.data.trend
import com.repmacro.app.data.weeksAt
import com.repmacro.app.data.weeksToGoal
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/** For building muscle and losing fat at once: which of the two comes first. */
@Composable
fun BalanceSlider(p: Profile, m: Measures, year: Int, onProfile: (Profile) -> Unit) = Panel {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        val plan = planFor(p, year)
        val shift = recompShift(p.balance)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Lose more fat", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
            Text("Gain more muscle", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, textAlign = TextAlign.End)
        }
        Slider(
            p.balance.toFloat(), { v -> v.roundToInt().let { if (it != p.balance) onProfile(p.copy(balance = it)) } }, valueRange = 0f..BALANCE_MOST.toFloat(), steps = BALANCE_MOST - 1,
            colors = SliderDefaults.colors(inactiveTrackColor = Hue.inset),
            modifier = Modifier.semantics { contentDescription = "Between losing fat and gaining muscle"; stateDescription = "${abs(shift * 100).roundToInt()}% ${if (shift < 0) "less" else "more"} than you burn" },
        )
        val side = if (shift < 0) "under" else "over"
        Text(
            if (plan == null) "You eat ${abs(shift * 100).roundToInt()}% $side what you burn."
            else if (plan.weekly == 0.0) "You eat about what you burn."
            else "You eat about ${m.energyText((abs(plan.maintenance * shift) / 10).roundToInt() * 10.0)} a day $side what you burn, so your weight ${if (plan.weekly < 0) "drops" else "rises"} by about ${m.changeText(abs(plan.weekly))} a week.",
        )
        Text(
            "This needs strength training and plenty of protein. It works best if lifting is new to you, if you're coming back to it, or if you have fat to lose. Judge it by your lifts and body fat too, not only by the scale.",
            style = MaterialTheme.typography.bodySmall, color = muted,
        )
    }
}

/** An optional weight to work towards. [onWrong] says whether what was typed can't be used. */
@Composable
fun GoalWeightField(p: Profile, m: Measures, showErrors: Boolean, onProfile: (Profile) -> Unit, onWrong: (Boolean) -> Unit) {
    val stone = m.body == BodyUnit.STONE
    val start = p.goalKg?.let(m::bodyNumber)
    fun tenth(v: Double) = (v * 10).roundToInt() / 10.0
    var a by rememberSaveable { mutableStateOf(start?.let { if (stone) "${(it / 14).toInt()}" else fmt(it) } ?: "") }
    var b by rememberSaveable { mutableStateOf(start?.let { if (stone) fmt(tenth(it % 14)) else null } ?: "") }
    var typed by rememberSaveable { mutableStateOf(false) }
    val shown = parseNutrient(a)?.let { if (stone) it * 14 + (parseNutrient(b) ?: 0.0) else it }
    // Opening the page never rounds what is stored.
    val kg = if (!typed) p.goalKg else shown?.let(m::bodyKg)
    val now = p.weightKg
    val low = p.heightCm?.let(::lowestGoal)
    val problem = when {
        a.isBlank() -> null
        kg == null || kg !in BODY_KG -> "Check this weight"
        p.aim == Aim.LOSE && now != null && kg >= now -> "Pick less than the ${m.weighText(now)} you weigh now"
        p.aim == Aim.GAIN && now != null && kg <= now -> "Pick more than the ${m.weighText(now)} you weigh now"
        low != null && kg < low - .05 && (now == null || kg < now) -> "Too low for your height. Pick ${m.weighText(low)} or more"
        else -> null
    }
    LaunchedEffect(kg, problem, typed, p.aim) {
        if (typed || problem != null) (if (problem == null) kg else null).let { if (it != p.goalKg) onProfile(p.copy(goalKg = it)) }
        if (problem != null) typed = true
        onWrong(problem != null)
    }
    val error = problem?.takeIf { showErrors || a.length >= (if (stone) 2 else 3) }
    if (stone) Pair2(
        { NumberField("Goal weight", a, { a = it; typed = true }, it, "st", error) },
        { NumberField("Pounds", b, { b = it; typed = true }, it, "lb", last = true) },
    ) else NumberField("Goal weight (optional)", a, { a = it; typed = true }, suffix = m.body.symbol, error = error, last = true)
}

/** How long the plan takes to get to the goal weight, and what that rests on. */
fun planTime(p: Profile, m: Measures, today: LocalDate): Pair<String, String?> {
    val plan = planFor(p, today.year) ?: return "How long will it take?" to "Fill in your personal info, how active you are and what you want to do, and it shows here."
    val weeks = weeksToGoal(p, today.year)
    val pace = "about ${m.changeText(abs(plan.weekly))} a week"
    return when {
        weeks == 0 -> "You're at your goal weight" to null
        weeks != null -> timeText(weeks, today) to "If you change by $pace, as planned. It's an estimate: your body, your days and the scale all vary."
        plan.note != null -> "No date for this goal" to plan.note
        p.aim == Aim.RECOMP && (plan.weekly < 0) != (p.target!! < p.weightKg!!) -> "This goes the other way" to "With the slider here your weight ${if (plan.weekly < 0) "drops" else "rises"}, away from your goal weight. Move it toward ${if (plan.weekly < 0) "gaining muscle" else "losing fat"}."
        else -> "More than four years" to "At $pace. A faster pace or a closer goal gives you something to look forward to."
    }
}

/** Asks for the same moment every week. */
@Composable
fun WeighReminder(prefs: Prefs, onChange: (ReminderPref) -> Unit, onDay: (DayOfWeek) -> Unit) = Panel {
    val r = prefs.reminders.getValue(Reminder.WEIGH_IN)
    var picking by remember { mutableStateOf(false) }
    Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Toggle("Remind me to weigh in every week", "Recommended. On the same day and at the same time your weights compare, so you can see if you're on track.", r.on) { onChange(r.copy(on = it)) }
        if (r.on) {
            WeighDays(prefs.weighDay, onDay)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Time", Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant)
                TextButton({ picking = true }) { Text(minuteText(r.minute)) }
            }
        }
    }
    if (picking) TimeDialog("Weekly weigh-in", r.minute, { onChange(r.copy(minute = it)); picking = false }) { picking = false }
}

@Composable
fun WeighDays(day: DayOfWeek, onDay: (DayOfWeek) -> Unit) = WrapPills(DayOfWeek.entries, day, { it.getDisplayName(TextStyle.SHORT, Locale.getDefault()) }, onDay)

/** A time of day the way this phone writes it. */
@Composable
fun minuteText(minute: Int): String {
    val is24 = android.text.format.DateFormat.is24HourFormat(LocalContext.current)
    return LocalTime.of(minute / 60, minute % 60).format(DateTimeFormatter.ofPattern(if (is24) "HH:mm" else "h:mm a"))
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimeDialog(title: String, minute: Int, onSet: (Int) -> Unit, onDismiss: () -> Unit) {
    val state = rememberTimePickerState(minute / 60, minute % 60, android.text.format.DateFormat.is24HourFormat(LocalContext.current))
    AlertDialog(
        onDismiss, title = { Text(title) }, text = { TimeInput(state) },
        confirmButton = { TextButton({ onSet(state.hour * 60 + state.minute) }) { Text("Set time") } },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
    )
}

/** How far along the goal weight is, and when it should be there: by the plan, and by how it is really going. */
@Composable
fun GoalStatus(prefs: Prefs, weighIns: List<WeighIn>, onGoal: () -> Unit, onRemind: () -> Unit, today: LocalDate = LocalDate.now()) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val m = prefs.measures
    val kg = weighIns.firstOrNull()?.kg ?: prefs.profile.weightKg
    val p = prefs.profile.copy(weightKg = kg)
    val goal = p.target
    if (goal == null || kg == null) return OutlinedButton(onGoal) { Text("Set a goal weight") }
    val from = p.goalFromKg ?: kg
    val there = reached(kg, goal, from)
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Goal weight", style = MaterialTheme.typography.bodySmall, color = muted)
                Text(m.weighText(goal), style = MaterialTheme.typography.titleMedium)
            }
            TextButton(onGoal) { Text("Change goal", maxLines = 1, autoSize = TextAutoSize.StepBased(maxFontSize = MaterialTheme.typography.labelLarge.fontSize)) }
        }
        Bar(if (there) 1.0 else if (from == goal) 0.0 else (from - kg) / (from - goal), Hue.training, height = 8.dp)
        if (there) return@Column Text("You're there. Pick a new goal, or switch to staying the same.")
        Text("${m.changeText(abs(kg - goal).let { (it * 10).roundToInt() / 10.0 })} to go", style = MaterialTheme.typography.titleSmall)
        planTime(p, m, today).let { (a, b) -> Text(a); if (b != null) Text(b, style = MaterialTheme.typography.bodySmall, color = muted) }
        val real = remember(weighIns, today) { trend(weighIns, today) }
        Text(
            when {
                real == null -> "Weigh in for two weeks, three times or more, and the app also works it out from how it's really going."
                else -> weeksAt(kg, goal, real)?.let { "By your weigh-ins of the last four weeks (${m.changeSigned(real)} a week): ${timeText(it, today).replaceFirstChar(Char::lowercase)}." }
                    ?: "Your weigh-ins of the last four weeks (${m.changeSigned(real)} a week) don't lead to this goal yet."
            },
            style = MaterialTheme.typography.bodySmall, color = muted,
        )
        if (!prefs.reminders.getValue(Reminder.WEIGH_IN).on) OutlinedButton(onRemind) { Text("Remind me every week") }
    }
}

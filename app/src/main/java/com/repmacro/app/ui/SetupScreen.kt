package com.repmacro.app.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.graphics.graphicsLayer
import com.repmacro.app.data.ReminderPref
import java.time.DayOfWeek
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.repmacro.app.data.ActivityLevel
import com.repmacro.app.data.Aim
import com.repmacro.app.data.BodyUnit
import com.repmacro.app.data.CM_PER_INCH
import com.repmacro.app.data.Goals
import com.repmacro.app.data.LB
import com.repmacro.app.data.Look
import com.repmacro.app.data.Measures
import com.repmacro.app.data.Prefs
import com.repmacro.app.data.Profile
import com.repmacro.app.data.Reminder
import com.repmacro.app.data.Sex
import com.repmacro.app.data.fmt
import com.repmacro.app.data.fmtG
import com.repmacro.app.data.parseNutrient
import com.repmacro.app.data.planFor
import java.time.LocalDate
import kotlin.math.roundToInt

enum class SetupStep(val title: String, val text: String) {
    UNITS("Welcome to RepMacro", "A few quick questions set the app up for you. Everything can be changed later in Settings. First, how do you measure things?"),
    ABOUT("About you", "Used only on this phone, to estimate how much energy you need. Leave anything blank if you'd rather set your goals yourself."),
    AIM("Your goal", "How active you are, and where you want to go."),
    GOALS("Daily goals", ""),
    LOOK("Make it yours", "Pick a look. The rest of the app changes with it."),
    EXTRAS("Reminders and health", "Both are optional."),
}

@Composable
fun SetupScreen(
    prefs: Prefs, steps: List<SetupStep>, canSkip: Boolean, healthAvailable: Boolean, healthOn: Boolean,
    onMeasures: (Measures) -> Unit, onProfile: (Profile) -> Unit, onGoals: (Goals) -> Unit, onLook: (Look) -> Unit, onPickWall: () -> Unit,
    onReminder: (Reminder, ReminderPref) -> Unit, onWeighDay: (DayOfWeek) -> Unit, onConnect: () -> Unit, onDone: () -> Unit, onBack: () -> Unit, year: Int = LocalDate.now().year,
) {
    var at by rememberSaveable { mutableIntStateOf(0) }
    /** Something on this page can't be read; and whether Next was tapped anyway. */
    var wrong by rememberSaveable { mutableStateOf(false) }
    var tried by rememberSaveable { mutableStateOf(false) }
    var goals by rememberSaveable(stateSaver = goalsSaver) { mutableStateOf<Goals?>(prefs.goals) }
    val step = steps[at]
    val muted = MaterialTheme.colorScheme.onSurfaceVariant

    /** Which way the last step went, for where the next one comes from. */
    var way by rememberSaveable { mutableIntStateOf(1) }
    fun go(by: Int) { way = by; at += by; wrong = false; tried = false }
    BackHandler(at > 0) { go(-1) }
    Column(Modifier.fillMaxSize().imePadding()) {
        Row(Modifier.fillMaxWidth().height(56.dp).padding(start = 20.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f).semantics(mergeDescendants = true) { contentDescription = "Step ${at + 1} of ${steps.size}" }, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                steps.indices.forEach { i ->
                    Box(Modifier.weight(1f).height(4.dp).background(animateColorAsState(if (i <= at) MaterialTheme.colorScheme.primary else Hue.inset, label = "step").value, CircleShape))
                }
            }
            TextButton(if (canSkip) onDone else onBack, Modifier.padding(start = 8.dp)) { Text(if (canSkip) "Skip setup" else "Cancel") }
        }
        // A new step starts at the top.
        key(step) {
            val t = filling(1f, tween(280, easing = FastOutSlowInEasing))
            Column(Modifier.weight(1f).graphicsLayer { alpha = t.value; translationX = way * (1 - t.value) * 48.dp.toPx() }.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Column(Modifier.padding(horizontal = 4.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(step.title, Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineSmall)
                    if (step.text.isNotEmpty()) Text(step.text, color = muted)
                }
                when (step) {
                    SetupStep.UNITS -> UnitChoices(prefs.measures, onMeasures)
                    SetupStep.ABOUT -> AboutStep(prefs, year, tried, onProfile) { wrong = it }
                    SetupStep.AIM -> AimStep(prefs, year, tried, onProfile, onReminder, onWeighDay) { wrong = it }
                    SetupStep.GOALS -> GoalStep(prefs, year) { goals = it }
                    SetupStep.LOOK -> {
                        Text("Background", style = MaterialTheme.typography.titleMedium)
                        WallChoices(prefs.look, prefs.me, prefs.me.hasBackground, onLook, onPickWall)
                        LookBasics(prefs.look, onLook)
                    }
                    SetupStep.EXTRAS -> ExtrasStep(prefs, healthAvailable, healthOn, onReminder, onConnect)
                }
                Box(Modifier.height(8.dp))
            }
        }
        Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (at > 0) OutlinedButton({ go(-1) }, Modifier.weight(1f)) { Text("Back") }
            Button(
                {
                    if (step == SetupStep.GOALS) goals?.let(onGoals)
                    if (wrong) tried = true else if (at == steps.lastIndex) onDone() else go(1)
                },
                Modifier.weight(1f), enabled = step != SetupStep.GOALS || goals != null,
            ) { Text(if (at == steps.lastIndex) (if (canSkip) "Get started" else "Save") else "Next", maxLines = 1) }
        }
    }
}

private val goalsSaver = androidx.compose.runtime.saveable.listSaver<Goals?, Double>(
    { if (it == null) emptyList() else listOf(it.kcal, it.protein, it.carbs, it.fat) }, { if (it.size == 4) Goals(it[0], it[1], it[2], it[3]) else null },
)

@Composable
private fun AboutStep(prefs: Prefs, year: Int, showErrors: Boolean, onProfile: (Profile) -> Unit, onWrong: (Boolean) -> Unit) {
    val p = prefs.profile
    val m = prefs.measures
    Text("Sex", Modifier.padding(horizontal = 4.dp), style = MaterialTheme.typography.titleMedium)
    WrapPills(Sex.entries, p.sex, { it.label }, { onProfile(p.copy(sex = it)) })
    Text(
        "The formula differs between bodies. Choose \"Rather not say\" for a value in between.",
        Modifier.padding(horizontal = 4.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
    )

    var born by rememberSaveable { mutableStateOf(p.birthYear?.toString() ?: "") }
    // Height and weight are one or two boxes, depending on the unit.
    fun whole(v: Double) = fmt((v * 10).roundToInt() / 10.0)
    val inches = p.heightCm?.let { (it / CM_PER_INCH).roundToInt() }
    val lbs = p.weightKg?.let { (it / LB).roundToInt() }
    var h1 by rememberSaveable { mutableStateOf(if (m.feet) inches?.let { "${it / 12}" } ?: "" else p.heightCm?.let(::whole) ?: "") }
    var h2 by rememberSaveable { mutableStateOf(inches?.let { "${it % 12}" } ?: "") }
    var w1 by rememberSaveable {
        mutableStateOf(when (m.body) { BodyUnit.KG -> p.weightKg?.let(::whole); BodyUnit.LB -> p.weightKg?.let { whole(it / LB) }; BodyUnit.STONE -> lbs?.let { "${it / 14}" } } ?: "")
    }
    var w2 by rememberSaveable { mutableStateOf(lbs?.let { "${it % 14}" } ?: "") }

    val birth = born.trim().toIntOrNull()?.takeIf { year - it in 13..100 }
    val cm = (if (m.feet) parseNutrient(h1)?.let { (it * 12 + (parseNutrient(h2) ?: 0.0)) * CM_PER_INCH } else parseNutrient(h1))?.takeIf { it in 100.0..250.0 }
    val kg = when (m.body) {
        BodyUnit.KG -> parseNutrient(w1); BodyUnit.LB -> parseNutrient(w1)?.let { it * LB }
        BodyUnit.STONE -> parseNutrient(w1)?.let { (it * 14 + (parseNutrient(w2) ?: 0.0)) * LB }
    }?.takeIf { it in 30.0..350.0 }
    val badYear = born.isNotBlank() && birth == null
    val badHeight = h1.isNotBlank() && cm == null
    val badWeight = w1.isNotBlank() && kg == null
    // Only what was typed is stored, so opening this page never rounds what is already there.
    var typed by rememberSaveable { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(birth, cm, kg, badYear, badHeight, badWeight, typed) {
        if (typed) onProfile(prefs.profile.copy(birthYear = birth, heightCm = cm, weightKg = kg))
        onWrong(badYear || badHeight || badWeight)
    }

    NumberField("Year you were born", born, { born = it.take(4); typed = true }, error = if (badYear && (showErrors || born.length >= 4)) "Use a year from ${year - 100} to ${year - 13}" else null)
    val badH = if (badHeight && (showErrors || h1.length >= 3)) "Check your height" else null
    if (m.feet) Pair2(
        { NumberField("Height", h1, { h1 = it; typed = true }, it, "ft", badH) },
        { NumberField("Inches", h2, { h2 = it; typed = true }, it, "in") },
    ) else NumberField("Height", h1, { h1 = it; typed = true }, suffix = "cm", error = badH)
    val badW = if (badWeight && (showErrors || w1.length >= 3)) "Check your weight" else null
    if (m.body == BodyUnit.STONE) Pair2(
        { NumberField("Weight", w1, { w1 = it; typed = true }, it, "st", badW) },
        { NumberField("Pounds", w2, { w2 = it; typed = true }, it, "lb", last = true) },
    ) else NumberField("Weight", w1, { w1 = it; typed = true }, suffix = m.body.symbol, error = badW, last = true)
}

@Composable
private fun AimStep(
    prefs: Prefs, year: Int, showErrors: Boolean, onProfile: (Profile) -> Unit, onReminder: (Reminder, ReminderPref) -> Unit, onWeighDay: (DayOfWeek) -> Unit, onWrong: (Boolean) -> Unit,
) {
    val p = prefs.profile
    val m = prefs.measures
    Text("How active are you?", Modifier.padding(horizontal = 4.dp), style = MaterialTheme.typography.titleMedium)
    ActivityLevel.entries.forEach { a -> Choice(a.label, a.detail, p.activity == a) { onProfile(p.copy(activity = a)) } }
    Text("What do you want to do?", Modifier.padding(start = 4.dp, top = 8.dp), style = MaterialTheme.typography.titleMedium)
    Aim.entries.forEach { a -> Choice(a.label, if (a == Aim.RECOMP) "Both at once: near your usual calories, with more protein" else null, p.aim == a) { onProfile(p.copy(aim = a)) } }
    val aim = p.aim
    if (aim == Aim.RECOMP) {
        Text("What matters more?", Modifier.padding(start = 4.dp, top = 8.dp), style = MaterialTheme.typography.titleMedium)
        BalanceSlider(p, m, year, onProfile)
    }
    if (aim != null && aim.paces.size > 1) {
        Text("How fast?", Modifier.padding(start = 4.dp, top = 8.dp), style = MaterialTheme.typography.titleMedium)
        Segments(aim.paces.indices.toList(), p.pace, { listOf("Slow", "Steady", "Fast")[it] }, { onProfile(p.copy(pace = it)) }, Modifier.fillMaxWidth())
        Text(
            "About ${prefs.measures.changeText(aim.paces[p.pace.coerceIn(aim.paces.indices)])} a week.",
            Modifier.padding(horizontal = 4.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    // Someone still growing gets no weight to work towards.
    if (aim == null || aim == Aim.MAINTAIN || p.birthYear?.let { year - it < 18 } == true) return LaunchedEffect(Unit) { onWrong(false) }
    Text("What weight are you going for?", Modifier.padding(start = 4.dp, top = 8.dp), style = MaterialTheme.typography.titleMedium)
    GoalWeightField(p, m, showErrors, onProfile, onWrong)
    if (p.target == null) return
    Panel(Modifier.appear()) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            val (time, why) = planTime(p, m, LocalDate.now())
            Text(time, style = MaterialTheme.typography.titleMedium)
            if (why != null) Text(why, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    WeighReminder(prefs, { onReminder(Reminder.WEIGH_IN, it) }, onWeighDay)
}

@Composable
private fun GoalStep(prefs: Prefs, year: Int, onGoals: (Goals?) -> Unit) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val m = prefs.measures
    val plan = planFor(prefs.profile, year)
    // Starts on the suggestion; "keep my goals" goes back to what was there before.
    var useOld by rememberSaveable { mutableStateOf(plan == null) }
    val start = if (useOld || plan == null) prefs.goals else plan.goals
    androidx.compose.runtime.LaunchedEffect(start) { onGoals(start) }
    if (plan == null) Text("For a suggestion, go back and fill in about you and your goal. Or type your own numbers here.", Modifier.padding(horizontal = 4.dp), color = muted)
    else {
        Text("You burn about ${m.energyText((plan.maintenance / 10).roundToInt() * 10.0)} a day. These goals follow from that, and you can change any of them.", Modifier.padding(horizontal = 4.dp), color = muted)
        plan.note?.let { Panel { Text(it, Modifier.padding(18.dp)) } }
        if (prefs.goals != Goals() && prefs.goals != plan.goals) {
            val g = prefs.goals
            Choice("Suggested", goalLine(plan.goals, m), !useOld) { useOld = false }
            Choice("Keep my current goals", goalLine(g, m), useOld) { useOld = true }
        }
    }
    key(start) { GoalFields(start, onGoals) }
    Text(
        "An estimate from the Mifflin-St Jeor formula; real needs vary, so adjust it after two or three weeks. It isn't meant for pregnancy, breastfeeding or medical diets. Ask a doctor or dietitian in those cases.",
        Modifier.padding(horizontal = 4.dp), style = MaterialTheme.typography.bodySmall, color = muted,
    )
}

private fun goalLine(g: Goals, m: Measures) = "${m.energyText(g.kcal)}, ${fmtG(g.protein)} P   ${fmtG(g.fat)} F   ${fmtG(g.carbs)} C"

@Composable
private fun ExtrasStep(prefs: Prefs, healthAvailable: Boolean, healthOn: Boolean, onReminder: (Reminder, ReminderPref) -> Unit, onConnect: () -> Unit) {
    Panel {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text("Reminders", style = MaterialTheme.typography.titleMedium)
            Reminder.entries.forEachIndexed { i, r ->
                if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                val v = prefs.reminders.getValue(r)
                Toggle(r.label, r.detail, v.on) { onReminder(r, v.copy(on = it)) }
            }
            Text("Times and training days are in Settings > Reminders.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    if (healthAvailable) Panel {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Samsung Health and Google", style = MaterialTheme.typography.titleMedium)
            Text("Shares meals and workouts through Health Connect, and brings back your steps and active calories.")
            if (healthOn) Text("Connected", color = MaterialTheme.colorScheme.onSurfaceVariant) else OutlinedButton(onConnect) { Text("Connect") }
        }
    }
}

package com.repmacro.app.ui

import com.repmacro.app.data.Theme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import com.repmacro.app.data.Goals
import com.repmacro.app.data.Prefs
import com.repmacro.app.data.fmt
import com.repmacro.app.data.fmtInt
import com.repmacro.app.data.parseNutrient
import com.repmacro.app.health.Health
import com.repmacro.app.health.HealthStatus

private val STEP_GOALS = 1_000..100_000

@Composable
fun SettingsScreen(
    prefs: Prefs, status: HealthStatus, granted: Set<String>, syncProblem: Boolean,
    onGoals: (Goals) -> Unit, onConnect: () -> Unit, onInstall: () -> Unit, onManage: () -> Unit,
    onSync: (Boolean) -> Unit, onAddBurned: (Boolean) -> Unit, onAddCardio: (Boolean) -> Unit, onStepGoal: (Int) -> Unit, onResend: () -> Unit,
    onRest: (Int) -> Unit, onReminders: () -> Unit, onPlan: () -> Unit, onUnits: () -> Unit, onAppearance: () -> Unit, onDashboard: () -> Unit,
    onSetup: () -> Unit, onCredits: () -> Unit, updates: String, onUpdates: () -> Unit, onTransfer: () -> Unit, onAssistant: () -> Unit, modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 24.dp)) {
        ScreenTitle("Settings")
        SectionTitle("Daily goals")
        GoalFields(prefs.goals) { g -> if (g != null) onGoals(g) }
        TextButton(onPlan, Modifier.padding(top = 4.dp)) { Text("Work out my goals for me") }
        SectionTitle("Steps and cardio")
        Panel {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                var steps by rememberSaveable { mutableStateOf("${prefs.stepGoal}") }
                val goal = steps.toIntOrNull()?.takeIf { it in STEP_GOALS }
                NumberField("Step goal per day", steps, { v -> steps = v.filter(Char::isDigit).take(6); steps.toIntOrNull()?.takeIf { it in STEP_GOALS }?.let(onStepGoal) }, suffix = "steps", error = if (goal == null) "Enter ${fmtInt(STEP_GOALS.first.toDouble())} to ${fmtInt(STEP_GOALS.last.toDouble())}" else null, last = true)
                if (Health.READ_STEPS !in granted) Text("Your steps come from Samsung Health, Google or your watch. Connect Health Connect below to count them.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Toggle("Add cardio to my budget", "What you burn with cardio exercises can be eaten the same day. Turn it off if your calorie goal already counts your training.", prefs.addCardio, onAddCardio)
            }
        }
        SectionTitle("Personalize")
        Panel {
            val m = prefs.measures
            val look = prefs.look
            NavLine("Units", listOf(m.energyUnit, if (m.foodOunces) "oz" else "g", if (m.drinkOunces) "fl oz" else "ml", if (m.pounds) "lb in the gym" else "kg in the gym").joinToString(), onUnits)
            HorizontalDivider(Modifier.padding(horizontal = 20.dp), color = MaterialTheme.colorScheme.outlineVariant)
            NavLine("Appearance", (if (look.theme == Theme.STANDARD) look.background.label else look.theme.label) + ", " + if (look.wallpaper) "wallpaper color" else (look.accent?.label ?: if (look.theme == Theme.ONE_UI) "blue" else "plain").lowercase() + " buttons", onAppearance)
            HorizontalDivider(Modifier.padding(horizontal = 20.dp), color = MaterialTheme.colorScheme.outlineVariant)
            NavLine("Dashboard", count(prefs.modules.size, "card"), onDashboard)
            HorizontalDivider(Modifier.padding(horizontal = 20.dp), color = MaterialTheme.colorScheme.outlineVariant)
            val on = prefs.reminders.filterValues { it.on }.keys
            NavLine("Notifications", if (on.isEmpty()) "Workout, reminders" else on.joinToString { it.label }, onReminders)
        }
        SectionTitle("Training")
        Panel {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Rest timer after each set")
                Pills(listOf(0, 60, 90, 120, 180, 240), prefs.restSeconds, { if (it == 0) "Off" else clock(it.toLong()) }, onRest)
            }
            HorizontalDivider(Modifier.padding(horizontal = 20.dp), color = MaterialTheme.colorScheme.outlineVariant)
            NavLine("Import or export", "Exercises, workouts and past sessions as a file", onTransfer)
        }
        SectionTitle("Assistant")
        Panel { NavLine("Assistant", prefs.helper?.label ?: "Ask about your food and training", onAssistant) }
        SectionTitle("Samsung Health and Google")
        Panel {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                HealthSection(prefs, status, granted, syncProblem, onConnect, onInstall, onManage, onSync, onAddBurned, onResend)
            }
        }
        SectionTitle("About")
        Panel {
            NavLine("App updates", updates, onUpdates)
            HorizontalDivider(Modifier.padding(horizontal = 20.dp), color = MaterialTheme.colorScheme.outlineVariant)
            NavLine("Credits", "The people behind the fonts, foods and exercises", onCredits)
        }
        Text(
            "Packaged products come from Open Food Facts, which anyone can edit, so check anything that looks off against the label. Everyday foods come from the USDA and work offline.\n\n" +
                "Your diary, workouts and weigh-ins stay on this phone, unless you let the assistant show them to Google's Gemini. Search words and barcodes go to Open Food Facts, and what you allow the assistant to look up goes there or to Wikipedia; meals, workouts and weigh-ins go to Health Connect only if you connect it. Scales are read directly over Bluetooth, only while you weigh in. Looking for updates only reads a page on GitHub.",
            Modifier.padding(start = 4.dp, end = 4.dp, top = 12.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        TextButton(onSetup, Modifier.padding(top = 12.dp)) { Text("Run the first-start setup again") }
    }
}

/** Reports goals as they are typed, and null while a field can't be read. */
@Composable
fun GoalFields(goals: Goals, onGoals: (Goals?) -> Unit) {
    val m = LocalMeasures.current
    val shownKcal = fmt(m.energy(goals.kcal).roundToInt().toDouble())
    val first = rememberSaveable { goals.kcal }
    val firstText = rememberSaveable { shownKcal }
    var kcal by rememberSaveable { mutableStateOf(shownKcal) }
    var protein by rememberSaveable { mutableStateOf(fmt(goals.protein)) }
    var carbs by rememberSaveable { mutableStateOf(fmt(goals.carbs)) }
    var fat by rememberSaveable { mutableStateOf(fmt(goals.fat)) }
    fun read() = listOf(if (kcal == firstText) first else parseNutrient(kcal)?.let(m::toKcal), parseNutrient(protein), parseNutrient(carbs), parseNutrient(fat))
    val parsed = read()
    fun push() {
        val v = read()
        onGoals(if (v.all { it != null } && v[0]!! > 0) Goals(v[0]!!, v[1]!!, v[2]!!, v[3]!!) else null)
    }
    fun err(v: Double?) = if (v == null) "Needed" else null
    Panel {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            NumberField(m.energyName, kcal, { kcal = it; push() }, suffix = m.energyUnit, error = if ((parsed[0] ?: 0.0) <= 0) "Needed" else null)
            Trio(
                { x -> NumberField("Protein", protein, { protein = it; push() }, x, "g", err(parsed[1])) },
                { x -> NumberField("Carbs", carbs, { carbs = it; push() }, x, "g", err(parsed[2])) },
                { x -> NumberField("Fat", fat, { fat = it; push() }, x, "g", err(parsed[3]), last = true) },
            )
            if (parsed.all { it != null }) Text(
                "These macros add up to ${m.energyText(parsed[1]!! * 4 + parsed[2]!! * 4 + parsed[3]!! * 9)}.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun HealthSection(
    prefs: Prefs, status: HealthStatus, granted: Set<String>, syncProblem: Boolean,
    onConnect: () -> Unit, onInstall: () -> Unit, onManage: () -> Unit,
    onSync: (Boolean) -> Unit, onAddBurned: (Boolean) -> Unit, onResend: () -> Unit,
) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    when {
        status == HealthStatus.UNAVAILABLE -> Text("This phone doesn't support Health Connect, which Samsung Health and Google use to share data.")
        status == HealthStatus.NEEDS_INSTALL -> {
            Text("Samsung Health and Google share data through Health Connect. Install or update it to continue.")
            Button(onInstall) { Text("Get Health Connect") }
        }
        Health.WRITE !in granted -> {
            Text("Your meals, workouts and weigh-ins go to Health Connect, where Samsung Health and Google Health can pick them up. Your steps, active calories and weight from other apps, such as the one of your scale, come back the same way.")
            Button(onConnect) { Text("Connect") }
        }
        else -> {
            Toggle("Share my meals, workouts and weight", "Adds, edits and deletions are kept in step.", prefs.healthSync, onSync)
            if (Health.READ_ACTIVE in granted) {
                Toggle("Add burned calories to my budget", "Uses active calories from your watch or phone. If you also log cardio, only the higher of the two counts.", prefs.addBurned, onAddBurned)
            }
            if (!granted.containsAll(Health.PERMISSIONS)) {
                Text("Not everything is allowed yet: " + listOfNotNull("workouts".takeIf { Health.WRITE_WORKOUTS !in granted }, "steps".takeIf { Health.READ_STEPS !in granted }, "active calories".takeIf { Health.READ_ACTIVE !in granted }, "weight".takeIf { !granted.containsAll(setOf(Health.READ_WEIGHT, Health.WRITE_WEIGHT)) }, "body fat".takeIf { !granted.containsAll(setOf(Health.READ_FAT, Health.WRITE_FAT)) }).joinToString() + ".", color = muted)
                OutlinedButton(onConnect) { Text("Allow the rest") }
            }
            if (syncProblem) Text("The last sync didn't go through. It will retry the next time you open the app.", color = MaterialTheme.colorScheme.error)
            Text(
                "Last step, in the other app, allow Nutrition, Exercise and Weight:\nSamsung Health > Settings > Health Connect > App permissions > Samsung Health\nGoogle Health > Connections > Partner apps > Manage Health Connect\n\nGoogle Fit connects through Health Connect too, but may only share activity.",
                style = MaterialTheme.typography.bodySmall, color = muted,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onManage) { Text("Permissions") }
                if (prefs.healthSync) OutlinedButton(onResend) { Text("Send all again") }
            }
        }
    }
}

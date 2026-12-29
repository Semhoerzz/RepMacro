package com.repmacro.app.ui

import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.repmacro.app.R
import com.repmacro.app.ai.Asking
import com.repmacro.app.ai.ModelState
import com.repmacro.app.ai.Models
import com.repmacro.app.ai.PhoneModel
import com.repmacro.app.ai.Proposal
import com.repmacro.app.ai.Turn
import com.repmacro.app.data.Helper
import com.repmacro.app.data.Measures
import com.repmacro.app.data.Prefs
import com.repmacro.app.data.fmt
import java.time.LocalDate

private val IDEAS = listOf("How am I doing today?", "What can I eat to reach my protein goal?", "Make me a push day", "What should I train next?")

/** Models like to write Markdown. Shows its bold, headings and lists, and leaves the rest as it is. */
fun rich(text: String): AnnotatedString = buildAnnotatedString {
    text.lines().forEachIndexed { i, raw ->
        if (i > 0) append('\n')
        val heading = Regex("^#{1,6} +").find(raw)
        val line = if (heading != null) raw.substring(heading.value.length).replace("**", "") else raw.replace(Regex("^(\\s*)[*-] +"), "$1•  ")
        if (heading != null) withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append(line) }
        else line.split("**").let { p -> p.forEachIndexed { n, s -> if (n % 2 == 1 && n < p.lastIndex) withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append(s) } else append(if (n % 2 == 1) "**$s" else s) } }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AssistantScreen(
    turns: List<Turn>, writing: String?, asking: Asking?, problem: String?, helper: Helper?, ready: Boolean, measures: Measures,
    onAsk: (String) -> Unit, onStop: () -> Unit, onAgain: () -> Unit, onAllow: (Boolean) -> Unit, onTake: (Int, Int) -> Unit, onClear: () -> Unit, onSetup: () -> Unit, onBack: () -> Unit,
) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    var typed by rememberSaveable { mutableStateOf("") }
    val list = rememberLazyListState()
    val links = LocalUriHandler.current
    // Keeps the newest question on top with the answer growing below it, until the user scrolls on their own.
    val question = turns.indexOfLast { it.fromUser }
    var follow by remember(question) { mutableStateOf(true) }
    val dragged by list.interactionSource.collectIsDraggedAsState()
    LaunchedEffect(dragged) { if (dragged) follow = false }
    LaunchedEffect(question, turns.size, writing, asking, problem) { if (follow && question >= 0) list.scrollToItem(question) }
    Column(Modifier.fillMaxSize().imePadding()) {
        BackBar("Assistant", onBack) {
            if (turns.isNotEmpty()) IconButton(onClear) { Icon(Icons.Filled.Refresh, "New chat") }
            IconButton(onSetup) { Icon(painterResource(R.drawable.ic_tune), "Assistant options") }
        }
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = list, contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (turns.isEmpty()) item {
                Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (!ready) {
                        Text("An assistant for your food and training", style = MaterialTheme.typography.titleLarge)
                        Text("It can answer questions about your diary and workouts, look up foods, and put together meals and workouts that you add with one tap.", color = muted)
                        Button(onSetup) { Text("Set it up") }
                    } else {
                        Text("Ask about your food and training", style = MaterialTheme.typography.titleLarge)
                        Text("Answers can be wrong, and are no medical advice. Chats are gone when you close the app.", color = muted)
                        IDEAS.forEach { q -> OutlinedButton({ onAsk(q) }) { Text(q) } }
                    }
                }
            }
            itemsIndexed(turns) { i, t ->
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (t.fromUser) Box(Modifier.fillMaxWidth().padding(start = 48.dp), Alignment.CenterEnd) {
                        Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerHigh) { Text(t.text, Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) }
                    } else SelectionContainer { Text(remember(t.text) { rich(t.text) }, Modifier.padding(horizontal = 4.dp)) }
                    t.proposals.forEachIndexed { n, p -> ProposalCard(p, n in t.done, measures) { onTake(i, n) } }
                    if (t.pages.isNotEmpty()) Column {
                        Text("Looked up", Modifier.padding(horizontal = 4.dp), style = MaterialTheme.typography.bodySmall, color = muted)
                        // Phones without a browser throw here.
                        t.pages.forEach { p -> TextButton({ runCatching { links.openUri(p.url) } }, contentPadding = PaddingValues(horizontal = 4.dp)) { Text("${p.title}, ${p.place.label}") } }
                    }
                }
            }
            if (writing != null && (asking == null || writing.isNotEmpty())) item {
                Text(
                    if (writing.isEmpty()) if (helper == Helper.GEMINI) "Thinking…" else "Thinking… The first answer takes the longest." else rich(writing).text,
                    Modifier.padding(horizontal = 4.dp).semantics { if (writing.isEmpty()) liveRegion = LiveRegionMode.Polite }, color = if (writing.isEmpty()) muted else MaterialTheme.colorScheme.onSurface,
                )
            }
            if (asking != null) item {
                Panel {
                    Column(Modifier.padding(18.dp).semantics { liveRegion = LiveRegionMode.Polite }, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Can I look this up online?", style = MaterialTheme.typography.titleMedium)
                        Text("“${asking.words}”")
                        Text("On ${asking.place.label}. Only these words leave your phone.", color = muted)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button({ onAllow(true) }) { Text("Allow") }
                            TextButton({ onAllow(false) }) { Text("No, just answer") }
                        }
                    }
                }
            }
            if (problem != null) item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(problem, Modifier.padding(horizontal = 4.dp).semantics { liveRegion = LiveRegionMode.Polite }, color = MaterialTheme.colorScheme.error)
                    OutlinedButton(onAgain) { Text("Try again") }
                }
            }
        }
        if (ready) Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 4.dp, bottom = 12.dp), verticalAlignment = Alignment.Bottom) {
            TextField(
                typed, { typed = it.take(4000) }, Modifier.weight(1f), placeholder = { Text("Ask something") }, maxLines = 5, shape = FieldShape, colors = fieldColors(),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            )
            if (writing != null) IconButton(onStop) { Icon(Icons.Filled.Clear, "Stop") }
            else IconButton({ onAsk(typed); typed = "" }, enabled = typed.isNotBlank()) { Icon(Icons.AutoMirrored.Filled.Send, "Send") }
        }
    }
}

@Composable
private fun ProposalCard(p: Proposal, done: Boolean, measures: Measures, onTake: () -> Unit) = Panel {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        @Composable fun Line(left: String, right: String) = Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(left, Modifier.weight(1f)); Text(right, color = muted)
        }
        when (p) {
            is Proposal.Plan -> {
                Text(p.name, style = MaterialTheme.typography.titleMedium)
                p.exercises.forEach { Line(it.exercise.name, count(it.sets, "set") + if (it.warmUps > 0) " + ${it.warmUps} warm-up" else "") }
            }
            is Proposal.Food -> {
                Text(p.meal.label, style = MaterialTheme.typography.titleMedium)
                p.items.forEach { Line(it.food.name, "${fmt(it.amount)} ${it.unit.label}\n${measures.energyText(it.nutrients.kcal)}") }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Text("${measures.energyText(p.total.kcal)}   ${macroLine(p.total)}", style = MaterialTheme.typography.titleSmall)
            }
        }
        if (done) Text(if (p is Proposal.Plan) "Saved to My workouts" else "Added to your diary", color = muted)
        else {
            // A model may claim it already did it.
            Text(if (p is Proposal.Plan) "Not saved yet" else "Not in your diary yet", color = muted)
            Button(onTake) { Text(if (p is Proposal.Plan) "Save workout" else "Add to today") }
        }
    }
}

/** Which model answers, and what it needs. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AssistantSetupScreen(
    prefs: Prefs, hasKey: Boolean, checkingKey: Boolean, keyProblem: String?, models: ModelState, supported: Boolean, fits: (PhoneModel) -> Boolean,
    onHelper: (Helper) -> Unit, onKey: (String) -> Unit, onRemoveKey: () -> Unit, onShare: (Boolean) -> Unit,
    onDownload: (PhoneModel, Boolean) -> Unit, onCancel: () -> Unit, onRemoveModel: (PhoneModel) -> Unit, onKeyPage: () -> Unit, onBack: () -> Unit,
) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    var key by remember { mutableStateOf("") }
    var onlyWifi by rememberSaveable { mutableStateOf(true) }
    /** The button that picks this one, or that it's in use. */
    @Composable fun Use(h: Helper) = if (prefs.helper == h) Text("In use", Modifier.padding(vertical = 12.dp), style = MaterialTheme.typography.labelLarge) else Button({ onHelper(h) }) { Text("Use this") }
    Column(Modifier.fillMaxSize().imePadding()) {
        BackBar("Assistant options", onBack)
        Column(Modifier.verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 24.dp)) {
            SectionTitle("On this phone")
            Text("Private and free, and works without internet. Slower and less clever than Gemini. It asks before it looks anything up online.", Modifier.padding(start = 4.dp, end = 4.dp, bottom = 10.dp), color = muted)
            Panel {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    if (!supported) return@Column Text("This doesn't run on this phone.")
                    if (models.problem != null) Text(models.problem, color = MaterialTheme.colorScheme.error)
                    PhoneModel.entries.forEachIndexed { i, m ->
                        if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Text("${m.label}, ${Models.size(m.size)}", style = MaterialTheme.typography.titleMedium)
                        Text(m.detail, color = muted)
                        when {
                            m in models.ready -> FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Use(Helper.entries.first { it.model == m })
                                TextButton({ onRemoveModel(m) }) { Text("Remove from phone") }
                            }
                            models.busy == m -> {
                                Text(if (models.checking) "Checking…" else if (models.waiting) "Waiting for ${if (onlyWifi) "Wi-Fi" else "a connection"}, ${((models.progress ?: 0f) * 100).toInt()}% done" else "Downloading, ${((models.progress ?: 0f) * 100).toInt()}%. You can close the app.")
                                LinearProgressIndicator({ models.progress ?: 0f }, Modifier.fillMaxWidth())
                                if (!models.checking) TextButton(onCancel) { Text("Cancel") }
                            }
                            !fits(m) -> Text("This phone doesn't have enough memory for it.")
                            else -> OutlinedButton({ onDownload(m, onlyWifi) }, enabled = models.busy == null) { Text("Download") }
                        }
                    }
                    if (models.busy == null && PhoneModel.entries.any { it !in models.ready && fits(it) }) Toggle("Only download over Wi-Fi", "Otherwise it may use up your mobile data.", onlyWifi) { onlyWifi = it }
                }
            }
            SectionTitle("Gemini")
            Text("Google's model on the internet. Quicker and cleverer, with your own key from Google.", Modifier.padding(start = 4.dp, end = 4.dp, bottom = 10.dp), color = muted)
            Panel {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    val young = prefs.profile.birthYear?.let { LocalDate.now().year - it < 18 } == true
                    if (young) return@Column Text("Google only allows this from the age of 18. A model on your phone is fine.")
                    if (hasKey) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Use(Helper.GEMINI)
                        TextButton(onRemoveKey) { Text("Remove key") }
                    } else {
                        TextField(
                            key, { key = it.trim().take(200) }, Modifier.widthIn(max = 600.dp).fillMaxWidth(), label = { Text("Gemini API key") }, singleLine = true, shape = FieldShape, colors = fieldColors(),
                            visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
                            isError = keyProblem != null, supportingText = keyProblem?.let { { Text(it) } },
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button({ onKey(key) }, enabled = key.isNotBlank() && !checkingKey) { Text(if (checkingKey) "Checking…" else "Connect") }
                            TextButton(onKeyPage) { Text("Get a key from Google") }
                        }
                    }
                    Toggle("Let it see my diary and workouts", "Goals, body measurements, a week of food and your latest workouts. Without it, answers are general.", prefs.shareWithGemini, onShare)
                    Text(
                        "Your questions go to Google, and so does the above if it's on. With a free key, Google may use them to improve its products and people may read them, so it asks you not to send personal information. With a paid key it doesn't use them.\n\n" +
                            "Google requires an age of 18, and a paid key for apps like this in the EU, UK and Switzerland. Your key is stored encrypted on this phone. Steps and calories from Health Connect are never sent.",
                        style = MaterialTheme.typography.bodySmall, color = muted,
                    )
                }
            }
        }
    }
}

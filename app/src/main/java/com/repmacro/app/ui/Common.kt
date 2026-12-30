package com.repmacro.app.ui

import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.material3.LocalTextStyle
import androidx.compose.foundation.text.TextAutoSize
import com.repmacro.app.data.Theme
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.remember
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.repmacro.app.data.Meal
import com.repmacro.app.data.Nutrients
import com.repmacro.app.data.fmtG
import com.repmacro.app.data.fmtInt

val FieldShape: Shape @Composable get() = MaterialTheme.shapes.small

@Composable
fun fieldColors() = TextFieldDefaults.colors(
    focusedContainerColor = Hue.inset, unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    errorContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent, errorIndicatorColor = Color.Transparent,
    focusedLabelColor = MaterialTheme.colorScheme.onSurfaceVariant,
)

/** Below 1 on a page with a picture behind it, so some of it shows through. Text stays readable on any picture down to .9. */
val LocalPanelAlpha = compositionLocalOf { 1f }

@Composable
fun Panel(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, content: @Composable () -> Unit) {
    val shape = MaterialTheme.shapes.large
    val color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = LocalPanelAlpha.current)
    val edge = Hue.edge?.let { BorderStroke(1.dp, it) }
    if (onClick == null) return Surface(modifier.fillMaxWidth(), shape = shape, color = color, border = edge) { Column { content() } }
    val touch = remember { MutableInteractionSource() }
    Surface(onClick, modifier.fillMaxWidth().sink(touch), shape = shape, color = color, border = edge, interactionSource = touch) { Column { content() } }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BackBar(title: String, onBack: () -> Unit, actions: @Composable () -> Unit = {}) {
    TopAppBar(
        colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
        // Names of workouts can be long, so they first get smaller and only then lose their end.
        title = { LocalTextStyle.current.let { Text(title, autoSize = TextAutoSize.StepBased(minFontSize = 15.sp, maxFontSize = it.fontSize), maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis) } },
        navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
        actions = { actions() },
    )
}

@Composable
fun ScreenTitle(title: String, sub: String? = null, actions: @Composable () -> Unit = {}) {
    // One UI keeps the top of a page for looking and the rest for touching.
    if (LocalTheme.current == Theme.ONE_UI) return Column(Modifier.fillMaxWidth().padding(top = 44.dp, bottom = 4.dp)) {
        Text(title, Modifier.fillMaxWidth(), textAlign = TextAlign.Center, style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Normal))
        if (sub != null) Text(sub, Modifier.fillMaxWidth(), textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) { actions() }
    }
    Row(Modifier.fillMaxWidth().padding(start = 4.dp, top = 12.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            if (sub != null) Text(sub, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(title, style = MaterialTheme.typography.headlineSmall)
        }
        actions()
    }
}

/** Where the goal sits on a meter, leaving room to show going past it. */
const val GOAL_AT = 0.8f

/** A thin bar in a wide track, with a tick at the goal. */
@Composable
fun Meter(value: Double, goal: Double?, color: Color, modifier: Modifier = Modifier) {
    val fill = filling(if (goal != null && goal > 0) (value / goal * GOAL_AT).toFloat().coerceIn(0f, 1f) else 0f)
    BoxWithConstraints(modifier.fillMaxWidth().height(16.dp).clip(RoundedCornerShape(5.dp)).background(Hue.inset), contentAlignment = Alignment.CenterStart) {
        Canvas(Modifier.fillMaxWidth().height(7.dp)) {
            val w = size.width * fill.value; val r = CornerRadius(minOf(3.dp.toPx(), w))
            if (w > 0) drawPath(Path().apply { addRoundRect(RoundRect(Rect(0f, 0f, w, size.height), topRight = r, bottomRight = r)) }, color)
        }
        if (goal != null && goal > 0) Box(Modifier.offset(x = maxWidth * GOAL_AT - 1.5.dp).width(3.dp).height(12.dp).background(Hue.tick, CircleShape))
    }
}

@Composable
fun Dot(color: Color) = Box(Modifier.size(8.dp).clip(CircleShape).background(color))

/** "Protein   84 / 125 g" over a meter. */
@Composable
fun NutrientMeter(label: String, value: Double, goal: Double, unit: String, color: Color, modifier: Modifier = Modifier) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            Text(
                buildAnnotatedString {
                    append(if (unit == "g") fmtG(value) else fmtInt(LocalMeasures.current.energy(value)))
                    withStyle(SpanStyle(color = muted)) { append(" / ${if (unit == "g") "${fmtG(goal)} g" else LocalMeasures.current.energyText(goal)}") }
                },
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        Meter(value, goal, color)
    }
}

@Composable
private fun MacroAmount(label: String, value: Double, color: Color, modifier: Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Dot(color)
            Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text("${fmtG(value)} g", style = MaterialTheme.typography.titleLarge, maxLines = 1)
    }
}

@Composable
fun MacroRow(n: Nutrients, modifier: Modifier = Modifier) = Trio(
    { MacroAmount("Protein", n.protein, Hue.protein, it) },
    { MacroAmount("Fat", n.fat, Hue.fat, it) },
    { MacroAmount("Carbs", n.carbs, Hue.carbs, it) },
    modifier,
)

/** Three things side by side, or stacked when a narrow screen or large text leaves too little room. */
@Composable
fun Trio(
    a: @Composable (Modifier) -> Unit, b: @Composable (Modifier) -> Unit, c: @Composable (Modifier) -> Unit, modifier: Modifier = Modifier,
) {
    val fontScale = LocalDensity.current.fontScale
    BoxWithConstraints(modifier.fillMaxWidth()) {
        if (maxWidth / fontScale >= 280.dp) Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            a(Modifier.weight(1f)); b(Modifier.weight(1f)); c(Modifier.weight(1f))
        } else Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            a(Modifier.fillMaxWidth()); b(Modifier.fillMaxWidth()); c(Modifier.fillMaxWidth())
        }
    }
}

/** Energy shares of protein, fat and carbs as whole percentages that add up to 100. */
fun macroShares(n: Nutrients): Triple<Int, Int, Int>? {
    val e = listOf(n.protein * 4, n.fat * 9, n.carbs * 4)
    val sum = e.sum()
    if (sum <= 0) return null
    val exact = e.map { it / sum * 100 }
    val whole = exact.map { it.toInt() }.toMutableList()
    exact.indices.sortedByDescending { exact[it] - whole[it] }.take(100 - whole.sum()).forEach { whole[it]++ }
    return Triple(whole[0], whole[1], whole[2])
}

@Composable
fun MacroSplitBar(n: Nutrients, modifier: Modifier = Modifier) {
    val s = macroShares(n)
    Row(modifier.fillMaxWidth().height(6.dp).clip(CircleShape).background(Hue.inset), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        if (s != null) listOf(s.first to Hue.protein, s.second to Hue.fat, s.third to Hue.carbs).forEach { (v, c) ->
            if (v > 0) Box(Modifier.weight(v.toFloat()).fillMaxHeight().background(c))
        }
    }
}

/** Fiber, sugar and so on, leaving out anything the source did not give. */
fun minorLine(n: Nutrients): String = listOfNotNull(
    n.fiber?.let { "Fiber ${fmtG(it)} g" },
    n.sugar?.let { "Sugar ${fmtG(it)} g" },
    n.satFat?.let { "Sat. fat ${fmtG(it)} g" },
    n.sodiumMg?.let { "Sodium ${fmtInt(it)} mg" },
).joinToString("   ")

fun macroLine(n: Nutrients) = "${fmtG(n.protein)} P   ${fmtG(n.fat)} F   ${fmtG(n.carbs)} C"

@Composable
fun Pill(text: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected, onClick, { Text(text, maxLines = 1) }, shape = CircleShape, border = Hue.outline?.let { BorderStroke(2.dp, it) },
        colors = FilterChipDefaults.filterChipColors(
            containerColor = Hue.inset, labelColor = MaterialTheme.colorScheme.onSurface,
            selectedContainerColor = MaterialTheme.colorScheme.primary, selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
        ),
    )
}

@Composable
fun <T> Pills(options: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { o -> Pill(label(o), o == selected) { onSelect(o) } }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun <T> MultiPills(options: List<T>, selected: Set<T>, label: (T) -> String, onToggle: (T) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { options.forEach { o -> Pill(label(o), o in selected) { onToggle(o) } } }
}

/** [Pills] that wrap onto the next line instead of scrolling, for when every choice should be in view. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun <T> WrapPills(options: List<T>, selected: T?, label: (T) -> String, onSelect: (T) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { options.forEach { o -> Pill(label(o), o == selected) { onSelect(o) } } }
}

/** One rounded track holding all the choices, for switching what a view shows. */
@Composable
fun <T> Segments(options: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit, modifier: Modifier = Modifier) {
    // The chosen part is one shape that slides to where it is needed.
    val at = animateFloatAsState(options.indexOf(selected).coerceAtLeast(0).toFloat(), spring(.8f, Spring.StiffnessMediumLow), label = "segment")
    val thumb = if (selected in options) Modifier.drawBehind {
        val w = size.width / options.size
        val x = (if (layoutDirection == LayoutDirection.Rtl) options.size - 1 - at.value else at.value) * w
        drawRoundRect(Hue.segment, Offset(x, 0f), Size(w, size.height), CornerRadius(size.height / 2))
    } else Modifier
    Row(modifier.clip(CircleShape).background(Hue.inset).then(Hue.outline?.let { Modifier.border(2.dp, it, CircleShape) } ?: Modifier).padding(3.dp).then(thumb), verticalAlignment = Alignment.CenterVertically) {
        options.forEach { o ->
            val on = o == selected
            Box(
                Modifier.weight(1f).clip(CircleShape)
                    .selectable(on, role = Role.Tab) { onSelect(o) }.padding(vertical = 9.dp, horizontal = 8.dp),
                contentAlignment = Alignment.Center,
            ) { Text(label(o), style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center) }
        }
    }
}

@Composable
fun MealChips(selected: Meal, onSelect: (Meal) -> Unit, modifier: Modifier = Modifier) =
    Pills(listOf(Meal.BREAKFAST, Meal.LUNCH, Meal.DINNER, Meal.SNACK), selected, { it.label }, onSelect, modifier)

/** One line that gets a little smaller rather than losing its last letters. */
@Composable
fun FitText(text: String, modifier: Modifier = Modifier, style: TextStyle = LocalTextStyle.current, color: Color = Color.Unspecified, textAlign: TextAlign? = null) =
    Text(text, modifier, color, autoSize = TextAutoSize.StepBased(minFontSize = 8.sp, maxFontSize = style.fontSize), textAlign = textAlign, softWrap = false, maxLines = 1, style = style)

/** Shows a unit behind what was typed, without it becoming part of it. */
private class UnitAfter(private val unit: String) : VisualTransformation {
    override fun filter(text: AnnotatedString) = if (text.isEmpty()) TransformedText(text, OffsetMapping.Identity) else TransformedText(
        text + AnnotatedString(" $unit"),
        object : OffsetMapping {
            override fun originalToTransformed(offset: Int) = offset
            override fun transformedToOriginal(offset: Int) = offset.coerceAtMost(text.length)
        },
    )
    override fun equals(other: Any?) = other is UnitAfter && other.unit == unit
    override fun hashCode() = unit.hashCode()
}

@Composable
fun NumberField(
    label: String, value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier,
    suffix: String? = null, error: String? = null, last: Boolean = false, onDone: () -> Unit = {},
) = BoxWithConstraints(modifier.fillMaxWidth()) {
    // A unit on the right also takes that room from the label, so in a narrow field it follows the number.
    val narrow = maxWidth / LocalDensity.current.fontScale < 130.dp
    TextField(
        value = value,
        onValueChange = { v -> onChange(v.filter { it.isDigit() || it in ".,/ " }.take(12)) },
        modifier = Modifier.fillMaxWidth(),
        label = { FitText(label) },
        suffix = suffix?.takeIf { !narrow }?.let { { Text(it) } },
        visualTransformation = if (narrow && suffix != null) UnitAfter(suffix) else VisualTransformation.None,
        isError = error != null,
        supportingText = error?.let { { Text(it) } },
        singleLine = true, shape = FieldShape, colors = fieldColors(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = if (last) ImeAction.Done else ImeAction.Next),
        keyboardActions = if (last) KeyboardActions(onDone = { onDone() }) else KeyboardActions.Default,
    )
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier, action: String? = null, onAction: () -> Unit = {}) {
    Row(modifier.fillMaxWidth().padding(start = 4.dp, top = 24.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge.copy(fontSize = MaterialTheme.typography.titleMedium.fontSize * 1.15f))
        if (action != null) Text(
            action, Modifier.clip(CircleShape).clickable(onClick = onAction).padding(horizontal = 8.dp, vertical = 4.dp),
            style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

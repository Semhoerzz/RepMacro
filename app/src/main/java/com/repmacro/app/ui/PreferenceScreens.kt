package com.repmacro.app.ui

import androidx.compose.animation.animateColorAsState
import com.repmacro.app.data.TabPlace
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role as SemanticRole
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.repmacro.app.data.AppFont
import com.repmacro.app.data.Background
import com.repmacro.app.data.BodyUnit
import com.repmacro.app.data.Corners
import com.repmacro.app.data.Look
import com.repmacro.app.data.Me
import com.repmacro.app.data.Measures
import com.repmacro.app.data.Nutrients
import com.repmacro.app.data.OwnFont
import com.repmacro.app.data.PhoneFont
import com.repmacro.app.data.PhoneFonts
import com.repmacro.app.data.Role
import com.repmacro.app.data.Theme
import com.repmacro.app.data.Swatch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** A tappable line leading to another page. */
@Composable
fun NavLine(title: String, detail: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 20.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null)
    }
}

@Composable
fun Toggle(title: String, detail: String, on: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().toggleable(on, role = SemanticRole.Checkbox, onValueChange = onChange),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        TickBox(on)
    }
}

// --- units ---

/** Every kind of measurement has its own switch; the two buttons on top set them all at once. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun UnitChoices(m: Measures, onChange: (Measures) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            // Energy isn't part of either system: kcal and kJ are both used with grams.
            Pill("All metric", m.copy(kilojoules = false) == Measures.METRIC) { onChange(Measures.METRIC.copy(kilojoules = m.kilojoules)) }
            Pill("All imperial", m.copy(kilojoules = false) == Measures.IMPERIAL) { onChange(Measures.IMPERIAL.copy(kilojoules = m.kilojoules)) }
        }
        Panel {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                @Composable
                fun <T> line(title: String, options: List<T>, now: T, label: (T) -> String, set: (T) -> Unit) {
                    Text(title, Modifier.padding(top = 4.dp))
                    Segments(options, now, label, set, Modifier.fillMaxWidth())
                }
                val both = listOf(false, true)
                line("Energy", both, m.kilojoules, { if (it) "Kilojoules" else "Calories" }) { onChange(m.copy(kilojoules = it)) }
                line("Food", both, m.foodOunces, { if (it) "Ounces" else "Grams" }) { onChange(m.copy(foodOunces = it)) }
                line("Drinks", both, m.drinkOunces, { if (it) "Fluid ounces" else "Millilitres" }) { onChange(m.copy(drinkOunces = it)) }
                line("Gym weights", both, m.pounds, { if (it) "Pounds" else "Kilograms" }) { onChange(m.copy(pounds = it)) }
                line("Body weight", BodyUnit.entries, m.body, { when (it) { BodyUnit.KG -> "Kilograms"; BodyUnit.LB -> "Pounds"; BodyUnit.STONE -> "Stone" } }) { onChange(m.copy(body = it)) }
                line("Height", both, m.feet, { if (it) "Feet, inches" else "Centimetres" }) { onChange(m.copy(feet = it)) }
            }
        }
        Text(
            "You can still pick any unit for a single food. Protein, carbs and fat stay in grams, as on labels.",
            Modifier.padding(horizontal = 4.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
fun UnitsScreen(m: Measures, onChange: (Measures) -> Unit, onBack: () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        BackBar("Units", onBack)
        Column(Modifier.verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 24.dp)) { UnitChoices(m, onChange) }
    }
}

// --- appearance ---

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Swatches(options: List<Swatch?>, selected: Swatch?, none: Boolean, plainName: String? = null, plainColor: Color? = null, onPick: (Swatch?) -> Unit) {
    val dark = MaterialTheme.colorScheme.background.luminance() < .5f
    val plain = plainName ?: if (LocalTheme.current == Theme.ONE_UI) "One UI blue" else "Plain"
    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        options.forEach { s ->
            val c = if (s == null) plainColor ?: plainAccent(LocalTheme.current, dark) else Color(if (dark) s.dark else s.light)
            val on = !none && s == selected
            Box(
                Modifier.size(48.dp).clip(CircleShape).selectable(on, role = SemanticRole.RadioButton) { onPick(s) }
                    .semantics { contentDescription = s?.label ?: plain },
                contentAlignment = Alignment.Center,
            ) {
                Box(Modifier.size(38.dp).background(c, CircleShape), contentAlignment = Alignment.Center) {
                    if (on) Icon(Icons.Filled.Check, null, tint = if (c.luminance() > .35f) Color.Black else Color.White)
                }
            }
        }
    }
}

/** Background, accent and color sets: what the first-start setup asks. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LookBasics(look: Look, onChange: (Look) -> Unit) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Theme", style = MaterialTheme.typography.titleMedium)
        StyleChoices(look, onChange)
        // OLED Black is always black, and One UI's dark is black already.
        if (look.theme != Theme.OLED) {
            Text("Light or dark", Modifier.padding(top = 10.dp), style = MaterialTheme.typography.titleMedium)
            val one = look.theme == Theme.ONE_UI
            WrapPills(
                if (one) Background.entries - Background.BLACK else Background.entries, if (one && look.background == Background.BLACK) Background.DARK else look.background,
                { it.label }, { onChange(look.copy(background = it)) },
            )
        }
        Panel {
            Box(Modifier.padding(16.dp)) {
                Toggle("Outlines", "Draws a line around checkboxes and choices, so they're easier to see.", look.outlines) { onChange(look.copy(outlines = it)) }
            }
        }
        Text("Buttons and selections", Modifier.padding(top = 10.dp), style = MaterialTheme.typography.titleMedium)
        Panel {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Swatches(listOf(null) + Swatch.entries.filter { it != Swatch.GREY }, look.accent, look.wallpaper) { onChange(look.copy(accent = it, wallpaper = false)) }
                if (Build.VERSION.SDK_INT >= 31) Toggle("Match my wallpaper", "Uses the color Android picks from it.", look.wallpaper) { onChange(look.copy(wallpaper = it)) }
            }
        }
        Text("Graph colors", Modifier.padding(top = 10.dp), style = MaterialTheme.typography.titleMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill("Classic", look.colors == Look.CLASSIC) { onChange(look.copy(colors = Look.CLASSIC)) }
            Pill("Color-blind friendly", look.colors == Look.CLEAR) { onChange(look.copy(colors = Look.CLEAR)) }
        }
        LookPreview()
        if (look.colors != Look.CLASSIC && look.colors != Look.CLEAR) Text("Using your own colors.", style = MaterialTheme.typography.bodySmall, color = muted)
    }
}

/** Each theme as a tiny page in its own colors. */
@Composable
private fun StyleChoices(look: Look, onChange: (Look) -> Unit) = Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
    val context = LocalContext.current
    val phoneDark = isSystemInDarkTheme()
    Theme.entries.forEach { s ->
        val on = look.theme == s
        val of = look.with(s)
        val c = remember(of, phoneDark) { isDark(of, phoneDark).let { d -> schemeFor(of, d, accentFor(of, d, context)) } }
        val shape = MaterialTheme.shapes.medium
        val line = when { on -> MaterialTheme.colorScheme.primary; Hue.outline != null -> Hue.outline!!; else -> MaterialTheme.colorScheme.outlineVariant }
        Column(
            Modifier.weight(1f).clip(shape).selectable(on, role = SemanticRole.RadioButton) { onChange(of) }.padding(2.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Column(Modifier.fillMaxWidth().clip(shape).background(c.background).border(if (on) 3.dp else 1.dp, line, shape).padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                val bar = RoundedCornerShape(50)
                Box(Modifier.align(if (s == Theme.ONE_UI) Alignment.CenterHorizontally else Alignment.Start).size(34.dp, 6.dp).background(c.onBackground, bar))
                repeat(2) {
                    val card = RoundedCornerShape(if (s == Theme.ONE_UI) 10.dp else 7.dp)
                    Box(Modifier.fillMaxWidth().height(22.dp).background(c.surfaceContainerLowest, card).border(1.dp, if (s == Theme.OLED) c.outlineVariant else Color.Transparent, card).padding(horizontal = 8.dp), Alignment.CenterStart) {
                        Box(Modifier.size(if (it == 0) 26.dp else 18.dp, 5.dp).background(if (it == 0) c.primary else c.onSurfaceVariant, bar))
                    }
                }
            }
            Text(
                s.label, Modifier.padding(bottom = 6.dp), textAlign = TextAlign.Center, style = MaterialTheme.typography.labelLarge, maxLines = 1,
                autoSize = TextAutoSize.StepBased(minFontSize = 9.sp, maxFontSize = MaterialTheme.typography.labelLarge.fontSize),
            )
        }
    }
}

/** Where the tabs go, each as a tiny page. */
@Composable
private fun TabChoices(look: Look, onChange: (Look) -> Unit) = Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
    TabPlace.entries.forEach { t ->
        val on = look.tabs == t
        val shape = MaterialTheme.shapes.medium
        val c = MaterialTheme.colorScheme
        val line by animateColorAsState(when { on -> c.primary; Hue.outline != null -> Hue.outline!!; else -> c.outlineVariant }, label = "place")
        Column(
            Modifier.weight(1f).clip(shape).selectable(on, role = SemanticRole.RadioButton) { onChange(look.copy(tabs = t)) }.padding(2.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            val dot = RoundedCornerShape(50)
            Box(Modifier.fillMaxWidth().height(76.dp).clip(shape).background(c.background).border(if (on) 3.dp else 1.dp, line, shape).padding(12.dp)) {
                if (t == TabPlace.MENU) Column(verticalArrangement = Arrangement.spacedBy(4.dp)) { repeat(3) { Box(Modifier.size(20.dp, 3.dp).background(c.primary, dot)) } }
                else Row(Modifier.fillMaxWidth().align(if (t == TabPlace.TOP) Alignment.TopCenter else Alignment.BottomCenter), Arrangement.SpaceBetween) {
                    repeat(5) { Box(Modifier.size(8.dp).background(if (it == 0) c.primary else c.onSurfaceVariant, dot)) }
                }
                Box(Modifier.fillMaxWidth().height(20.dp).align(if (t == TabPlace.BOTTOM) Alignment.TopCenter else Alignment.BottomCenter).background(c.surfaceContainerLowest, RoundedCornerShape(6.dp)).border(1.dp, c.outlineVariant, RoundedCornerShape(6.dp)))
            }
            FitText(t.label, Modifier.padding(bottom = 6.dp), MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun LookPreview() = Panel {
    Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        NutrientMeter(LocalMeasures.current.energyName, 1240.0, 2000.0, "energy", Hue.calories)
        NutrientMeter("Protein", 84.0, 125.0, "g", Hue.protein)
        NutrientMeter("Fat", 41.0, 67.0, "g", Hue.fat)
        NutrientMeter("Carbs", 133.0, 225.0, "g", Hue.carbs)
        MacroSplitBar(Nutrients(1240.0, 84.0, 133.0, 41.0))
        Text("Example numbers", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun AppearanceScreen(look: Look, me: Me, onChange: (Look) -> Unit, onPickWall: () -> Unit, onAddFont: () -> Unit, onRemoveFont: (OwnFont) -> Unit, onBack: () -> Unit) {
    var open by rememberSaveable { mutableStateOf<Role?>(null) }
    val dark = MaterialTheme.colorScheme.background.luminance() < .5f
    Column(Modifier.fillMaxSize()) {
        BackBar("Appearance", onBack)
        Column(Modifier.verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Tabs", style = MaterialTheme.typography.titleMedium)
            TabChoices(look, onChange)
            Text("Background", Modifier.padding(top = 10.dp), style = MaterialTheme.typography.titleMedium)
            WallChoices(look, me, true, onChange, onPickWall)
            Spacer(Modifier.height(10.dp))
            LookBasics(look, onChange)
            Panel {
                Role.entries.forEach { r ->
                    val now = look.colors.getValue(r)
                    Row(
                        Modifier.fillMaxWidth().clickable { open = if (open == r) null else r }.padding(horizontal = 18.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(Modifier.size(20.dp).background(Color(if (dark) now.dark else now.light), CircleShape))
                        Text(r.label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                        Text(now.label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Icon(if (open == r) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown, null)
                    }
                    if (open == r) Box(Modifier.padding(start = 14.dp, end = 14.dp, bottom = 12.dp)) {
                        Swatches(Swatch.entries, now, false) { s ->
                            // Taking another item's color swaps the two, so no two ever look the same.
                            val owner = look.colors.entries.find { it.value == s }?.key
                            onChange(look.copy(colors = look.colors + (r to s!!) + (if (owner != null && owner != r) mapOf(owner to now) else emptyMap())))
                        }
                    }
                    if (r != Role.entries.last()) HorizontalDivider(Modifier.padding(horizontal = 18.dp), color = MaterialTheme.colorScheme.outlineVariant)
                }
            }
            Text("Font", Modifier.padding(top = 10.dp), style = MaterialTheme.typography.titleMedium)
            FontChoices(look, onChange, onAddFont, onRemoveFont)
            Text("Corners", Modifier.padding(top = 10.dp), style = MaterialTheme.typography.titleMedium)
            Segments(Corners.entries, look.corners, { it.label }, { onChange(look.copy(corners = it)) }, Modifier.fillMaxWidth())
        }
    }
}

/** Every font written in itself. */
@Composable
private fun FontChoices(look: Look, onChange: (Look) -> Unit, onAdd: () -> Unit, onRemove: (OwnFont) -> Unit) = Panel {
    val context = LocalContext.current
    @Composable
    fun line(id: String, name: String, detail: String, own: OwnFont? = null) {
        val on = look.font == id
        val family = remember(id) { familyFor(context, id) }
        Row(
            Modifier.fillMaxWidth().selectable(on, role = SemanticRole.RadioButton) { onChange(look.copy(font = id)) }.padding(start = 18.dp, end = 8.dp).heightIn(min = 60.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
                Text(name, style = MaterialTheme.typography.titleMedium.copy(fontFamily = family), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(detail, style = MaterialTheme.typography.bodySmall.copy(fontFamily = family), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (on) TickBox(true, Modifier.padding(horizontal = 10.dp))
            if (own != null) IconButton({ onRemove(own) }) { Icon(Icons.Filled.Close, "Remove $name") }
        }
        HorizontalDivider(Modifier.padding(horizontal = 18.dp), color = MaterialTheme.colorScheme.outlineVariant)
    }
    AppFont.entries.forEach { line(it.name, it.label, it.detail) }
    // The fonts that came with the phone, found when asked for. The one in use always shows.
    var more by rememberSaveable { mutableStateOf(false) }
    val installed by produceState<List<PhoneFont>?>(null, more) { if (more) value = withContext(Dispatchers.IO) { PhoneFonts.all() } }
    val used = PhoneFont.parse(look.font)
    if (more) (installed.orEmpty() + listOfNotNull(used)).distinctBy { it.id }.forEach { line(it.id, it.name, "On this phone, 1,234 kcal") }
    else if (used != null) line(used.id, used.name, "On this phone, 1,234 kcal")
    Row(Modifier.fillMaxWidth().clickable { more = !more }.padding(horizontal = 18.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(if (more) "Hide this phone's fonts" else "More fonts on this phone", style = MaterialTheme.typography.bodyLarge)
            val n = installed?.size
            if (more) Text(
                if (n == null) "Looking for fonts" else if (n == 0) "No other fonts found" else "Found $n", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Icon(if (more) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown, null)
    }
    HorizontalDivider(Modifier.padding(horizontal = 18.dp), color = MaterialTheme.colorScheme.outlineVariant)
    look.ownFonts.forEach { line(it.file, it.name, "Your font, 1,234 kcal", it) }
    Row(Modifier.fillMaxWidth().clickable(onClick = onAdd).padding(horizontal = 18.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("Add your own font", style = MaterialTheme.typography.bodyLarge)
            Text("Pick a .ttf or .otf file from your phone.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(Icons.Filled.Add, null)
    }
}

/** One of a few answers, with room for an explanation. */
@Composable
fun Choice(title: String, detail: String?, selected: Boolean, onClick: () -> Unit) {
    val shape = MaterialTheme.shapes.medium
    val line by animateColorAsState(if (selected) MaterialTheme.colorScheme.primary else Hue.outline ?: MaterialTheme.colorScheme.primary.copy(alpha = 0f), label = "choice")
    Row(
        Modifier.fillMaxWidth().clip(shape).background(MaterialTheme.colorScheme.surfaceContainerLowest)
            .border(if (selected && Hue.outline != null) 4.dp else 2.dp, line, shape)
            .selectable(selected, role = SemanticRole.RadioButton, onClick = onClick).padding(horizontal = 18.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (detail != null) Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (selected) TickBox(true, Modifier.pop()) else Box(Modifier.height(30.dp))
    }
}

package com.repmacro.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.repmacro.app.data.DEFAULT_MODULES
import com.repmacro.app.data.Module
import com.repmacro.app.data.Style
import com.repmacro.app.data.Widget

private fun Module.name() = if (widget == Widget.HEADING && title.isNotBlank()) title else widget.label

private fun Module.summary() = listOfNotNull(
    if (widget.styles.size > 1 || widget == Widget.HEADING) style.label else null,
    if (widget.periods.size > 1) "$days days" else null,
    if (widget.wideOnly) null else if (wide) "full width" else "half width",
).joinToString(", ").ifEmpty { "Full width" }.replaceFirstChar { it.uppercase() }

/** The cards in order. Tapping one opens its options. */
@Composable
fun CustomizeScreen(modules: List<Module>, onChange: (List<Module>) -> Unit, onEdit: (Module) -> Unit, onAdd: () -> Unit, onReset: () -> Unit, onBack: () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        BackBar("Customize dashboard", onBack) { if (modules != DEFAULT_MODULES) TextButton(onReset) { Text("Reset") } }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 16.dp)) {
            Text(
                "Tap a card to change its graph, size or period.",
                Modifier.padding(start = 4.dp, bottom = 12.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (modules.isNotEmpty()) Panel {
                modules.forEachIndexed { i, m ->
                    fun move(by: Int) = onChange(modules.toMutableList().apply { add(i + by, removeAt(i)) })
                    Row(Modifier.clickable { onEdit(m) }.padding(start = 18.dp, end = 8.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(m.name(), style = MaterialTheme.typography.bodyLarge)
                            Text(m.summary(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        IconButton({ move(1) }, enabled = i < modules.lastIndex) { Icon(Icons.Filled.KeyboardArrowDown, "Move ${m.name()} down") }
                        IconButton({ move(-1) }, enabled = i > 0) { Icon(Icons.Filled.KeyboardArrowUp, "Move ${m.name()} up") }
                    }
                    if (i < modules.lastIndex) HorizontalDivider(Modifier.padding(horizontal = 18.dp), color = MaterialTheme.colorScheme.outlineVariant)
                }
            }
        }
        Button(onAdd, Modifier.fillMaxWidth().padding(16.dp)) { Text("Add a card") }
    }
}

@Composable
fun AddCardScreen(onPick: (Widget) -> Unit, onBack: () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        BackBar("Add a card", onBack)
        Column(Modifier.verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 24.dp)) {
            Panel {
                Widget.entries.forEach { w ->
                    Row(Modifier.fillMaxWidth().clickable { onPick(w) }.padding(horizontal = 18.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(w.label, style = MaterialTheme.typography.bodyLarge)
                            Text(w.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Icon(Icons.Filled.Add, null)
                    }
                    if (w != Widget.entries.last()) HorizontalDivider(Modifier.padding(horizontal = 18.dp), color = MaterialTheme.colorScheme.outlineVariant)
                }
            }
        }
    }
}

@Composable
fun EditCardScreen(m: Module, data: DashData, onChange: (Module) -> Unit, onRemove: () -> Unit, onBack: () -> Unit) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Column(Modifier.fillMaxSize().imePadding()) {
        BackBar(m.widget.label, onBack)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // A picture of the card: its own buttons do nothing here.
            Row(Modifier.fillMaxWidth().clearAndSetSemantics {}, horizontalArrangement = Arrangement.Center) {
                Box(Modifier.fillMaxWidth(if (m.wide) 1f else .5f)) { ModuleCard(m, data, DashActions({}, {}, {})) }
            }
            if (m.widget == Widget.HEADING) {
                var text by rememberSaveable { mutableStateOf(m.title) }
                TextField(
                    text, { text = it.take(40); onChange(m.copy(title = text.trim())) }, Modifier.fillMaxWidth(), label = { Text("Text") }, singleLine = true,
                    shape = FieldShape, colors = fieldColors(), keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                )
            }
            if (m.widget.styles.size > 1) {
                Text("Show as", Modifier.padding(top = 8.dp), style = MaterialTheme.typography.titleMedium)
                Pills(m.widget.styles, m.style, Style::label, { onChange(m.copy(style = it)) })
            }
            if (m.widget.periods.size > 1) {
                Text("Period", Modifier.padding(top = 8.dp), style = MaterialTheme.typography.titleMedium)
                Segments(m.widget.periods, m.days, { "$it days" }, { onChange(m.copy(days = it)) }, Modifier.fillMaxWidth())
            }
            if (!m.widget.wideOnly) {
                Text("Size", Modifier.padding(top = 8.dp), style = MaterialTheme.typography.titleMedium)
                Segments(listOf(false, true), m.wide, { if (it) "Full width" else "Half width" }, { onChange(m.copy(wide = it)) }, Modifier.fillMaxWidth())
            }
            Text(m.widget.detail + ".", style = MaterialTheme.typography.bodySmall, color = muted)
        }
        Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(onRemove, Modifier.weight(1f)) { Text("Remove", color = MaterialTheme.colorScheme.error) }
            Button(onBack, Modifier.weight(1f)) { Text("Done") }
        }
    }
}

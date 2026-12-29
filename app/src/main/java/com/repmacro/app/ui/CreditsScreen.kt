package com.repmacro.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Surface
import androidx.compose.runtime.produceState
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.repmacro.app.data.Credit
import com.repmacro.app.data.FONT_CREDITS
import com.repmacro.app.data.OTHER_CREDITS
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun CreditsScreen(onBack: () -> Unit) = Column(Modifier.fillMaxSize()) {
    BackBar("Credits", onBack)
    Column(Modifier.verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 24.dp)) {
        Text("RepMacro is built on work these people chose to share. Thank you.", Modifier.padding(horizontal = 4.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        SectionTitle("Fonts")
        CreditList(FONT_CREDITS)
        SectionTitle("Data, pictures and code")
        CreditList(OTHER_CREDITS)
    }
}

@Composable
private fun CreditList(list: List<Credit>) = Panel { list.forEachIndexed { i, c ->
    if (i > 0) HorizontalDivider(Modifier.padding(horizontal = 18.dp), color = MaterialTheme.colorScheme.outlineVariant)
    CreditLine(c)
} }

@Composable
private fun CreditLine(c: Credit) {
    val context = LocalContext.current
    val links = LocalUriHandler.current
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    var open by remember { mutableStateOf(false) }
    Column(Modifier.padding(start = 18.dp, end = 18.dp, top = 14.dp, bottom = 6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(c.what, style = MaterialTheme.typography.titleMedium)
        Text("By ${c.who}", style = MaterialTheme.typography.bodyMedium)
        Text(c.terms, style = MaterialTheme.typography.bodySmall, color = muted)
        if (open && c.license != null) {
            val text by produceState<String?>(null) { value = withContext(Dispatchers.IO) { context.assets.open("licenses/${c.license}").bufferedReader().use { it.readText().trim() } } }
            text?.let { if (it.length < 100_000) Text(it, Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodySmall, color = muted) else LongText(c.what, it) { open = false } }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (c.license != null) TextButton({ open = !open }, Modifier.semantics { contentDescription = "${if (open) "Hide" else "Read"} the license of ${c.what}" }) { Text(if (open) "Hide license" else "License") }
            // Phones without a browser throw here.
            if (c.url != null) TextButton({ runCatching { links.openUri(c.url) } }, Modifier.semantics { contentDescription = "Website of ${c.what}" }) { Text("Website") }
        }
    }
}

/** A text as long as a book, of which only the visible part is laid out. */
@Composable
private fun LongText(title: String, text: String, onClose: () -> Unit) = Dialog(onClose, DialogProperties(usePlatformDefaultWidth = false)) {
    val parts = remember(text) { text.split(Regex("\n{2,}")) }
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.safeDrawingPadding()) {
            BackBar(title, onClose)
            LazyColumn(contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(parts) { Text(it, style = MaterialTheme.typography.bodySmall) }
            }
        }
    }
}

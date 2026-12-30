package com.repmacro.app.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.repmacro.app.data.Block
import com.repmacro.app.data.DEFAULT_BLOCKS
import com.repmacro.app.data.Figure
import com.repmacro.app.data.MAX_FIGURES
import com.repmacro.app.data.Me
import com.repmacro.app.data.Picture
import com.repmacro.app.data.ProfilePictures
import com.repmacro.app.data.Swatch
import com.repmacro.app.data.Wall
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun isDark() = MaterialTheme.colorScheme.background.luminance() < .5f
@Composable
internal fun Swatch.color() = Color(if (isDark()) dark else light)

/** A picture from the profile, or null while it loads and when there is none. */
@Composable
internal fun rememberPicture(name: String?, shrink: Int = 1): Bitmap? {
    val context = LocalContext.current.applicationContext
    var shown by remember(name) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(name) { if (name != null) shown = withContext(Dispatchers.IO) { ProfilePictures.load(context, name, shrink) } }
    return shown
}

/** Behind the whole You tab, status bar included. The page keeps its words on cards, so any picture works. Without one the app's own background shows. */
@Composable
fun ProfileBackground(me: Me) {
    if (!me.hasBackground) return
    val page = MaterialTheme.colorScheme.background
    val picture = rememberPicture(me.backgroundPicture)
    val color = me.background?.color()
    Box(Modifier.fillMaxSize().background(page)) {
        if (picture != null) {
            Image(picture.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            // Keeps the clock and the battery readable.
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to page.copy(alpha = .75f), .09f to page.copy(alpha = .15f), 1f to page.copy(alpha = .15f))))
        } else if (me.backgroundPicture == null && me.scene != null) Scene(me.scene, me, onCards = true)
        else if (me.backgroundPicture == null && color != null) Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(lerp(page, color, .5f), lerp(page, color, .12f)))))
    }
}

@Composable
fun Banner(me: Me, modifier: Modifier = Modifier) {
    val picture = rememberPicture(me.bannerPicture)
    val color = me.banner?.color() ?: Hue.training
    Box(modifier.fillMaxWidth().aspectRatio(Picture.BANNER.width / Picture.BANNER.height.toFloat()).clipToBounds().background(color)) {
        if (me.bannerPicture != null) { if (picture != null) Image(picture.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
        // Weight plates, seen from the side of the bar.
        else Canvas(Modifier.fillMaxSize()) {
            drawRect(Brush.linearGradient(listOf(lerp(color, Color.White, .12f), lerp(color, Color.Black, .45f))))
            for ((x, y, r) in listOf(Triple(.86f, .3f, .62f), Triple(.56f, 1.02f, .42f), Triple(.2f, -.05f, .3f))) {
                val at = Offset(size.width * x, size.height * y); val radius = size.height * r
                drawCircle(Color.White.copy(alpha = .07f), radius, at)
                for (f in listOf(1f, .72f, .2f)) drawCircle(Color.White.copy(alpha = .16f), radius * f, at, style = Stroke(2.dp.toPx()))
            }
        }
    }
}

@Composable
fun Avatar(me: Me, size: Dp, modifier: Modifier = Modifier) {
    val picture = rememberPicture(me.photo)
    val card = MaterialTheme.colorScheme.surfaceContainerLowest
    val color = me.banner?.color() ?: Hue.training
    Box(modifier.size(size).background(card, CircleShape).padding(4.dp).clip(CircleShape).background(lerp(card, color, .3f)), contentAlignment = Alignment.Center) {
        if (picture != null) Image(picture.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        // Initials are a picture too: they don't grow with the text size.
        else if (me.photo == null && me.initials.isNotEmpty()) Text(me.initials, Modifier.clearAndSetSemantics {}, fontSize = (size.value * .34f / androidx.compose.ui.platform.LocalDensity.current.fontScale).sp, style = MaterialTheme.typography.headlineMedium)
        else if (me.photo == null) Icon(Icons.Filled.Person, null, Modifier.size(size * .5f))
    }
}

/** Banner, picture, name and the numbers someone chose, like the top of a public profile. */
@Composable
fun ProfileHeader(me: Me, figures: List<Pair<String, String>>, since: String?, onEdit: () -> Unit) = Panel {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Box {
        Banner(me)
        Row(Modifier.align(Alignment.BottomStart).offset(y = 44.dp).padding(horizontal = 14.dp)) { Avatar(me, 96.dp) }
    }
    Row(Modifier.fillMaxWidth().padding(start = 116.dp, end = 14.dp, top = 8.dp), horizontalArrangement = Arrangement.End) {
        OutlinedButton(onEdit, Modifier.heightIn(min = 40.dp)) { Text("Edit profile", maxLines = 1) }
    }
    Column(Modifier.padding(start = 18.dp, end = 18.dp, top = 6.dp, bottom = 18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (me.name.isBlank()) Text("Add your name", Modifier.clickable(onClick = onEdit), style = MaterialTheme.typography.headlineSmall, color = muted)
        else Text(me.name.trim(), style = MaterialTheme.typography.headlineSmall)
        if (me.bio.isNotBlank()) Text(me.bio.trim())
        if (since != null) Text(since, style = MaterialTheme.typography.bodySmall, color = muted)
        if (figures.isNotEmpty()) Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            figures.forEach { (label, value) ->
                Column(Modifier.weight(1f).semantics(mergeDescendants = true) {}) {
                    FitText(value, style = MaterialTheme.typography.titleLarge)
                    Text(label, style = MaterialTheme.typography.bodySmall, color = muted)
                }
            }
        }
    }
}

@Composable
internal fun PictureButtons(what: String, has: Boolean, onPick: () -> Unit, onRemove: () -> Unit) = Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    OutlinedButton(onPick) { Text(if (has) "Change $what" else "Choose $what") }
    if (has) TextButton(onRemove) { Text("Remove") }
}

/** Changes show right away, so there is nothing to save. */
@Composable
fun EditProfileScreen(me: Me, onChange: ((Me) -> Me) -> Unit, onPick: (Picture) -> Unit, onPins: () -> Unit, onInfo: () -> Unit, onBack: () -> Unit) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    var name by rememberSaveable { mutableStateOf(me.name) }
    var bio by rememberSaveable { mutableStateOf(me.bio) }
    val reorder = rememberReorder(me.blocks.map { it.block.ordinal.toLong() })
    val move = { id: Long, by: Int -> onChange { it.move(Block.entries[id.toInt()], by) } }
    Column(Modifier.fillMaxSize().imePadding()) {
        BackBar("Edit profile", onBack)
        LazyColumn(Modifier.weight(1f), reorder.list, contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item(key = "pictures") {
                Panel {
                    Box(Modifier.clearAndSetSemantics {}) {
                        Banner(me)
                        Row(Modifier.align(Alignment.BottomStart).offset(y = 44.dp).padding(horizontal = 14.dp)) { Avatar(me, 96.dp) }
                    }
                    Column(Modifier.padding(start = 18.dp, end = 18.dp, top = 56.dp, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        PictureButtons("photo", me.photo != null, { onPick(Picture.PHOTO) }) { onChange { it.copy(photo = null) } }
                        PictureButtons("banner", me.bannerPicture != null, { onPick(Picture.BANNER) }) { onChange { it.copy(bannerPicture = null) } }
                        PictureButtons("background", me.backgroundPicture != null, { onPick(Picture.BACKGROUND) }) { onChange { it.copy(backgroundPicture = null) } }
                    }
                }
            }
            item(key = "words") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    TextField(
                        name, { v -> name = v.take(40); onChange { it.copy(name = name) } }, Modifier.fillMaxWidth(), label = { Text("Name") }, singleLine = true, shape = FieldShape, colors = fieldColors(),
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Next),
                    )
                    TextField(
                        bio, { v -> bio = v.take(160); onChange { it.copy(bio = bio) } }, Modifier.fillMaxWidth(), label = { Text("About you") }, maxLines = 4, shape = FieldShape, colors = fieldColors(),
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    )
                }
            }
            item(key = "colors") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Banner color", Modifier.padding(start = 4.dp, top = 8.dp), style = MaterialTheme.typography.titleMedium)
                    Swatches(listOf(null) + Swatch.entries, me.banner, me.bannerPicture != null, "Training color", Hue.training) { c -> onChange { it.copy(banner = c, bannerPicture = null) } }
                    Text("Background", Modifier.padding(start = 4.dp, top = 8.dp), style = MaterialTheme.typography.titleMedium)
                    SceneChoices(me) { w -> onChange { it.withScene(w) } }
                    Text("Background color", Modifier.padding(start = 4.dp, top = 8.dp), style = MaterialTheme.typography.titleMedium)
                    Swatches(listOf(null) + Swatch.entries, me.background, me.backgroundPicture != null, "No color", MaterialTheme.colorScheme.surfaceContainerHighest) { c -> onChange { it.withBackground(c) } }
                    if (me.backgroundPicture == null && me.scene == Wall.BUBBLES) Text("The bubbles take on this color.", Modifier.padding(horizontal = 4.dp), style = MaterialTheme.typography.bodySmall, color = muted)
                    if (me.bannerPicture != null || me.backgroundPicture != null) Text("Choosing a color replaces the picture.", Modifier.padding(horizontal = 4.dp), style = MaterialTheme.typography.bodySmall, color = muted)
                }
            }
            item(key = "figures") {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Numbers under your name", Modifier.padding(start = 4.dp, top = 8.dp), style = MaterialTheme.typography.titleMedium)
                    Text("Choose up to $MAX_FIGURES.", Modifier.padding(horizontal = 4.dp), style = MaterialTheme.typography.bodySmall, color = muted)
                    MultiPills(Figure.entries, me.figures.toSet(), { it.label }) { f -> onChange { it.toggle(f) } }
                }
            }
            item(key = "blocks") {
                Row(Modifier.fillMaxWidth().padding(start = 4.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("On your profile", style = MaterialTheme.typography.titleMedium)
                        Text("Drag the bar to change the order.", style = MaterialTheme.typography.bodySmall, color = muted)
                    }
                    if (me.blocks != DEFAULT_BLOCKS) TextButton({ onChange { it.copy(blocks = DEFAULT_BLOCKS) } }) { Text("Reset") }
                }
            }
            items(reorder.order, key = { it }) { id ->
                val b = me.blocks.find { it.block.ordinal.toLong() == id } ?: return@items
                DragRow(reorder, id) {
                    Panel {
                        Box {
                            Box(Modifier.padding(start = DragBarWidth + 14.dp, end = 14.dp, top = 10.dp, bottom = 10.dp)) { Toggle(b.block.label, b.block.detail, b.on) { on -> onChange { it.show(b.block, on) } } }
                            DragBar(reorder, id, b.block.label, move)
                        }
                    }
                }
            }
            item(key = "more") {
                Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(onPins, Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Pin badges", textAlign = TextAlign.Center) }
                    OutlinedButton(onInfo, Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Age, height, weight and goals", textAlign = TextAlign.Center) }
                    Text("Your profile stays on this phone. Nobody else can see it.", Modifier.padding(horizontal = 4.dp), style = MaterialTheme.typography.bodySmall, color = muted)
                }
            }
        }
    }
}

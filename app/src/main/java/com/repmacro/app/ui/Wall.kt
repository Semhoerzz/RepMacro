package com.repmacro.app.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.repmacro.app.data.Look
import com.repmacro.app.data.Me
import com.repmacro.app.data.Wall
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

/** Behind every page. Many pages have words right on it, so whatever it shows has to leave those readable. */
@Composable
fun AppBackground(look: Look, me: Me, small: Boolean = false) {
    val page = MaterialTheme.colorScheme.background
    Box(Modifier.fillMaxSize().background(page).clipToBounds()) {
        when (look.wall) {
            Wall.NONE -> {}
            Wall.OWN -> VeiledPicture(look.wallPicture, small)
            // The one of the You tab was made to go behind cards, so here it gets a veil too.
            Wall.PROFILE -> if (me.backgroundPicture != null) VeiledPicture(me.backgroundPicture, small) else if (me.scene != null) Scene(me.scene, me) else me.background?.color()?.let { c ->
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(tinted(page, c))))
            }
            else -> Scene(look.wall, me)
        }
    }
}

/** The color from the top down, no stronger than words on it allow. */
@Composable
private fun tinted(page: Color, c: Color) = MaterialTheme.colorScheme.onSurfaceVariant.let { ink -> remember(page, c, ink) { tint(page, c, ink, 0f) } }

/** Leaves room for something white on top, as strong as [shine]. */
fun tint(page: Color, c: Color, ink: Color, shine: Float): List<Color> {
    val most = generateSequence(.5f) { it - .02f }.first { it <= .02f || lerp(page, c, it).let { b -> minOf(contrast(b, ink), contrast(lerp(b, Color.White, shine), ink)) } >= READABLE }
    return listOf(lerp(page, c, most), lerp(page, c, most / 2))
}

@Composable
private fun VeiledPicture(name: String?, small: Boolean) {
    val picture = rememberPicture(name, if (small) 4 else 1) ?: return
    val page = MaterialTheme.colorScheme.background
    val ink = MaterialTheme.colorScheme.onSurfaceVariant
    val veil = remember(picture, page, ink) { veilFor(picture, page, ink) }
    Image(picture.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
    Box(Modifier.fillMaxSize().background(page.copy(alpha = veil)))
}

/** What small text needs, by the accessibility guidelines. */
const val READABLE = 4.5f

fun contrast(a: Color, b: Color): Float { val (x, y) = a.luminance() to b.luminance(); return (maxOf(x, y) + .05f) / (minOf(x, y) + .05f) }

/** How much of the page's own color has to go over a picture before [ink] can be read on it: little on a calm dark photo, a lot on a bright one. */
fun veilFor(picture: Bitmap, page: Color, ink: Color): Float {
    val small = Bitmap.createScaledBitmap(picture, 24, 48, true)
    val spots = IntArray(24 * 48).also { small.getPixels(it, 0, 24, 0, 0, 24, 48) }.map { Color(it).copy(alpha = 1f) }
    // A few bright spots, like a lamp, don't have to dim everything.
    val allowed = spots.size / 50
    return generateSequence(.2f) { it + .05f }.first { v -> v >= .9f || spots.count { contrast(lerp(it, page, v), ink) < READABLE } <= allowed }.coerceAtMost(.9f)
}

/** The drawn backgrounds. They are drawn by the app itself, so they fit every screen and take no space. With all words [onCards] the bubbles can be brighter. */
@Composable
fun Scene(wall: Wall, me: Me, onCards: Boolean = false) {
    val dark = isDark()
    val colors = tintedBubbles(me, onCards)
    Canvas(Modifier.fillMaxSize().clipToBounds()) { if (wall == Wall.BUBBLES) bubbles(colors) else scene(wall, dark) }
}

@Composable
private fun tintedBubbles(me: Me, onCards: Boolean): List<Color> {
    val page = MaterialTheme.colorScheme.background; val ink = MaterialTheme.colorScheme.onSurfaceVariant
    val c = (me.background ?: me.banner)?.color() ?: Hue.training
    return remember(page, ink, c, onCards) { if (onCards) listOf(lerp(page, c, .6f), lerp(page, c, .25f)) else tint(page, c, ink, BUBBLE_SHINE) }
}

/** A ring on top of a filled circle. */
const val BUBBLE_SHINE = .19f

/** Like the banner of the profile, but for a whole page. */
fun DrawScope.bubbles(colors: List<Color>) {
    drawRect(Brush.verticalGradient(colors))
    for ((x, y, r) in listOf(Triple(.92f, .1f, .46f), Triple(.12f, .33f, .3f), Triple(.8f, .56f, .36f), Triple(.16f, .82f, .44f), Triple(.95f, .93f, .26f))) {
        val at = Offset(size.width * x, size.height * y); val radius = size.width * r
        drawCircle(Color.White.copy(alpha = .05f), radius, at)
        for (f in listOf(1f, .72f, .2f)) drawCircle(Color.White.copy(alpha = .11f), radius * f, at, style = Stroke(2.dp.toPx()))
    }
}

fun DrawScope.scene(wall: Wall, dark: Boolean) {
    fun c(night: Long, day: Long) = Color(if (dark) night else day)
    fun down(colors: List<Color>) = drawRect(Brush.verticalGradient(colors))
    val w = size.width; val h = size.height
    /** Everything below a line across the screen; [y] gets and returns shares of the width and height. */
    fun hills(color: Color, y: (Float) -> Float) = drawPath(Path().apply {
        moveTo(0f, h); for (i in 0..STEPS) { val x = i / STEPS.toFloat(); lineTo(x * w, y(x) * h) }; lineTo(w, h); close()
    }, color)
    fun wave(x: Float, times: Float, shift: Float) = sin((x * times + shift) * 2 * PI).toFloat()
    when (wall) {
        Wall.AURORA -> {
            down(listOf(c(0xFF0B1024, 0xFFEAF0FC), c(0xFF0A1518, 0xFFE9F6F1)))
            for ((x, y, r, color) in listOf(
                Blob(.1f, .12f, .95f, c(0xFF1A3F82, 0xFFBCD2FA)), Blob(1f, .3f, .9f, c(0xFF46277A, 0xFFDCC8F8)),
                Blob(.05f, .62f, .95f, c(0xFF0C524C, 0xFFB5E6DB)), Blob(.95f, .95f, 1f, c(0xFF173E70, 0xFFC3DCFA)),
            )) drawCircle(Brush.radialGradient(listOf(color, color.copy(alpha = 0f)), Offset(x * w, y * h), r * w), r * w, Offset(x * w, y * h))
        }
        Wall.SUNSET -> {
            down(listOf(c(0xFF1C1440, 0xFFDDD6F7), c(0xFF4A1F4E, 0xFFF8D4DE), c(0xFF602C24, 0xFFFFDFC0), c(0xFF33201C, 0xFFFFEBD6)))
            val at = Offset(w * .5f, h * .6f); val r = w * .27f
            drawCircle(Brush.radialGradient(listOf(c(0xFF7A3F24, 0xFFFFF3DC), c(0x007A3F24, 0x00FFF3DC)), at, r * 2.2f), r * 2.2f, at)
            drawCircle(c(0xFF7C3B1F, 0xFFFFF6E4), r, at)
            drawRect(Brush.verticalGradient(listOf(c(0xFF3A1D33, 0xFFF3CDD0), c(0xFF120E22, 0xFFDCD2F0)), h * .64f, h), Offset(0f, h * .64f), Size(w, h * .36f))
            // The sun on the water, narrower and further apart towards the viewer.
            for (i in 0..6) { val wide = r * (1.7f - i * .2f); drawRect(c(0xFF7A3F24, 0xFFFFF0DA).copy(alpha = .8f - i * .1f), Offset(at.x - wide / 2, h * (.655f + i * i * .0035f + i * .012f)), Size(wide, h * .005f)) }
        }
        Wall.MOUNTAINS -> {
            down(listOf(c(0xFF14233D, 0xFFDCE9FA), c(0xFF33415A, 0xFFF6EEE9)))
            drawCircle(c(0xFF454F66, 0xFFFFFBF0), w * .12f, Offset(w * .74f, h * .2f))
            // Sharp ridges, each closer one darker.
            fun ridge(x: Float, base: Float, tall: Float, seed: Int): Float {
                val rnd = Random(seed); val tops = List(7) { rnd.nextFloat() }
                val p = x * 5.999f; val i = p.toInt(); val f = p - i
                return base - tall * (tops[i] * (1 - f) + tops[i + 1] * f + .07f * wave(x, 7.3f, seed * .1f) + .03f * wave(x, 13.7f, seed * .3f))
            }
            hills(c(0xFF2B3A55, 0xFFCAD9EE)) { ridge(it, .52f, .2f, 4) }
            hills(c(0xFF21304A, 0xFFB9CCE6)) { ridge(it, .64f, .2f, 11) }
            hills(c(0xFF18253B, 0xFFC6D5E8)) { ridge(it, .78f, .18f, 23) }
            hills(c(0xFF101A2B, 0xFFD6E1EF)) { ridge(it, .92f, .16f, 8) }
        }
        Wall.FOREST -> {
            down(listOf(c(0xFF1D3330, 0xFFE4F1EC), c(0xFF26403A, 0xFFF3F7EE)))
            // Rows of firs that come out of the mist.
            fun firs(color: Color, base: Float, tall: Float, n: Int, seed: Int) {
                val rnd = Random(seed)
                drawRect(color, Offset(0f, h * base), Size(w, h * (1 - base) + 1))
                repeat(n) { i ->
                    val x = w * (i + .5f + (rnd.nextFloat() - .5f) * .7f) / n; val t = h * tall * (.6f + .4f * rnd.nextFloat()); val foot = h * base + 1
                    drawPath(Path().apply {
                        for (k in 0..2) { val top = foot - t + t * .26f * k; val low = foot - t + t * (.5f + .25f * k); val half = t * (.11f + .055f * k); moveTo(x, top); lineTo(x + half, low); lineTo(x - half, low); close() }
                    }, color)
                }
            }
            firs(c(0xFF2A4A43, 0xFFCFE4DB), .5f, .16f, 13, 3); firs(c(0xFF1F3B35, 0xFFBDD8CD), .66f, .2f, 10, 5)
            firs(c(0xFF152B27, 0xFFC9E0D3), .82f, .24f, 8, 9); firs(c(0xFF0D1D1A, 0xFFDAEBDF), .99f, .26f, 6, 2)
        }
        Wall.WAVES -> {
            down(listOf(c(0xFF0C1B33, 0xFFEFF6FE), c(0xFF0C1B33, 0xFFE3F0FD)))
            for (i in 0..5) hills(lerp(c(0xFF14305A, 0xFFDBEBFC), c(0xFF0A4A5C, 0xFFB4DAF0), i / 5f)) { x -> .3f + i * .125f + .035f * wave(x, .9f, i * .23f) + .014f * wave(x, 1.9f, i * .37f) }
        }
        Wall.DUNES -> {
            down(listOf(c(0xFF2A1D33, 0xFFFBE9DD), c(0xFF4A2E2E, 0xFFFFF4E4)))
            drawCircle(c(0xFF6B4A3C, 0xFFFFFDF4), w * .1f, Offset(w * .24f, h * .2f))
            for (i in 0..4) hills(lerp(c(0xFF5A3A2C, 0xFFF6DDC2), c(0xFF21150F, 0xFFEECDAA), i / 4f)) { x -> .44f + i * .13f + .055f * wave(x, .55f, .1f + i * .41f) + .012f * wave(x, 1.3f, i * .2f) }
        }
        Wall.STARS -> {
            down(listOf(c(0xFF070A1C, 0xFFD9DDF6), c(0xFF161A3C, 0xFFE9E2F8), c(0xFF241B42, 0xFFF8E8F1)))
            val rnd = Random(7)
            // Small enough not to get in the way of letters.
            repeat(170) { drawCircle(Color.White.copy(alpha = (.12f + .45f * rnd.nextFloat()) * if (dark) 1f else 1.6f), (.5f + 1.1f * rnd.nextFloat()) * density, Offset(rnd.nextFloat() * w, rnd.nextFloat() * h)) }
            drawCircle(c(0xFF4E5378, 0xFFFFFFFF), w * .11f, Offset(w * .78f, h * .15f))
            drawCircle(c(0xFF0B0E24, 0xFFDCDFF6), w * .1f, Offset(w * .735f, h * .138f))
        }
        Wall.PLATES -> {
            down(listOf(c(0xFF1B1D22, 0xFFF1F2F5), c(0xFF0F1013, 0xFFE4E6EC)))
            for ((x, y, r) in listOf(Triple(.95f, .14f, .62f), Triple(.02f, .5f, .5f), Triple(.88f, .86f, .72f))) {
                val at = Offset(w * x, h * y); val radius = w * r
                drawCircle(c(0xFF24272D, 0xFFE3E5EB), radius, at)
                drawCircle(c(0xFF1C1E23, 0xFFECEEF2), radius * .74f, at)
                for (f in listOf(1f, .9f, .74f, .24f)) drawCircle(c(0xFF3B3F48, 0xFFCDD0D8), radius * f, at, style = Stroke(2.dp.toPx()))
                drawCircle(c(0xFF0C0D0F, 0xFFF8F8FA), radius * .13f, at)
            }
        }
        else -> {}
    }
}

private const val STEPS = 240
private data class Blob(val x: Float, val y: Float, val r: Float, val color: Color)

/** Backgrounds as small phones, next to each other. */
@Composable
private fun WallRow(options: List<Wall>, selected: Wall?, onPick: (Wall) -> Unit, preview: @Composable (Wall) -> Unit) = Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
    val scheme = MaterialTheme.colorScheme
    options.forEach { wall ->
        val on = selected == wall
        Column(
            Modifier.width(84.dp).clip(MaterialTheme.shapes.medium).selectable(on, role = Role.RadioButton) { onPick(wall) },
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(
                Modifier.fillMaxWidth().height(136.dp).clip(MaterialTheme.shapes.medium).background(scheme.background)
                    .border(if (on) 3.dp else if (Hue.outline != null) 2.dp else 1.dp, if (on) scheme.primary else Hue.outline ?: scheme.outlineVariant, MaterialTheme.shapes.medium),
                contentAlignment = Alignment.Center,
            ) {
                preview(wall)
                if (on) TickBox(true)
            }
            Text(wall.label, Modifier.padding(horizontal = 2.dp), style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
        }
    }
}

/** For the whole app, and what goes with the chosen one. In the first setup there is no profile yet to take one from. */
@Composable
fun WallChoices(look: Look, me: Me, withProfile: Boolean, onChange: (Look) -> Unit, onPick: () -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    val options = Wall.entries.filter { it != Wall.PROFILE || withProfile || look.wall == it }
    WallRow(options, look.wall, { wall -> if (wall == Wall.OWN && look.wallPicture == null) onPick() else onChange(look.copy(wall = wall)) }) { wall ->
        if (wall == Wall.OWN && look.wallPicture == null) Icon(Icons.Filled.Add, null)
        else if (wall != Wall.NONE) AppBackground(look.copy(wall = wall), me, small = true)
    }
    if (look.wall == Wall.OWN && look.wallPicture != null) PictureButtons("picture", true, onPick) { onChange(look.copy(wall = Wall.NONE, wallPicture = null)) }
    val hint = when {
        look.wall == Wall.PROFILE && !me.hasBackground -> "Your You tab has no background yet. Pick one there under Edit profile."
        look.wall == Wall.PROFILE -> "Follows the background of your You tab when you change it there."
        look.wall == Wall.OWN -> "Your picture is dimmed just enough to keep everything readable."
        else -> null
    }
    if (hint != null) Text(hint, Modifier.padding(horizontal = 4.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** For the You tab only. */
@Composable
fun SceneChoices(me: Me, onPick: (Wall?) -> Unit) = WallRow(listOf(Wall.NONE) + Wall.DRAWN, if (me.backgroundPicture != null) null else me.scene ?: Wall.NONE, { onPick(it.takeIf { w -> w != Wall.NONE }) }) { wall ->
    if (wall != Wall.NONE) Scene(wall, me, onCards = true)
}

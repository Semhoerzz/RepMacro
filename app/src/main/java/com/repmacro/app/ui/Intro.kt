package com.repmacro.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.sin

/** How long the dumbbell takes, before the page behind it comes through. */
private const val PLAY = 1250

/**
 * The app's icon puts itself together, does one rep and makes way for the app, which has been loading behind it. Touching
 * it anywhere ends it. That touch goes no further, so it can't press a button that isn't visible yet.
 */
@Composable
fun Intro(onDone: () -> Unit) {
    val time = remember { Animatable(0f) }
    val away = remember { Animatable(0f) }
    var skipped by remember { mutableStateOf(false) }
    LaunchedEffect(skipped) {
        if (!skipped) {
            // The first frames are the slowest ones, and would swallow the start.
            repeat(3) { withFrameNanos {} }
            time.animateTo(PLAY.toFloat(), tween(PLAY, easing = LinearEasing))
        }
        away.animateTo(1f, tween(if (skipped) 120 else 300))
        onDone()
    }
    fun part(from: Int, length: Int, easing: Easing = LinearOutSlowInEasing) = easing.transform(((time.value - from) / length).coerceIn(0f, 1f))

    val bar = Hue.carbs; val inner = Hue.protein; val outer = Hue.fat
    Box(
        Modifier.fillMaxSize().testTag("intro").pointerInput(Unit) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false).consume(); skipped = true
                do { val e = awaitPointerEvent(); e.changes.forEach { it.consume() } } while (e.changes.any { it.pressed })
            }
        }.graphicsLayer { alpha = 1 - away.value }.background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(260.dp).graphicsLayer { (1 + .15f * away.value).let { scaleX = it; scaleY = it } }) {
            // The same shapes as in ic_launcher_foreground.xml, 108 wide.
            val u = size.width / 108
            fun piece(x: Float, y: Float, w: Float, h: Float, color: Color) =
                drawRoundRect(color, Offset(x * u, y * u), Size(w * u, h * u), CornerRadius(minOf(w, h) * .45f * u))
            val rep = part(700, 480, FastOutSlowInEasing)
            rotate(-9 * sin(rep * 2 * PI.toFloat())) {
                val up = -12 * sin(rep * PI.toFloat())
                part(0, 320, FastOutSlowInEasing).let { if (it > 0) piece(54 - 33 * it, 51 + up, 66 * it, 6f, bar) }
                fun pair(from: Int, x: Float, y: Float, w: Float, h: Float, color: Color) {
                    val t = part(from, 340); val off = 60 * (1 - t); val c = color.copy(alpha = color.alpha * (t * 2).coerceAtMost(1f))
                    if (t > 0) { piece(54 + x + off, y + up, w, h, c); piece(54 - x - w - off, y + up, w, h, c) }
                }
                pair(180, 10f, 33f, 9f, 42f, inner)
                pair(340, 20.5f, 41f, 8f, 26f, outer)
            }
        }
        // Only for the eye: a screen reader starts with the app itself.
        Text(
            "RepMacro",
            Modifier.offset { IntOffset(0, (96.dp + 14.dp * (1 - part(650, 350))).roundToPx()) }.graphicsLayer { alpha = part(650, 350); compositingStrategy = CompositingStrategy.ModulateAlpha }.clearAndSetSemantics {},
            color = MaterialTheme.colorScheme.onBackground, style = MaterialTheme.typography.headlineSmall,
        )
    }
}

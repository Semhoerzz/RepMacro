package com.repmacro.app.ui

import kotlin.math.abs
import kotlinx.coroutines.launch
import kotlinx.coroutines.Job
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.animation.core.animate
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import com.repmacro.app.Screen
import kotlin.random.Random

// Everything here follows the phone's "Remove animations" setting: Compose then jumps to the end at once.

/**
 * Follows [to], starting from nothing the first time it is on screen, so meters fill and bars grow. Scrolling away and
 * back doesn't start it again.
 */
@Composable
fun filling(to: Float, spec: FiniteAnimationSpec<Float> = tween(650, easing = FastOutSlowInEasing)): State<Float> {
    var shown by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    return animateFloatAsState(if (shown) to else 0f, spec, label = "filling")
}

/** Fades and slides a card into place, each a little after the one above. */
@Composable
fun Modifier.appear(index: Int = 0): Modifier {
    val t = filling(1f, tween(260, minOf(index, 6) * 30, FastOutSlowInEasing))
    return graphicsLayer { alpha = t.value; translationY = (1 - t.value) * 20.dp.toPx() }
}

/** Pops up a little larger than it is, then settles. */
@Composable
fun Modifier.pop(): Modifier {
    val t = filling(1f, spring(.45f, Spring.StiffnessMediumLow))
    return graphicsLayer { scaleX = t.value; scaleY = t.value }
}

/** Gives way a little under the finger. */
@Composable
fun Modifier.sink(source: InteractionSource): Modifier {
    val down by source.collectIsPressedAsState()
    val t = animateFloatAsState(if (down) .975f else 1f, spring(.6f, Spring.StiffnessMedium), label = "sink")
    return graphicsLayer { scaleX = t.value; scaleY = t.value }
}

/** One moment of the navigation: what is on screen, and how deep. */
data class Page(val depth: Int, val screen: Screen)

private val TAB_ORDER = listOf(Screen.Dashboard, Screen.Diary, Screen.Workout, Screen.You, Screen.Settings)
val Screen.isTab get() = this in TAB_ORDER

/** Deeper pages come from the right and leave that way again. Tabs move in the direction of the tab that was tapped. */
fun between(from: Page, to: Page): ContentTransform {
    val a = TAB_ORDER.indexOf(from.screen); val b = TAB_ORDER.indexOf(to.screen)
    val way = when { a >= 0 && b >= 0 -> b.compareTo(a); to.depth != from.depth -> to.depth.compareTo(from.depth); else -> 0 }
    val move = tween<androidx.compose.ui.unit.IntOffset>(260, easing = FastOutSlowInEasing)
    return ContentTransform(
        fadeIn(tween(160, 20)) + slideInHorizontally(move) { way * it / 8 }, fadeOut(tween(90)) + slideOutHorizontally(move) { -way * it / 8 }, sizeTransform = null,
    )
}

/** The tab [by] places further in the bar, or null past either end. */
fun Screen.neighbour(by: Int): Screen? = TAB_ORDER.indexOf(this).let { if (it < 0) null else TAB_ORDER.getOrNull(it + by) }

/**
 * Sliding sideways goes to the next tab (1) or the one before (-1). The page gives way a little under the finger, and less
 * when [can] says there is nothing on that side. What scrolls by itself, up and down or sideways, goes first.
 */
@Composable
fun Modifier.slideBetween(on: Boolean, can: (Int) -> Boolean, go: (Int) -> Unit): Modifier {
    val scope = rememberCoroutineScope()
    val canNow by rememberUpdatedState(can); val goNow by rememberUpdatedState(go)
    val forward = if (LocalLayoutDirection.current == LayoutDirection.Rtl) 1 else -1
    var shift by remember { mutableFloatStateOf(0f) }
    val back = remember { arrayOfNulls<Job>(1) }
    return pointerInput(on, forward) {
        if (!on) return@pointerInput
        var moved = 0f
        val speed = VelocityTracker()
        fun way() = if (moved * forward > 0) 1 else -1
        fun letGo() { back[0] = scope.launch { animate(shift, 0f, animationSpec = tween(220, easing = FastOutSlowInEasing)) { v, _ -> shift = v } } }
        detectHorizontalDragGestures(
            onDragStart = { moved = 0f; speed.resetTracking(); back[0]?.cancel() }, onDragCancel = ::letGo,
            onDragEnd = {
                val v = speed.calculateVelocity().x
                val meant = abs(moved) > 90.dp.toPx() && v * moved >= 0 || abs(moved) > 24.dp.toPx() && abs(v) > 500.dp.toPx() && v * moved > 0
                if (meant && canNow(way())) goNow(way())
                letGo()
            },
        ) { change, by ->
            change.consume(); moved += by; speed.addPosition(change.uptimeMillis, change.position)
            shift = (moved * if (canNow(way())) .3f else .08f).coerceIn(-28.dp.toPx(), 28.dp.toPx())
        }
    }.graphicsLayer { translationX = shift }
}

val AnimatedVisibilityScope.leaving get() = transition.targetState == EnterExitState.PostExit

/** A page on its way out can't be tapped or read out, so a double tap never saves something twice. */
@Composable
fun Modifier.gone(leaving: Boolean) = untouchable(leaving).then(if (leaving) Modifier.clearAndSetSemantics {} else Modifier)

/** Always listens, because a finger that is already down is only followed by what was there when it came down. */
@Composable
fun Modifier.untouchable(now: Boolean): Modifier {
    val off by rememberUpdatedState(now)
    return pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent(PointerEventPass.Initial).let { e -> if (off) e.changes.forEach { it.consume() } } } }
}

/** A number that rolls over to its next value. */
@Composable
fun RollingText(text: String, modifier: Modifier = Modifier, style: TextStyle) = AnimatedContent(
    text, modifier, label = "number",
    transitionSpec = { (fadeIn(tween(220, 60)) + slideInVertically { it / 2 }) togetherWith (fadeOut(tween(120)) + slideOutVertically { -it / 2 }) },
) { Text(it, Modifier.gone(leaving), style = style, maxLines = 1) }

private class Scrap(r: Random, val color: Int) {
    val x = r.nextFloat(); val delay = r.nextFloat() * .25f; val drift = r.nextFloat() * .3f - .15f
    val speed = .8f + r.nextFloat() * .5f; val turn = r.nextFloat() * 900 - 450; val size = 5 + r.nextFloat() * 5
}

/** Two seconds of paper falling over the page, once. */
@Composable
fun Confetti(modifier: Modifier = Modifier) {
    var done by rememberSaveable { mutableStateOf(false) }
    if (done) return
    val t = remember { Animatable(0f) }
    val scraps = remember { Random(7).let { r -> List(70) { Scrap(r, it % 5) } } }
    LaunchedEffect(Unit) { t.animateTo(1f, tween(2200, easing = LinearEasing)); done = true }
    Canvas(modifier.fillMaxSize()) {
        val colors = listOf(Hue.calories, Hue.protein, Hue.fat, Hue.carbs, Hue.training)
        scraps.forEach { s ->
            val go = ((t.value - s.delay) / (1 - s.delay)).coerceAtLeast(0f)
            if (go <= 0) return@forEach
            val at = Offset((s.x + s.drift * go) * size.width, (-.05f + 1.2f * s.speed * go * (.45f + .55f * go)) * size.height)
            val side = s.size.dp.toPx()
            rotate(s.turn * go, at) { drawRect(colors[s.color], Offset(at.x - side / 2, at.y - side / 4), Size(side, side / 2), alpha = ((1 - go) * 4).coerceIn(0f, 1f)) }
        }
    }
}

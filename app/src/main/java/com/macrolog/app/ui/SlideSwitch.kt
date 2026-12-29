package com.macrolog.app.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

// The mark, measured from the middle of the knob in knob radiuses: a slash when off, a check when on.
private val slash = listOf(Offset(-.55f, .48f), Offset(-.08f, .07f), Offset(.55f, -.48f))
private val check = listOf(Offset(-.45f, -.02f), Offset(-.08f, .36f), Offset(.58f, -.42f))

/**
 * Off is a solid knob with a slash. Switching on slides it across while it fades into the track and the slash folds
 * into a check, so only the check is left. Pass null for [onChange] when the row around it does the switching.
 */
@Composable
fun SlideSwitch(on: Boolean, onChange: ((Boolean) -> Unit)?, modifier: Modifier = Modifier) {
    val t by animateFloatAsState(if (on) 1f else 0f, tween(340, easing = FastOutSlowInEasing), label = "switch")
    val solid = MaterialTheme.colorScheme.onSurface
    val behind = MaterialTheme.colorScheme.surfaceContainerLowest
    val accent = MaterialTheme.colorScheme.primary
    // A little stronger than other tracks, because without the knob it is all there is to see.
    val track = lerp(Hue.inset, solid, .07f)
    val press = if (onChange == null) Modifier
    else Modifier.minimumInteractiveComponentSize().toggleable(on, interactionSource = null, indication = null, role = Role.Switch, onValueChange = onChange)
    Canvas(modifier.then(press).size(58.dp, 30.dp)) {
        val round = CornerRadius(size.height / 2)
        drawRoundRect(track, cornerRadius = round)
        val r = size.height / 2 - 3.dp.toPx()
        val from = size.height / 2
        val x = from + (size.width - 2 * from) * if (layoutDirection == LayoutDirection.Rtl) 1 - t else t
        val middle = Offset(x, size.height / 2)
        drawCircle(lerp(solid, track, t), r, middle)
        // The mark stays cut out of the knob until the knob is nearly gone.
        val ink = lerp(behind, accent, ((t - .6f) / .25f).coerceIn(0f, 1f))
        val (a, b, c) = slash.zip(check) { p, q -> middle + lerp(p, q, t) * r }
        drawPath(
            Path().apply { moveTo(a.x, a.y); lineTo(b.x, b.y); lineTo(c.x, c.y) }, ink,
            style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
        Hue.outline?.let {
            val w = 2.dp.toPx()
            drawRoundRect(it, Offset(w / 2, w / 2), Size(size.width - w, size.height - w), CornerRadius((size.height - w) / 2), Stroke(w))
        }
    }
}

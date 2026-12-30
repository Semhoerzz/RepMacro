package com.repmacro.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.repmacro.app.data.fmtInt
import kotlin.math.ceil
import kotlin.math.log10
import kotlin.math.pow

data class Bar(val label: String, val value: Double?)

private fun DrawScope.bar(cx: Float, w: Float, top: Float, bottom: Float, color: Color, round: Float = 4.dp.toPx()) {
    val r = CornerRadius(minOf(round, w / 2))
    drawPath(Path().apply { addRoundRect(RoundRect(Rect(cx - w / 2, minOf(top, bottom - 1), cx + w / 2, bottom), topLeft = r, topRight = r)) }, color)
}

fun DrawScope.goalLine(y: Float, right: Float = size.width) =
    drawLine(Hue.tick, Offset(0f, y), Offset(right, y), 2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx())))

/** Bars with no axes, for cards where the headline number carries the value. */
@Composable
fun MiniBars(values: List<Double?>, color: Color, modifier: Modifier = Modifier, goal: Double? = null) {
    val max = maxOf(values.maxOfOrNull { it ?: 0.0 } ?: 0.0, goal ?: 0.0, 1.0) * 1.05
    val t = filling(1f)
    Canvas(modifier.fillMaxWidth()) {
        val slot = size.width / values.size
        values.forEachIndexed { i, v ->
            val top = if (v == null) size.height - 2.dp.toPx() else (size.height * (1 - v / max * t.value)).toFloat()
            bar(slot * (i + .5f), minOf(slot - 3.dp.toPx(), 22.dp.toPx()), top, size.height, if (v == null) Hue.inset else color)
        }
        if (goal != null && goal > 0) goalLine((size.height * (1 - goal / max)).toFloat())
    }
}

/** The same data as [MiniBars] as a line. Days without a value leave a gap; a day on its own is a dot. */
@Composable
fun MiniLine(values: List<Double?>, color: Color, modifier: Modifier = Modifier, goal: Double? = null, surface: Color = MaterialTheme.colorScheme.surfaceContainerLowest) {
    val max = maxOf(values.maxOfOrNull { it ?: 0.0 } ?: 0.0, goal ?: 0.0, 1.0) * 1.05
    val t = filling(1f)
    Canvas(modifier.fillMaxWidth()) {
        val r = 4.dp.toPx()
        val step = (size.width - 3 * r) / (values.size - 1).coerceAtLeast(1)
        fun at(i: Int, v: Double) = Offset(1.5f * r + step * i, (1.5f * r + (size.height - 3 * r) * (1 - v / max)).toFloat())
        if (goal != null && goal > 0) goalLine(at(0, goal).y)
        val line = Path()
        // Drawn from left to right.
        clipRect(right = size.width * t.value) { values.forEachIndexed { i, v ->
            if (v == null) return@forEachIndexed
            val p = at(i, v)
            if (values.getOrNull(i - 1) == null) {
                line.moveTo(p.x, p.y)
                if (values.getOrNull(i + 1) == null) drawCircle(color, r * .75f, p)
            } else line.lineTo(p.x, p.y)
        }
        drawPath(line, color, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)) }
        val last = values.indexOfLast { it != null }
        if (last >= 0 && t.value == 1f) at(last, values[last]!!).let { drawCircle(surface, r * 1.5f, it); drawCircle(color, r, it) }
    }
}

/** A ring split into [parts] (each a share of 1), starting at the top, with something in the middle. */
@Composable
fun Ring(parts: List<Pair<Float, Color>>, modifier: Modifier = Modifier, center: @Composable () -> Unit = {}) {
    val t = filling(1f, tween(800, easing = FastOutSlowInEasing))
    // A changed share runs on from where it was.
    val shares = parts.map { filling(it.first) }
    Box(modifier.aspectRatio(1f), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.minDimension * .13f
            fun arc(from: Float, share: Float, c: Color) = drawArc(
                c, from * 360 - 90, share * 360, false, Offset(w / 2, w / 2), Size(size.width - w, size.height - w), style = Stroke(w),
            )
            arc(0f, 1f, Hue.inset)
            val gap = if (parts.size > 1) 2.dp.toPx() / (Math.PI.toFloat() * (size.width - w)) else 0f
            var from = 0f
            parts.forEachIndexed { i, (_, c) -> val share = shares[i].value * t.value; if (share > gap) arc(from + gap / 2, share - gap, c); from += share }
        }
        center()
    }
}

/** Round axis steps: 1, 2 or 5 times a power of ten. */
fun axisStep(max: Double, lines: Int = 4): Double {
    val raw = max / lines
    val p = 10.0.pow(kotlin.math.floor(log10(raw)))
    return listOf(1.0, 2.0, 2.5, 5.0, 10.0).first { it * p >= raw - 1e-9 } * p
}

@Composable
fun BarChart(bars: List<Bar>, color: Color, goal: Double?, selected: Int?, description: String, onTap: (Int) -> Unit, modifier: Modifier = Modifier) {
    val measurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.labelMedium.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
    val grid = MaterialTheme.colorScheme.outlineVariant
    val step = axisStep(maxOf(bars.maxOf { it.value ?: 0.0 }, goal ?: 0.0, 1.0))
    val max = ceil(maxOf(bars.maxOf { it.value ?: 0.0 }, goal ?: 0.0, 1.0) / step + 0.01) * step
    val density = LocalDensity.current
    val axis = remember(max, style, density) { measurer.measure(fmtInt(max), style).size.width + with(density) { 10.dp.toPx() } }
    val sizes = remember(bars, style, density) { bars.map { measurer.measure(it.label, style).size } }
    val labelWidth = sizes.maxOf { it.width }
    val labelHeight = sizes.maxOf { it.height }
    val grow = filling(1f)
    Canvas(
        modifier.fillMaxWidth().semantics { contentDescription = description }.pointerInput(bars.size, axis) {
            detectTapGestures { p -> onTap((p.x / (size.width - axis) * bars.size).toInt().coerceIn(bars.indices)) }
        }
    ) {
        val right = size.width - axis
        val bottom = size.height - labelHeight - 6.dp.toPx()
        val top = 8.dp.toPx()
        fun y(v: Double) = (bottom - v / max * (bottom - top)).toFloat()
        var g = 0.0
        while (g <= max + 1e-6) {
            drawLine(grid, Offset(0f, y(g)), Offset(right, y(g)), 1.dp.toPx())
            val t = measurer.measure(fmtInt(g), style)
            drawText(t, topLeft = Offset(size.width - t.size.width, y(g) - t.size.height / 2f))
            g += step
        }
        val slot = right / bars.size
        val every = ceil((labelWidth + 8.dp.toPx()) / slot).toInt()
        bars.forEachIndexed { i, b ->
            val cx = slot * (i + .5f)
            if (b.value != null) bar(cx, minOf(slot - 2.dp.toPx(), 28.dp.toPx()), y(b.value * grow.value), bottom, if (selected == null || selected == i) color else color.copy(alpha = .35f))
            // Counting back from the end keeps the latest one labelled.
            if ((bars.lastIndex - i) % every == 0) {
                val t = measurer.measure(b.label, style)
                val x = cx - t.size.width / 2
                if (x >= 0) drawText(t, topLeft = Offset(x, size.height - t.size.height))
            }
        }
        if (goal != null && goal > 0) goalLine(y(goal), right)
    }
}

/** Seven small tracks, one per day, each filled towards its goal. */
@Composable
fun WeekCells(values: List<Double?>, goal: Double, color: Color, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        values.forEach { v ->
            Box(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(5.dp)).background(Hue.inset), contentAlignment = Alignment.BottomCenter) {
                val f = if (goal > 0) ((v ?: 0.0) / goal * .85).toFloat().coerceIn(0f, 1f) else 0f
                val t = filling(f)
                Canvas(Modifier.fillMaxWidth(.34f).fillMaxHeight()) { if (t.value > 0) bar(size.width / 2, size.width, size.height * (1 - t.value), size.height, color, 2.dp.toPx()) }
            }
        }
    }
}

/** Thirty squares, oldest first. */
@Composable
fun HabitGrid(days: List<Boolean>, color: Color, modifier: Modifier = Modifier, perRow: Int = 10) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        days.chunked(perRow).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                row.forEach { on -> Box(Modifier.weight(1f).aspectRatio(1f).background(if (on) color else Hue.inset, RoundedCornerShape(3.dp))) }
            }
        }
    }
}

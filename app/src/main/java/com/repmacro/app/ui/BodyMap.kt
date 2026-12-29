package com.repmacro.app.ui

import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import com.repmacro.app.data.Muscle

enum class Side { FRONT, BACK }

class Region(val muscle: Muscle?, val path: Path) {
    val bounds: Rect = path.getBounds()
}

/** Muscle outlines from react-native-body-highlighter (MIT). */
class BodyArt private constructor(lines: Sequence<String>) {
    private val sides: Map<Side, List<Region>>
    /** Same frame for both sides, so they line up next to each other. */
    val frame: Rect

    init {
        val out = mapOf(Side.FRONT to mutableListOf<Region>(), Side.BACK to mutableListOf())
        for (line in lines) {
            val (s, m, d) = line.split('\t').takeIf { it.size == 3 } ?: continue
            val list = out.getValue(if (s == "F") Side.FRONT else Side.BACK)
            val path = PathParser().parsePathString(d).toPath()
            val muscle = Muscle.entries.find { it.name == m }
            when {
                // The drawing has one front shoulder shape; its outer part is the side head.
                muscle == Muscle.FRONT_DELTS -> list += split(path, Muscle.SIDE_DELTS, 0.40f, 0.45f, Muscle.FRONT_DELTS, 0.10f)
                m == "TRICEPS" -> list += split(path, Muscle.TRICEPS_LATERAL, 0.46f, 0.56f, Muscle.TRICEPS_LONG, 0.30f)
                else -> list += Region(muscle, path)
            }
        }
        sides = out
        val all = out.values.flatten().map { it.bounds }
        frame = Rect(all.minOf { it.left }, all.minOf { it.top }, all.maxOf { it.right }, all.maxOf { it.bottom })
    }

    fun regions(side: Side) = sides.getValue(side)

    /** Cuts a shape of the arm lengthwise. The outer part ends at [end] of the width and the inner one starts at [start]. */
    private fun split(p: Path, outer: Muscle, end: Float, start: Float, inner: Muscle, slant: Float): List<Region> {
        val b = p.getBounds()
        val left = b.center.x < 362
        fun band(from: Float, to: Float) = Path().apply {
            // Slanted, following the arm: lower down, the cut sits further out.
            fun x(f: Float) = if (left) b.left + f * b.width else b.right - f * b.width
            moveTo(x(from + slant), b.top - 5); lineTo(x(to + slant), b.top - 5)
            lineTo(x(to - slant), b.bottom + 5); lineTo(x(from - slant), b.bottom + 5); close()
        }
        fun cut(from: Float, to: Float) = Path.combine(PathOperation.Intersect, p, band(from, to))
        return listOf(Region(outer, cut(-1f, end)), Region(inner, cut(start, 2f)))
    }

    companion object {
        @Volatile private var cached: BodyArt? = null
        fun get(c: Context): BodyArt = cached ?: c.assets.open("body.tsv").bufferedReader().useLines { BodyArt(it) }.also { cached = it }
    }
}

@Composable
fun BodyMap(side: Side, color: (Muscle) -> Color, modifier: Modifier = Modifier, onTap: ((Muscle) -> Unit)? = null) {
    val context = LocalContext.current
    val art = remember { BodyArt.get(context) }
    val f = art.frame
    val tap = if (onTap == null) Modifier else Modifier.pointerInput(side) {
        detectTapGestures { p ->
            val k = size.width / f.width
            val at = Offset(p.x / k + f.left, p.y / k + f.top)
            // Fingers are blunter than muscles: take the nearest one within reach.
            art.regions(side).filter { it.muscle != null }.minByOrNull { distance(it.bounds, at) }
                ?.takeIf { distance(it.bounds, at) < 40 }?.let { onTap(it.muscle!!) }
        }
    }
    Canvas(modifier.aspectRatio(f.width / f.height).then(tap)) {
        withTransform({ scale(size.width / f.width, Offset.Zero); translate(-f.left, -f.top) }) {
            art.regions(side).forEach { r -> drawPath(r.path, r.muscle?.let(color) ?: Hue.still) }
        }
    }
}

/** 0 at the middle of small shapes, so that overlapping boxes resolve to the closest center. */
private fun distance(b: Rect, p: Offset): Float {
    val dx = maxOf(b.left - p.x, 0f, p.x - b.right)
    val dy = maxOf(b.top - p.y, 0f, p.y - b.bottom)
    val outside = kotlin.math.hypot(dx, dy)
    return outside + (b.center - p).getDistance() * 0.05f
}

/** A close-up of one muscle on the side of the body that shows it best. */
@Composable
fun MuscleIcon(muscle: Muscle, color: Color, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val art = remember { BodyArt.get(context) }
    val (side, box) = remember(muscle) {
        val side = Side.entries.maxBy { s -> art.regions(s).filter { it.muscle == muscle }.sumOf { (it.bounds.width * it.bounds.height).toDouble() } }
        val b = art.regions(side).filter { it.muscle == muscle }.map { it.bounds }
        val cx = art.frame.center.x
        val cy = (b.minOf { it.top } + b.maxOf { it.bottom }) / 2
        val half = maxOf(b.maxOf { it.bottom } - b.minOf { it.top }, b.maxOf { it.right } - b.minOf { it.left }, 340f) / 2 + 20
        side to Rect(cx - half, cy - half, cx + half, cy + half)
    }
    Canvas(modifier.aspectRatio(1f).clipToBounds()) {
        scale(size.width / box.width, Offset.Zero) {
            translate(-box.left, -box.top) {
                art.regions(side).forEach { r -> drawPath(r.path, if (r.muscle == muscle) color else Hue.backdrop) }
            }
        }
    }
}

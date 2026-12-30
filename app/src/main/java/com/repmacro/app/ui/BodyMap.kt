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
import com.repmacro.app.data.MuscleGroup

enum class Side { FRONT, BACK }

class Region(val muscle: Muscle?, val path: Path) {
    val bounds: Rect = path.getBounds()
    fun contains(p: Offset) = bounds.contains(p) && !Path.combine(PathOperation.Intersect, path, Path().apply { addRect(Rect(p, 1f)) }).isEmpty
}

/** A curve from edge to edge: start, the point it bends towards, end. In fractions of the shape, x from the outside of the body to the middle and y down. */
private class Curve(vararg val at: Pair<Float, Float>)

/** Cuts a shape of the drawing into the parts it shows. [curves] run down the limb when [lengthwise], otherwise across, and lie between [parts]. */
private class Cut(val lengthwise: Boolean, val parts: List<Muscle>, vararg val curves: Curve) {
    fun apply(p: Path): List<Region> {
        val b = p.getBounds()
        val left = b.center.x < 362
        /** Half a gap to either side, and running on past the edges of the shape. */
        fun line(c: Curve, side: Int): List<Offset> {
            val q = c.at.map { (u, v) ->
                val x = u * b.width + if (lengthwise) side * GAP / 2 else 0f
                Offset(if (left) b.left + x else b.right - x, b.top + v * b.height + if (lengthwise) 0f else side * GAP / 2)
            }
            val on = if (lengthwise) Offset(0f, 9f) else Offset(if (left) 9f else -9f, 0f)
            return listOf(q[0] - on) + q + (q[2] + on)
        }
        val out = if (lengthwise) Curve(-3f to 0f, -3f to .5f, -3f to 1f) else Curve(0f to -3f, .5f to -3f, 1f to -3f)
        val end = if (lengthwise) Curve(4f to 0f, 4f to .5f, 4f to 1f) else Curve(0f to 4f, .5f to 4f, 1f to 4f)
        val all = listOf(out) + curves + end
        return parts.mapIndexed { i, m ->
            val s = line(all[i], 1); val e = line(all[i + 1], -1)
            val piece = Path().apply {
                moveTo(s[0].x, s[0].y); lineTo(s[1].x, s[1].y); quadraticTo(s[2].x, s[2].y, s[3].x, s[3].y); lineTo(s[4].x, s[4].y)
                lineTo(e[4].x, e[4].y); lineTo(e[3].x, e[3].y); quadraticTo(e[2].x, e[2].y, e[1].x, e[1].y); lineTo(e[0].x, e[0].y); close()
            }
            Region(m, Path.combine(PathOperation.Intersect, p, piece))
        }
    }

    private companion object { const val GAP = 4f }
}

/** The shapes in body.tsv that show several parts at once. */
private val cuts = mapOf(
    "CHEST" to Cut(false, listOf(Muscle.CHEST_UPPER, Muscle.CHEST_MID, Muscle.CHEST_LOWER), Curve(0f to .20f, .5f to .27f, 1f to .33f), Curve(0f to .56f, .45f to .80f, 1f to .72f)),
    "BICEPS" to Cut(true, listOf(Muscle.BICEPS_LONG, Muscle.BICEPS_SHORT), Curve(.74f to 0f, .60f to .5f, .20f to 1f)),
    "FRONT_DELTS" to Cut(true, listOf(Muscle.SIDE_DELTS, Muscle.FRONT_DELTS), Curve(.525f to 0f, .425f to .5f, .325f to 1f)),
    "QUADS_FRONT" to Cut(true, listOf(Muscle.QUADS_OUTER, Muscle.QUADS_MIDDLE), Curve(.40f to 0f, .22f to .45f, .60f to 1f)),
    "TRAPS" to Cut(false, listOf(Muscle.TRAPS_UPPER, Muscle.TRAPS_MID, Muscle.TRAPS_LOWER), Curve(0f to .17f, .5f to .22f, 1f to .27f), Curve(0f to .42f, .5f to .50f, 1f to .58f)),
    "TRICEPS_TOP" to Cut(true, listOf(Muscle.TRICEPS_LATERAL, Muscle.TRICEPS_LONG), Curve(.80f to 0f, .5f to .5f, .22f to 1f)),
    "TRICEPS_LOW" to Cut(false, listOf(Muscle.TRICEPS_LONG, Muscle.TRICEPS_MEDIAL), Curve(0f to .58f, .5f to .60f, 1f to .62f)),
)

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
            val cut = cuts[m]
            if (cut != null) list += cut.apply(path) else list += Region(Muscle.entries.find { it.name == m }, path)
        }
        sides = out
        val all = out.values.flatten().map { it.bounds }
        frame = Rect(all.minOf { it.left }, all.minOf { it.top }, all.maxOf { it.right }, all.maxOf { it.bottom })
    }

    fun regions(side: Side) = sides.getValue(side)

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
            val all = art.regions(side).filter { it.muscle != null }
            (all.find { it.contains(at) } ?: all.minBy { distance(it.bounds, at) }.takeIf { distance(it.bounds, at) < 40 })?.let { onTap(it.muscle!!) }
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

/** A close-up of one muscle, or parts of it, on the side of the body that shows it best. */
@Composable
fun MuscleIcon(muscles: List<Muscle>, color: Color, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val art = remember { BodyArt.get(context) }
    val (side, box) = remember(muscles) {
        val side = Side.entries.maxBy { s -> art.regions(s).filter { it.muscle in muscles }.sumOf { (it.bounds.width * it.bounds.height).toDouble() } }
        // The parts of an arm are small, so one arm fills the picture. Of the rest of the body both halves fit.
        val arm = muscles.all { it.group == MuscleGroup.ARMS }
        val b = art.regions(side).filter { it.muscle in muscles }.map { it.bounds }.let { all -> if (arm) all.filter { it.center.x > art.frame.center.x } else all }
        val cx = if (arm) (b.minOf { it.left } + b.maxOf { it.right }) / 2 else art.frame.center.x
        val cy = (b.minOf { it.top } + b.maxOf { it.bottom }) / 2
        val half = maxOf(b.maxOf { it.bottom } - b.minOf { it.top }, b.maxOf { it.right } - b.minOf { it.left }, if (arm) 170f else 340f) / 2 + 20
        side to Rect(cx - half, cy - half, cx + half, cy + half)
    }
    Canvas(modifier.aspectRatio(1f).clipToBounds()) {
        scale(size.width / box.width, Offset.Zero) {
            translate(-box.left, -box.top) {
                art.regions(side).forEach { r -> drawPath(r.path, if (r.muscle in muscles) color else Hue.backdrop) }
            }
        }
    }
}

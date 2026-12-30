package com.repmacro.app.ui

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.repmacro.app.R
import com.repmacro.app.data.Badge
import com.repmacro.app.data.BadgeBook
import com.repmacro.app.data.BadgeGroup
import com.repmacro.app.data.Me
import com.repmacro.app.data.Muscle
import com.repmacro.app.data.WholeMuscle
import java.time.LocalDate
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Bronze, silver, gold, emerald, sapphire, amethyst and ruby. They look the same in every theme; the level is always written next to them. */
private val METALS = listOf(0xFFD6965F, 0xFFBCC5CF, 0xFFEBC04C, 0xFF63CFA4, 0xFF73B9F7, 0xFFB79BF5, 0xFFF58A9B).map(::Color)
private val INK = Color(0xFF1D1D22)

/** A badge with a single level is gold. */
fun metal(b: Badge, level: Int): Color = if (b.steps.size == 1) METALS[2] else METALS[(level - 1).coerceIn(METALS.indices)]

@Composable
private fun symbol(b: Badge): Painter = when (b.id) {
    "weeks" -> painterResource(R.drawable.ic_flame); "workouts", "day" -> painterResource(R.drawable.ic_dumbbell)
    "full" -> rememberVectorPainter(Icons.Filled.DateRange); "diary" -> painterResource(R.drawable.ic_food)
    "total" -> painterResource(R.drawable.ic_kettlebell); "plates" -> painterResource(R.drawable.ic_plate); "records" -> painterResource(R.drawable.ic_trophy)
    "bodyweight" -> rememberVectorPainter(Icons.Filled.ThumbUp); "early" -> painterResource(R.drawable.ic_sun); "late" -> painterResource(R.drawable.ic_moon)
    "toe" -> rememberVectorPainter(Icons.Filled.Person); "explorer" -> painterResource(R.drawable.ic_compass); "long" -> painterResource(R.drawable.ic_clock)
    "step-goal" -> painterResource(R.drawable.ic_steps); "step-row" -> painterResource(R.drawable.ic_flame); "step-best" -> painterResource(R.drawable.ic_trophy); "step-total" -> painterResource(R.drawable.ic_compass)
    "back" -> rememberVectorPainter(Icons.Filled.Favorite); "foods" -> rememberVectorPainter(Icons.Filled.ShoppingCart)
    else -> rememberVectorPainter(Icons.Filled.Star)
}

/** The badge itself; its name and level belong next to it in words. */
@Composable
fun Medal(b: Badge, size: Dp, modifier: Modifier = Modifier, level: Int = b.level) = Box(modifier.size(size), contentAlignment = Alignment.Center) {
    val won = level > 0
    val color = if (won) metal(b, level) else Hue.inset
    val line = Hue.outline
    Canvas(Modifier.fillMaxSize()) {
        val r = this.size.minDimension / 2
        val edge = Path().apply {
            for (i in 0..180) {
                val a = i / 180.0 * 2 * PI
                val d = r * (.94f + .05f * cos(14 * a).toFloat())
                val x = center.x + d * cos(a).toFloat(); val y = center.y + d * sin(a).toFloat()
                if (i == 0) moveTo(x, y) else lineTo(x, y)
            }
            close()
        }
        if (won) drawPath(edge, Brush.linearGradient(listOf(lerp(color, Color.White, .35f), color, lerp(color, Color.Black, .22f)))) else drawPath(edge, color)
        if (won) drawCircle(INK.copy(alpha = .35f), r * .76f, style = Stroke(r * .045f))
        if (line != null) drawPath(edge, line, style = Stroke(2.dp.toPx()))
    }
    val leg = WholeMuscle.QUADS.takeIf { b.id == "legs" }
    val muscle = b.muscle ?: leg
    if (muscle != null) Box(Modifier.size(size * .7f).clip(CircleShape).background(if (won) INK else MaterialTheme.colorScheme.surfaceContainerLowest)) {
        MuscleIcon(muscle.parts, if (won) color else MaterialTheme.colorScheme.onSurfaceVariant, Modifier.fillMaxSize())
    } else Icon(symbol(b), null, Modifier.size(size * .42f), tint = if (won) INK else MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
fun Bar(share: Double, color: Color, modifier: Modifier = Modifier, height: Dp = 6.dp) = Box(modifier.fillMaxWidth().height(height).clip(CircleShape).background(Hue.inset)) {
    val t = filling(share.toFloat().coerceIn(0f, 1f))
    Canvas(Modifier.fillMaxSize()) { drawRoundRect(color, size = Size(size.width * t.value, size.height), cornerRadius = CornerRadius(size.height / 2)) }
}

/** Medal, name and level. Without a level yet, how far along it is. */
@Composable
private fun BadgeCell(b: Badge, size: Dp, modifier: Modifier, onClick: () -> Unit) = Column(
    modifier.clip(MaterialTheme.shapes.medium).clickable(onClick = onClick).padding(vertical = 8.dp, horizontal = 2.dp).semantics(mergeDescendants = true) {},
    horizontalAlignment = Alignment.CenterHorizontally,
) {
    Medal(b, size)
    Text(b.name, Modifier.padding(top = 8.dp), style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
    Text(if (b.level > 0) b.amount(b.steps[b.level - 1]) else b.amount(b.steps[0]), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
    if (b.level == 0) Bar(b.progress, Hue.training, Modifier.padding(top = 6.dp, start = 14.dp, end = 14.dp), 4.dp)
}

/** Three next to each other, or two when large text needs the room. */
@Composable
fun BadgeRows(badges: List<Badge>, onPick: (Badge) -> Unit, modifier: Modifier = Modifier) = BoxWithConstraints(modifier.fillMaxWidth()) {
    val across = if (maxWidth / LocalDensity.current.fontScale >= 290.dp) 3 else 2
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        badges.chunked(across).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                row.forEach { b -> BadgeCell(b, 72.dp, Modifier.weight(1f)) { onPick(b) } }
                repeat(across - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/** A line with how far along the next level is. */
@Composable
fun NextBadge(b: Badge, onClick: () -> Unit) = Row(
    Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).clickable(onClick = onClick).padding(vertical = 4.dp).semantics(mergeDescendants = true) {},
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
) {
    Medal(b, 44.dp, level = 0)
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(b.name, style = MaterialTheme.typography.titleSmall)
        Text("${fmtShort(b.value)} of ${b.amount(b.next ?: b.value)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Bar(b.progress, Hue.training)
    }
}
private fun fmtShort(v: Double) = com.repmacro.app.data.fmtInt(v)

@Composable
fun BadgeDialog(b: Badge, pinned: Boolean, onPin: () -> Unit, onClose: () -> Unit, today: LocalDate = LocalDate.now()) = AlertDialog(
    onClose,
    icon = { Medal(b, 96.dp) }, title = { Text(b.name, textAlign = TextAlign.Center) },
    text = {
        val muted = MaterialTheme.colorScheme.onSurfaceVariant
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(b.how)
            if (b.next != null) Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("So far: ${b.amount(b.value)}", style = MaterialTheme.typography.bodySmall)
                Bar(b.progress, Hue.training)
            }
            b.steps.forEachIndexed { i, s ->
                val at = b.reached.getOrNull(i)
                Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(Modifier.size(22.dp).background(if (at != null) metal(b, i + 1) else Hue.inset, CircleShape), contentAlignment = Alignment.Center) {
                        if (at != null) Icon(Icons.Filled.Check, "Earned", Modifier.size(15.dp), tint = INK)
                    }
                    Column(Modifier.weight(1f)) {
                        Text(b.amount(s), style = MaterialTheme.typography.titleSmall, color = if (at != null) MaterialTheme.colorScheme.onSurface else muted)
                        b.names.getOrNull(i)?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = muted) }
                    }
                    if (at != null) Text(dayName(at.date, today), style = MaterialTheme.typography.bodySmall, color = muted)
                }
            }
        }
    },
    confirmButton = { TextButton(onClose) { Text("Close") } },
    dismissButton = if (b.level == 0) null else { { TextButton({ onPin(); onClose() }) { Text(if (pinned) "Unpin from profile" else "Pin to profile") } } },
)

@Composable
fun BadgesScreen(badges: BadgeBook?, me: Me, start: BadgeGroup?, onPin: (String) -> Unit, onBack: () -> Unit, today: LocalDate = LocalDate.now()) {
    var group by rememberSaveable { mutableStateOf(start) }
    var open by remember { mutableStateOf<String?>(null) }
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Column(Modifier.fillMaxSize()) {
        BackBar("Badges", onBack)
        if (badges == null) return@Column
        LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp)) {
            item {
                val n = badges.all.count { it.level > 0 }
                Text("$n of ${badges.all.size} earned", Modifier.padding(start = 4.dp, bottom = 8.dp), color = muted)
                Pills(listOf(null) + BadgeGroup.entries, group, { it?.label ?: "All" }, { group = it })
            }
            BadgeGroup.entries.filter { group == null || it == group }.forEach { g ->
                item(key = g.name) {
                    SectionTitle(g.label)
                    Panel { BadgeRows(badges.all.filter { it.group == g }, { open = it.id }, Modifier.padding(horizontal = 8.dp, vertical = 10.dp)) }
                }
            }
            item {
                Text(
                    "Badges follow from your workouts, steps and diary, so changing or deleting a workout can change them too. Warm-up sets don't count, and exercises without weight add nothing to the weight on a muscle.",
                    Modifier.padding(horizontal = 4.dp, vertical = 16.dp), style = MaterialTheme.typography.bodySmall, color = muted,
                )
            }
        }
    }
    badges?.all?.find { it.id == open }?.let { b -> BadgeDialog(b, b.id in me.pins, { onPin(b.id) }, { open = null }, today) }
}

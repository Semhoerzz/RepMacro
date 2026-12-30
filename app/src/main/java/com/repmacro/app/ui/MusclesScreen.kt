package com.repmacro.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.repmacro.app.data.BadgeBook
import com.repmacro.app.data.Muscle
import com.repmacro.app.data.MuscleGroup
import com.repmacro.app.data.RecordBook
import com.repmacro.app.data.Volume
import com.repmacro.app.data.Workout
import com.repmacro.app.data.fmt
import com.repmacro.app.data.lastDays
import com.repmacro.app.data.mainMuscles
import com.repmacro.app.data.muscleSets
import java.time.LocalDate

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ZoneLegend(modifier: Modifier = Modifier) {
    FlowRow(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterHorizontally)) {
        listOf(Volume.Zone.LOW, Volume.Zone.GROWTH, Volume.Zone.HIGH).forEach { z ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Dot(Hue.zone(z))
                Text(z.label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
fun MusclesScreen(workouts: List<Workout>?, startWithLast: Boolean, records: RecordBook?, badges: BadgeBook?, pounds: Boolean, onBack: () -> Unit, today: LocalDate = LocalDate.now()) {
    var lastOnly by rememberSaveable { mutableStateOf(startWithLast) }
    var group by rememberSaveable { mutableStateOf<MuscleGroup?>(null) }
    var picked by rememberSaveable { mutableStateOf<Muscle?>(null) }
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val last = workouts.orEmpty().firstOrNull { it.session.endedAt != null }
    val sets = remember(workouts, lastOnly) { muscleSets(if (lastOnly) listOfNotNull(last) else workouts.orEmpty().lastDays(7, today)) }
    val main = remember(last) { mainMuscles(listOfNotNull(last)) }
    fun color(m: Muscle): Color {
        val n = sets[m] ?: 0.0
        // Weekly zones say nothing about a single session, so that view only shows what was hit.
        return if (!lastOnly) Hue.zone(Volume.zone(n)) else if (n <= 0) Hue.zone(Volume.Zone.NONE) else if (m in main) Hue.training else lerp(Hue.zone(Volume.Zone.NONE), Hue.training, .4f)
    }
    // What isn't picked fades back.
    fun mapColor(m: Muscle) = if ((picked == null || picked == m) && (group == null || m.group == group)) color(m) else color(m).copy(alpha = .3f)
    val shown = Muscle.entries.filter { (picked == null || it == picked) && (group == null || it.group == group) }
        .filter { !lastOnly || (sets[it] ?: 0.0) > 0 }.sortedByDescending { sets[it] ?: 0.0 }

    val win = startWithLast && last != null && (records?.broken?.get(last.session.id).orEmpty().isNotEmpty() || badges?.earnedIn(last.session.id).orEmpty().isNotEmpty())
    Box(Modifier.fillMaxSize()) { Column(Modifier.fillMaxSize()) {
        BackBar("Muscles", onBack)
        Segments(listOf(false, true), lastOnly, { if (it) "Last session" else "Last 7 days" }, { lastOnly = it }, Modifier.fillMaxWidth().padding(horizontal = 16.dp))
        // Right after a workout its records and badges are still being worked out. Waiting for them keeps the page from jumping.
        if (lastOnly && last != null && (records == null || badges == null || last.session.id !in records || last.session.id !in badges)) return@Column
        LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
            // Right after a workout, the first question is how it went.
            if (lastOnly && last != null) item { WorkoutSummary(last, records?.broken?.get(last.session.id).orEmpty(), badges?.earnedIn(last.session.id).orEmpty(), pounds, Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp)) }
            item {
                Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(28.dp, Alignment.CenterHorizontally)) {
                    val tap = { m: Muscle -> group = null; picked = if (picked == m) null else m }
                    BodyMap(Side.FRONT, ::mapColor, Modifier.weight(1f, false).heightIn(max = 300.dp).semantics { contentDescription = "Front of the body. Every muscle is listed below." }, tap)
                    BodyMap(Side.BACK, ::mapColor, Modifier.weight(1f, false).heightIn(max = 300.dp).semantics { contentDescription = "Back of the body. Every muscle is listed below." }, tap)
                }
            }
            item {
                if (lastOnly) Text(last?.let { "${it.session.name}, ${dayName(it.session.date, today).lowercase()}" + if (it.trained && it.setCount == 0) ". Cardio doesn't count as sets for a muscle." else "" } ?: "No finished workouts yet", Modifier.fillMaxWidth().padding(horizontal = 24.dp), color = muted, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                else ZoneLegend()
            }
            item {
                Pills(
                    listOf(null) + MuscleGroup.entries, group, { it?.label ?: "All muscles" }, { group = it; picked = null },
                    Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp),
                )
            }
            items(shown, key = { it.name }) { m -> MuscleCard(m, sets[m] ?: 0.0, color(m), !lastOnly) }
            item {
                Text(
                    "A set counts as one for the muscles an exercise mainly works and as half for the ones that help. " +
                        if (lastOnly) "Muscles that only helped are fainter in the picture." else "The zones are a common rule of thumb: growth starts around ${Volume.GROWTH} sets a week. What suits you may differ.",
                    Modifier.padding(horizontal = 20.dp, vertical = 16.dp), style = MaterialTheme.typography.bodySmall, color = muted,
                )
            }
        }
    }
        if (win && lastOnly) Confetti()
    }
}

@Composable
private fun MuscleCard(m: Muscle, sets: Double, color: Color, weekly: Boolean) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Panel(Modifier.padding(horizontal = 16.dp, vertical = 5.dp).semantics(mergeDescendants = true) {}) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                MuscleIcon(listOf(m), if (sets > 0) color else Hue.tick, Modifier.size(56.dp).clip(RoundedCornerShape(14.dp)).background(Hue.inset))
                Column {
                    Text(m.label, style = MaterialTheme.typography.titleMedium)
                    Text(
                        buildAnnotatedString {
                            withStyle(SpanStyle(color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold)) { append(fmt(sets)) }
                            append(if (weekly) " of ${Volume.MAX} weekly sets" else if (sets == 1.0) " set" else " sets")
                        },
                        style = MaterialTheme.typography.bodyMedium, color = muted,
                    )
                    if (weekly) Text(Volume.status(sets), style = MaterialTheme.typography.bodyMedium, color = if (Volume.zone(sets) >= Volume.Zone.GROWTH) color else muted)
                }
            }
            if (weekly) {
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth().height(8.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    (1..Volume.MAX).forEach { i ->
                        val c = Hue.zone(Volume.zone(i.toDouble()))
                        // The last segment can be half full, because helpers count as half a set.
                        val f = (sets - (i - 1)).coerceIn(0.0, 1.0).toFloat()
                        Box(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(3.dp)).background(c.copy(alpha = .25f))) {
                            Box(Modifier.fillMaxWidth(f).fillMaxHeight().background(c))
                        }
                    }
                }
            }
        }
    }
}

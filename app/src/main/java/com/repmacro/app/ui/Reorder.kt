package com.repmacro.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListItemInfo
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LocalPinnableContainer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Changes the order of rows by dragging them. A row's id is also its key in the list. */
class Reorder(val list: LazyListState, private val scope: CoroutineScope) {
    /** The order on screen, ahead of what is saved while a row is being dragged. */
    var order by mutableStateOf(emptyList<Long>())
        private set
    var dragged by mutableStateOf<Long?>(null)
        private set
    /** False while a dropped row slides into its place. */
    private var held by mutableStateOf(false)
    private var saved = emptyList<Long>()
    /** Where the dragged row is drawn, and the finger inside it. */
    private var top by mutableFloatStateOf(0f)
    private var finger = 0f
    private var settling: Job? = null

    /** Takes over the saved order whenever that changes. */
    fun follow(ids: List<Long>) {
        if (ids == saved) return
        saved = ids
        if (!held || order.toSet() != ids.toSet()) order = ids
    }

    private fun row(id: Long): LazyListItemInfo? = list.layoutInfo.visibleItemsInfo.find { it.key == id }

    fun shift(id: Long): Float = if (id != dragged) 0f else row(id)?.let { top - it.offset } ?: 0f

    fun start(id: Long, at: Float) {
        val r = row(id) ?: return
        settling?.cancel()
        // Picking up a row that is still sliding continues from where it is.
        if (dragged != id) top = r.offset.toFloat()
        finger = at; held = true; dragged = id
    }

    fun drag(by: Float) { if (held) { top += by; swap() } }

    /** Changes places with a neighbor once the edge of the dragged row passes its middle. */
    private fun swap() {
        val id = dragged ?: return
        val i = order.indexOf(id)
        val me = row(id) ?: return
        val above = order.getOrNull(i - 1)?.let(::row)
        val below = order.getOrNull(i + 1)?.let(::row)
        // Until the list has been laid out again, its rows are still in the old order.
        val to = when {
            above != null && above.index < me.index && top < above.offset + above.size / 2f -> i - 1
            below != null && below.index > me.index && top + me.size > below.offset + below.size / 2f -> i + 1
            else -> return
        }
        // The list keeps its first row in place, so it would follow that row when it moves.
        val first = list.firstVisibleItemIndex
        if (me.index == first || (if (to < i) above else below)?.index == first) list.requestScrollToItem(first, list.firstVisibleItemScrollOffset)
        order = order.toMutableList().apply { add(to, removeAt(i)) }
    }

    /** Scrolls along while the finger is near the top or bottom of the list. */
    fun scrollStep(edge: Float): Float {
        if (!held || dragged == null) return 0f
        val y = top + finger
        val start = list.layoutInfo.viewportStartOffset
        val end = list.layoutInfo.viewportEndOffset
        return when {
            y < start + edge && list.canScrollBackward -> -((start + edge - y) / edge).coerceAtMost(1f)
            y > end - edge && list.canScrollForward -> ((y - end + edge) / edge).coerceAtMost(1f)
            else -> 0f
        } * edge / 6
    }
    suspend fun scroll(by: Float) { list.scrollBy(by); swap() }

    /** How far the row ended up from where it was saved. */
    fun drop(onMove: (Long, Int) -> Unit) {
        val id = dragged ?: return
        if (!held) return
        held = false
        val by = order.indexOf(id) - saved.indexOf(id)
        if (by != 0) onMove(id, by)
        settling = scope.launch {
            Animatable(top).animateTo(row(id)?.offset?.toFloat() ?: top) { top = value }
            dragged = null
        }
    }
}

@Composable
fun rememberReorder(ids: List<Long>): Reorder {
    val list = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val r = remember { Reorder(list, scope) }
    r.follow(ids)
    val edge = with(LocalDensity.current) { 80.dp.toPx() }
    val scrolling by remember { derivedStateOf { r.scrollStep(edge) != 0f } }
    LaunchedEffect(scrolling) { while (scrolling) { withFrameNanos { }; r.scroll(r.scrollStep(edge)) } }
    return r
}

/** Room for [DragBar] at the start of a row. */
val DragBarWidth = 28.dp

/** Lifts the row while it is dragged, and lets the others slide out of its way. */
@Composable
fun LazyItemScope.DragRow(r: Reorder, id: Long, content: @Composable () -> Unit) {
    val dragging = r.dragged == id
    if (dragging) LocalPinnableContainer.current?.let { c -> DisposableEffect(c) { val pin = c.pin(); onDispose { pin.release() } } }
    Box(
        if (dragging) Modifier.zIndex(1f).graphicsLayer { translationY = r.shift(id); shadowElevation = 10.dp.toPx(); scaleX = 1.015f; scaleY = 1.015f }
        else Modifier.animateItem(fadeInSpec = null, fadeOutSpec = null),
    ) { content() }
}

/** The bar along the side of a row to drag it by. Belongs on top of the row's content, in the same box. */
@Composable
fun BoxScope.DragBar(r: Reorder, id: Long, name: String, onMove: (Long, Int) -> Unit) {
    val haptics = LocalHapticFeedback.current
    val move by rememberUpdatedState(onMove)
    val dots = MaterialTheme.colorScheme.onSurfaceVariant
    val i = r.order.indexOf(id)
    Box(Modifier.matchParentSize()) {
        Box(
            Modifier.fillMaxHeight().width(DragBarWidth).background(Hue.inset)
                .pointerInput(r, id) {
                    detectVerticalDragGestures(
                        onDragStart = { haptics.performHapticFeedback(HapticFeedbackType.LongPress); r.start(id, it.y) },
                        onDragEnd = { r.drop(move) }, onDragCancel = { r.drop(move) },
                    ) { change, by -> change.consume(); r.drag(by) }
                }
                .semantics {
                    contentDescription = "Drag to move $name"
                    customActions = listOfNotNull(
                        if (i > 0) CustomAccessibilityAction("Move up") { move(id, -1); true } else null,
                        if (i < r.order.lastIndex) CustomAccessibilityAction("Move down") { move(id, 1); true } else null,
                    )
                },
            contentAlignment = Alignment.Center,
        ) {
            Canvas(Modifier.padding(4.dp).size(10.dp, 26.dp)) {
                for (x in 0..1) for (y in 0..3) drawCircle(dots, 1.7.dp.toPx(), Offset(size.width * (.2f + .6f * x), size.height * (.125f + .25f * y)))
            }
        }
    }
}

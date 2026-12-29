package com.repmacro.app

import androidx.compose.ui.test.*
import com.repmacro.app.data.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalTestApi::class)
class DragTest : Driver() {
    private val names = listOf("Barbell Bench Press - Medium Grip", "Barbell Squat", "Barbell Curl", "Face Pull")
    private var id = 0L
    private fun order() = runBlocking { app.repo.training.workout(id)!!.exercises.map { it.exercise.name } }
    private fun bar(name: String) = rule.onNodeWithContentDescription("Drag to move $name")
    private fun saved(vararg want: Int) = try { rule.waitUntil(5000) { rule.waitForIdle(); order() == want.map(names::get) } } catch (e: Throwable) { throw AssertionError("Have ${order()}", e) }

    @Test fun session() {
        runBlocking {
            val lib = app.library.search("", emptyList(), null).associateBy { it.name }
            id = app.repo.training.insert(Session(name = "Drag day", startedAt = System.currentTimeMillis(), updatedAt = 0))
            names.forEach { app.repo.addExercise(id, lib.getValue(it), 2) }
        }
        tab("Workout"); tap("Continue workout"); see(names[0]); shot("drag-before")
        // What was typed has to survive the move.
        rule.onNode(hasContentDescription("Reps, set 1 of ${names[0]}") and hasSetTextAction()).performTextInput("9")
        bar(names[0]).performTouchInput { down(center); repeat(20) { moveBy(androidx.compose.ui.geometry.Offset(0f, height * .055f)); advanceEventTime(30) } }
        shot("drag-during"); assertEquals("only saved when dropped", names, order())
        bar(names[0]).performTouchInput { up() }
        saved(1, 0, 2, 3); shot("drag-after")
        rule.onNode(hasContentDescription("Reps, set 1 of ${names[0]}") and hasSetTextAction()).assertTextContains("9")
        // Back up, past the first one, which is also the row the list holds on to.
        bar(names[0]).performTouchInput { down(center); repeat(20) { moveBy(androidx.compose.ui.geometry.Offset(0f, -height * .055f)); advanceEventTime(30) }; up() }
        saved(0, 1, 2, 3)
        // Holding it at the bottom scrolls along to the end of the list.
        bar(names[0]).performTouchInput { down(center); repeat(12) { moveBy(androidx.compose.ui.geometry.Offset(0f, 200f)); advanceEventTime(16) } }
        rule.mainClock.autoAdvance = false; rule.mainClock.advanceTimeBy(6000); rule.mainClock.autoAdvance = true
        bar(names[0]).performTouchInput { up() }
        saved(1, 2, 3, 0)
        // Without dragging.
        val up = bar(names[0]).fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsActions.CustomActions]
        assertEquals(listOf("Move up"), up.map { it.label }); rule.runOnUiThread { up[0].action() }
        saved(1, 2, 0, 3)
    }
}

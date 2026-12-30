package com.repmacro.app

import androidx.compose.ui.test.*
import com.repmacro.app.data.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

/** Making, finding, changing and removing your own exercises. */
@OptIn(ExperimentalTestApi::class)
class OwnExerciseTest : Driver() {
    private fun own() = runBlocking { app.repo.training.ownExercises() }
    private fun type(field: String, text: String) = rule.onNode(hasText(field) and hasSetTextAction()).performTextReplacement(text)
    private fun until(what: () -> Boolean) = rule.waitUntil(5000) { rule.waitForIdle(); what() }

    @Test fun strengthAndCardio() {
        tab("Workout"); see("Add your own strength or cardio exercises"); shot("own-1"); tap("My exercises"); see("show up here"); tap("Add your own exercise")
        see("New exercise"); rule.onNode(hasText("Save") and hasClickAction()).assertIsNotEnabled()
        type("Name", "Sandbag press"); type("Equipment (optional)", "Sandbag"); rule.onAllNodesWithText("Chest")[0].performScrollTo().performClick(); shot("own-2")
        rule.onNode(hasText("Save") and hasClickAction()).performClick(); until { own().size == 1 }
        assertEquals(CustomExercise(own()[0].id, "Sandbag press", "Sandbag", WholeMuscle.CHEST.parts, emptyList()), own()[0])
        see("Tap one to change it"); tap("Add your own exercise"); type("Name", "Parkour"); tap("Cardio"); tap("Hard"); shot("own-3")
        rule.onNode(hasText("Save") and hasClickAction()).performClick(); until { own().size == 2 }
        assertEquals(Cardio(8.0), own()[1].cardio); see("Tap one to change it"); see("Chest   Sandbag"); shot("own-4")
        rule.onNode(hasContentDescription("Remove Parkour from the list")).performClick(); until { own().size == 1 }; tap("Undo"); until { own().size == 2 }
    }

    /** A correction also counts where the exercise was used before. */
    @Test fun change() {
        val (w, r) = runBlocking {
            val t = app.repo.training; val a = CustomExercise(0, "Sandbg press", "", listOf(Muscle.CHEST_MID), emptyList()).let { it.copy(id = t.insert(it)) }.toExercise()
            val b = CustomExercise(0, "Parkour", "", emptyList(), emptyList(), Cardio(6.5, Pace.RUN)).let { it.copy(id = t.insert(it)) }.toExercise()
            val now = System.currentTimeMillis(); val id = t.insert(Session(name = "Old", startedAt = now - 9e6.toLong(), endedAt = now - 6e6.toLong(), updatedAt = now))
            app.repo.addExercise(id, a, 1); app.repo.addExercise(id, b, 1); id to app.repo.addRoutine("Plan", listOf(Triple(a, 3, 0), Triple(b, 1, 0)))
        }
        fun used() = runBlocking { app.repo.training.workout(w)!!.exercises.map { it.exercise } }
        fun planned() = runBlocking { app.repo.training.allRoutines().single().exercises }
        tab("Workout"); see("Parkour, Sandbg press"); tap("My exercises"); tap("Sandbg press"); see("Edit exercise")
        rule.onAllNodesWithText("Cardio").assertCountEquals(0); type("Name", "Sandbag press"); rule.onNodeWithText("Middle").performScrollTo().performClick(); rule.onAllNodesWithText("Triceps")[0].performScrollTo().performClick(); shot("own-5")
        rule.onNode(hasText("Save") and hasClickAction()).performClick(); see("Tap one to change it"); see("Sandbag press")
        for ((n, m) in listOf(used()[0].let { it.name to it.primaryMuscles }, planned()[0].let { it.name to it.primaryMuscles }, own()[0].let { it.name to it.primaryMuscles })) { assertEquals("Sandbag press", n); assertEquals(WholeMuscle.TRICEPS.parts, m) }
        // In between easy, moderate and hard: only another name leaves the rest alone.
        tap("Parkour"); type("Name", "Free running"); rule.onNode(hasText("Save") and hasClickAction()).performClick(); see("Free running"); assertEquals(Cardio(6.5, Pace.RUN), own()[1].cardio); assertEquals(own()[1].cardio, used()[1].cardio)
        tap("Free running"); tap("Easy"); rule.onNode(hasText("Save") and hasClickAction()).performClick(); see("Tap one to change it"); until { own()[1].cardio == Cardio(3.0, Pace.RUN) }
        assertEquals(own()[1].cardio, used()[1].cardio); assertEquals(own()[1].cardio, planned()[1].cardio); assertEquals("Free running", planned()[1].name)
    }

    /** From a workout, the button is there right away, for whichever kind the list shows. */
    @Test fun fromAWorkout() {
        tab("Workout"); tap("Start workout"); tap("Add exercise"); see("Create your own exercise"); rule.onNodeWithText("Create your own exercise").assertIsDisplayed(); shot("own-6")
        rule.onNodeWithText("Cardio").performScrollTo().performClick(); tap("Create your own cardio exercise"); see("How hard is it?"); type("Name", "Trampoline"); tap("Save and add"); see("Minutes")
        assertEquals(listOf("Trampoline"), own().map { it.name })
    }
}

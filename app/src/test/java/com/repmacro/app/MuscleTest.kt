package com.repmacro.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.repmacro.app.data.*
import com.repmacro.app.data.Muscle.*
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onNodeWithText
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Which part of the triceps, forearms and calves an exercise trains. */
@RunWith(RobolectricTestRunner::class)
class MuscleTest {
    private val all = runBlocking { ExerciseLibrary(ApplicationProvider.getApplicationContext<Context>()).search("", emptyList(), null) }.associateBy { it.name }

    @Test fun theRightPart() {
        fun check(name: String, main: List<Muscle>, helpers: List<Muscle>) = all.getValue(name).let { assertEquals(name, main to helpers, it.primary to it.secondary) }
        check("Palms-Up Barbell Wrist Curl Over A Bench", listOf(FOREARMS_INNER), emptyList())
        check("Cable Wrist Curl", listOf(FOREARMS_INNER), emptyList())
        check("Palms-Down Wrist Curl Over A Bench", listOf(FOREARMS_OUTER), emptyList())
        check("Hammer Curls", listOf(BRACHIALIS, BICEPS_LONG), listOf(BICEPS_SHORT, FOREARMS_OUTER))
        check("Barbell Curl", listOf(BICEPS_LONG, BICEPS_SHORT), listOf(BRACHIALIS, FOREARMS_INNER))
        check("Incline Dumbbell Curl", listOf(BICEPS_LONG), listOf(BICEPS_SHORT, BRACHIALIS))
        check("Preacher Curl", listOf(BICEPS_SHORT), listOf(BICEPS_LONG, BRACHIALIS))
        check("Cable Rope Overhead Triceps Extension", listOf(TRICEPS_LONG), listOf(TRICEPS_LATERAL, TRICEPS_MEDIAL))
        check("Triceps Pushdown", listOf(TRICEPS_LATERAL, TRICEPS_MEDIAL), listOf(TRICEPS_LONG))
        check("Barbell Bench Press - Medium Grip", listOf(CHEST_MID, CHEST_LOWER), listOf(CHEST_UPPER, FRONT_DELTS, TRICEPS_LATERAL, TRICEPS_MEDIAL))
        check("Incline Dumbbell Press", listOf(CHEST_UPPER), listOf(CHEST_MID, FRONT_DELTS, TRICEPS_LATERAL, TRICEPS_MEDIAL))
        check("Dips - Chest Version", listOf(CHEST_LOWER), listOf(CHEST_MID, FRONT_DELTS, TRICEPS_LATERAL, TRICEPS_MEDIAL))
        // On a slope, a push-up is the other way round.
        assertEquals(listOf(CHEST_LOWER) to listOf(CHEST_UPPER), all.getValue("Incline Push-Up").primary to all.getValue("Decline Push-Up").primary)
        assertEquals(listOf(QUADS_MIDDLE, QUADS_OUTER, QUADS_INNER) to listOf(QUADS_OUTER, QUADS_INNER), all.getValue("Leg Extensions").primary to all.getValue("Barbell Squat").primary)
        assertEquals(listOf(GLUTES_MED) to listOf(GLUTES_MAX), all.getValue("Cable Hip Abduction").primary to all.getValue("Barbell Hip Thrust").primary)
        assertEquals(listOf(ABS_LOWER) to listOf(ABS_UPPER), all.getValue("Hanging Leg Raise").primary to all.getValue("Crunches").primary)
        check("Standing Calf Raise, Toes Out", listOf(CALVES_INNER), listOf(CALVES_OUTER, CALVES_LOWER))
        check("Seated Calf Raise", listOf(CALVES_LOWER), emptyList())
        check("Standing Calf Raises", listOf(CALVES_OUTER, CALVES_INNER), listOf(CALVES_LOWER))
        check("Popeye's Pronator, Pronation", listOf(FOREARMS_INNER), emptyList())
        check("Popeye's Pronator, Supination", listOf(FOREARMS_OUTER), listOf(BICEPS_LONG, BICEPS_SHORT))
        check("Forearm Finisher", listOf(FOREARMS_OUTER), emptyList())
        // Only what turns a bar both ways has both sides of the forearm as main muscles.
        assertEquals(setOf("Wrist Roller", "Wrist Rotations with Straight Bar"), all.values.filter { FOREARMS_INNER in it.primary && FOREARMS_OUTER in it.primary }.map { it.name }.toSet())
    }

    @Test fun briefNames() {
        fun names(vararg m: Muscle) = Muscle.names(m.toList())
        assertEquals("Triceps", names(TRICEPS_LONG, TRICEPS_LATERAL, TRICEPS_MEDIAL)); assertEquals("Triceps (lateral and medial head)", names(TRICEPS_LATERAL, TRICEPS_MEDIAL))
        assertEquals("Brachialis, Biceps (long head)", names(BRACHIALIS, BICEPS_LONG)); assertEquals("Upper chest, Lats", names(CHEST_UPPER, LATS)); assertEquals("Chest (middle and lower)", names(CHEST_MID, CHEST_LOWER))
        assertEquals("Lower calves, Glute med", names(CALVES_LOWER, GLUTES_MED))
    }

    @Test fun goldenGripTools() {
        fun found(q: String) = searchExercises(all.values.toList(), q, null).map { it.name }
        val both = setOf("Popeye's Pronator, Pronation", "Popeye's Pronator, Supination")
        for (q in listOf("popeye's pronator", "popeyes pronator", "Popeye’s Pronator", "popeye")) assertEquals(q, both, found(q).take(2).toSet())
        assertEquals("Forearm Finisher", found("forearm finisher").first()); assertEquals(both + "Forearm Finisher", found("golden grip").toSet())
    }

    @Test fun oldNames() {
        assertEquals(listOf(CHEST_UPPER, CHEST_MID, CHEST_LOWER, TRICEPS_LONG, TRICEPS_LATERAL, TRICEPS_MEDIAL, LATS), Muscle.read(listOf("CHEST", "TRICEPS", "TRICEPS_LONG", "NOPE", "", "LATS")))
        // Every name of 1.04 still means something.
        for (n in "CHEST LATS UPPER_BACK TRAPS LOWER_BACK FRONT_DELTS SIDE_DELTS REAR_DELTS BICEPS TRICEPS_LONG TRICEPS_LATERAL FOREARMS_INNER FOREARMS_OUTER QUADS HAMSTRINGS GLUTES CALVES_UPPER CALVES_LOWER ADDUCTORS ABS OBLIQUES".split(' '))
            assertTrue(n, Muscle.read(listOf(n)).isNotEmpty())
        assertEquals(listOf("muscle-TRICEPS", "muscle-CHEST", "weeks"), readMe("""{"pins":["muscle-TRICEPS_LONG","muscle-TRICEPS_LATERAL","muscle-CHEST","weeks"]}""").pins)
        val f = TrainingFile.parse("""{"app":"RepMacro","format":1,"exercises":[{"key":"custom-1","name":"Grip","primary":["FOREARMS"],"secondary":["CALVES"]}]}""").exercises.single()
        assertEquals(listOf(FOREARMS_INNER, FOREARMS_OUTER) to listOf(CALVES_OUTER, CALVES_INNER, CALVES_LOWER), f.primary to f.secondary)
    }
}

/** The drawing. */
@RunWith(RobolectricTestRunner::class)
@org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
class BodyArtTest {
    private val art = com.repmacro.app.ui.BodyArt.get(ApplicationProvider.getApplicationContext<Context>())

    @Test fun everyPartIsDrawn() {
        fun on(s: com.repmacro.app.ui.Side) = art.regions(s).filter { it.bounds.width > 5 && it.bounds.height > 5 }.mapNotNull { it.muscle }.toSet()
        val front = on(com.repmacro.app.ui.Side.FRONT); val back = on(com.repmacro.app.ui.Side.BACK)
        assertEquals(Muscle.entries.toSet(), front + back)
        // The triceps are on the back of the arm only. What shows on its inside at the front is the brachialis.
        assertEquals(WholeMuscle.TRICEPS.parts.toSet(), back.filter { it.whole == WholeMuscle.TRICEPS }.toSet())
        assertTrue(front.none { it.whole == WholeMuscle.TRICEPS }); assertTrue(BRACHIALIS in front && BRACHIALIS !in back)
        assertTrue(front.containsAll(WholeMuscle.CHEST.parts + WholeMuscle.BICEPS.parts + WholeMuscle.QUADS.parts))
    }

    @Test fun tapsFindTheRightPart() {
        fun at(s: com.repmacro.app.ui.Side, x: Float, y: Float) = art.regions(s).find { it.contains(androidx.compose.ui.geometry.Offset(x, y)) }?.muscle
        val f = com.repmacro.app.ui.Side.FRONT; val b = com.repmacro.app.ui.Side.BACK
        assertEquals(listOf(CHEST_UPPER, CHEST_MID, CHEST_LOWER), listOf(330f, 375f, 420f).map { at(f, 310f, it) })
        assertEquals(listOf(CHEST_UPPER, CHEST_MID, CHEST_LOWER), listOf(330f, 375f, 420f).map { at(f, 417f, it) })
        assertEquals(BRACHIALIS, at(f, 225f, 460f)); assertEquals(TRICEPS_MEDIAL, at(b, 203f, 515f)); assertEquals(TRICEPS_LATERAL, at(b, 185f, 480f))
        assertEquals(listOf(BICEPS_LONG, BICEPS_SHORT), listOf(192f, 215f).map { at(f, it, 440f) }); assertNull(at(f, 362f, 380f))
    }
}

/** On the screen. */
class MuscleScreenTest : Driver() {
    private val names = listOf("Palms-Up Barbell Wrist Curl Over A Bench", "Triceps Pushdown", "Seated Calf Raise")

    private fun workout(minutesAgo: Int, title: String, list: List<Exercise>) = runBlocking {
        val start = System.currentTimeMillis() - minutesAgo * 60_000L
        val id = app.repo.training.insert(Session(name = title, startedAt = start, endedAt = start + 60_000, updatedAt = start))
        list.forEach { x -> app.repo.addExercise(id, x, 3); app.repo.training.workout(id)!!.exercises.last().sets.forEach { s -> app.repo.training.update(s.copy(weightKg = 20.0, reps = 12, done = true)) } }
        id
    }

    @Test fun oldWorkoutIsCorrected() {
        val lib = runBlocking { names.map { n -> app.library.search(n, emptyList(), null).first { it.name == n } } }
        val id = workout(30, "Arms", lib)
        val mine = Exercise("custom-7", "My grip thing", "", listOf(FOREARMS_INNER, FOREARMS_OUTER), emptyList())
        runBlocking {
            app.repo.addExercise(id, mine, 1); app.repo.addRoutine("Arm day", listOf(Triple(lib[0], 3, 0)))
            // As the version before saved them.
            for (t in listOf("session_exercises", "routine_exercises")) for ((x, m) in lib.zip(listOf("FOREARMS", "TRICEPS", "CALVES")))
                app.repo.training.let { d -> if (t[0] == 's') d.setSessionMuscles(x.key, m, "") else d.setRoutineMuscles(x.key, m, "") }
            assertEquals(listOf(FOREARMS_INNER, FOREARMS_OUTER), app.repo.training.workout(id)!!.exercises[0].exercise.primaryMuscles)
            app.repo.correctMuscles(app.library)
            val e = app.repo.training.workout(id)!!.exercises.map { it.exercise.primaryMuscles }
            assertEquals(listOf(listOf(FOREARMS_INNER), listOf(TRICEPS_LATERAL, TRICEPS_MEDIAL), listOf(CALVES_LOWER), mine.primary), e)
            assertEquals(listOf(FOREARMS_INNER), app.repo.training.allRoutines().single().exercises.single().primaryMuscles)
            app.repo.training.deleteExercise(app.repo.training.workout(id)!!.exercises.last().exercise.id)
        }
        tab("Workout"); see("My exercises"); scrollTo("Arms"); scrollTo("Last 7 days"); tap("Last 7 days"); tap("Last session")
        scrollTo("Inner forearms"); scrollTo("Triceps, lateral head"); shot("muscles-parts")
        scrollTo("Lower calves"); rule.waitForIdle(); rule.onAllNodes(hasText("Outer forearms")).assertCountEquals(0)
        scrollTo("Triceps, long head"); shot("muscles-parts-2")
        tap("Last 7 days"); tap("Arms"); scrollTo("Outer forearms"); shot("muscles-parts-week")
    }

    @Test fun partsOfYourOwnExercise() {
        tab("Workout"); tap("Start workout"); tap("Add exercise")
        rule.onNode(hasSetTextAction()).performTextReplacement("incline dumbbell"); see("Incline Dumbbell Press"); shot("parts-search")
        rule.onNode(hasSetTextAction()).performTextReplacement("xyz press"); tap("Create your own exercise")
        rule.onAllNodesWithText("Chest")[0].performClick(); see("Which part of the chest?"); rule.onNodeWithText("Middle").performClick(); rule.onNodeWithText("Lower").performClick()
        rule.onAllNodesWithText("Triceps")[1].performScrollTo().performClick(); shot("parts-new")
        tap("Save and add"); see("Upper chest, helped by triceps"); shot("parts-session")
    }

    /** Pictures of a week with a bit of everything, and of all parts in their own color. */
    @Test fun pictures() {
        val lib = runBlocking { listOf("Incline Dumbbell Press", "Triceps Pushdown", "Hammer Curls", "Barbell Squat", "Wide-Grip Lat Pulldown", "Bent Over Barbell Row", "Standing Calf Raises", "Hanging Leg Raise").map { n -> app.library.search(n, emptyList(), null).first { it.name == n } } }
        workout(30, "Everything", lib); workout(1500, "Push", lib.take(2)); workout(3000, "Push", lib.take(2))
        tab("Workout"); see("Everything"); tap("Last 7 days"); shot("parts-week"); tap("Chest"); shot("parts-chest"); rule.onAllNodesWithText("Arms").let { it[it.fetchSemanticsNodes().size - 1] }.performScrollTo().performClick(); shot("parts-arms"); rule.onAllNodes(androidx.compose.ui.test.hasScrollToNodeAction())[0].performScrollToNode(hasText("Brachialis")); shot("parts-arms-2")
    }
}

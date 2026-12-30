package com.repmacro.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.repmacro.app.data.*
import com.repmacro.app.data.Muscle.*
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasText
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
        check("Hammer Curls", listOf(BICEPS), listOf(FOREARMS_OUTER))
        check("Cable Rope Overhead Triceps Extension", listOf(TRICEPS_LONG), listOf(TRICEPS_LATERAL))
        check("Triceps Pushdown", listOf(TRICEPS_LATERAL), listOf(TRICEPS_LONG))
        check("Barbell Bench Press - Medium Grip", listOf(CHEST), listOf(FRONT_DELTS, TRICEPS_LATERAL))
        check("Seated Calf Raise", listOf(CALVES_LOWER), emptyList())
        check("Standing Calf Raises", listOf(CALVES_UPPER), listOf(CALVES_LOWER))
        check("Popeye's Pronator, Pronation", listOf(FOREARMS_INNER), emptyList())
        check("Popeye's Pronator, Supination", listOf(FOREARMS_OUTER), listOf(BICEPS))
        check("Forearm Finisher", listOf(FOREARMS_OUTER), emptyList())
        // Only what turns a bar both ways has both sides of the forearm as main muscles.
        assertEquals(setOf("Wrist Roller", "Wrist Rotations with Straight Bar"), all.values.filter { FOREARMS_INNER in it.primary && FOREARMS_OUTER in it.primary }.map { it.name }.toSet())
    }

    @Test fun goldenGripTools() {
        fun found(q: String) = searchExercises(all.values.toList(), q, null).map { it.name }
        val both = setOf("Popeye's Pronator, Pronation", "Popeye's Pronator, Supination")
        for (q in listOf("popeye's pronator", "popeyes pronator", "Popeye’s Pronator", "popeye")) assertEquals(q, both, found(q).take(2).toSet())
        assertEquals("Forearm Finisher", found("forearm finisher").first()); assertEquals(both + "Forearm Finisher", found("golden grip").toSet())
    }

    @Test fun oldNames() {
        assertEquals(listOf(CHEST, TRICEPS_LONG, TRICEPS_LATERAL), Muscle.read(listOf("CHEST", "TRICEPS", "TRICEPS_LONG", "NOPE", "")))
        val f = TrainingFile.parse("""{"app":"RepMacro","format":1,"exercises":[{"key":"custom-1","name":"Grip","primary":["FOREARMS"],"secondary":["CALVES"]}]}""").exercises.single()
        assertEquals(listOf(FOREARMS_INNER, FOREARMS_OUTER) to listOf(CALVES_UPPER, CALVES_LOWER), f.primary to f.secondary)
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
            assertEquals(listOf(listOf(FOREARMS_INNER), listOf(TRICEPS_LATERAL), listOf(CALVES_LOWER), mine.primary), e)
            assertEquals(listOf(FOREARMS_INNER), app.repo.training.allRoutines().single().exercises.single().primaryMuscles)
            app.repo.training.deleteExercise(app.repo.training.workout(id)!!.exercises.last().exercise.id)
        }
        tab("Workout"); see("Arms"); tap("Last 7 days"); tap("Last session")
        scrollTo("Inner forearms"); scrollTo("Triceps, lateral head"); shot("muscles-parts")
        scrollTo("Lower calves"); rule.waitForIdle(); rule.onAllNodes(hasText("Outer forearms")).assertCountEquals(0)
        scrollTo("Triceps, long head"); shot("muscles-parts-2")
        tap("Last 7 days"); tap("Arms"); scrollTo("Outer forearms"); shot("muscles-parts-week")
    }
}

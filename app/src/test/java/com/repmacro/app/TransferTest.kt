package com.repmacro.app

import android.content.Intent
import android.net.Uri
import androidx.compose.ui.test.*
import androidx.lifecycle.ViewModelProvider
import com.repmacro.app.data.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.robolectric.Shadows.shadowOf
import java.io.ByteArrayInputStream
import java.io.File

/** Exercises, workouts and sessions to a file and back. */
@OptIn(ExperimentalTestApi::class)
class TransferTest : Driver() {
    private val dao get() = app.repo.training
    private val vm get() = ViewModelProvider(rule.activity)[AppViewModel::class.java]
    private fun desc(d: String) { rule.waitUntilAtLeastOneExists(hasContentDescription(d), 10_000); rule.onNodeWithContentDescription(d).performClick() }
    private fun library(name: String) = runBlocking { app.library.search(name, emptyList(), null).first { it.name == name } }
    private fun wipe() = runBlocking {
        dao.allRoutines().forEach { dao.deleteRoutine(it.routine.id) }; dao.ownExercises().forEach { dao.delete(it) }
        dao.finished().forEach { dao.deleteSession(it.session.id) }
        assertTrue(app.repo.trainingFile().isEmpty)
    }

    /** One own exercise in a workout, one that isn't in any, and a session with a warm-up set and an unfinished set. */
    private fun fill() = runBlocking {
        val sled = dao.insert(CustomExercise(0, "Sled drag", "Sled", listOf(Muscle.entries[0]), listOf(Muscle.entries[1])))
        dao.insert(CustomExercise(0, "Zercher \"carry\"", "", listOf(Muscle.entries[2]), emptyList()))
        val own = dao.ownExercises().first { it.id == sled }.toExercise()
        app.repo.addRoutine("Été 🏋 day", listOf(Triple(own, 4, 1), Triple(library("Face Pull"), 3, 0)))
        val start = System.currentTimeMillis() - 86_400_000
        val id = dao.insert(Session(name = "Morning", startedAt = start, endedAt = start + 3_000_000, updatedAt = start))
        app.repo.addExercise(id, own, 3); app.repo.addExercise(id, library("Face Pull"), 1)
        val w = dao.workout(id)!!
        w.exercises[0].sets.forEachIndexed { i, s -> dao.update(s.copy(weightKg = if (i == 1) null else 42.5, reps = 8, done = i < 2, warmUp = i == 0)) }
        w.exercises[1].sets.forEach { dao.update(it.copy(weightKg = 20.0, reps = 12, done = true)) }
    }

    @Test fun roundTrip(): Unit = runBlocking {
        fill()
        val before = app.repo.trainingFile()
        assertEquals(Triple(2, 1, 1), Triple(before.exercises.size, before.workouts.size, before.sessions.size))
        assertEquals(listOf(FileSet(42.5, 8, true), FileSet(null, 8, false)), before.sessions[0].exercises[0].sets)
        val text = before.write()
        assertEquals(before, TrainingFile.parse(text))
        // On the phone it came from there is nothing new.
        assertTrue(dao.add(TrainingFile.parse(text), 1).none)
        assertEquals(before, app.repo.trainingFile())

        // On another phone the own exercises get other numbers, and everything still belongs together.
        wipe()
        dao.insert(CustomExercise(0, "Something else", "", listOf(Muscle.entries[5]), emptyList()))
        assertEquals(Added(2, 1, 1), dao.add(TrainingFile.parse(text), 1))
        val sled = dao.ownExercises().first { it.name == "Sled drag" }
        assertEquals("Sled", sled.equipment); assertEquals(listOf(Muscle.entries[1]), sled.secondaryMuscles)
        val routine = dao.allRoutines().single()
        assertEquals("Été 🏋 day", routine.routine.name)
        assertEquals(listOf(Triple("custom-${sled.id}", 4, 1), Triple(library("Face Pull").key, 3, 0)), routine.exercises.sortedBy { it.position }.map { Triple(it.exerciseKey, it.sets, it.warmUps) })
        assertEquals("custom-${sled.id}", dao.finished().single().exercises[0].exercise.exerciseKey)
        assertEquals(before.sessions[0].uuid, dao.finished().single().session.uuid)
        repeat(2) { assertTrue(dao.add(TrainingFile.parse(text), 1).none) }
        assertEquals(3, dao.ownExercises().size)
    }

    @Test fun deletedExerciseKeepsItsHistory(): Unit = runBlocking {
        fill()
        dao.ownExercises().filter { it.name == "Sled drag" }.forEach { dao.delete(it) }
        val f = TrainingFile.parse(app.repo.trainingFile().write())
        assertEquals("gone-sled drag", f.workouts[0].exercises[0].exercise.key)
        // Someone else's own exercise can't end up under a number that means another exercise here.
        wipe(); dao.insert(CustomExercise(0, "Mine", "", listOf(Muscle.entries[0]), emptyList()))
        dao.add(f, 1)
        assertEquals("gone-sled drag", dao.finished().single().exercises[0].exercise.exerciseKey)
        assertTrue(dao.add(f, 1).none)
    }

    @Test fun choosing() {
        val a = Exercise("custom-1", "A", "", listOf(Muscle.entries[0]), emptyList()); val b = a.copy(key = "custom-2", name = "B")
        val f = TrainingFile(listOf(a, b), listOf(FileWorkout("W", listOf(FilePlanned(a, 3, 0)))), emptyList())
        assertEquals(listOf(a), f.only(withExercises = false, withWorkouts = true, withSessions = true).exercises)
        assertTrue(f.only(false, false, true).isEmpty)
        // The same exercise twice in a file, under two keys.
        val twins = TrainingFile(listOf(a, a.copy(key = "custom-9", name = "a")), listOf(FileWorkout("W", listOf(FilePlanned(a.copy(key = "custom-9"), 3, 0)))))
        val plan = ImportPlan(twins, emptyList(), emptyList(), emptySet())
        assertEquals(1, plan.exercises.size); assertEquals("custom-77", plan.key(twins.workouts[0].exercises[0].exercise, mapOf("custom-1" to "custom-77")))
    }

    @Test fun strangeFiles() {
        fun bad(text: String, says: String) = assertTrue(assertThrows(TransferException::class.java) { TrainingFile.parse(text) }.message!!.contains(says))
        bad("", "isn't"); bad("hello", "isn't"); bad("[1]", "isn't"); bad("{\"app\":\"Other\"}", "isn't"); bad("{\"app\":\"RepMacro\",\"format\":3}", "newer version")
        assertThrows(TransferException::class.java) { TrainingFile.read(object : java.io.InputStream() { override fun read() = 32; override fun read(b: ByteArray) = b.size }) }
        val m = Muscle.entries[0].name
        val f = TrainingFile.read(ByteArrayInputStream(("\uFEFF" + """{"app":"RepMacro","format":1,"exercises":[{"key":"custom-1","name":"  Two\n words ","primary":["$m","$m","NOPE"],"secondary":["$m"]},{"name":"No muscle"},{"primary":["$m"]},7],
            "workouts":[{"name":"","exercises":[]},{"name":"W","exercises":[{"name":"X","primary":["$m"],"sets":9999,"warmUps":-4}]}],
            "sessions":[{"id":"x","start":1,"end":2},{"id":"${WORKOUT_PREFIX}00000000-0000-0000-0000-000000000000","start":1700000000000,"end":1700000100000,"exercises":[{"name":"X","primary":["$m"],"sets":[{"reps":-1},{"reps":5,"kg":1e300},{"reps":5,"kg":60},{"kg":60}]}]}]}""").encodeToByteArray()))
        assertEquals("Two words", f.exercises.single().name); assertEquals(1, f.exercises[0].primary.size); assertTrue(f.exercises[0].secondary.isEmpty())
        assertEquals(MAX_SETS to 0, f.workouts.single().exercises[0].let { it.sets to it.warmUps })
        assertEquals(listOf(FileSet(null, 5, false), FileSet(60.0, 5, false)), f.sessions.single().exercises[0].sets)
    }

    @Test fun screens() {
        tab("Workout"); see("Put together a workout once"); tap("Import or export"); see("Nothing to export yet"); shot("transfer-none")
        desc("Back"); fill()
        tap("Import or export"); see("1 session with weights and reps"); see("2 exercises"); shot("transfer")
        tap("Share"); rule.waitUntil(5000) { rule.waitForIdle(); shadowOf(rule.activity).peekNextStartedActivity() != null }
        val sent = shadowOf(rule.activity).nextStartedActivity.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)!!
        assertEquals("application/json", sent.type)
        val text = File(app.cacheDir, "share").listFiles()!!.single().readText()
        assertEquals(1, TrainingFile.parse(text).sessions.size)

        // Without what isn't chosen.
        val out = File(app.cacheDir, "out.json")
        rule.runOnUiThread { vm.exportTo(Uri.fromFile(out), TrainingFile.parse(text).only(true, true, false)) }; see("Saved")
        assertTrue(TrainingFile.parse(out.readText()).sessions.isEmpty())

        wipe(); out.writeText(text)
        rule.runOnUiThread { vm.openImport(Uri.fromFile(out)) }; see("New in this file: 2 exercises, 1 workout, 1 past session"); shot("transfer-new")
        tap("Without past sessions"); see("Added 2 exercises, 1 workout")
        rule.runOnUiThread { vm.openImport(Uri.fromFile(out)) }; see("Already here, so left out: 2 exercises, 1 workout"); shot("transfer-some")
        rule.onNode(hasText("Import") and hasClickAction()).performClick(); see("Added 1 past session")
        rule.runOnUiThread { vm.openImport(Uri.fromFile(out)) }; see("Everything in this file is already here"); tap("OK"); see("Choose a file")
        out.writeText("nope"); rule.runOnUiThread { vm.openImport(Uri.fromFile(out)) }; see("That isn't an exercise file from RepMacro")
        desc("Back"); see("Été")
        assertEquals(1, runBlocking { dao.routines().first() }.size)
    }
}

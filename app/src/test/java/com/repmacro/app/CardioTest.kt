package com.repmacro.app

import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.test.*
import androidx.health.connect.client.records.ExerciseSessionRecord
import com.repmacro.app.data.*
import com.repmacro.app.health.healthType
import com.repmacro.app.notify.messageFor
import com.repmacro.app.notify.statusOf
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

/** Cardio, the calories it adds to the day, and steps. */
class CardioTest {
    private val today = LocalDate.of(2026, 7, 15)
    private fun workout(vararg e: Pair<SessionExercise, List<WorkSet>>, date: LocalDate = today): Workout {
        val at = date.atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        return Workout(Session(id = date.toEpochDay(), name = "W", startedAt = at, endedAt = at + 3_600_000, updatedAt = 0), e.map { (x, s) -> ExerciseWithSets(x, s) })
    }
    private fun run(kg: Double? = 80.0, key: String = "rm-running") = SessionExercise(1, 1, 0, key, "Running", emptyList(), emptyList(), Cardio(9.3, Pace.RUN), kg)
    private val bench = SessionExercise(2, 1, 1, "bench", "Bench", listOf(Muscle.CHEST_MID), emptyList())
    private fun round(min: Int?, km: Double? = null, kcal: Double? = null, done: Boolean = true) = WorkSet(1, 1, 0, done = done, seconds = min?.times(60), meters = km?.times(1000), kcal = kcal)

    @Test fun calories() {
        // Rowing for an hour: 5 MET, one of which the body burns anyway.
        assertEquals(320.0, Cardio(5.0).kcal(3600, null, 80.0), 0.0); assertEquals(300.0, Cardio(5.0).kcal(3600, null, null), 0.0)
        assertEquals(0.0, Cardio(5.0).kcal(null, 5000.0, 80.0), 0.0); assertEquals(0.0, Cardio(5.0).kcal(0, null, 80.0), 0.0)
        // 6 mph is 9.3 MET whichever way it is written down.
        assertEquals(9.3, Pace.RUN.met(6.15 * METERS_PER_MILE / 3600), 1e-6)
        assertEquals("between 7 and 7.5 mph", 11.4, Pace.RUN.met(7.25 * METERS_PER_MILE / 3600), 1e-6)
        assertEquals(2.3, Pace.WALK.met(.1), 0.0); assertEquals(12.0, Pace.RIDE.met(30.0), 0.0)
        Pace.entries.forEach { p -> val v = (0..200).map { p.met(it / 10.0) }; assertEquals("faster never costs less: $p", v.sorted(), v) }
        // A real 5 km in half an hour is about 1 kcal per kg per km.
        assertEquals(320.0, Cardio(9.3, Pace.RUN).kcal(1800, 5000.0, 80.0), 25.0)
        assertEquals("a slow run costs less", true, Cardio(9.3, Pace.RUN).kcal(1800, 3500.0, 80.0) < Cardio(9.3, Pace.RUN).kcal(1800, 5000.0, 80.0))
        val w = workout(run() to listOf(round(30), round(10, kcal = 150.0), round(60, done = false)), bench to listOf(WorkSet(3, 2, 0, 60.0, 10, true)))
        assertEquals("the typed number goes first, and only what is done counts", 8.3 * 80 / 2 + 150, w.cardioKcal, 1e-6)
        assertEquals(2400, w.cardioSeconds); assertEquals(1, w.setCount); assertEquals(600.0, w.volumeKg, 0.0)
        assertEquals("25.5", minutesText(1530)); assertEquals("5.25", distanceNumber(5250.0, false)); assertEquals("3.11 mi", distanceText(5000.0, true)); assertEquals("100", minutesText(6000))
    }

    @Test fun budget() {
        val p = Prefs()
        assertEquals("cardio counts from the start", 300.0, p.earned(500.0, 300.0), 0.0); assertEquals(0.0, p.copy(addCardio = false).earned(500.0, 300.0), 0.0)
        assertEquals("a watch saw the same run", 500.0, p.copy(addBurned = true).earned(500.0, 300.0), 0.0); assertEquals(300.0, p.copy(addBurned = true).earned(null, 300.0), 0.0)
        val w = listOf(workout(run() to listOf(round(30, kcal = 400.0))), workout(run() to listOf(round(30, kcal = 100.0)), date = today.minusDays(1)))
        assertEquals(400.0, w.cardioKcal(today), 0.0); assertEquals(0.0, w.cardioKcal(today.plusDays(1)), 0.0)
        assertEquals(Goals().kcal + 400, com.repmacro.app.ui.DashData(emptyList(), w, p, null, 0.0, today).budget, 0.0)
        assertEquals("2,400 kcal and 125 g protein left today.", messageFor(Reminder.LUNCH, today, emptyList(), w, Goals(), extra = 400.0)!!.text)
    }

    @Test fun countsAsTraining() {
        val w = workout(run() to listOf(round(30, 5.0)))
        assertTrue(w.trained); assertEquals(0, w.setCount); assertTrue(muscleSets(listOf(w)).isEmpty()); assertTrue(RecordBook(listOf(w)).bests.isEmpty())
        val b = BadgeBook(listOf(w), today = today)
        assertEquals(1, b.all.first { it.id == "workouts" }.level); assertEquals(0.0, b.all.first { it.id == "bodyweight" }.value, 0.0)
        assertEquals(ExerciseSessionRecord.EXERCISE_TYPE_RUNNING, w.healthType())
        assertEquals(ExerciseSessionRecord.EXERCISE_TYPE_STRENGTH_TRAINING, workout(run() to listOf(round(5)), bench to listOf(WorkSet(3, 2, 0, 60.0, 10, true))).healthType())
        assertEquals(ExerciseSessionRecord.EXERCISE_TYPE_OTHER_WORKOUT, workout(run() to listOf(round(5)), run(key = "rm-rowing-machine") to listOf(round(5))).healthType())
        val s = statusOf(w.copy(session = w.session.copy(endedAt = null), rawExercises = listOf(ExerciseWithSets(run(), listOf(round(null, done = false))))), null)
        assertEquals("Running", s.text); assertEquals(0 to 1, s.done to s.total)
    }

    @Test fun steps() {
        fun day(ago: Long, n: Long, goal: Int = 8000) = DaySteps(today.minusDays(ago), n, goal)
        val b = BadgeBook(steps = listOf(day(9, 9000), day(8, 8000), day(7, 8001), day(6, 7999), day(5, 8500), day(4, 9000, 10_000), day(3, 21_000), day(-1, 90_000)), today = today)
        fun get(id: String) = b.all.first { it.id == id }
        assertEquals(5.0, get("step-goal").value, 0.0); assertEquals(1, get("step-goal").level); assertEquals(today.minusDays(9), get("step-goal").reached[0].date)
        assertEquals(3.0, get("step-row").value, 0.0); assertEquals(1, get("step-row").level); assertEquals(3, get("step-best").level); assertEquals(1, get("step-total").level)
        assertEquals("21,000 steps", get("step-best").let { it.amount(it.value) })
    }
}

@OptIn(ExperimentalTestApi::class)
class CardioScreenTest : Driver() {
    private fun type(what: String, text: String) { rule.onNode(hasSetTextAction() and hasContentDescription(what, substring = true)).performTextReplacement(text); rule.waitForIdle() }
    private fun session() = runBlocking { app.repo.training.workouts().first().maxBy { it.session.startedAt } }

    @Test fun keepsStepsWithTheirGoal() = runBlocking {
        val t = LocalDate.now(); val dao = app.repo.training
        dao.saveSteps(mapOf(t.minusDays(1) to 6500L, t to 2000L), 6000, t); dao.saveSteps(mapOf(t.minusDays(1) to 6600L, t to 7000L), 8000, t)
        assertEquals(listOf(DaySteps(t.minusDays(1), 6600, 6000), DaySteps(t, 7000, 8000)), dao.steps().first())
        dao.setStepGoal(t, 7000); assertTrue(dao.steps().first().all { it.reached }); dao.saveSteps(emptyMap(), 1, t)
    }

    @Test fun fileKeepsCardio() = runBlocking {
        val repo = app.repo; repo.settings.update { it.copy(profile = it.profile.copy(weightKg = 81.0)) }
        repo.training.insert(CustomExercise(0, "Parkour", "", emptyList(), emptyList(), Cardio(8.0)))
        val lib = app.library.search("", emptyList(), null, cardio = true); assertEquals(52, lib.size)
        repo.addRoutine("Cardio day", listOf(Triple(lib.first { it.name == "Running" }, 2, 3)))
        val id = repo.startWorkout(repo.training.allRoutines().single()); val e = repo.training.workout(id)!!.rawExercises.single()
        assertEquals("no warm-ups", 2, e.rawSets.size); assertEquals(81.0, e.exercise.bodyKg!!, 0.0); assertEquals(Cardio(9.3, Pace.RUN), e.exercise.cardio)
        assertFalse("nothing filled in", repo.finishWorkout(id))
        repo.saveSet(e.sets[0].copy(seconds = 1530, meters = 5012.5, kcal = null, done = true)); assertTrue(repo.finishWorkout(id))
        val was = repo.training.workout(id)!!; assertEquals(1, was.rawExercises.single().rawSets.size)
        val file = TrainingFile.parse(repo.trainingFile().write()); assertEquals(repo.trainingFile(), file)
        repo.training.deleteSession(id); repo.training.ownExercises().forEach { repo.training.delete(it) }; repo.training.deleteRoutine(repo.training.allRoutines().single().routine.id)
        assertEquals(Added(1, 1, 1), repo.training.add(file, 1))
        val back = repo.training.finished().single(); assertEquals(was.cardioKcal, back.cardioKcal, 1e-9); assertEquals(5012.5, back.meters, 0.0); assertEquals(Cardio(8.0), repo.training.ownExercises().single().cardio)
        // Doing it again later uses the weight of then.
        repo.settings.update { it.copy(profile = it.profile.copy(weightKg = 70.0)) }
        assertEquals(70.0, repo.training.workout(repo.startWorkout(back))!!.rawExercises.single().exercise.bodyKg!!, 0.0)
        // Nonsense in a file is left out.
        val odd = """{"app":"RepMacro","format":2,"sessions":[{"id":"workout-00000000-0000-0000-0000-000000000000","name":"x","start":1700000000000,"end":1700000001000,"exercises":[{"name":"Run","met":7,"pace":"FLY","sets":[{"seconds":-5,"kcal":-3},{"seconds":60,"meters":-1}]},{"name":"No muscles","met":900,"sets":[{"reps":1}]}]}]}"""
        TrainingFile.parse(odd).sessions.single().exercises.single().let { assertEquals(Cardio(7.0), it.exercise.cardio); assertEquals(listOf(FileSet(null, null, false, 60)), it.sets) }
    }

    @Test fun logARun() {
        app.repo.settings.update { it.copy(profile = it.profile.copy(weightKg = 80.0)) }
        tab("Workout"); tap("Start workout"); tap("Add exercise"); rule.onNode(hasText("Cardio") and hasClickAction()).performScrollTo().performClick(); see("Rowing Machine"); shot("cardio-1")
        rule.onNode(hasSetTextAction()).performTextInput("treadmill run"); see("Treadmill Run"); tap("Treadmill Run"); see("Minutes"); see("80 kg")
        rule.onAllNodesWithText("Add warm-up").assertCountEquals(0)
        type("Minutes, round 1", "30"); rule.onNodeWithText("332").assertExists("the estimate for 9.3 MET"); type("Distance, round 1", "5"); shot("cardio-2")
        rule.onNodeWithContentDescription("Round 1 of Treadmill Run done").performClick(); see("30 min of cardio done"); assertNull("no rest after a run", app.live.rest.value)
        val kcal = session().cardioKcal; assertEquals(320.0, kcal, 25.0)
        tap("Finish"); see("Burned with cardio"); see("Distance"); see("Cardio doesn't count as sets"); shot("cardio-3")
        rule.onNodeWithContentDescription("Back").performClick(); see("from cardio")
        tab("Food"); see("from cardio"); see(fmtInt(app.repo.settings.prefs.value.goals.kcal + kcal)); shot("cardio-4")
        tab("Settings"); scrollInto("Add cardio to my budget"); shot("cardio-5"); rule.onNode(hasText("Add cardio to my budget") and isToggleable()).performClick()
        rule.onNode(hasSetTextAction() and hasText("Step goal per day")).performTextReplacement("12"); see("Enter 1,000"); assertEquals(8000, app.repo.settings.prefs.value.stepGoal)
        rule.onNode(hasSetTextAction() and hasText("Step goal per day")).performTextReplacement("9000"); rule.waitForIdle(); assertEquals(9000, SettingsStore(app).prefs.value.stepGoal); assertFalse(SettingsStore(app).prefs.value.addCardio)
        tab("Food"); see("left"); rule.onAllNodes(hasText("from cardio", substring = true)).assertCountEquals(0)
    }
    private fun scrollInto(text: String) { rule.onAllNodes(hasText(text))[0].performScrollTo(); rule.waitForIdle() }

    @Test fun typedCaloriesAndMiles() {
        app.repo.settings.update { it.copy(measures = it.measures.copy(feet = true, kilojoules = true)) }
        tab("Workout"); tap("Start workout"); tap("Add exercise"); rule.onNode(hasSetTextAction()).performTextInput("cycling"); tap("Cycling"); see("Miles"); see("your weight wasn't filled in")
        type("Minutes, round 1", "60"); type("Distance, round 1", "10"); type("Calories, round 1", "1000"); tap("Add round"); rule.waitUntilAtLeastOneExists(hasContentDescription("Minutes, round 2", substring = true)); shot("cardio-6")
        tap("Finish"); see("1,000 kJ"); val s = session().rawExercises.single().rawSets.single(); assertEquals(16093.44, s.meters!!, .01); assertEquals(239.0, s.kcal!!, .1); assertEquals(3600, s.seconds)
    }

    @Test fun ownCardio() {
        tab("Workout"); tap("Start workout"); tap("Add exercise"); rule.onNode(hasSetTextAction()).performTextInput("Parkour"); tap("Create your own exercise"); see("Mainly works"); tap("Cardio"); tap("Hard"); shot("cardio-7")
        tap("Save and add"); see("Minutes"); assertEquals(Cardio(8.0), session().rawExercises.single().exercise.cardio); assertEquals(1, session().rawExercises.single().rawSets.size)
    }

    @Test fun stepBadges() {
        runBlocking { val t = LocalDate.now(); app.repo.training.saveSteps((0L..9).associate { t.minusDays(it) to 8200 + it * 600 }, 8000, t) }
        app.repo.settings.update { it.copy(me = it.me.copy(pins = listOf("step-goal"))) }
        tab("You"); see("Goal getter"); scrollTo("Badges"); rule.onAllNodes(hasText("All") and hasClickAction())[0].performClick(); see("earned"); rule.onAllNodes(hasText("Steps") and hasClickAction())[0].performScrollTo().performClick(); see("Globetrotter"); shot("cardio-8")
    }

    @Test fun stepsCard() {
        val t = LocalDate.now(); val steps = (0L..29).associate { t.minusDays(it) to 5200 + (it * 2711) % 6400 }
        val d = com.repmacro.app.ui.DashData(emptyList(), emptyList(), Prefs(), steps, 0.0, t)
        rule.runOnUiThread { rule.activity.setContent { com.repmacro.app.ui.MacroTheme { androidx.compose.foundation.layout.Column {
            for (m in listOf(Module(1, Widget.STEPS, Style.BARS, true, 14), Module(2, Widget.STEPS, Style.LINE, true, 30), Module(3, Widget.STEPS, Style.NUMBER, true), Module(4, Widget.STEPS, Style.BARS, false)))
                androidx.compose.foundation.layout.Box(if (m.wide) androidx.compose.ui.Modifier else androidx.compose.ui.Modifier.fillMaxWidth(.5f)) { com.repmacro.app.ui.ModuleCard(m, d, com.repmacro.app.ui.DashActions({}, {}, {})) }
        } } } }
        rule.waitForIdle(); see("Goal"); see("of 8,000 today"); shot("cardio-9")
    }
}

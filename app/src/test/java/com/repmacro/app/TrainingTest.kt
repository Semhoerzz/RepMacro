package com.repmacro.app

import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.repmacro.app.data.*
import com.repmacro.app.health.Health
import com.repmacro.app.health.toRecord
import com.repmacro.app.notify.ReminderReceiver
import com.repmacro.app.notify.messageFor
import com.repmacro.app.notify.nextTime
import com.repmacro.app.ui.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class TrainingTest {
    private val ctx = ApplicationProvider.getApplicationContext<android.app.Application>()
    private val db = Room.inMemoryDatabaseBuilder(ctx, MacroDb::class.java).build()
    private val repo = Repo(db.dao(), db.training(), db.body(), Usda(ctx), OpenFoodFacts(), Health(ctx), SettingsStore(ctx))
    private val today = LocalDate.now()
    private val bench = Exercise("bench", "Bench press", "Barbell", listOf(Muscle.CHEST_MID), listOf(Muscle.TRICEPS_LATERAL, Muscle.FRONT_DELTS))
    private suspend fun get(id: Long) = repo.training.workout(id)!!

    @Test fun sessionFromStartToFinish() = runTest {
        val id = repo.startWorkout()
        assertEquals("only one at a time", id, repo.startWorkout())
        repo.addExercise(id, bench, 4)
        repo.addExercise(id, bench.copy(key = "squat", name = "Squat", primary = listOf(Muscle.QUADS_OUTER), secondary = emptyList()), 3)
        assertFalse("nothing filled in", repo.finishWorkout(id))
        val s = get(id).exercises[0].sets
        repo.saveSet(s[0].copy(weightKg = 60.0, reps = 8, done = true))
        repo.saveSet(s[1].copy(weightKg = 62.5, reps = 6)) // typed, never ticked
        repo.saveSet(s[2].copy(weightKg = 65.0)) // weight only
        assertEquals(1, get(id).setCount)
        assertTrue(repo.finishWorkout(id))
        val w = get(id)
        assertNotNull(w.session.endedAt)
        assertEquals("untouched exercise is dropped", 1, w.exercises.size)
        assertEquals(2, w.setCount)
        assertEquals(60.0 * 8 + 62.5 * 6, w.volumeKg, 1e-9)
        val m = muscleSets(listOf(w))
        assertEquals(2.0, m[Muscle.CHEST_MID]!!, 0.0)
        assertEquals(1.0, m[Muscle.TRICEPS_LATERAL]!!, 0.0)
        assertNull(m[Muscle.QUADS_OUTER])
        assertEquals(1, repo.training.dirtyWorkouts().map { it.session }.size)

        val again = repo.startWorkout(w)
        assertEquals(listOf(null, null), get(again).exercises.single().sets.map { it.reps })
        assertEquals(listOf(8, 6), listOf(w).previousSets("bench", get(again).session).map { it.reps })

        repo.removeWorkout(w.session)
        assertEquals(listOf(w.session.uuid), repo.dao.deletedUuids())
        repo.restoreWorkout(w)
        assertEquals(2, get(id).setCount)
        assertTrue(repo.dao.deletedUuids().isEmpty())
    }

    @Test fun warmUpsDontCount() = runTest {
        val id = repo.startWorkout()
        repo.addExercise(id, bench, 2)
        val row = get(id).exercises.single().exercise.id
        repeat(2) { repo.training.addWarmUp(row) }
        val s = get(id).exercises.single().sets
        assertEquals("at the top", listOf(true, true, false, false), s.map { it.warmUp }); assertEquals(listOf(0, 1, 2, 3), s.map { it.position })
        s.forEachIndexed { i, x -> repo.saveSet(x.copy(weightKg = listOf(20.0, 40.0, 60.0, 60.0)[i], reps = 5, done = true)) }
        val w = get(id)
        assertEquals(2, w.setCount); assertEquals(600.0, w.volumeKg, 0.0); assertEquals(2.0, muscleSets(listOf(w))[Muscle.CHEST_MID]!!, 0.0)
        assertTrue(repo.finishWorkout(id))
        // Repeating it brings the warm-up along, and last time's numbers include it.
        val again = get(repo.startWorkout(get(id)))
        assertEquals(listOf(true, true, false, false), again.exercises.single().sets.map { it.warmUp })
        assertEquals(listOf(20.0, 40.0, 60.0, 60.0), listOf(get(id)).previousSets("bench", again.session).map { it.weightKg })
        // A row that was on screen before the warm-up went in keeps the new order.
        val old = again.exercises.single().sets[2]
        repo.training.addWarmUp(again.exercises.single().exercise.id); repo.saveSet(old.copy(reps = 3))
        assertEquals(listOf(null, null, null, 3, null), get(again.session.id).exercises.single().sets.map { it.reps })
    }

    @Test fun warmUpsInTheNotification() = runTest {
        val id = repo.startWorkout()
        repo.addExercise(id, bench, 2); repo.training.addWarmUp(get(id).exercises.single().exercise.id)
        fun line(s: com.repmacro.app.notify.WorkoutStatus) = "${s.text} | ${s.done}/${s.total}"
        assertEquals("Bench press, warm-up 1 of 1 | 0/2", line(com.repmacro.app.notify.statusOf(get(id), null)))
        repo.saveSet(get(id).exercises.single().sets[0].copy(reps = 10, done = true))
        assertEquals("Bench press, set 1 of 2 | 0/2", line(com.repmacro.app.notify.statusOf(get(id), null)))
    }

    @Test fun forgottenWorkoutEndsAtTheLastSet() = runTest {
        val start = System.currentTimeMillis() - 10 * 3_600_000L
        val id = repo.training.insert(Session(name = "x", startedAt = start, updatedAt = start + 2_400_000))
        val e = repo.training.insert(SessionExercise(0, id, 0, "bench", "Bench", listOf(Muscle.CHEST_MID), emptyList()))
        repo.training.insert(WorkSet(exerciseId = e, position = 0, reps = 5, done = true))
        assertTrue(repo.finishWorkout(id))
        assertEquals(40L, get(id).minutes)
    }

    @Test fun reordering() = runTest {
        val id = repo.startWorkout()
        listOf("a", "b", "c").forEach { repo.addExercise(id, bench.copy(key = it, name = it), 1) }
        repo.moveExercise(get(id), get(id).exercises[2], -1)
        assertEquals(listOf("a", "c", "b"), get(id).exercises.map { it.exercise.name })
        repo.moveExercise(get(id), get(id).exercises[0], -1)
        assertEquals(listOf("a", "c", "b"), get(id).exercises.map { it.exercise.name })
    }

    @Test fun healthRecordForWorkout() {
        val s = Session(name = "Push", startedAt = 1_700_000_000_000, endedAt = 1_700_000_000_000 + 3_600_000, updatedAt = 5)
        val r = s.toRecord()
        assertEquals(s.uuid, r.metadata.clientRecordId)
        assertEquals(3600, r.endTime.epochSecond - r.startTime.epochSecond)
        assertTrue(s.copy(endedAt = s.startedAt).toRecord().let { it.endTime > it.startTime })
    }

    /** Builds the database exactly as an older version left it, then opens it with this version. */
    @Test fun diarySurvivesTheUpdateFrom1() = diarySurvives(1)
    @Test fun diarySurvivesTheUpdateFrom2() = diarySurvives(2)
    @Test fun diarySurvivesTheUpdateFrom3() = diarySurvives(3)
    @Test fun diarySurvivesTheUpdateFrom4() = diarySurvives(4)
    @Test fun diarySurvivesTheUpdateFrom5() = diarySurvives(5)
    @Test fun diarySurvivesTheUpdateFrom6() = diarySurvives(6)
    @Test fun diarySurvivesTheUpdateFrom7() = diarySurvives(7)
    /** Phones out there hold these versions. Changing one, or leaving out the way up from it, would lose people's data. */
    @Test fun everyReleasedDatabaseCanBeUpdated() {
        val released = mapOf(3 to "46986af3c13c6b4f076e8010de874ba8", 4 to "99718d8c1de94d99d31161f6954262dc", 5 to "8bb459ba8cea90c2726fb618fc12ec31", 7 to "63ec521e0f5194cc1ab451998b16b5d5")
        fun schema(v: Int) = JSONObject(File("schemas/com.repmacro.app.data.MacroDb/$v.json").readText()).getJSONObject("database")
        released.forEach { (v, hash) -> assertEquals("version $v is on phones: add a new version instead of changing it", hash, schema(v).getString("identityHash")) }
        val now = db.openHelper.readableDatabase.version
        assertEquals("each older version needs a diarySurvivesTheUpdate test, then goes here", 8, now)
        assertEquals((1..now).toList(), File("schemas/com.repmacro.app.data.MacroDb").list()!!.map { it.removeSuffix(".json").toInt() }.sorted())
    }
    private fun diarySurvives(version: Int) {
        val schema = JSONObject(File("schemas/com.repmacro.app.data.MacroDb/$version.json").readText()).getJSONObject("database")
        val probe = MacroDb.open(ctx)
        val name = probe.openHelper.databaseName!!
        probe.close()
        ctx.deleteDatabase(name)
        val path = ctx.getDatabasePath(name).apply { parentFile!!.mkdirs() }
        SQLiteDatabase.openOrCreateDatabase(path, null).use { old ->
            val entities = schema.getJSONArray("entities")
            for (t in (0 until entities.length()).map(entities::getJSONObject)) {
                val table = t.getString("tableName")
                val sql = listOf(t) + (t.optJSONArray("indices")?.let { a -> (0 until a.length()).map(a::getJSONObject) } ?: emptyList())
                sql.forEach { old.execSQL(it.getString("createSql").replace("\${TABLE_NAME}", table)) }
            }
            val setup = schema.getJSONArray("setupQueries")
            for (i in 0 until setup.length()) old.execSQL(setup.getString(i))
            old.version = version
        }
        // Rows are written through the old tables' own columns, copied from a current database.
        runBlocking { repo.log(Food(info = FoodInfo("Oats", source = Source.USDA, code = "1", per100 = Nutrients(380.0, 13.0, 67.0, 7.0))), 100.0, Portion("g", 1.0), Meal.LUNCH, today) }
        SQLiteDatabase.openDatabase(path.path, null, SQLiteDatabase.OPEN_READWRITE).use { old ->
            for (table in listOf("entries", "foods")) db.openHelper.readableDatabase.query("SELECT * FROM $table").use { c ->
                while (c.moveToNext()) {
                    val v = android.content.ContentValues()
                    c.columnNames.forEachIndexed { i, n -> if (!c.isNull(i)) v.put(n, c.getString(i)) }
                    old.insertOrThrow(table, null, v)
                }
            }
            if (version >= 3) {
                old.execSQL("INSERT INTO sessions VALUES (7, 'workout-a', 'Push', 1000, 2000, 2000, 1)")
                old.execSQL("INSERT INTO session_exercises (id, sessionId, position, exerciseKey, name, primaryMuscles, secondaryMuscles) VALUES (8, 7, 0, 'bench', 'Bench', 'CHEST', 'TRICEPS')")
                old.execSQL("INSERT INTO sets (id, exerciseId, position, weightKg, reps, done) VALUES (9, 8, 0, 62.5, 8, 1)")
                old.execSQL("INSERT INTO routines VALUES (3, 'Push day')")
                old.execSQL("INSERT INTO routine_exercises (id, routineId, position, exerciseKey, name, primaryMuscles, secondaryMuscles, sets) VALUES (4, 3, 0, 'bench', 'Bench', 'CHEST', 'TRICEPS', 5)")
            }
        }
        val updated = MacroDb.open(ctx)
        runBlocking {
            val e = updated.dao().allOn(today).single()
            assertEquals("Oats", e.info.name)
            assertNull("nobody looked for a picture yet", e.info.image)
            assertEquals(380.0, e.nutrients.kcal, 0.001)
            assertEquals(1, updated.dao().allFoods().size)
            if (version >= 3) {
                val w = updated.training().workouts().first().single()
                assertEquals("Push", w.session.name); assertEquals(1, w.setCount); assertEquals(500.0, w.volumeKg, 0.0); assertEquals(0, w.exercises.single().warmUps)
                assertEquals(listOf("Push day", 5, 0), updated.training().routines().first().single().let { listOf(it.routine.name, it.setCount, it.exercises.single().warmUps) })
            } else {
                assertTrue(updated.training().workouts().first().isEmpty())
                assertTrue(updated.training().routines().first().isEmpty())
            }
            updated.training().insert(Session(name = "First", startedAt = 1, updatedAt = 1))
            assertTrue(updated.dao().savedMeals().first().isEmpty())
            updated.dao().addMeal(SavedMeal(name = "Bowl"), listOf(Ingredient(0, 0, 0, e.info, 50.0, "g", 50.0)))
            assertEquals(190.0, updated.dao().savedMeals().first().single().total.kcal, 0.001)
        }
        updated.close()
    }

    @Test fun moreExercises() = runTest {
        val lib = ExerciseLibrary(ctx)
        val all = lib.search("", emptyList(), null)
        assertEquals(1103, all.size)
        assertEquals("ids are stored with workouts", all.size, all.map { it.key }.toSet().size)
        assertEquals("the first 736 keep theirs", 736, all.count { !it.key.startsWith("rm-") })
        assertTrue(all.none { e -> e.primary.isEmpty() == (e.cardio == null) || e.primary.any { it in e.secondary } }); assertEquals(52, all.count { it.cardio != null })
        for ((q, name) in mapOf(
            "bulgarian split squat" to "Bulgarian Split Squat", "pec deck" to "Butterfly", "overhead press" to "Standing Military Press", "RDL" to "Romanian Deadlift", "pendlay" to "Pendlay Row",
            "nordic" to "Nordic Hamstring Curl", "bench press" to "Barbell Bench Press - Medium Grip", "squat" to "Barbell Squat", "side plank" to "Side Plank Hip Dip", "hip thrust" to "Barbell Hip Thrust",
        )) lib.search(q, emptyList(), null).let { r -> assertTrue("$q: ${r.take(6).map { it.name }}", r.take(6).any { it.name == name }) }
        assertTrue(lib.search("bicycle crunch", emptyList(), null).any { it.name == "Air Bike" })
    }

    @Test fun exerciseLibrary() = runTest {
        val lib = ExerciseLibrary(ctx)
        val all = lib.search("", emptyList(), null)
        assertEquals(1103, all.size)
        assertTrue(all.first().common)
        assertEquals("every muscle can be trained", Muscle.entries.toSet(), all.flatMap { it.primary }.toSet())
        assertTrue(lib.search("bench press", emptyList(), null).first().name.contains("Bench Press"))
        assertEquals("Barbell Squat", lib.search("squat barbell", emptyList(), null).first().name)
        assertTrue(lib.search("", emptyList(), MuscleGroup.CORE).all { x -> x.primary.any { it.group == MuscleGroup.CORE } })
        assertEquals("mine", lib.search("curl", listOf(Exercise("custom-1", "Curl", "", listOf(Muscle.BICEPS_LONG), emptyList())), null).first { it.key == "custom-1" }.let { "mine" })
        assertTrue(lib.search("zzzz", emptyList(), null).isEmpty())
    }

    @Test fun everyMuscleIsOnTheBody() {
        val art = BodyArt.get(ctx)
        val drawn = Side.entries.flatMap { art.regions(it) }.filter { !it.path.isEmpty }.mapNotNull { it.muscle }.toSet()
        assertEquals(Muscle.entries.toSet(), drawn)
    }

    @Test fun zones() {
        assertEquals("6 sets to Growth zone", Volume.status(0.0))
        assertEquals("1 set to Growth zone", Volume.status(5.5))
        assertEquals("Growth zone", Volume.status(6.0))
        assertEquals("High volume", Volume.status(13.0))
    }

    @Test fun reminderTimes() {
        val wed = LocalDateTime.of(2026, 7, 1, 12, 0)
        assertEquals(wed.withHour(20), nextTime(20 * 60, DayOfWeek.entries.toSet(), wed))
        assertEquals(wed.plusDays(1).withHour(9), nextTime(9 * 60, DayOfWeek.entries.toSet(), wed))
        assertEquals("same time next week", wed.plusDays(7), nextTime(12 * 60, setOf(DayOfWeek.WEDNESDAY), wed))
        assertNull(nextTime(600, emptySet(), wed))
    }

    @Test fun reminderMessages() = runTest {
        val goals = Goals()
        assertEquals("2,000 kcal and 125 g protein left today.", messageFor(Reminder.LUNCH, today, emptyList(), emptyList(), goals)!!.text)
        repo.log(Food(info = FoodInfo("Oats", source = Source.USDA, per100 = Nutrients(500.0, 25.0, 10.0, 5.0))), 100.0, Portion("g", 1.0), Meal.LUNCH, today)
        val e = repo.dao.allOn(today)
        assertNull("already logged", messageFor(Reminder.LUNCH, today, e, emptyList(), goals))
        assertEquals("1,500 kcal and 100 g protein left today.", messageFor(Reminder.DINNER, today, e, emptyList(), goals)!!.text)
        assertEquals("1,500 kcal under, 100 g protein to go.", messageFor(Reminder.SUMMARY, today, e, emptyList(), goals)!!.text)
        assertNotNull(messageFor(Reminder.WORKOUT, today, e, emptyList(), goals))
        val id = repo.startWorkout()
        assertNull("already training", messageFor(Reminder.WORKOUT, today, e, listOf(get(id)), goals))
    }

    @Test fun settingsSurviveARestart() {
        val a = SettingsStore(ctx)
        a.update {
            Prefs(
                Goals(1850.0, 140.0, 180.0, 60.0), true, true, false, 12_345, Measures(true, true, true, true, BodyUnit.STONE, true), 0,
                listOf(Module(1, Widget.HEADING, title = "Mine, \"quoted\""), Module(2, Widget.PROTEIN, Style.LINE, true, 30), Module(3, Widget.TODAY)),
                Look(Background.LIGHT, Swatch.TEAL, true, Corners.SQUARE, Look.CLEAR, theme = Theme.OLED, tabs = TabPlace.MENU, wall = Wall.DUNES), Profile(Sex.FEMALE, 1990, 165.5, 62.5, ActivityLevel.ACTIVE, Aim.RECOMP, 2, 8, 70.5, 62.5), true,
                it.reminders + (Reminder.DINNER to ReminderPref(true, 1100)), liveWorkout = false, autoUpdate = false, trainingDays = emptySet(), weighDay = java.time.DayOfWeek.TUESDAY,
            )
        }
        assertEquals(a.prefs.value, SettingsStore(ctx).prefs.value)
    }

    @Test fun settingsFromVersion2AreKept() {
        ctx.getSharedPreferences("settings", 0).edit().putFloat("kcal", 2300f).putBoolean("pounds", true)
            .putString("cards", "STEPS:1,MUSCLES:0,CALORIES:1,MACROS:0,VOLUME:0,WORKOUT_HABIT:1,FOOD_HABIT:0").commit()
        val p = SettingsStore(ctx).prefs.value
        assertEquals(2300.0, p.goals.kcal, 0.0); assertTrue(p.pounds); assertFalse("shown the new questions once", p.setupDone)
        assertEquals(Look(), p.look)
        assertEquals(listOf(Widget.WEEK, Widget.HEADING, Widget.STEPS, Widget.CALORIES, Widget.CALORIES, Widget.HEADING, Widget.WORKOUT_HABIT), p.modules.map { it.widget })
        assertEquals(p.modules.size, p.modules.map { it.id }.toSet().size)
    }

    @Test fun weightsAndShares() {
        assertEquals("100", weightText(toKg(100.0, true), true))
        assertEquals("61.25", weightText(61.25, false))
        val s = macroShares(Nutrients(0.0, 33.0, 33.0, 15.0))!!
        assertEquals(100, s.first + s.second + s.third)
        assertNull(macroShares(Nutrients()))
        assertEquals("1:05", clock(65)); assertEquals("1:00:01", clock(3601))
        assertEquals(500.0, axisStep(2000.0), 0.0)
    }

    @Test fun weeklyBucketsAverageLoggedDays() {
        val days = mapOf(today to Nutrients(2000.0), today.minusDays(1) to Nutrients(1000.0), today.minusDays(7) to Nutrients(500.0))
        val b = buckets(days, Range.QUARTER, today)
        assertEquals(13, b.size)
        assertEquals(1500.0, b[12].average!!.kcal, 0.0)
        assertEquals(500.0, b[11].average!!.kcal, 0.0)
        assertNull(b[0].average)
        assertEquals(7, buckets(days, Range.WEEK, today).size)
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ReminderReceiverTest {
    private val app = ApplicationProvider.getApplicationContext<App>()
    private val alarms get() = shadowOf(app.getSystemService(Context.ALARM_SERVICE) as AlarmManager).scheduledAlarms
    private val shown get() = shadowOf(app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).allNotifications

    private fun send(i: Intent) {
        ReminderReceiver().onReceive(app, i)
    }
    private fun until(what: String, ok: () -> Boolean) {
        repeat(400) { shadowOf(android.os.Looper.getMainLooper()).idle(); if (ok()) return; Thread.sleep(50) }
        fail("never: $what")
    }

    /** A new app id or database name would leave everyone's data behind in the old app. */
    @Test fun renamedButStillTheSameApp() {
        assertEquals("RepMacro", app.getString(R.string.app_name)); assertEquals("com.macrolog.app", app.packageName)
        assertEquals("icons on home screens point here", "com.macrolog.app.MainActivity", app.packageManager.getLaunchIntentForPackage(app.packageName)!!.component!!.className)
        kotlinx.coroutines.runBlocking { app.repo.training.active() }
        assertTrue(app.getDatabasePath("macrolog.db").exists())
    }

    @Test fun firesOnceAndPlansTheNextDay() {
        shadowOf(app).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        app.repo.settings.update { it.copy(reminders = it.reminders + (Reminder.LUNCH to ReminderPref(true, 800))) }
        app.notifier.scheduleAll(app.repo.settings.prefs.value)
        assertEquals("only what is switched on", 1, alarms.size)
        assertTrue(alarms.single().triggerAtTime > System.currentTimeMillis())
        send(Intent(ReminderReceiver.REMIND).putExtra("reminder", "LUNCH"))
        until("notification") { shown.size == 1 }
        assertEquals("Log your lunch", shadowOf(shown.single()).contentTitle)
        assertEquals(1, alarms.size)
        app.repo.settings.update { it.copy(reminders = it.reminders + (Reminder.LUNCH to ReminderPref(false, 800))) }
        app.notifier.scheduleAll(app.repo.settings.prefs.value)
        assertTrue(alarms.isEmpty())
    }

    @Test fun comesBackAfterRestart() {
        app.repo.settings.update { it.copy(reminders = it.reminders + (Reminder.SUMMARY to ReminderPref(true, 1200))) }
        assertTrue(alarms.isEmpty())
        send(Intent(Intent.ACTION_BOOT_COMPLETED))
        until("alarm") { alarms.size == 1 }
    }

    @Test fun restTimer() {
        shadowOf(app).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        app.notifier.scheduleRest(System.currentTimeMillis() + 90_000)
        assertEquals(1, alarms.size)
        send(Intent(ReminderReceiver.REST))
        until("notification") { shown.size == 1 }
        app.notifier.scheduleRest(null)
        assertTrue(alarms.isEmpty() && shown.isEmpty())
    }

    private fun press(n: android.app.Notification, title: String) =
        send(shadowOf(n.actions.single { it.title == title }.actionIntent).savedIntent)
    private fun live() = shown.find { it.channelId == "workout" }

    private fun runningWorkout(): Long = kotlinx.coroutines.runBlocking {
        val id = app.repo.startWorkout()
        app.repo.addExercise(id, Exercise("x", "Bench press", "", listOf(Muscle.CHEST_MID), emptyList()), 3)
        app.live.refresh(); id
    }

    @Test fun workoutNotification() {
        shadowOf(app).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        val id = runningWorkout()
        val n = live()!!
        assertEquals("Bench press, set 1 of 3", shadowOf(n).contentText); assertEquals("0 of 3 sets", n.extras.getString("android.subText"))
        assertTrue(n.flags and android.app.Notification.FLAG_ONGOING_EVENT != 0); assertNull(n.actions)
        val start = n.`when`

        // Resting counts down and can be changed from the notification.
        val ends = System.currentTimeMillis() + 90_000
        kotlinx.coroutines.runBlocking {
            app.repo.saveSet(app.repo.training.workout(id)!!.exercises[0].sets[0].copy(reps = 8, done = true))
            app.live.startRest(com.repmacro.app.notify.Rest(ends, 90)); app.live.refresh()
        }
        assertEquals("Rest, then Bench press, set 2 of 3", shadowOf(live()!!).contentText); assertEquals(ends, live()!!.`when`)
        assertTrue(live()!!.extras.getBoolean("android.chronometerCountDown")); assertEquals(1, live()!!.extras.getInt("android.progress"))
        press(live()!!, "+15 s"); until("longer rest") { live()?.`when` == ends + 15_000 }
        assertEquals("the timer moved too", ends + 15_000, alarms.single().triggerAtTime)
        assertEquals("kept when Android closes the app", ends + 15_000, com.repmacro.app.notify.LiveWorkout(app, app.repo, app.notifier).rest.value!!.endsAt)
        press(live()!!, "Skip rest"); until("rest skipped") { live()?.`when` == start }
        assertTrue(alarms.isEmpty())

        // Finished: gone.
        kotlinx.coroutines.runBlocking { app.repo.finishWorkout(id); app.live.refresh() }
        assertNull(live())
    }

    @Test fun workoutNotificationStaysAway() {
        runningWorkout(); assertNull("not allowed", live())
        shadowOf(app).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        kotlinx.coroutines.runBlocking { app.live.refresh() }; assertNotNull("allowed later", live())
        app.repo.settings.update { it.copy(liveWorkout = false) }
        kotlinx.coroutines.runBlocking { app.live.refresh() }; assertNull("switched off", live())
        app.repo.settings.update { it.copy(liveWorkout = true) }
        send(Intent(Intent.ACTION_BOOT_COMPLETED)); until("back after a restart") { live() != null }
        val swipe = shadowOf(live()!!.deleteIntent).savedIntent
        (app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).cancelAll()
        send(swipe); until("remembered") { app.getSharedPreferences("live", 0).contains("dismissed") }
        kotlinx.coroutines.runBlocking { app.live.refresh(again = true) }; assertNull("swiped away", live())
    }

    /** Android 16's own check for what may go in the status bar and Samsung's Now Bar. */
    @Test @Config(sdk = [36]) fun workoutIsALiveUpdate() {
        shadowOf(app).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        val id = runningWorkout()
        assertTrue(live()!!.hasPromotableCharacteristics())
        app.live.startRest(com.repmacro.app.notify.Rest(System.currentTimeMillis() + 90_000, 90)); kotlinx.coroutines.runBlocking { app.live.refresh() }
        assertTrue(live()!!.hasPromotableCharacteristics()); assertTrue(live()!!.extras.getBoolean("android.requestPromotedOngoing"))
        assertTrue(id > 0)
    }
}

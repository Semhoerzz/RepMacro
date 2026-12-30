package com.repmacro.app

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.core.app.ApplicationProvider
import com.repmacro.app.data.*
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.LocalDate

/** Drives the real app. Set SHOTS to a folder to also save a picture of each screen. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xhdpi")
abstract class Driver {
    /** Runs before the app opens. Most tests start where someone who has finished the setup would. */
    protected open fun prepare() = app.repo.settings.update { it.copy(setupDone = true, measures = Measures()) }
    @get:Rule(order = 0) val before = object : org.junit.rules.ExternalResource() { override fun before() { app.updater.fetch = { throw java.io.IOException() }; prepare() } }
    @get:Rule(order = 1) val rule = createAndroidComposeRule<MainActivity>()

    protected fun shot(name: String) {
        val dir = System.getenv("SHOTS") ?: return
        rule.waitForIdle()
        rule.runOnUiThread {
            val v = rule.activity.window.decorView
            val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
            v.draw(Canvas(b))
            File(dir, "$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }
    protected fun see(text: String) = try {
        rule.waitUntilAtLeastOneExists(hasText(text, substring = true), 10_000)
    } catch (e: Throwable) {
        shot("failed")
        throw AssertionError("Never saw '$text'. Screen: " + rule.onAllNodes(hasText("", substring = true)).fetchSemanticsNodes().map { n ->
            n.config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.Text)?.joinToString() }, e)
    }
    protected fun tap(text: String) { see(text); rule.onAllNodes(hasText(text, substring = true) and hasClickAction())[0].performClick() }
    protected fun tab(name: String) { rule.onNode(hasText(name) and isSelectable()).performClick() }
    protected fun scrollTo(text: String) = rule.onAllNodes(hasScrollToNodeAction())[0].performScrollToNode(hasText(text, substring = true))
    protected val app: App get() = ApplicationProvider.getApplicationContext()

    /** A month of meals and workouts. */
    protected fun seed() {
        val repo = app.repo
        fun f(n: String, b: String, k: Double, p: Double, c: Double, f: Double) =
            Food(info = FoodInfo(n, b, if (b.isEmpty()) Source.USDA else Source.OFF, n, per100 = Nutrients(k, p, c, f, 3.0, 5.0, 1.0, 90.0), portions = listOf(Portion("1 cup", 150.0)),
                image = mapOf("Por" to "food:oatmeal", "Gre" to "food:greek-yogurt", "Chi" to "food:roast-chicken", "Ric" to "food:rice")[n.take(3)].orEmpty()))
        runBlocking {
            val g = Portion("g", 1.0)
            for (d in 0..26) {
                if (d == 4) continue
                val day = LocalDate.now().minusDays(d.toLong())
                repo.log(f("Porridge oats", "Quaker", 374.0, 11.0, 60.0, 8.0), 60.0, g, Meal.BREAKFAST, day)
                repo.log(f("Greek yogurt, plain", "Fage", 97.0, 9.0, 3.8, 5.0), 1.0, Portion("1 cup", 150.0), Meal.BREAKFAST, day)
                repo.log(f("Chicken, broilers or fryers, breast, meat only, cooked, roasted", "", 165.0, 31.0, 0.0, 3.6), 180.0 + d * 12, g, Meal.LUNCH, day)
                repo.log(f("Rice, white, long-grain, regular, enriched, cooked", "", 130.0, 2.7, 28.0, 0.3), 1.5 + d % 3, Portion("1 cup", 158.0), Meal.LUNCH, day)
                if (d % 2 == 1) repo.log(f("Pizza, pepperoni", "Acme", 270.0, 11.0, 33.0, 10.0), 350.0, g, Meal.DINNER, day)
            }
            val lib = app.library.search("", emptyList(), null).associateBy { it.name }
            val push = listOf("Barbell Bench Press - Medium Grip" to 60.0, "Standing Military Press" to 40.0, "Side Lateral Raise" to 10.0, "Triceps Pushdown" to 25.0)
            val pull = listOf("Barbell Deadlift" to 110.0, "Wide-Grip Lat Pulldown" to 55.0, "Seated Cable Rows" to 50.0, "Barbell Curl" to 30.0, "Face Pull" to 20.0)
            val legs = listOf("Barbell Squat" to 90.0, "Leg Press" to 140.0, "Standing Calf Raises" to 60.0, "Plank" to null)
            for ((i, d) in listOf(1, 3, 5, 6, 8, 11, 13, 16, 18, 22).withIndex()) {
                val (title, list) = listOf("Pull day" to pull, "Push day" to push, "Leg day" to legs)[i % 3]
                val start = System.currentTimeMillis() - d * 86_400_000L
                val id = repo.training.insert(Session(name = title, startedAt = start, endedAt = start + (52 + i) * 60_000L, updatedAt = start))
                for ((x, kg) in list) {
                    repo.addExercise(id, lib.getValue(x), 4)
                    repo.training.workout(id)!!.exercises.last().sets.forEach { repo.training.update(it.copy(weightKg = kg, reps = 8 + it.position, done = true)) }
                }
            }
        }
    }
}

@OptIn(ExperimentalTestApi::class)
class FlowTest : Driver() {
    private fun addTo(meal: String) {
        see("kcal left")
        rule.onAllNodes(hasScrollToNodeAction())[0].performScrollToNode(hasContentDescription("Add to $meal"))
        rule.onNodeWithContentDescription("Add to $meal").performClick()
    }

    @Test fun logEditDeleteUndo() {
        see("Weekly nutrition"); tab("Food"); see("2,000"); see("kcal left")
        addTo("breakfast")
        see("Foods you log will show up here"); shot("search-empty")
        rule.onNode(hasSetTextAction()).performTextInput("banana")
        see("Bananas, raw"); see("Search Open Food Facts"); shot("search")
        tap("Bananas, raw")
        see("1 cup, mashed"); shot("amount")
        rule.onNode(hasText("Unit")).performClick()
        tap("1 medium (7")
        rule.onNode(hasSetTextAction() and hasText("Amount")).performTextReplacement("1 1/2")
        see("in 177 g"); shot("amount-portion")
        rule.onNodeWithContentDescription("Star this food").performClick()
        rule.waitUntilExactlyOneExists(hasContentDescription("Remove star"), 5000)
        tap("Add to breakfast")
        see("Bananas, raw"); see("158 / 2,000 kcal"); shot("diary-one")
        tap("Bananas, raw"); see("Edit entry")
        rule.onNode(hasSetTextAction() and hasText("Amount")).performTextReplacement("2")
        tap("Save changes"); see("210 / 2,000 kcal")
        tap("Bananas, raw"); tap("Delete"); see("0 / 2,000 kcal"); tap("Undo"); see("210 / 2,000 kcal")
        // The star and last amount come back on the next search.
        addTo("lunch")
        see("Starred and recent"); see("1.5 × 1 medium"); rule.onAllNodesWithText("Bananas, raw").assertCountEquals(1)
    }

    @Test fun ownFoodAndQuickAdd() {
        see("Weekly nutrition"); tab("Food"); see("kcal left")
        addTo("dinner")
        tap("New food"); see("The values below are for")
        fun field(label: String, v: String) = rule.onNode(hasSetTextAction() and hasText(label)).performScrollTo().performTextInput(v)
        rule.onNodeWithText("Save and choose amount").performClick(); see("Give it a name")
        field("Name", "Gran's curry"); tap("1 serving"); field("One serving weighs (optional)", "350")
        field("Calories", "560"); field("Protein", "35"); field("Carbs", "60"); field("Fat", "20"); shot("new-food")
        rule.onNodeWithText("Save and choose amount").performClick()
        see("serving (350 g)"); see("in 350 g"); see("560")
        tap("Add to dinner"); see("560 / 2,000 kcal")
        addTo("snacks")
        tap("Quick add"); field("Protein", "10"); field("Carbs", "10"); see("80 from macros"); shot("quick-add")
        tap("Add to snacks"); see("640 / 2,000 kcal")
    }
}

@OptIn(ExperimentalTestApi::class)
class WorkoutFlowTest : Driver() {
    private fun cell(label: String) = rule.onNode(hasContentDescription(label) and hasSetTextAction())
    private fun tick(n: Int, name: String) = rule.onNodeWithContentDescription("Set $n of $name done").performScrollTo().performClick()
    private fun add(query: String, name: String) {
        tap("Add exercise"); see("Barbell Bench Press"); if (query == "bench") shot("exercise-picker")
        rule.onNode(hasSetTextAction()).performTextInput(query); tap(name)
        rule.waitUntilAtLeastOneExists(hasContentDescription("Weight, set 1 of $name"), 10_000)
    }

    @Test fun trainRepeatAndDelete() {
        val bench = "Barbell Bench Press - Medium Grip"
        tab("Workout"); see("Finished workouts show up here"); shot("workout-empty")
        tap("Start workout"); see("Add your first exercise")
        rule.onNodeWithText("Finish").performClick(); see("at least one set first")
        add("bench", bench)
        cell("Weight, set 1 of $bench").performTextInput("60"); cell("Reps, set 1 of $bench").performTextInput("8")
        tick(1, bench); see("Rest 1:"); see("1 set done"); shot("session-active")
        // Ticking an empty set repeats the one above.
        tick(2, bench); see("2 sets done"); cell("Weight, set 2 of $bench").assertTextContains("60")
        // Typed but never ticked still counts at the end.
        cell("Weight, set 3 of $bench").performTextInput("57,5"); cell("Reps, set 3 of $bench").performTextInput("6")
        add("face pull", "Face Pull")
        rule.onNodeWithText("Finish").performClick()
        see("Last session"); see("All muscles"); scrollTo("Front delts"); see("1.5"); shot("muscles-session")
        tap("Last 7 days"); see("of 16 weekly sets"); shot("muscles-first")
        rule.onNodeWithContentDescription("Back").performClick()
        see("3 × $bench"); see("1,305 kg")
        rule.onAllNodesWithText("1 × Face Pull").assertCountEquals(0)

        rule.mainClock.advanceTimeBy(10_000); scrollTo("Repeat"); tap("Repeat"); see("60 × 8"); see("57.5 × 6"); shot("session-repeat")
        tick(1, bench); see("1 set done"); cell("Reps, set 1 of $bench").assertTextContains("8")
        rule.onNodeWithContentDescription("Workout options").performClick(); tap("Discard workout"); see("Start workout")
        tap("Undo"); see("In progress"); tap("Continue workout"); see("1 set done")
        rule.onNodeWithContentDescription("Workout options").performClick(); tap("Discard workout"); see("Start workout")

        // Finished workouts can be corrected.
        rule.mainClock.advanceTimeBy(20_000)
        rule.onNode(hasText(bench, substring = true) and hasClickAction()).performClick(); see("Done")
        cell("Reps, set 3 of $bench").performTextReplacement("10"); see("1,535 kg"); shot("session-past")
        rule.onNodeWithContentDescription("Workout options").performClick(); tap("Edit name"); see("Length"); shot("session-edit")
        rule.onNode(hasText("Name") and hasSetTextAction()).performTextReplacement("Chest day"); rule.onNode(hasText("Length") and hasSetTextAction()).performTextReplacement("75")
        tap("Save"); see("Chest day"); see("1 h 15 min")
        rule.onNodeWithContentDescription("Workout options").performClick(); tap("Delete workout"); see("Workout deleted"); see("Finished workouts show up here")
        tap("Undo"); see("1,535 kg")
    }

    @Test fun ownExerciseInPounds() {
        app.repo.settings.update { it.copy(measures = Measures(pounds = true), restSeconds = 0) }
        tab("Workout"); tap("Start workout"); tap("Add exercise"); see("Barbell Bench Press")
        rule.onNode(hasSetTextAction()).performTextInput("Zercher thing"); see("No exercise matches"); tap("Create your own")
        see("Mainly works"); rule.onAllNodesWithText("Quads")[0].performClick(); rule.onAllNodesWithText("Glutes")[1].performScrollTo().performClick(); shot("exercise-new")
        tap("Save and add"); see("Quads, helped by glutes")
        cell("Weight, set 1 of Zercher thing").performTextInput("225"); cell("Reps, set 1 of Zercher thing").performTextInput("5"); tick(1, "Zercher thing")
        see("1 set done"); rule.onAllNodes(hasText("Rest", substring = true)).assertCountEquals(0)
        val s = runBlocking { app.repo.training.workout(app.repo.training.active()!!.id)!! }.exercises.single().sets[0]
        org.junit.Assert.assertEquals(102.058, s.weightKg!!, 0.001)
        tap("Add exercise"); see("Zercher thing")
        rule.onNodeWithContentDescription("Remove Zercher thing from the list").performClick(); see("Past workouts keep it")
    }

    @Test fun remindersAndCards() {
        see("Weekly nutrition")
        rule.onNodeWithContentDescription("Reminders").performClick(); see("Evening summary")
        rule.onNodeWithContentDescription("Workout reminder").performClick(); see("Training days"); see("Android is blocking"); shot("reminders")
        org.junit.Assert.assertTrue(app.repo.settings.prefs.value.reminders.getValue(Reminder.WORKOUT).on)
        tap("9:00"); see("Set time"); shot("reminder-time"); tap("Set time")
        rule.onNodeWithContentDescription("Back").performClick()
        rule.onNodeWithContentDescription("Customize dashboard").performClick()
        // Turn the calorie bars into a wide 30-day line.
        rule.onAllNodes(hasText("Calories") and hasClickAction())[0].performClick(); see("Show as")
        tap("Line"); tap("30 days"); tap("Full width"); shot("card-edit"); tap("Done")
        see("Line, 30 days, full width")
        rule.onNodeWithContentDescription("Move Macros up").performScrollTo().performClick(); shot("customize")
        // Take one away, and add another.
        rule.onNode(hasText("Muscles") and hasClickAction()).performScrollTo().performClick(); tap("Remove"); see("Removed Muscles"); tap("Undo")
        rule.waitUntil(5000) { modules().any { it.widget == Widget.MUSCLES } }
        tap("Add a card"); see("What's left of today's goals"); shot("card-add"); rule.onNode(hasText("Shortcuts") and hasClickAction()).performScrollTo().performClick(); see("Buttons to log a meal"); tap("Done")
        rule.onNodeWithContentDescription("Back").performClick(); see("Weekly nutrition")
        rule.onNode(hasText("Start workout")).performScrollTo(); shot("shortcuts")
        org.junit.Assert.assertEquals(listOf(Widget.WEEK, Widget.HEADING, Widget.MUSCLES, Widget.MACROS, Widget.CALORIES), modules().take(5).map { it.widget })
        rule.onNode(hasText("Start workout")).performClick(); see("Add your first exercise")
    }
    private fun modules() = app.repo.settings.prefs.value.modules

    /** The bar in the app closes itself after a while. It must not take the notification with it while the app is away. */
    @Test fun restNotificationStaysUntilSeen() {
        org.robolectric.Shadows.shadowOf(app).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        app.repo.settings.update { it.copy(restSeconds = 1) }
        val shown = org.robolectric.Shadows.shadowOf(app.getSystemService(android.app.NotificationManager::class.java))
        tab("Workout"); tap("Start workout"); add("face pull", "Face Pull")
        cell("Reps, set 1 of Face Pull").performTextInput("12"); tick(1, "Face Pull"); see("1 set done")
        rule.activityRule.scenario.moveToState(androidx.lifecycle.Lifecycle.State.CREATED)
        com.repmacro.app.notify.ReminderReceiver().onReceive(app, android.content.Intent(com.repmacro.app.notify.ReminderReceiver.REST))
        Thread.sleep(1500)
        rule.mainClock.advanceTimeBy(15_000)
        org.junit.Assert.assertEquals(1, shown.allNotifications.count { it.channelId == "rest" })
        rule.activityRule.scenario.moveToState(androidx.lifecycle.Lifecycle.State.RESUMED)
        see("Rest's over")
        rule.mainClock.advanceTimeBy(15_000)
        rule.waitUntil(5000) { shown.allNotifications.none { it.channelId == "rest" } }
    }

    @Test fun notificationOpensSearch() {
        see("Weekly nutrition")
        rule.runOnUiThread { rule.activity.startActivity(android.content.Intent(rule.activity, MainActivity::class.java)) }
        rule.activityRule.scenario.onActivity { a -> androidx.core.app.ActivityCompat.recreate(a) }
        rule.activityRule.scenario.onActivity { a ->
            MainActivity::class.java.getDeclaredMethod("onNewIntent", android.content.Intent::class.java)
                .invoke(a, android.content.Intent().putExtra(MainActivity.OPEN, "meal:DINNER"))
        }
        see("Add to dinner")
    }
}

/** Every screen with a month of data, on different phones. */
class ScreensTest : Driver() {
    @Test fun bigPhone() = month("big")
    @Test @Config(qualifiers = "w320dp-h640dp", fontScale = 1.5f) fun smallPhoneLargeText() = month("small")
    @Test @Config(qualifiers = "w360dp-h740dp") fun commonPhone() = month("w360")

    private fun month(name: String) {
        seed()
        see("Weekly nutrition"); see("Insights"); shot("$name-dashboard")
        rule.onAllNodes(hasScrollAction())[0].performTouchInput { swipeUp() }; shot("$name-dashboard2")
        rule.onAllNodes(hasScrollAction())[0].performTouchInput { swipeUp() }; shot("$name-dashboard3")
        tab("Food"); see("975 / 2,000 kcal"); shot("$name-diary")
        tab("Workout"); see("My exercises"); scrollTo("Building up"); shot("$name-workout"); scrollTo("Pull day"); shot("$name-workout2"); scrollTo("Building up")
        tap("Last 7 days"); see("Growth zone"); shot("$name-muscles")
        tap("Shoulders"); scrollTo("Side delts"); shot("$name-muscles-shoulders")
        rule.onNodeWithContentDescription("Back").performClick()
        tab("Settings"); see("Daily goals"); shot("$name-settings")
        rule.onAllNodes(hasScrollAction())[0].performTouchInput { swipeUp() }; shot("$name-settings2")
        tab("Dashboard"); see("Weekly nutrition")
        rule.onAllNodes(hasText("Calories") and hasClickAction())[0].performScrollTo().performClick()
        shot("$name-calories"); scrollTo("Macros by day"); scrollTo("Daily average")
        rule.onNodeWithText("3M").performScrollTo().performClick(); see("Each bar is a week"); shot("$name-calories3m")
        rule.onAllNodes(hasScrollToNodeAction())[0].performScrollToIndex(0); rule.onNodeWithText("Protein").performClick(); see("125 g goal")
    }
}

package com.repmacro.app

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.*
import com.repmacro.app.data.*
import com.repmacro.app.notify.messageFor
import com.repmacro.app.notify.nextTime
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.robolectric.annotation.Config
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class GoalTest {
    private val man = Profile(Sex.MALE, 1996, 180.0, 80.0, ActivityLevel.ACTIVE, Aim.LOSE)
    private val today = LocalDate.of(2026, 3, 11)
    private fun at(d: LocalDate, kg: Double) = WeighIn(at = d.atTime(8, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(), kg = kg)

    @Test fun buildMuscleAndLoseFat() {
        fun plan(b: Int) = planFor(man.copy(aim = Aim.RECOMP, balance = b), 2026)!!
        // 2,759 kcal a day is what he burns.
        assertEquals(2350.0, plan(0).goals.kcal, 0.0); assertEquals(2620.0, plan(5).goals.kcal, 0.0); assertEquals(2900.0, plan(10).goals.kcal, 0.0)
        assertEquals(-.376, plan(0).weekly, .001); assertEquals(.125, plan(10).weekly, .001)
        assertEquals("more protein than the other aims", 176.0, plan(5).goals.protein, 0.0)
        (0..10).map { plan(it).goals.kcal }.zipWithNext { a, b -> assertTrue(b > a) }
        val teen = planFor(man.copy(aim = Aim.RECOMP, balance = 0, birthYear = 2010), 2026)!!; assertEquals(0.0, teen.weekly, 0.0); assertNotNull(teen.note)
        val thin = man.copy(aim = Aim.RECOMP, weightKg = 55.0)
        assertEquals("nobody underweight is helped to lose", 0.0, planFor(thin.copy(balance = 2), 2026)!!.weekly, 0.0); assertTrue(planFor(thin.copy(balance = 10), 2026)!!.weekly > 0)
    }

    @Test fun howLong() {
        assertEquals("5 kg at half a kilo a week", 10, weeksToGoal(man.copy(goalKg = 75.0), 2026)); assertEquals(20, weeksToGoal(man.copy(goalKg = 75.0, pace = 0), 2026))
        assertEquals(10, weeksToGoal(man.copy(aim = Aim.GAIN, goalKg = 82.0), 2026))
        assertEquals(0, weeksToGoal(man.copy(goalKg = 80.0), 2026)); assertNull("no goal", weeksToGoal(man, 2026)); assertNull(weeksToGoal(man.copy(aim = Aim.MAINTAIN, goalKg = 75.0), 2026))
        assertNull("the wrong way", weeksToGoal(man.copy(aim = Aim.RECOMP, balance = 10, goalKg = 75.0), 2026))
        val slow = weeksToGoal(man.copy(aim = Aim.RECOMP, balance = 0, goalKg = 75.0), 2026)!!; assertTrue("$slow", slow in 13..14)
        // Someone small can't eat little enough for the fast pace, so it takes longer than the pace says.
        val small = Profile(Sex.FEMALE, 1980, 160.0, 60.0, ActivityLevel.SITTING, Aim.LOSE, 2, goalKg = 54.0); assertTrue(weeksToGoal(small, 2026)!! > 8)
        assertNull("too young", weeksToGoal(man.copy(birthYear = 2010, goalKg = 75.0), 2026))
        assertEquals("About 3 weeks, around 1 April", timeText(3, today)); assertEquals("About 1 week, around 18 March", timeText(1, today)); assertEquals("About 10 weeks, around May 2026", timeText(10, today)); assertEquals("About 5 months, around July 2026", timeText(20, today))
        assertEquals(60.0, lowestGoal(180.0), 0.0)
    }

    @Test fun howItIsReallyGoing() {
        val week = listOf(81.5, 81.0, 80.5, 80.0).mapIndexed { i, kg -> at(today.minusWeeks(3L - i), kg) }.reversed()
        assertEquals(-.5, trend(week, today)!!, .001); assertNull("two aren't enough", trend(week.take(2), today)); assertNull("nor is one week", trend((0L..6L).map { at(today.minusDays(it), 80.0 + it) }, today))
        assertEquals(10, weeksAt(80.0, 75.0, -.5)); assertNull(weeksAt(80.0, 75.0, .5)); assertNull(weeksAt(80.0, 75.0, -.01))
        assertTrue(reached(75.0, 75.0, 80.0)); assertTrue(reached(74.0, 75.0, 80.0)); assertFalse(reached(76.0, 75.0, 80.0)); assertTrue(reached(83.0, 82.0, 80.0)); assertFalse(reached(81.0, 82.0, 80.0))
    }

    @Test fun weeklyReminder() {
        val wed = today.atTime(9, 0)
        assertEquals("next week, not today again", LocalDateTime.of(2026, 3, 18, 8, 0), nextTime(480, setOf(DayOfWeek.WEDNESDAY), wed))
        fun say(w: WeighIn?) = messageFor(Reminder.WEIGH_IN, today, emptyList(), emptyList(), Goals(), weighed = w)
        assertNull("already weighed in", say(at(today, 80.0))); assertTrue(say(at(today.minusDays(7), 80.0))!!.text.startsWith("Last time it was 80 kg")); assertEquals("weigh", say(null)!!.open)
    }
}

/** The goal weight and the places the tabs can be, in the real app. */
@OptIn(ExperimentalTestApi::class)
class GoalScreenTest : Driver() {
    private val p get() = app.repo.settings.prefs.value
    private fun pick(t: String) = rule.onAllNodes(hasText(t) and hasClickAction())[0].performScrollTo().performClick()
    private fun goal(v: String) = rule.onNode(hasSetTextAction() and hasText("Goal weight", substring = true)).performScrollTo().performTextReplacement(v)

    private fun toGoal() {
        app.repo.settings.update { it.copy(profile = Profile(Sex.MALE, LocalDate.now().year - 30, 180.0, 80.0, ActivityLevel.ACTIVE)) }
        see("Weekly nutrition"); tab("Settings"); see("Daily goals"); pick("Work out my goals for me"); see("About you"); rule.onNodeWithText("Next").performClick(); see("What do you want to do?")
    }

    private fun walk(n: String) {
        toGoal(); pick("Build muscle and lose fat"); see("What matters more?")
        val slider = rule.onNodeWithContentDescription("Between losing fat and gaining muscle"); slider.performScrollTo(); see("140 kcal a day under"); shot("$n-recomp")
        slider.performSemanticsAction(SemanticsActions.SetProgress) { it(0f) }; rule.waitForIdle(); assertEquals(0, p.profile.balance); see("410 kcal a day under"); see("0.38 kg a week")
        goal("55"); rule.onNodeWithText("Next").performClick(); see("Too low for your height. Pick 60 kg or more"); assertNull(p.profile.goalKg)
        goal("75"); see("About 14 weeks"); assertEquals(75.0, p.profile.goalKg!!, 0.0); assertEquals(80.0, p.profile.goalFromKg!!, 0.0)
        rule.onNode(hasText("Remind me to weigh in every week", substring = true) and isToggleable()).performScrollTo().performClick(); rule.waitForIdle(); assertTrue(p.reminders.getValue(Reminder.WEIGH_IN).on)
        pick("Wed"); rule.waitForIdle(); assertEquals(DayOfWeek.WEDNESDAY, p.weighDay); see("Time"); shot("$n-goal")
        slider.performScrollTo().performSemanticsAction(SemanticsActions.SetProgress) { it(10f) }; see("This goes the other way"); pick("Lose weight"); see("About 10 weeks")
        rule.onNodeWithText("Next").performClick(); see("2210"); tap("Save"); see("Daily goals"); assertEquals(2210.0, p.goals.kcal, 0.0)
    }
    @Test fun recomposition() = walk("goal")
    @Test @Config(qualifiers = "w320dp-h640dp", fontScale = 1.5f) fun recompositionSmall() = walk("goalsmall")

    @Test fun onYourWeight() {
        app.repo.settings.update { it.copy(profile = Profile(Sex.MALE, LocalDate.now().year - 30, 180.0, 81.5, ActivityLevel.ACTIVE, Aim.LOSE, goalKg = 75.0, goalFromKg = 82.0)) }
        runBlocking { for (w in 3 downTo 0) app.repo.saveWeighIn(WeighIn(at = System.currentTimeMillis() - w * 7 * 86_400_000L, kg = 80.0 + w * .5)) }
        app.repo.settings.update { it.copy(measures = Measures()) }
        see("Weekly nutrition"); app.sendTo("weigh"); see("Goal weight"); see("5 kg to go"); see("If you change by about 0.5 kg a week"); see("By your weigh-ins of the last four weeks"); shot("goal-weight")
        tap("Remind me every week"); see("You'll be reminded"); assertTrue(p.reminders.getValue(Reminder.WEIGH_IN).on)
        rule.onNodeWithContentDescription("Back").performClick(); scrollTo("Goal weight"); shot("goal-you")
        app.repo.settings.update { it.copy(profile = it.profile.copy(goalKg = 80.0)) }; see("You're there")
    }
    private fun App.sendTo(where: String) = rule.runOnUiThread { rule.activity.startActivity(android.content.Intent(this, MainActivity::class.java)); androidx.lifecycle.ViewModelProvider(rule.activity)[AppViewModel::class.java].openFrom(where) }

    @Test fun tabsInOtherPlaces() {
        seed(); see("Weekly nutrition"); tab("Settings"); see("Personalize"); rule.onNode(hasText("Appearance") and hasClickAction()).performScrollTo().performClick(); see("Tabs"); shot("tabs-choice")
        rule.onNode(hasText("Top") and isSelectable()).performClick(); rule.waitForIdle(); assertEquals(TabPlace.TOP, p.look.tabs); rule.onNodeWithContentDescription("Back").performClick()
        see("Daily goals"); for ((t, s) in listOf("Dashboard" to "Weekly nutrition", "Food" to "kcal left", "Workout" to "My workouts", "You" to "Edit profile")) { tab(t); see(s); shot("tabs-top-$t") }
        assertTrue("above the page", rule.onNode(hasText("Food") and isSelectable()).fetchSemanticsNode().positionInRoot.y < 200)
        app.repo.settings.update { it.copy(look = it.look.with(Theme.ONE_UI)) }; rule.waitForIdle(); shot("tabs-top-one")
        app.repo.settings.update { it.copy(look = Look(tabs = TabPlace.MENU)) }; rule.waitForIdle(); shot("tabs-menu-You")
        val button = rule.onNodeWithContentDescription("Open menu")
        button.performClick(); rule.waitForIdle(); shot("tabs-menu-open"); tab("Food"); see("kcal left"); rule.waitForIdle(); shot("tabs-menu-Food")
        button.performClick(); rule.waitForIdle(); rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }; rule.waitForIdle(); see("kcal left"); assertFalse(rule.activity.isFinishing)
        button.performClick(); rule.waitForIdle(); tab("Dashboard"); see("Weekly nutrition"); shot("tabs-menu-Dashboard")
        rule.onNodeWithContentDescription("Reminders").performClick(); see("Weekly weigh-in"); button.assertDoesNotExist()
    }

    @Test fun onlyTheButtonOpensTheMenu() {
        fun slide(right: Boolean) { rule.onAllNodes(isRoot())[0].performTouchInput { val y = height * .6f; if (right) swipe(Offset(width * .3f, y), Offset(width * .9f, y), 250) else swipe(Offset(width * .8f, y), Offset(width * .1f, y), 250) }; rule.waitForIdle() }
        fun open() = rule.onAllNodesWithText("RepMacro").fetchSemanticsNodes().any { it.positionInRoot.x >= 0 }
        app.repo.settings.update { it.copy(look = Look(tabs = TabPlace.MENU)) }; see("Weekly nutrition"); rule.waitForIdle()
        slide(true); assertFalse(open()); see("Weekly nutrition")
        for (s in listOf("kcal left", "My workouts", "Edit profile", "Daily goals")) { slide(false); see(s); rule.waitForIdle(); assertFalse(open()) }
        slide(true); see("Edit profile"); assertFalse(open())
        // Sliding the open menu away leaves the tab as it was.
        rule.onNodeWithContentDescription("Open menu").performClick(); rule.waitForIdle(); assertTrue(open()); slide(false); assertFalse(open()); see("Edit profile")
        rule.onNodeWithContentDescription("Open menu").performClick(); rule.waitForIdle(); tab("Food"); see("kcal left"); rule.waitForIdle(); assertFalse(open())
    }

    @Test fun slidingSwitchesTabs() {
        seed()
        fun slide(from: Float, to: Float, ms: Long = 250, high: Float = .6f) { rule.onAllNodes(isRoot())[0].performTouchInput { swipe(Offset(width * from, height * high), Offset(width * to, height * high), ms) }; rule.waitForIdle() }
        fun on(tab: String) = rule.onNode(hasText(tab) and isSelectable()).assertIsSelected()
        val tabs = listOf("Dashboard" to "Weekly nutrition", "Food" to "kcal left", "Workout" to "My workouts", "You" to "Edit profile", "Settings" to "Daily goals")
        for (place in listOf(TabPlace.BOTTOM, TabPlace.TOP)) {
            app.repo.settings.update { it.copy(look = Look(tabs = place)) }; see("Weekly nutrition"); rule.waitForIdle()
            slide(.2f, .8f); on("Dashboard")
            for ((t, s) in tabs.drop(1)) { slide(.8f, .2f); see(s); rule.waitForIdle(); on(t) }
            slide(.8f, .2f); on("Settings")
            for ((t, s) in tabs.reversed().drop(1)) { slide(.2f, .8f); see(s); rule.waitForIdle(); on(t) }
        }
        // A short, slow one isn't meant, and neither is scrolling.
        slide(.5f, .4f, 1500); on("Dashboard"); rule.onAllNodes(isRoot())[0].performTouchInput { swipe(Offset(width * .6f, height * .8f), Offset(width * .5f, height * .2f), 300) }; rule.waitForIdle(); on("Dashboard")
        // Pages above a tab stay where they are.
        tab("Settings"); see("Daily goals"); rule.onNode(hasText("Appearance") and hasClickAction()).performScrollTo().performClick(); see("Menu button"); slide(.2f, .8f); see("Menu button")
        // The row of backgrounds scrolls, and the page with it stays.
        val row = rule.onNodeWithText("Aurora").fetchSemanticsNode().positionInRoot
        rule.onAllNodes(isRoot())[0].performTouchInput { swipe(Offset(width * .8f, row.y + 20), Offset(width * .3f, row.y + 20), 250) }; rule.waitForIdle(); assertTrue(rule.onNodeWithText("Aurora").fetchSemanticsNode().positionInRoot.x < row.x)
    }

    /** A second tap on a button of the page that is leaving does nothing. */
    @Test fun doubleTapSavesOnce() {
        see("Weekly nutrition"); tab("Food"); see("kcal left")
        rule.onAllNodes(hasScrollToNodeAction())[0].performScrollToNode(hasContentDescription("Add to dinner")); rule.onNodeWithContentDescription("Add to dinner").performClick()
        tap("Quick add"); rule.onNode(hasSetTextAction() and hasText("Calories")).performTextInput("500")
        val b = rule.onNode(hasText("Add to dinner") and hasClickAction()).fetchSemanticsNode().boundsInRoot.center
        rule.mainClock.autoAdvance = false
        repeat(5) { rule.onRoot().performTouchInput { click(b) }; rule.mainClock.advanceTimeBy(48); Thread.sleep(60); rule.runOnIdle {} }
        rule.mainClock.autoAdvance = true; see("500 / 2,000 kcal"); assertEquals(1, runBlocking { app.repo.dao.allOn(LocalDate.now()) }.size)
    }
}

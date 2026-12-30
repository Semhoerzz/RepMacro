package com.repmacro.app

import androidx.compose.ui.test.*
import com.repmacro.app.data.*
import org.junit.Assert.*
import org.junit.Test
import org.robolectric.annotation.Config
import java.time.LocalDate

@OptIn(ExperimentalTestApi::class)
class SetupTest : Driver() {
    override fun prepare() {}
    private val p get() = app.repo.settings.prefs.value
    private fun field(label: String, v: String) = rule.onNode(hasSetTextAction() and hasText(label)).performScrollTo().performTextReplacement(v)
    private fun next() = rule.onNodeWithText("Next").performClick()
    private fun pick(t: String) = rule.onAllNodes(hasText(t) and hasClickAction())[0].performScrollTo().performClick()

    @Test fun firstStart() = walk("setup")
    @Test @Config(qualifiers = "w320dp-h640dp", fontScale = 1.5f) fun firstStartSmall() = walk("setupsmall")

    private fun walk(name: String) {
        see("Welcome to RepMacro"); assertEquals("a new phone set to US English", Measures.IMPERIAL, p.measures)
        pick("All metric"); pick("Kilojoules"); shot("$name-1units"); next()
        see("Year you were born"); pick("Male")
        field("Year you were born", "2025"); see("Use a year from")
        field("Year you were born", "199"); rule.onAllNodesWithText("Use a year", substring = true).assertCountEquals(0); next(); see("Use a year from")
        field("Year you were born", "${LocalDate.now().year - 30}"); field("Height", "180"); field("Weight", "80"); shot("$name-2about"); next()
        see("How active are you?"); pick("Active"); pick("Lose weight"); see("About 0.5 kg a week"); shot("$name-3aim"); next()
        // 2,210 kcal in kilojoules.
        see("Daily goals"); see("9247"); shot("$name-4goals"); next()
        assertEquals(2210.0, p.goals.kcal, 0.0)
        see("Make it yours"); rule.onNodeWithText("Same as You tab").assertDoesNotExist(); pick("Bubbles"); assertEquals(Wall.BUBBLES, p.look.wall); pick("Light"); rule.onNodeWithContentDescription("Teal").performScrollTo().performClick(); shot("$name-5look")
        assertEquals(Background.LIGHT, p.look.background); assertEquals(Swatch.TEAL, p.look.accent); next()
        see("Reminders and health"); pick("Lunch"); shot("$name-6extras"); assertTrue(p.reminders.getValue(Reminder.LUNCH).on); assertFalse(p.setupDone)
        tap("Get started"); see("Weekly nutrition"); shot("$name-done"); assertTrue(p.setupDone)
        tab("Food"); see("kJ left"); see("9,247")
        // Asking again later keeps the answers, and offers the goals in use.
        app.repo.settings.update { it.copy(goals = Goals(2500.0, 150.0, 250.0, 80.0)) }
        tab("Settings"); see("Personalize"); rule.onNodeWithText("Work out my goals for me").performScrollTo().performClick(); see("About you")
        rule.onNode(hasSetTextAction() and hasText("Height")).performScrollTo().assertTextContains("180"); next(); see("How active"); next()
        see("Keep my current goals"); pick("Keep my current goals"); shot("$name-goals-again"); tap("Save"); see("Daily goals")
        assertEquals(Goals(2500.0, 150.0, 250.0, 80.0), p.goals)
    }

    @Test fun skipping() {
        see("Welcome to RepMacro"); tap("Skip setup"); see("Weekly nutrition"); assertEquals(Goals(), p.goals); assertTrue(p.setupDone)
        rule.activityRule.scenario.recreate(); see("Weekly nutrition")
    }

    @Test fun switchingUnitsConverts() {
        see("Welcome to RepMacro"); next(); see("Inches")
        field("Height", "5"); field("Inches", "11"); field("Weight", "176")
        rule.waitUntil(5000) { p.profile.weightKg != null }
        assertEquals(180.34, p.profile.heightCm!!, 0.01); assertEquals(79.83, p.profile.weightKg!!, 0.01)
        rule.onNodeWithText("Back").performClick(); pick("Stone"); pick("Centimetres"); shot("setup-units-mixed"); next()
        rule.onNode(hasSetTextAction() and hasText("Height")).assertTextContains("180.3")
        rule.onNode(hasSetTextAction() and hasText("Weight")).assertTextContains("12"); rule.onNode(hasSetTextAction() and hasText("Pounds")).assertTextContains("8")
        next(); see("How active"); assertEquals("looking doesn't round", 180.34, p.profile.heightCm!!, 0.01)
    }
}

/** Every card in every style, and the main screens in each look. */
@OptIn(ExperimentalTestApi::class)
class LooksTest : Driver() {
    private fun all(wide: Boolean): List<Module> {
        var id = 0
        return Widget.entries.flatMap { w -> w.styles.map { Module(++id, w, it, wide || w.wideOnly, title = "Group") } }
    }
    private fun pages(name: String, last: String) {
        seed(); see("Dashboard")
        rule.waitUntil(10_000) { rule.onAllNodes(hasText("Pull day", substring = true)).fetchSemanticsNodes().isNotEmpty() }
        for (i in 1..4) { shot("$name-$i"); rule.onAllNodes(hasScrollAction())[0].performTouchInput { swipeUp(durationMillis = 800) } }
        rule.onAllNodesWithText(last)[0].performScrollTo()
    }
    private fun show(look: Look, wide: Boolean, m: Measures = Measures()) = app.repo.settings.update { it.copy(look = look, modules = all(wide), measures = m) }

    @Test fun lightCards() { show(Look(Background.LIGHT), false); pages("light", "Customize dashboard") }
    @Test fun blackWideCards() { show(Look(Background.BLACK, Swatch.LEMON, corners = Corners.SQUARE, colors = Look.CLEAR), true, Measures(kilojoules = true)); pages("black", "Customize dashboard") }
    @Test @Config(qualifiers = "w320dp-h640dp", fontScale = 1.3f) fun smallCards() { show(Look(corners = Corners.SOFT), false); pages("smallcards", "Customize dashboard") }

    @Test fun lightScreens() {
        app.repo.settings.update { it.copy(look = Look(Background.LIGHT, Swatch.PURPLE), measures = Measures.IMPERIAL) }
        seed(); see("Weekly nutrition"); shot("ls-dashboard"); tab("Food"); see("kcal left"); shot("ls-diary")
        rule.onAllNodes(hasScrollToNodeAction())[0].performScrollToNode(hasContentDescription("Add to snacks")); rule.onNodeWithContentDescription("Add to snacks").performClick()
        see("Starred and recent"); rule.onNode(hasSetTextAction()).performTextInput("lentils"); see("1 oz"); shot("ls-search")
        rule.onAllNodes(hasText("1 oz", substring = true) and hasClickAction())[0].performClick(); see("Add food"); shot("ls-amount")
        repeat(2) { rule.onNodeWithContentDescription("Back").performClick() }
        tab("Workout"); see("Building up"); shot("ls-workout"); tap("Last 7 days"); see("Growth zone"); shot("ls-muscles"); rule.onNodeWithContentDescription("Back").performClick()
        tap("Repeat"); see("0 sets done"); rule.onNodeWithContentDescription("Set 1 of Barbell Deadlift done").performClick(); see("1 set done"); shot("ls-session")
        rule.onNodeWithContentDescription("Back").performClick()
        tab("Settings"); see("Personalize"); shot("ls-settings"); rule.onNode(hasText("Appearance") and hasClickAction()).performScrollTo().performClick(); see("Graph colors"); shot("ls-look")
        rule.onAllNodes(hasText("Fat") and hasClickAction())[0].performScrollTo().performClick()
        rule.onAllNodes(hasContentDescription("Coral"))[1].performScrollTo().performClick(); shot("ls-look2")
        app.repo.settings.prefs.value.look.colors.let { assertEquals(Swatch.CORAL, it[Role.FAT]); assertEquals("swapped", Swatch.YELLOW, it[Role.PROTEIN]) }
        tap("Square"); rule.onNodeWithContentDescription("Back").performClick(); rule.onNode(hasText("Units") and hasClickAction()).performScrollTo().performClick(); see("Fluid ounces"); shot("ls-units")
    }

    @Test fun kilojoulesRoundTrip() {
        app.repo.settings.update { it.copy(measures = Measures(kilojoules = true)) }
        tab("Food"); see("kJ left"); rule.onAllNodes(hasScrollToNodeAction())[0].performScrollToNode(hasContentDescription("Add to dinner")); rule.onNodeWithContentDescription("Add to dinner").performClick()
        tap("Quick add"); rule.onNode(hasSetTextAction() and hasText("Energy")).performTextInput("2092"); tap("Add to dinner"); see("2,092 / 8,368 kJ")
        val e = kotlinx.coroutines.runBlocking { app.repo.dao.allOn(LocalDate.now()) }.single()
        assertEquals("stored in kcal", 500.0, e.nutrients.kcal, 0.001)
        tab("Settings"); rule.onNode(hasSetTextAction() and hasText("Protein")).performScrollTo().performTextReplacement("130")
        assertEquals("editing protein leaves energy alone", 2000.0, app.repo.settings.prefs.value.goals.kcal, 0.0)
    }

    private fun themeScreens(n: String) {
        see("Weekly nutrition"); shot("$n-dash"); tab("Food"); see("kcal left"); shot("$n-food"); tab("Workout"); see("Building up"); shot("$n-workout")
        rule.onAllNodes(hasScrollToNodeAction())[0].performScrollToNode(hasText("Repeat")); rule.onAllNodesWithText("Repeat")[0].performClick(); see("0 sets done"); shot("$n-session")
        rule.onNodeWithContentDescription("Back").performClick(); tab("Settings"); see("Personalize"); shot("$n-settings")
        rule.onNode(hasText("Appearance") and hasClickAction()).performScrollTo().performClick(); see("Theme"); shot("$n-look")
    }

    @Test fun themes() {
        seed(); see("Weekly nutrition"); tab("Settings"); see("Personalize"); rule.onNode(hasText("Appearance") and hasClickAction()).performScrollTo().performClick(); see("Theme")
        fun look() = app.repo.settings.prefs.value.look
        shot("theme-standard"); rule.onNodeWithText("Black").assertExists()
        rule.onNodeWithText("One UI").performClick(); rule.waitForIdle()
        assertEquals(Theme.ONE_UI, look().theme); assertEquals("Samsung's own font", AppFont.PHONE.name, look().font); rule.onNodeWithText("Black").assertDoesNotExist()
        rule.onNodeWithText("OLED Black").performClick(); rule.waitForIdle()
        assertEquals(Theme.OLED, look().theme); assertEquals(AppFont.DM_SANS.name, look().font); rule.onNodeWithText("Same as phone").assertDoesNotExist()
        rule.onNodeWithText("Standard").performClick(); rule.waitForIdle(); assertEquals("back to where it was", Look(), look())
        assertEquals("a chosen font stays", "LORA", Look(font = "LORA").with(Theme.ONE_UI).with(Theme.OLED).font)
    }
    @Test fun oneUiDark() { app.repo.settings.update { it.copy(look = Look().with(Theme.ONE_UI)) }; seed(); themeScreens("one") }
    @Test fun oneUiLight() { app.repo.settings.update { it.copy(look = Look(Background.LIGHT).with(Theme.ONE_UI)) }; seed(); themeScreens("onel") }
    @Test fun oled() { app.repo.settings.update { it.copy(look = Look(Background.LIGHT).with(Theme.OLED)) }; seed(); themeScreens("oled") }
    @Test @Config(qualifiers = "w320dp-h640dp", fontScale = 1.5f) fun oneUiSmall() { app.repo.settings.update { it.copy(look = Look().with(Theme.ONE_UI)) }; seed(); see("Weekly nutrition"); shot("ones-dash"); tab("Settings"); see("Personalize"); shot("ones-settings"); rule.onNode(hasText("Appearance") and hasClickAction()).performScrollTo().performClick(); see("Theme"); shot("ones-look") }

    @Test fun notificationsPage() {
        see("Weekly nutrition"); rule.onNodeWithContentDescription("Reminders").performClick(); see("Workout in progress"); shot("notifications")
        rule.onNode(hasText("Workout in progress", substring = true) and isToggleable()).performClick(); rule.waitForIdle()
        assertEquals(false, app.repo.settings.prefs.value.liveWorkout)
    }
}

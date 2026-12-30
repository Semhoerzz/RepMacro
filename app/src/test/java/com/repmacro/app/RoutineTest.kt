package com.repmacro.app

import androidx.compose.ui.test.*
import com.repmacro.app.data.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.robolectric.annotation.Config
import java.io.File

@OptIn(ExperimentalTestApi::class)
class RoutineTest : Driver() {
    override fun prepare() { super.prepare(); org.robolectric.Shadows.shadowOf(app).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS) }
    private val bench = "Barbell Bench Press - Medium Grip"
    private fun cell(label: String) = rule.onNode(hasContentDescription(label) and hasSetTextAction())
    private fun desc(d: String) { rule.waitUntilAtLeastOneExists(hasContentDescription(d), 10_000); rule.onNodeWithContentDescription(d).performClick() }
    private fun add(query: String, name: String) {
        scrollTo("Add exercise"); tap("Add exercise"); see("Barbell Bench Press")
        rule.onNode(hasSetTextAction()).performTextInput(query); tap(name); see("Done")
        // It is saved first and only then shows up.
        rule.waitUntil(10_000) { runCatching { scrollTo(name) }.isSuccess }
    }
    private fun mineIs(vararg want: Pair<String, Int>) {
        try { rule.waitUntil(5000) { rule.waitForIdle(); mine().singleOrNull()?.exercises?.map { it.name to it.sets } == want.toList() } }
        catch (e: Throwable) { shot("failed"); throw AssertionError("Wanted ${want.toList()}, have ${mine()}", e) }
    }
    private fun mine() = runBlocking { app.repo.training.routines().first() }

    @Test fun makeStartEditRemove() {
        tab("Workout"); see("Put together a workout once"); shot("mine-none")
        tap("Make your own workout"); see("Add the exercises you want"); shot("mine-new")
        // Leaving without entering anything leaves nothing behind.
        rule.onNodeWithContentDescription("Back").performClick(); see("Put together a workout once")
        rule.waitUntil(5000) { rule.waitForIdle(); mine().isEmpty() }

        tap("Make your own workout"); see("Add the exercises you want")
        rule.onNode(hasText("Name") and hasSetTextAction()).performTextInput("Push day")
        add("bench", bench); add("face pull", "Face Pull")
        desc("One more set of $bench"); desc("One more set of $bench"); see("5 sets"); desc("One set less of $bench"); see("4 sets")
        shot("mine-edit")
        desc("Options for Face Pull"); tap("Move up")
        mineIs("Face Pull" to 3, bench to 4)
        desc("Options for Face Pull"); tap("Remove exercise"); see("Removed Face Pull"); tap("Undo")
        mineIs("Face Pull" to 3, bench to 4)
        tap("Done"); see("Push day"); see("2 exercises   7 sets"); see("Start an empty workout"); shot("mine-list")

        // Start: everything is there, ready for weight and reps.
        desc("Start Push day"); see("0 sets done"); see("Push day"); shot("mine-started")
        cell("Weight, set 1 of Face Pull").performTextInput("20"); cell("Reps, set 1 of Face Pull").performTextInput("12")
        rule.onNodeWithContentDescription("Set 1 of Face Pull done").performClick(); see("1 set done")
        rule.onNodeWithContentDescription("Back").performClick(); see("In progress")
        scrollTo("2 exercises   7 sets"); desc("Start Push day"); see("Finish or discard the workout in progress first")
        rule.onAllNodes(hasScrollToNodeAction())[0].performScrollToIndex(0); tap("Continue workout"); rule.onNodeWithText("Finish").performClick(); see("Last session")
        // Training doesn't change the plan, and last time's numbers show up the next time.
        rule.onNodeWithContentDescription("Back").performClick(); assertEquals(7, mine().single().setCount)
        see("Push day"); rule.onAllNodesWithContentDescription("Start Push day")[0].performClick(); see("20 × 12")
        rule.onNodeWithContentDescription("Workout options").performClick(); tap("Discard workout"); see("Start an empty workout")

        // Rename, then remove and bring back.
        rule.onNode(hasText("7 sets", substring = true) and hasClickAction()).performClick()
        rule.onNode(hasText("Name") and hasSetTextAction()).performTextReplacement("Chest"); tap("Done"); see("Chest")
        rule.onNode(hasText("7 sets", substring = true) and hasClickAction()).performClick()
        desc("Workout options"); tap("Remove workout"); see("Removed Chest"); rule.waitUntil(5000) { rule.waitForIdle(); mine().isEmpty() }
        tap("Undo"); rule.waitUntil(5000) { rule.waitForIdle(); mine().single().let { it.routine.name == "Chest" && it.setCount == 7 } }
        // The dashboard's button leads to the choice.
        tab("Dashboard"); see("Weekly nutrition")
        app.repo.settings.update { it.copy(modules = listOf(Module(1, Widget.ACTIONS))) }
        tap("Start workout"); see("Make your own workout")
    }

    @Test fun warmUps() {
        tab("Workout"); tap("Make your own workout"); see("Add the exercises you want"); add("face pull", "Face Pull"); see("No warm-up")
        repeat(7) { rule.onNodeWithContentDescription("One more warm-up set of Face Pull").performClick() }; see("5 warm-up")
        repeat(3) { rule.onNodeWithContentDescription("One warm-up set less of Face Pull").performClick() }; see("2 warm-up"); see("3 sets"); shot("warm-plan")
        tap("Done"); see("1 exercise   3 sets"); desc("Start My workout"); see("0 sets done")
        cell("Weight, warm-up 1 of Face Pull").performTextInput("10"); cell("Reps, warm-up 1 of Face Pull").performTextInput("15")
        rule.onNodeWithContentDescription("Warm-up 1 of Face Pull done").performClick(); see("0 sets done")
        cell("Weight, set 1 of Face Pull").performTextInput("20"); cell("Reps, set 1 of Face Pull").performTextInput("12")
        rule.onNodeWithContentDescription("Set 1 of Face Pull done").performClick(); see("1 set done")
        // One more, and one that changes its mind; what was typed stays.
        tap("Add warm-up"); rule.waitUntilAtLeastOneExists(hasContentDescription("Warm-up 3 of Face Pull"), 10_000)
        desc("Set 1 of Face Pull"); tap("Make it a warm-up set"); see("0 sets done"); shot("warm-session")
        cell("Weight, warm-up 4 of Face Pull").assertTextContains("20")
        desc("Warm-up 4 of Face Pull"); tap("Count as a normal set"); see("1 set done")
        rule.onNodeWithText("Finish").performClick(); see("Last session"); rule.onNodeWithContentDescription("Back").performClick(); see("My exercises"); scrollTo("1 × Face Pull")
        // Next time each kind shows its own numbers.
        rule.onAllNodesWithContentDescription("Start My workout")[0].performClick(); see("10 × 15"); see("20 × 12"); shot("warm-again")
    }

    @Test @Config(qualifiers = "w320dp-h640dp", fontScale = 1.5f) fun warmUpsSmall() {
        tab("Workout"); scrollTo("Make your own workout"); tap("Make your own workout"); see("Add the exercises you want"); add("face pull", "Face Pull")
        rule.onNodeWithContentDescription("One more warm-up set of Face Pull").performScrollTo().performClick(); see("1 warm-up"); shot("warm-plan-small")
        tap("Done"); scrollTo("My workout"); desc("Start My workout"); see("0 sets done"); shot("warm-session-small")
    }

    @Test fun ownExerciseAndNoName() {
        tab("Workout"); tap("Make your own workout"); tap("Add exercise"); see("Barbell Bench Press")
        rule.onNode(hasSetTextAction()).performTextInput("Zercher thing"); see("No exercise matches"); tap("Create your own"); see("Mainly works")
        rule.onAllNodesWithText("Quads")[0].performClick(); tap("Save and add"); see("3 sets")
        repeat(12) { rule.onNodeWithContentDescription("One more set of Zercher thing").performClick() }; see("10 sets")
        tap("Done"); see("My workout"); desc("Start My workout"); see("0 sets done"); see("My workout")
        assertEquals(10, runBlocking { app.repo.training.workout(app.repo.training.active()!!.id)!! }.exercises.single().sets.size)
    }

    @Test @Config(qualifiers = "w320dp-h640dp", fontScale = 1.5f) fun smallLargeText() {
        seed()
        runBlocking {
            val id = app.repo.training.insert(Routine(name = "Push day with a rather long name"))
            app.library.search("", emptyList(), null).take(5).forEach { app.repo.addToRoutine(id, it, 4) }
        }
        tab("Workout"); see("Push day with"); shot("mine-small-list")
        rule.onNode(hasText("5 exercises", substring = true) and hasClickAction()).performClick(); see("4 sets"); shot("mine-small-edit")
    }

    @Test fun credits() {
        tab("Settings"); see("Personalize"); rule.onNode(hasText("Credits") and hasClickAction()).performScrollTo().performClick(); see("Colophon Foundry"); shot("credits")
        rule.onNodeWithContentDescription("Read the license of Lora").performScrollTo().performClick(); see("Copyright 2011 The Lora Project Authors")
        // This one is as long as a book.
        rule.onNodeWithContentDescription("Read the license of Engine for that model").performScrollTo().performClick(); see("Parts with the same license are listed together"); shot("credits-long")
        rule.onAllNodesWithContentDescription("Back").onLast().performClick()
        // Every license named is really in the app, and every built-in font is credited.
        (FONT_CREDITS + OTHER_CREDITS).mapNotNull { it.license }.forEach { assertTrue(it, app.assets.open("licenses/$it").use { s -> s.readBytes().size } > 200) }
        val names = FONT_CREDITS.map { it.what }
        (AppFont.entries - AppFont.PHONE).forEach { f -> assertTrue(f.label, names.any { it.startsWith(f.label) }) }
        assertEquals(app.assets.list("licenses")!!.toSet() - "Alte Haas Grotesk licence.rtf", (FONT_CREDITS + OTHER_CREDITS).mapNotNull { it.license }.toSet())
    }

    @Test fun phoneFonts() {
        val dir = File(app.cacheDir, "sys").apply { mkdirs() }
        fun put(name: String, bytes: ByteArray) = File(dir, name).writeBytes(bytes)
        fun asset(n: String) = app.assets.open("fonts/$n.ttf").use { it.readBytes() }
        put("Lora.ttf", asset("lora")); put("Static.ttf", javaClass.getResource("/static.ttf")!!.readBytes())
        put("Broken.ttf", "nope".toByteArray()); put("Empty.otf", ByteArray(0)); put("Cut.ttf", asset("lexend").copyOf(20_000)); put("notes.xml", ByteArray(9))
        val found = PhoneFonts.all(listOf(dir, File("/nowhere")))
        assertEquals(listOf("Lora", "Nunito"), found.map { it.name })
        val f = found[0]; assertEquals(f, PhoneFont.parse(f.id)); assertTrue(f.present)
        app.repo.settings.update { it.copy(look = it.look.copy(font = f.id)) }
        assertEquals("kept", f.id, SettingsStore(app).prefs.value.look.font)
        tab("Settings"); see("Personalize"); rule.onNode(hasText("Appearance") and hasClickAction()).performScrollTo().performClick(); see("Graph colors")
        rule.onNodeWithText("On this phone, 1,234 kcal").performScrollTo().assertExists()
        rule.onNodeWithText("More fonts on this phone").performScrollTo().performClick(); see("No other fonts found"); shot("phone-fonts")
        File(dir, "Lora.ttf").delete()
        assertEquals("gone after moving to another phone", AppFont.DM_SANS.name, SettingsStore(app).prefs.value.look.font)
        dir.deleteRecursively()
    }
}

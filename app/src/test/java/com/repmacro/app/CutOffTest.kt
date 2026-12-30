package com.repmacro.app

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.*
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.style.TextOverflow
import com.repmacro.app.data.*
import org.junit.Assert.*
import org.junit.Test
import org.robolectric.annotation.Config

/** No word may lose its end or be split in two, whatever the font. Texts that end in "…" are meant to. */
@OptIn(ExperimentalTestApi::class)
class CutOffTest : Driver() {
    private val found = sortedSetOf<String>()

    private fun look(page: String) {
        rule.waitForIdle()
        val font = app.repo.settings.prefs.value.look.let { "${it.theme} ${it.font}" }
        fun visit(n: SemanticsNode) {
            val layouts = mutableListOf<TextLayoutResult>()
            n.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(layouts)
            for (t in layouts) {
                val s = t.layoutInput.text.text
                val cut = t.layoutInput.overflow != TextOverflow.Ellipsis && s.isNotEmpty() &&
                    (t.multiParagraph.didExceedMaxLines || (0 until t.lineCount).any { t.getLineRight(it) - t.getLineLeft(it) > t.size.width + 2 })
                val split = (0 until t.lineCount - 1).any { val e = t.getLineEnd(it); e in 1 until s.length && s[e - 1].isLetter() && s[e].isLetter() }
                if (cut || split) found += "$page | $s | ${if (cut) "cut" else "split"} | $font"
            }
            n.children.forEach(::visit)
        }
        rule.onAllNodes(isRoot(), useUnmergedTree = true).fetchSemanticsNodes().forEach(::visit)
    }

    private fun everywhere() {
        seed(); var id = 0
        val cards = Widget.entries.flatMap { w -> w.styles.flatMap { s -> (if (w.wideOnly) listOf(true) else listOf(false, true)).map { wide -> Module(++id, w, s, wide, title = "Group") } } }
        app.repo.settings.update { it.copy(modules = cards) }
        see("Dashboard"); rule.waitUntil(10_000) { rule.onAllNodes(hasText("Pull day", substring = true)).fetchSemanticsNodes().isNotEmpty() }
        val looks = AppFont.entries.map { Look(font = it.name) } + Look().with(Theme.ONE_UI)
        fun each(page: String) = looks.forEach { l -> app.repo.settings.update { it.copy(look = l) }; look(page) }
        each("Dashboard")
        tab("Settings"); see("Daily goals"); each("Settings"); shot("cut-settings")
        for (f in listOf("Protein", "Carbs", "Fat")) rule.onNode(hasSetTextAction() and hasText(f)).performTextClearance()
        each("Settings, empty"); shot("cut-settings-empty")
        for ((f, v) in listOf("Protein" to "125", "Carbs" to "225", "Fat" to "67")) rule.onNode(hasSetTextAction() and hasText(f)).performTextInput(v)
        tab("Workout"); see("My workouts"); each("Workout")
        tap("My exercises"); see("show up here"); each("My exercises, empty"); tap("Add your own exercise"); see("Mainly works"); rule.onAllNodesWithText("Triceps")[0].performScrollTo().performClick(); each("New exercise")
        rule.onNode(hasText("Name") and hasSetTextAction()).performScrollTo().performTextInput("Sandbag"); rule.onNode(hasText("Save") and hasClickAction()).performClick(); see("Tap one"); each("My exercises"); rule.onNodeWithContentDescription("Back").performClick(); see("My workouts")
        tap("Start"); tap("Add exercise"); see("Search exercises"); each("Exercises"); rule.onNode(hasSetTextAction()).performTextInput("steep incline"); tap("Steep Incline"); see("Minutes")
        rule.onNode(hasContentDescription("Minutes, round 1", substring = true)).performTextInput("1000.5"); rule.onNode(hasContentDescription("Distance, round 1", substring = true)).performTextInput("100.25"); each("Cardio"); shot("cut-cardio")
        tap("Finish"); see("Burned with cardio"); each("Cardio, finished"); rule.onNodeWithContentDescription("Back").performClick(); see("My workouts")
        app.repo.settings.update { it.copy(profile = Profile(Sex.UNSPECIFIED, 1996, 180.0, 82.0, ActivityLevel.entries[1], Aim.RECOMP, balance = 2, goalKg = 75.0, goalFromKg = 90.0)) }
        kotlinx.coroutines.runBlocking { for (d in 0..40 step 8) app.repo.saveWeighIn(WeighIn(at = System.currentTimeMillis() - d * 86_400_000L, kg = 82.0 + d / 10.0, fat = 21.5, source = "MY_SCALE")) }
        tab("You"); see("Edit profile"); each("You"); shot("cut-you")
        for (t in listOf("Top muscles", "Personal records", "Time trained", "Food statistics")) { scrollTo(t); each("You, $t") }; shot("cut-you-2")
        scrollTo("Edit profile"); tap("Edit profile"); see("Choose photo"); each("Edit profile"); scrollTo("Background color"); each("Edit profile, backgrounds"); scrollTo("On your profile"); each("Edit profile, blocks"); scrollTo("Pin badges"); tap("Pin badges"); see("earned"); each("Badges"); shot("cut-badges"); repeat(2) { rule.onNodeWithContentDescription("Back").performClick() }; see("Edit profile")
        scrollTo("All weigh-ins"); tap("All weigh-ins"); see("Goal weight"); each("Weight"); shot("cut-weight"); scrollTo("MY_SCALE"); each("Weight, list"); tap("Today"); see("Body fat (optional)"); each("Weigh-in"); repeat(2) { rule.onNodeWithContentDescription("Back").performClick() }
        tab("Settings"); see("Daily goals"); rule.onNodeWithText("Work out my goals for me").performScrollTo().performClick(); see("About you"); rule.onNodeWithText("Next").performClick(); see("What matters more?"); app.repo.settings.update { it.copy(reminders = it.reminders.mapValues { (_, r) -> r.copy(on = true) }) }; each("Goal"); shot("cut-goal")
        tap("Cancel"); see("Daily goals"); rule.onNode(hasText("Notifications") and hasClickAction()).performScrollTo().performClick(); see("Weekly weigh-in"); each("Notifications"); rule.onNodeWithContentDescription("Back").performClick()
        rule.onNode(hasText("Appearance") and hasClickAction()).performScrollTo().performClick(); see("Menu button"); each("Appearance"); for (t in listOf("Same as You tab", "Weight plates")) { rule.onNodeWithText(t).performScrollTo(); each("Appearance, $t") }; rule.onNodeWithContentDescription("Back").performClick(); see("Daily goals")
        tab("Food"); see("kcal left"); each("Food")
        rule.onAllNodes(hasScrollToNodeAction())[0].performScrollToNode(hasContentDescription("Add to breakfast")); rule.onNodeWithContentDescription("Add to breakfast").performClick()
        see("Make your own meal"); each("Search, no meals")
        kotlinx.coroutines.runBlocking { app.repo.dao.addMeal(SavedMeal(name = "Chicken bowl with rice and sauce", servings = 12), app.repo.dao.allFoods().mapIndexed { i, f -> Ingredient(0, 0, i, f.info, 1250.5, "g", 1250.5) }) }
        tap("Chicken bowl"); see("What's in all 12"); each("Add meal"); shot("cut-meal"); rule.onNodeWithContentDescription("Meal options").performClick(); tap("Edit meal"); see("All of this makes"); each("Edit meal"); shot("cut-meal-edit"); repeat(2) { rule.onNodeWithContentDescription("Back").performClick() }
        see("New food"); each("Search"); shot("cut-search"); tap("Quick add"); see("Protein"); each("Quick add"); rule.onNodeWithContentDescription("Back").performClick()
        tap("New food"); see("Protein"); each("New food"); rule.onNodeWithContentDescription("Back").performClick()
        tap("Porridge"); see("Protein"); each("Amount")
        assertEquals("", found.joinToString("\n"))
    }

    @Test @Config(qualifiers = "w360dp-h780dp-xxhdpi") fun commonPhone() = everywhere()
    @Test @Config(qualifiers = "w411dp-h891dp-xhdpi") fun widePhone() = everywhere()
    @Test @Config(qualifiers = "w360dp-h780dp-xxhdpi", fontScale = 1.3f) fun largerText() = everywhere()
}

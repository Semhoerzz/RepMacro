package com.repmacro.app

import androidx.compose.ui.test.*
import com.repmacro.app.data.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

@OptIn(ExperimentalTestApi::class)
class SavedMealTest : Driver() {
    private fun desc(d: String) { rule.waitUntilAtLeastOneExists(hasContentDescription(d), 10_000); rule.onAllNodesWithContentDescription(d)[0].performClick() }
    private fun field(label: String) = rule.onAllNodes(hasText(label) and hasSetTextAction())[0]
    private fun meals() = runBlocking { app.repo.dao.savedMeals().first() }
    private fun eaten() = runBlocking { app.repo.dao.allOn(LocalDate.now()) }
    private fun until(what: String, ok: () -> Boolean) = try { rule.waitUntil(10_000) { rule.waitForIdle(); ok() } } catch (e: Throwable) { shot("failed"); throw AssertionError("$what: ${meals()} ${eaten()}", e) }
    private fun toLunch() { rule.waitUntilAtLeastOneExists(hasText("Food") and isSelectable(), 10_000); tab("Food"); see("kcal left"); rule.onAllNodes(hasScrollToNodeAction())[0].performScrollToNode(hasContentDescription("Add to lunch")); desc("Add to lunch"); see("My meals") }
    private fun quick(name: String, kcal: String) {
        rule.onNodeWithText("Add food").performScrollTo().performClick(); see("Add to your meal"); tap("Quick add"); see("Name (optional)")
        field("Name (optional)").performTextInput(name); rule.onAllNodes(hasSetTextAction())[1].performTextInput(kcal); tap("Add to your meal"); see("All of this makes"); see(name)
    }

    @Test fun makeLogChangeRemove() {
        toLunch(); see("Make your own meal"); shot("meals-none")
        // Leaving without entering anything leaves nothing behind.
        tap("Make your own meal"); see("Add everything that goes in it"); shot("meals-new"); desc("Back"); see("Make your own meal")
        tap("Make your own meal"); see("Add everything that goes in it")
        field("Name").performTextInput("Chicken bowl")
        // A food from the list goes into the meal, not into the diary.
        rule.onNodeWithText("Add food").performClick(); see("Add to your meal"); rule.onAllNodesWithText("My meals").assertCountEquals(0)
        rule.onNode(hasSetTextAction()).performTextInput("rice white cooked"); see("Everyday foods"); rule.onAllNodes(hasText("rice", substring = true, ignoreCase = true) and hasClickAction() and !hasSetTextAction())[0].performClick()
        see("Unit"); rule.onAllNodesWithText("Breakfast").assertCountEquals(0); tap("Add to your meal"); see("All of this makes")
        quick("Chicken", "300"); quick("Sauce", "100")
        until("three things in it") { meals().single().rawItems.size == 3 }; assertTrue(eaten().isEmpty()); shot("meals-edit")
        desc("Remove Sauce"); until("gone") { meals().single().rawItems.size == 2 }; tap("Undo"); until("back") { meals().single().items.map { it.info.name }.drop(1) == listOf("Chicken", "Sauce") }
        // Another amount of what's in it.
        rule.onAllNodes(hasText("Chicken") and hasClickAction())[0].performScrollTo().performClick(); see("Change amount"); field("Amount").performTextReplacement("2"); tap("Save changes"); see("All of this makes")
        until("twice the chicken") { meals().single().items[1].nutrients.kcal == 600.0 }
        tap("Done"); see("New meal"); see("Chicken bowl"); shot("meals-list")

        // One tap logs one serving, as one line.
        val whole = meals().single().total.kcal
        desc("Add Chicken bowl to lunch"); see("kcal left"); until("logged") { eaten().size == 1 }
        eaten().single().let { assertEquals("Chicken bowl", it.info.name); assertEquals(Meal.LUNCH, it.meal); assertEquals(whole, it.nutrients.kcal, .01); assertEquals("serving", it.unit) }
        scrollTo("Chicken bowl"); see("1 serving"); shot("meals-diary")
        assertTrue("it isn't a food of its own", runBlocking { app.repo.dao.allFoods() }.none { it.info.source == Source.MEAL })

        // Less of one thing, none of another, just this time.
        toLunch(); tap("Chicken bowl"); see("What's in it"); tap("0.5")
        val chicken = rule.onNode(hasSetTextAction() and hasAnyAncestor(hasContentDescription("Amount of Chicken")) or (hasSetTextAction() and hasContentDescription("Amount of Chicken")))
        chicken.performScrollTo().performTextReplacement("1"); shot("meals-log")
        rule.onNode(hasSetTextAction() and hasAnyAncestor(hasContentDescription("Amount of Sauce")) or (hasSetTextAction() and hasContentDescription("Amount of Sauce"))).performScrollTo().performTextClearance(); see("Left out")
        rule.onNode(hasText("Add to lunch") and hasClickAction()).performClick(); until("logged again") { eaten().size == 2 }
        assertEquals((whole - 400) / 2, eaten().last().nutrients.kcal, .01); assertEquals(whole, meals().single().total.kcal, .01)

        // A big pot; what was eaten before stays as it was.
        toLunch(); tap("Chicken bowl"); see("What's in it"); desc("Meal options"); tap("Edit meal"); see("All of this makes")
        repeat(3) { rule.onNodeWithContentDescription("One more serving").performScrollTo().performClick() }; see("4 servings"); see("per serving"); tap("Done"); see("What's in all 4 servings")
        rule.onNode(hasText("Add to lunch") and hasClickAction()).performClick(); until("one of four") { eaten().size == 3 }
        assertEquals(whole / 4, eaten().last().nutrients.kcal, .01); assertEquals(whole, eaten().first().nutrients.kcal, .01)

        // Searching finds it, and removing it can be undone.
        toLunch(); rule.onNode(hasSetTextAction()).performTextInput("bowl chick"); see("My meals"); tap("Chicken bowl"); see("What's in all")
        desc("Meal options"); tap("Remove meal"); see("Removed Chicken bowl"); until("removed") { meals().isEmpty() }; assertEquals(3, eaten().size)
        tap("Undo"); until("restored") { meals().single().let { it.rawItems.size == 3 && it.meal.servings == 4 } }
    }

    @Test fun saveWhatWasLogged() {
        seed(); tab("Food"); see("kcal left"); rule.onAllNodes(hasScrollToNodeAction())[0].performScrollToNode(hasContentDescription("Lunch options"))
        val lunch = eaten().filter { it.meal == Meal.LUNCH }
        desc("Lunch options"); tap("Save to My meals"); see("All of this makes"); field("Name").performTextInput("Usual lunch"); shot("meals-saved"); tap("Done"); see("kcal left")
        until("saved") { meals().singleOrNull()?.let { it.meal.name == "Usual lunch" && it.rawItems.size == lunch.size } == true }
        assertEquals(lunch.sumOf { it.nutrients.kcal }, meals().single().total.kcal, .01); assertEquals(lunch.size, eaten().count { it.meal == Meal.LUNCH })
        toLunch(); see("Usual lunch"); shot("meals-pictures")
        // Dinner has nothing to save.
        desc("Back"); see("kcal left"); rule.onAllNodes(hasScrollToNodeAction())[0].performScrollToNode(hasContentDescription("Dinner options")); desc("Dinner options"); see("Copy from the day before"); rule.onAllNodesWithText("Save to My meals").assertCountEquals(0)
    }

    @Test fun sums() {
        fun item(i: Int, name: String, kcal: Double, amount: Double, image: String?) = Ingredient(0, 1, i, FoodInfo(name, source = Source.USDA, per100 = Nutrients(kcal, 10.0, 5.0, 2.0), image = image), amount, "g", amount)
        val m = MyMeal(SavedMeal(1, "Chili con carne", 4), listOf(item(1, "Beans", 100.0, 400.0, "b"), item(0, "Beef", 250.0, 500.0, "a"), item(2, "Water", 0.0, 100.0, null)))
        assertEquals(1650.0, m.total.kcal, .001); assertEquals(412.5, m.perServing.kcal, .001); assertEquals(412.5, m.toFood().per100.kcal, .001)
        assertEquals(listOf("Beef", "Beans", "Water"), m.items.map { it.info.name }); assertEquals("a", m.toFood().image)
        assertEquals(125.0, m.items[0].of(50.0).nutrients.kcal, .001)
        assertTrue(m.matches("carne CHI")); assertFalse(m.matches("chicken")); assertFalse(m.matches(" "))
    }
}

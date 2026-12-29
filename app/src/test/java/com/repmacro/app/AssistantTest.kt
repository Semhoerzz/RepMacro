package com.repmacro.app

import androidx.compose.ui.test.*
import androidx.lifecycle.ViewModelProvider
import com.repmacro.app.ai.*
import com.repmacro.app.data.*
import com.repmacro.app.ui.rich
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.robolectric.shadows.ShadowBuild
import java.time.LocalDate
import javax.crypto.KeyGenerator

@OptIn(ExperimentalTestApi::class)
class AssistantTest : Driver() {
    private val vm get() = ViewModelProvider(rule.activity)[AppViewModel::class.java]
    private fun desc(d: String) { rule.waitUntilAtLeastOneExists(hasContentDescription(d), 10_000); rule.onNodeWithContentDescription(d).performClick() }
    private fun entries() = runBlocking { app.repo.dao.entriesBetween(LocalDate.now(), LocalDate.now()).first() }
    private fun type(q: String) { rule.onNode(hasSetTextAction()).performTextInput(q); desc("Send") }

    @Test fun preparesOnlyWhatExists(): Unit = runBlocking {
        val cards = mutableListOf<Proposal>()
        val a = Assistant(app.repo, app.library)
        val tools = a.tools { cards += it }.associateBy { it.name }
        suspend fun run(t: String, json: String) = tools.getValue(t).run(JSONObject(json))
        assertTrue("error" in run("suggest_meal", """{"meal":"lunch","foods":[{"id":"food1","amount":100,"unit":"g"}]}""").toString())
        val f = run("find_food", """{"query":"chicken breast roasted"}""").getJSONArray("foods").getJSONObject(0)
        assertEquals("food1", f.getString("id")); assertEquals("100 g", f.getString("per")); assertTrue(f.getInt("kcal") in 100..300)
        assertTrue("can't be measured" in run("suggest_meal", """{"meal":"lunch","foods":[{"id":"food1","amount":1,"unit":"bucket"}]}""").toString())
        assertTrue("error" in run("suggest_meal", """{"meal":"lunch","foods":[{"id":"food1","amount":-5,"unit":"g"}]}""").toString()); assertTrue("error" in run("suggest_meal", "{}").toString())
        assertTrue(cards.isEmpty())
        val done = run("suggest_meal", """{"meal":"LUNCH","foods":[{"id":"food1","amount":200,"unit":"G"}]}""")
        assertEquals(2.0 * f.getInt("kcal"), done.getJSONObject("total").getDouble("kcal"), 2.0)
        assertEquals(Meal.LUNCH, (cards.single() as Proposal.Food).meal)
        assertTrue(run("find_exercise", """{"query":"dumbbell","muscles":"chest"}""").getJSONArray("exercises").length() > 3)
        assertTrue("hint" in run("find_exercise", """{"query":"qqqqzz"}""").toString())
        assertTrue("Not in the app: Qqzz" in run("suggest_workout", """{"name":"A","exercises":[{"name":"Face Pull","sets":3},{"name":"Qqzz","sets":3}]}""").toString())
        run("suggest_workout", """{"name":" Push  day ","exercises":[{"name":"face pull","sets":300,"warm_up_sets":-2}]}""")
        val p = cards.last() as Proposal.Plan
        assertEquals("Push day", p.name); assertEquals(PlannedExercise(p.exercises[0].exercise, MAX_SETS, 0), p.exercises.single()); assertEquals("Face Pull", p.exercises[0].exercise.name)
        assertTrue(entries().isEmpty()); assertTrue(app.repo.training.allRoutines().isEmpty())
    }

    @Test fun knowsOnlyWhatIsShared(): Unit = runBlocking {
        val a = Assistant(app.repo, app.library)
        assertTrue("Nothing logged to eat today" in a.about(true, false))
        seed()
        val all = a.about(true, false); println(all)
        assertTrue("Porridge oats" in all); assertTrue("Eaten today" in all); assertTrue("Push day" in all); assertTrue("Sets per muscle" in all)
        val short = a.about(true, true); assertTrue(short.length < all.length)
        val none = a.about(false, false)
        assertFalse("Porridge" in none); assertFalse("Daily goals" in none); assertFalse("Push day" in none); assertTrue("chose not to share" in none)
    }

    @Test fun keyIsStoredEncrypted() {
        val lock = KeyGenerator.getInstance("AES").run { init(256); generateKey() }
        KeyVault(app) { lock }.apply { assertFalse(present); assertNull(read()); save("AIza-secret") }
        val v = KeyVault(app) { lock }
        assertTrue(v.present); assertEquals("AIza-secret", v.read())
        assertFalse(app.getSharedPreferences(KeyVault.FILE, 0).all.values.any { "secret" in it.toString() })
        assertNull(KeyVault(app) { KeyGenerator.getInstance("AES").run { init(256); generateKey() } }.read())
        v.remove(); assertFalse(v.present); assertNull(v.read())
    }

    @Test fun markdown() {
        assertEquals("Title\n•  a b\n  •  c\n2 ** 3\nx*y", rich("## **Title**\n- a **b**\n  * c\n2 ** 3\nx*y").text)
        assertEquals(1, rich("a **b** c").spanStyles.size)
    }

    @Test fun chat() {
        seed()
        desc("Assistant"); see("An assistant for your food and training"); shot("assistant-first"); tap("Set it up"); see("On this phone"); shot("assistant-setup")
        scrollToKey(); shot("assistant-setup-gemini"); desc("Back")

        // A pretend model from here on.
        val asked = mutableListOf<List<Turn>>(); var knew = ""
        var act: suspend (List<Tool>, (String) -> Unit) -> String = { _, _ -> "" }
        app.getSharedPreferences(KeyVault.FILE, 0).edit().putString("gemini", "x").commit()
        rule.runOnUiThread {
            vm.chat.brainFor = { object : Brain { override suspend fun answer(about: String, chat: List<Turn>, tools: List<Tool>, onText: (String) -> Unit): String { knew = about; asked += chat; return act(tools, onText) } } }
            vm.chat::class.java.getDeclaredMethod("setHasKey", Boolean::class.java).apply { isAccessible = true }.invoke(vm.chat, true)
            vm.setHelper(Helper.GEMINI)
        }
        see("Make me a push day"); shot("assistant-empty")
        act = { t, say ->
            say("Here is")
            t.first { it.name == "suggest_workout" }.run(JSONObject("""{"name":"Push day","exercises":[{"name":"Barbell Bench Press - Medium Grip","sets":4,"warm_up_sets":2},{"name":"Side Lateral Raise","sets":3}]}"""))
            "Here is a **push day**:\n- Heavy first\n- Then lighter"
        }
        tap("Make me a push day"); see("Barbell Bench Press"); see("Heavy first"); shot("assistant-workout")
        // Nothing about the user goes out unless they chose so.
        assertTrue("chose not to share" in knew)
        val had = runBlocking { app.repo.training.allRoutines().size }
        see("Not saved yet"); tap("Save workout"); see("Saved to My workouts"); rule.waitForIdle()
        val new = runBlocking { app.repo.training.allRoutines() }
        assertEquals(had + 1, new.size); assertEquals(listOf(4 to 2, 3 to 0), new.last().exercises.sortedBy { it.position }.map { it.sets to it.warmUps })
        assertEquals(0, rule.onAllNodes(hasText("Save workout") and hasClickAction() and isEnabled()).fetchSemanticsNodes().size)

        rule.runOnUiThread { vm.setShareWithGemini(true) }
        act = { t, _ ->
            val id = t.first { it.name == "find_food" }.run(JSONObject("""{"query":"banana raw"}""")).getJSONArray("foods").getJSONObject(0).getString("id")
            t.first { it.name == "suggest_meal" }.run(JSONObject("""{"meal":"snack","foods":[{"id":"$id","amount":120,"unit":"g"}]}"""))
            "A banana."
        }
        val before = entries().size
        type("I ate a banana"); see("A banana."); shot("assistant-meal"); assertTrue("Eaten today" in knew); assertEquals(3, asked.last().size); assertEquals(before, entries().size)
        scrollTo("Add to today"); tap("Add to today"); see("Added to your diary"); rule.waitUntil(5000) { rule.waitForIdle(); entries().size == before + 1 }
        assertEquals(120.0, entries().last { it.meal == Meal.SNACK }.amount, 0.01)

        // Stop, a problem, and trying again.
        val busy = CompletableDeferred<Unit>()
        act = { _, say -> say("Half an"); busy.complete(Unit); awaitCancellation() }
        type("Long one"); see("Half an"); desc("Stop"); rule.waitUntilAtLeastOneExists(hasContentDescription("Send"), 5000); see("Half an")
        act = { _, _ -> throw AssistantException("The limit is reached.") }
        type("Next"); see("The limit is reached."); shot("assistant-problem")
        act = { _, _ -> "Fine now." }
        tap("Try again"); see("Fine now."); assertEquals(1, asked.last().count { it.text == "Next" })
        desc("New chat"); see("Make me a push day")
    }
    @Test fun asksBeforeLookingUp() {
        ShadowBuild.setSupportedAbis(arrayOf("arm64-v8a"))
        val searched = mutableListOf<String>(); val told = mutableListOf<String>(); var hadTool = false
        var words = listOf("creatine side effects")
        val pretend = object : Brain {
            override suspend fun answer(about: String, chat: List<Turn>, tools: List<Tool>, onText: (String) -> Unit): String {
                hadTool = tools.any { it.name == "look_up" }
                if (hadTool) words.forEach { told += tools.first { t -> t.name == "look_up" }.run(JSONObject().put("words", it)).toString() }
                return "Answer ${chat.size}."
            }
        }
        rule.runOnUiThread {
            vm.chat.brainFor = { pretend }
            vm.chat.articles = { searched += it; listOf(Article("Creatine", "https://en.wikipedia.org/wiki/Creatine", "Creatine is a compound.")) }
            val models = vm.chat.models; val f = models::class.java.getDeclaredField("_state").apply { isAccessible = true }
            @Suppress("UNCHECKED_CAST") (f.get(models) as kotlinx.coroutines.flow.MutableStateFlow<ModelState>).value = ModelState(ready = setOf(PhoneModel.GEMMA))
            vm.setHelper(Helper.GEMMA); vm.openAssistant()
        }
        see("Make me a push day")
        // Nothing is searched until the user says so.
        type("Is creatine safe?"); see("Can I look this up online?"); see("creatine side effects"); see("On Wikipedia. Only these words leave your phone."); shot("assistant-ask"); assertTrue(searched.isEmpty())
        tap("Allow"); see("Answer 1."); see("Creatine, Wikipedia"); shot("assistant-looked-up")
        assertEquals(listOf("creatine side effects"), searched); assertTrue("compound" in told.single())

        // One no is enough for the whole answer.
        told.clear(); words = listOf("a", "b")
        type("And then?"); see("Can I look this up online?"); tap("No, just answer"); see("Answer 3.")
        assertEquals(1, searched.size); assertTrue(told.size == 2 && told.all { "said no" in it })

        // Twice per answer at most, also when allowed.
        told.clear(); words = listOf("a", "b", "c")
        type("More"); see("“a”"); tap("Allow"); see("“b”"); tap("Allow"); see("Answer 5."); assertTrue("enough" in told.last()); assertEquals(3, searched.size)

        // Without a connection it still answers.
        words = listOf("offline"); rule.runOnUiThread { vm.chat.articles = { throw java.io.IOException() } }; told.clear()
        type("Offline"); see("“offline”"); tap("Allow"); see("Answer 7."); assertTrue("didn't work right now" in told.single())

        // Stop also takes the question away.
        type("Stop this"); see("“offline”"); desc("Stop"); rule.waitUntil(5000) { rule.waitForIdle(); vm.chat.asking == null && vm.chat.writing == null }

        // Gemini isn't offered this.
        rule.runOnUiThread { vm.setHelper(Helper.GEMINI); vm.chat.ask("Hi") }; rule.waitUntil(5000) { rule.waitForIdle(); vm.chat.writing == null && vm.chat.turns.last().text.startsWith("Answer") }; assertFalse(hadTool)
    }

    @Test fun picksTheRightParagraphs() {
        val intro = "Creatine is an organic compound that is in muscles and the brain of most animals."
        val text = "$intro\n\n== History ==\nIt was found a long time ago by a French chemist in Paris, as is well known.\n== Use ==\nLoading phases of twenty grams a day fill the muscles faster than a small dose does.\n== See also ==\nLoading phase, loading phase, loading phase, loading phase, loading."
        val best = Wikipedia.pick(text, "creatine loading phase")
        assertEquals("$intro\nLoading phases of twenty grams a day fill the muscles faster than a small dose does.", best)
        assertTrue(Wikipedia.pick((listOf(intro) + List(50) { "loading $it " + "word ".repeat(300) }).joinToString("\n"), "loading").length < 2300)
        assertEquals("", Wikipedia.pick("", "x"))
    }

    private fun scrollToKey() = rule.onNode(hasText("Gemini API key")).performScrollTo()

    @Test fun under18NoGemini() {
        app.repo.settings.update { it.copy(profile = it.profile.copy(birthYear = LocalDate.now().year - 15)) }
        rule.runOnUiThread { vm.open(Screen.AssistantSetup) }; see("Google only allows this from the age of 18")
    }
}

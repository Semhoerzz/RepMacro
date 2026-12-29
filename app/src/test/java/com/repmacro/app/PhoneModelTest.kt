package com.repmacro.app

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.repmacro.app.ai.*
import com.repmacro.app.data.*
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** Talks to a real model. Only runs when MODEL names a model file and LITERTLM the folder with the library for this computer. */
@RunWith(AndroidJUnit4::class)
class PhoneModelTest {
    @Test fun answersAndSuggests(): Unit = runBlocking {
        val file = System.getenv("MODEL")?.let(::File)
        assumeTrue(file != null)
        val app = ApplicationProvider.getApplicationContext<App>()
        val brain = PhoneBrain(file!!, File(app.cacheDir, "model"))
        val assistant = Assistant(app.repo, app.library)
        val chat = mutableListOf<Turn>()
        val log = StringBuilder()
        for (q in System.getenv("ASK").orEmpty().split("|").filter { it.isNotBlank() }) {
            val cards = mutableListOf<Proposal>()
            chat += Turn(true, q)
            var first = 0L
            val from = System.nanoTime()
            val tools = assistant.tools(Research({ place, words -> log.appendLine("  <asks to look up \"$words\" on $place>"); "NO" !in q }, { log.appendLine("  <page $it>") }, (System.getenv("WIKI")?.let { Wikipedia(it) } ?: Wikipedia())::find, app.repo::searchOnline)) { cards += it }.map { t -> Tool(t.name, t.description, t.parameters) { a -> t.run(a).also { log.appendLine("  [${t.name} $a -> ${it.toString().take(1500)}]") } } }
            val a = try { brain.answer(assistant.about(true, true, true), chat, tools) { if (first == 0L) first = System.nanoTime(); File(System.getenv("OUT")!! + ".now").writeText("${(System.nanoTime() - from) / 1_000_000} ms: $it") } } catch (e: AssistantException) { "PROBLEM: ${e.message}" }
            chat += Turn(false, a)
            log.appendLine("Q: $q\nA (${(first - from) / 1_000_000} ms, ${(System.nanoTime() - from) / 1_000_000} ms): $a\nCARDS: $cards\n")
            File(System.getenv("OUT")!!).writeText(log.toString())
        }
        // Stopping halfway, and carrying on afterwards.
        val begun = CompletableDeferred<Unit>()
        val job = launch(Dispatchers.Default) { brain.answer("You are helpful.", listOf(Turn(true, "Write a long story about a gym.")), emptyList()) { begun.complete(Unit) } }
        begun.await(); withTimeout(5000) { job.cancelAndJoin() }
        // Also while a tool waits for the user.
        val waits = CompletableDeferred<Unit>()
        val slow = Tool("look_up", "Looks up the weather", org.json.JSONObject("""{"type":"object","properties":{"words":{"type":"string"}}}""")) { waits.complete(Unit); awaitCancellation() }
        val asks = launch(Dispatchers.Default) { brain.answer("You are helpful. Use look_up for the weather.", listOf(Turn(true, "What is the weather in Paris?")), listOf(slow)) {} }
        withTimeout(30_000) { waits.await() }; withTimeout(9000) { asks.cancelAndJoin() }
        assertTrue("4" in brain.answer("You are helpful.", listOf(Turn(true, "What is 2 + 2?")), emptyList()) {})
        brain.close()
        assertTrue(chat.last().text.isNotBlank())
    }
}

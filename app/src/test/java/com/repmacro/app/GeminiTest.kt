package com.repmacro.app

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.repmacro.app.ai.*
import kotlinx.coroutines.*
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.net.InetAddress
import java.net.ServerSocket
import java.util.concurrent.CopyOnWriteArrayList

/** Against a small server that answers the way Google's documentation says Gemini does. */
@RunWith(AndroidJUnit4::class)
class GeminiTest {
    private class Asked(val line: String, val headers: Map<String, String>, val body: String) { val json get() = JSONObject(body) }
    private val server = ServerSocket(0, 10, InetAddress.getByName("127.0.0.1"))
    private val asked = CopyOnWriteArrayList<Asked>()
    private val answers = CopyOnWriteArrayList<Pair<Int, String>>()
    /** Keeps the connection open after the last line. */
    @Volatile private var hang = false
    private val gemini = Gemini("test-key", "http://127.0.0.1:${server.localPort}")
    init {
        Thread {
            while (true) {
                val s = try { server.accept() } catch (_: Exception) { return@Thread }
                val r = s.getInputStream().bufferedReader()
                val line = r.readLine() ?: continue
                val h = generateSequence { r.readLine().takeIf { !it.isNullOrEmpty() } }.associate { it.substringBefore(":").lowercase() to it.substringAfter(":").trim() }
                val buffer = CharArray(200_000); var n = 0; val size = h["content-length"]?.toInt() ?: 0
                while (String(buffer, 0, n).encodeToByteArray().size < size) n += r.read(buffer, n, buffer.size - n)
                asked += Asked(line, h, String(buffer, 0, n))
                val (code, text) = answers.removeAt(0)
                val o = s.getOutputStream()
                o.write("HTTP/1.1 $code X\r\nContent-Type: text/event-stream\r\nConnection: close\r\n\r\n$text".encodeToByteArray()); o.flush()
                if (!hang) s.close()
            }
        }.apply { isDaemon = true }.start()
    }
    @After fun stop() = server.close()

    private fun say(vararg parts: String, finish: String? = null) = parts.joinToString("") { p -> "data: {\"candidates\":[{\"content\":{\"role\":\"model\",\"parts\":[$p]}${finish?.let { ",\"finishReason\":\"$it\"" }.orEmpty()}}]}\r\n\r\n" }
    private val used = mutableListOf<String>()
    private val tools = listOf(Tool("find_food", "Finds", JSONObject("""{"type":"object"}""")) { used += it.toString(); JSONObject().put("kcal", 89) })
    private fun ask(vararg t: String, onText: (String) -> Unit = {}) = runBlocking { gemini.answer("RULES", t.mapIndexed { i, s -> Turn((t.size - i) % 2 == 1, s) }, tools, onText) }
    private fun fails(says: String) { val from = System.nanoTime(); val m = assertThrows(AssistantException::class.java) { ask("hi") }.message!!; println("${(System.nanoTime() - from) / 1_000_000} ms $m"); assertTrue(m, says in m) }

    @Test fun streams() {
        answers += 200 to say("""{"text":"hmm","thought":true}""", """{"text":"Hel"}""", """{"text":"lo ✓"}""", finish = "STOP")
        val seen = CopyOnWriteArrayList<String>()
        assertEquals("Hello ✓", ask("first", "answer", "second é") { seen += it })
        assertEquals(listOf("Hel", "Hello ✓"), seen.toList())
        val a = asked.single()
        assertEquals("POST /models/gemini-flash-latest:streamGenerateContent?alt=sse HTTP/1.1", a.line)
        assertEquals("test-key", a.headers["x-goog-api-key"])
        assertEquals("RULES", a.json.getJSONObject("systemInstruction").getJSONArray("parts").getJSONObject(0).getString("text"))
        val c = a.json.getJSONArray("contents")
        assertEquals(listOf("user", "model", "user"), (0 until c.length()).map { c.getJSONObject(it).getString("role") })
        assertEquals("second é", c.getJSONObject(2).getJSONArray("parts").getJSONObject(0).getString("text"))
        assertFalse(a.json.getBoolean("store")); assertFalse("test-key" in a.body)
    }

    @Test fun usesTools() {
        answers += 200 to say("""{"text":"Let me look."}""", """{"functionCall":{"name":"find_food","id":"c1","args":{"query":"banana"}},"thoughtSignature":"c2ln"}""", """{"functionCall":{"name":"nothing","args":{}}}""", finish = "STOP")
        answers += 200 to say("""{"text":"89 kcal."}""", finish = "STOP")
        assertEquals("Let me look.\n\n89 kcal.", ask("banana?"))
        assertEquals(listOf("""{"query":"banana"}"""), used)
        val c = asked[1].json.getJSONArray("contents")
        // What Gemini said goes back unchanged, signature included.
        assertEquals("c2ln", c.getJSONObject(1).getJSONArray("parts").getJSONObject(1).getString("thoughtSignature"))
        val r = c.getJSONObject(2).getJSONArray("parts")
        assertEquals("c1", r.getJSONObject(0).getJSONObject("functionResponse").getString("id")); assertEquals(89, r.getJSONObject(0).getJSONObject("functionResponse").getJSONObject("response").getInt("kcal"))
        assertTrue("error" in r.getJSONObject(1).toString())
    }

    @Test fun neverGoesRoundForever() {
        repeat(MAX_ROUNDS) { answers += 200 to say("""{"functionCall":{"name":"find_food","args":{}}}""") }
        fails("no answer")
        assertEquals(MAX_ROUNDS, asked.size); assertFalse(asked.last().json.has("tools")); assertTrue(asked[0].json.has("tools"))
    }

    @Test fun problems() {
        answers += 400 to """{"error":{"code":400,"message":"API key not valid. Please pass a valid API key.","details":[{"reason":"API_KEY_INVALID"}]}}"""; fails("doesn't recognize this key")
        answers += 400 to """{"error":{"code":400,"message":"User location is not supported for the API use."}}"""; fails("country")
        answers += 429 to "{}"; fails("limit"); answers += 503 to "<html>"; fails("overloaded"); answers += 418 to ""; fails("418")
        answers += 200 to "data: {\"promptFeedback\":{\"blockReason\":\"SAFETY\"}}\n\n"; fails("won't answer")
        answers += 200 to "data: {\"error\":{\"code\":503}}\n\n"; fails("overloaded")
        answers += 200 to "data: nonsense\n\n"; fails("unexpected"); answers += 200 to say(finish = "STOP"); fails("no answer")
        answers += 200 to "{}"; runBlocking { gemini.check() }; assertEquals("GET /models?pageSize=1 HTTP/1.1", asked.last().line)
        server.close(); fails("connection")
    }

    @Test fun stopsAtOnce(): Unit = runBlocking {
        hang = true; answers += 200 to say("""{"text":"One"}""")
        val seen = CompletableDeferred<String>()
        val job = launch(Dispatchers.Default) { gemini.answer("", listOf(Turn(true, "hi")), tools) { seen.complete(it) } }
        assertEquals("One", withTimeout(5000) { seen.await() })
        withTimeout(3000) { job.cancelAndJoin() }
    }
}

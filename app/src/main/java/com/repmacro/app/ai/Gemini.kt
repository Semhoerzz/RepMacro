package com.repmacro.app.ai

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.BufferedReader
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** Google's Gemini with the user's own key. The key goes in a header, so that it never ends up in an address. */
class Gemini(private val key: String, private val base: String = BASE) : Brain {
    override suspend fun answer(about: String, chat: List<Turn>, tools: List<Tool>, onText: (String) -> Unit): String {
        val contents = JSONArray()
        chat.takeLast(40).dropWhile { !it.fromUser }.filter { it.text.isNotBlank() }.forEach { contents.put(content(if (it.fromUser) "user" else "model", JSONObject().put("text", it.text))) }
        val said = StringBuilder()
        repeat(MAX_ROUNDS) { round ->
            val body = JSONObject()
                .put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", about))))
                .put("contents", contents)
                .put("generationConfig", JSONObject().put("maxOutputTokens", 8192))
                .put("store", false)
            // On the last round it has to answer with what it has.
            if (round < MAX_ROUNDS - 1) body.put("tools", JSONArray().put(JSONObject().put("functionDeclarations", JSONArray(tools.map { JSONObject().put("name", it.name).put("description", it.description).put("parametersJsonSchema", it.parameters) }))))
            // The parts go back exactly as they came: they can carry a signature that Gemini checks.
            val parts = JSONArray()
            var stopped = ""
            if (said.isNotEmpty()) said.append("\n\n")
            stream("$base/models/$MODEL:streamGenerateContent?alt=sse", body) { chunk ->
                chunk.optJSONObject("error")?.let { throw AssistantException(problem(it.optInt("code"), it)) }
                if (chunk.optJSONObject("promptFeedback")?.optString("blockReason").orEmpty().isNotEmpty()) stopped = "SAFETY"
                val c = chunk.optJSONArray("candidates")?.optJSONObject(0) ?: return@stream
                c.optString("finishReason").takeIf { it.isNotEmpty() }?.let { stopped = it }
                val new = c.optJSONObject("content")?.optJSONArray("parts") ?: return@stream
                for (i in 0 until new.length()) {
                    val p = new.getJSONObject(i)
                    parts.put(p)
                    if (!p.optBoolean("thought")) p.optString("text").takeIf { it.isNotEmpty() }?.let { said.append(it); onText(said.toString().trim()) }
                }
            }
            val calls = (0 until parts.length()).mapNotNull { parts.getJSONObject(it).optJSONObject("functionCall") }
            if (calls.isEmpty()) return said.toString().trim().ifEmpty {
                throw AssistantException(if (stopped in setOf("SAFETY", "PROHIBITED_CONTENT", "BLOCKLIST")) "Gemini won't answer that." else "Gemini sent no answer. Try asking again.")
            }
            contents.put(JSONObject().put("role", "model").put("parts", parts))
            contents.put(JSONObject().put("role", "user").put("parts", JSONArray(calls.map { call ->
                val result = tools.find { it.name == call.optString("name") }?.run?.invoke(call.optJSONObject("args") ?: JSONObject()) ?: JSONObject().put("error", "There is no such function.")
                JSONObject().put("functionResponse", JSONObject().put("name", call.optString("name")).putOpt("id", call.optString("id").ifEmpty { null }).put("response", result))
            })))
        }
        return said.toString().trim().ifEmpty { throw AssistantException("Gemini sent no answer. Try asking again.") }
    }

    /** Throws if the key doesn't work. */
    suspend fun check() { request("$base/models?pageSize=1", null) { it.readText() } }

    private suspend fun stream(url: String, body: JSONObject, onChunk: (JSONObject) -> Unit) {
        val context = currentCoroutineContext()
        request(url, body) { reader ->
            while (true) {
                val line = reader.readLine() ?: break
                context.ensureActive()
                if (line.startsWith("data:")) onChunk(JSONObject(line.substring(5)))
            }
        }
    }

    private suspend fun <T> request(url: String, body: JSONObject?, read: (BufferedReader) -> T): T = withContext(Dispatchers.IO) {
        val c = URL(url).openConnection() as HttpURLConnection
        // Stops waiting at once when the user taps Stop.
        val hook = launch { try { awaitCancellation() } finally { c.disconnect() } }
        try {
            c.connectTimeout = 15_000
            c.readTimeout = 90_000
            c.setRequestProperty("x-goog-api-key", key)
            if (body != null) {
                c.doOutput = true
                c.setRequestProperty("Content-Type", "application/json")
                c.outputStream.use { it.write(body.toString().encodeToByteArray()) }
            }
            val status = c.responseCode
            if (status != 200) {
                val text = c.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
                throw AssistantException(problem(status, runCatching { JSONObject(text).getJSONObject("error") }.getOrNull()))
            }
            c.inputStream.bufferedReader().use(read)
        } catch (e: IOException) {
            currentCoroutineContext().ensureActive()
            throw AssistantException("Couldn't reach Gemini. Check your connection.")
        } catch (e: JSONException) {
            throw AssistantException("Gemini sent something unexpected. Try again.")
        } finally {
            hook.cancel()
        }
    }

    companion object {
        const val BASE = "https://generativelanguage.googleapis.com/v1beta"
        /** Google keeps this name pointing at its newest quick model. */
        const val MODEL = "gemini-flash-latest"
        const val KEY_PAGE = "https://aistudio.google.com/apikey"

        private fun content(role: String, part: JSONObject) = JSONObject().put("role", role).put("parts", JSONArray().put(part))

        internal fun problem(status: Int, error: JSONObject?): String {
            val all = error?.toString().orEmpty()
            return when {
                "API_KEY_INVALID" in all || "API key not valid" in all || status == 401 -> "Google doesn't recognize this key. Copy it again from Google AI Studio."
                "location is not supported" in all -> "Google doesn't offer Gemini with this key in your country. A model on your phone works everywhere."
                status == 403 -> "This key isn't allowed to use Gemini. Check it in Google AI Studio."
                status == 429 -> "The limit of your Gemini key is reached. Wait a bit, or try again tomorrow."
                status >= 500 -> "Gemini is overloaded right now. Try again in a moment."
                else -> "Gemini couldn't answer (error $status). Try again."
            }
        }
    }
}

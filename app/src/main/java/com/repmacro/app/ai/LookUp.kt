package com.repmacro.app.ai

import com.repmacro.app.data.FoodInfo
import com.repmacro.app.data.OpenFoodFacts
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

enum class Place(val label: String) { WIKIPEDIA("Wikipedia"), PRODUCTS("Open Food Facts") }

/** The model wants to look something up. It waits until the user says yes or no. */
class Asking(val place: Place, val words: String) { val answer = CompletableDeferred<Boolean>() }

/** Something that was looked up, named below the answer. */
data class Page(val title: String, val place: Place, val url: String)

data class Article(val title: String, val url: String, val text: String)

/** What a model needs to look things up. Without [allow] saying yes, nothing goes online. */
class Research(val allow: suspend (Place, String) -> Boolean, val onPage: (Page) -> Unit, val articles: suspend (String) -> List<Article>, val products: suspend (String) -> List<FoodInfo>)

/** Finds the parts of Wikipedia articles that fit a question. Needs no account or key. */
class Wikipedia(private val base: String = "https://en.wikipedia.org") {
    /** Two requests, one after the other: Wikipedia turns people away who ask for more at once. */
    suspend fun find(words: String): List<Article> {
        val w = wanted(words)
        val pages = get("generator=search&gsrlimit=4&prop=extracts&exintro=1&explaintext=1&exlimit=4&gsrsearch=" + enc(words)).optJSONObject("query")?.optJSONArray("pages")
        val found = (0 until (pages?.length() ?: 0)).map { pages!!.getJSONObject(it) }.sortedBy { it.optInt("index") }.map { it.getString("title") to it.optString("extract") }
            .filter { (_, text) -> text.isNotBlank() && " refer to" !in text.take(150) }
            // An article on exactly what was asked beats one on something with a longer name.
            .sortedByDescending { (t, text) -> hits(text, w) + if (wanted(t).let { it.isNotEmpty() && w.containsAll(it) }) 2 else 0 }.take(2)
        val best = found.firstOrNull() ?: return emptyList()
        val whole = try {
            get("prop=extracts&explaintext=1&redirects=1&titles=" + enc(best.first)).optJSONObject("query")?.optJSONArray("pages")?.optJSONObject(0)?.optString("extract")
        } catch (e: IOException) {
            // The introduction is better than nothing.
            null
        }
        return found.mapIndexed { i, (t, intro) -> Article(t, "https://en.wikipedia.org/wiki/" + enc(t.replace(' ', '_')), if (i == 0) pick(whole?.ifBlank { null } ?: intro, words) else pick(intro, words).take(500)) }
    }

    private suspend fun get(query: String): JSONObject = withContext(Dispatchers.IO) {
        val c = URL("$base/w/api.php?action=query&format=json&formatversion=2&$query").openConnection() as HttpURLConnection
        // Stops waiting at once when the user taps Stop.
        val hook = launch { try { awaitCancellation() } finally { c.disconnect() } }
        try {
            c.connectTimeout = 10_000
            c.readTimeout = 15_000
            c.setRequestProperty("User-Agent", OpenFoodFacts.USER_AGENT)
            if (c.responseCode != 200) throw IOException("Status ${c.responseCode}")
            JSONObject(c.inputStream.bufferedReader().use { it.readText() })
        } catch (e: IOException) {
            currentCoroutineContext().ensureActive()
            throw e
        } catch (e: JSONException) {
            throw IOException(e)
        } finally {
            hook.cancel()
        }
    }

    companion object {
        /** A model on the phone reads slowly, so it only gets this many letters of an article. */
        private const val LONG = 2000
        private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")
        private fun wanted(words: String) = words.lowercase().split(Regex("[^\\p{L}\\p{N}]+")).filter { it.length > 3 }.map { it.take(6) }.distinct()
        private fun hits(text: String, wanted: List<String>) = text.lowercase().let { t -> wanted.count { it in t } }

        private fun cut(p: String, from: Int, max: Int) = p.drop(from).let { if (it.length <= max) it else it.take(max).substringBeforeLast(' ') + "…" }

        /** The beginning, and pieces of the paragraphs that fit the wanted words best, in their own order. */
        internal fun pick(text: String, words: String): String {
            val parts = text.substringBefore("\n== See also").substringBefore("\n== References").lines().map { it.trim() }.filter { it.length > 40 && !it.startsWith("==") }
            if (parts.isEmpty()) return text.trim().take(LONG)
            val w = wanted(words)
            // The name of the subject is everywhere, so a word counts more the fewer paragraphs have it.
            val low = parts.map { it.lowercase() }
            val weight = w.associateWith { x -> 1.0 / low.count { x in it }.coerceAtLeast(1) }
            val best = parts.indices.drop(1).map { i -> i to w.filter { it in low[i] }.sumOf { weight.getValue(it) } }.filter { it.second > 0 }.sortedByDescending { it.second }
            val chosen = sortedMapOf(0 to cut(parts[0], 0, 300))
            for ((i, _) in best) {
                if (chosen.values.sumOf { it.length } > LONG - 250) break
                // From the sentence with the rarest word on.
                val at = w.filter { it in low[i] }.minBy { weight.getValue(it) }.let { low[i].indexOf(it) }
                chosen[i] = cut(parts[i], parts[i].lastIndexOf(". ", at).let { if (it < 0) 0 else it + 2 }, 480)
            }
            return chosen.values.joinToString("\n")
        }
    }
}

package com.repmacro.app.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.BufferedReader

/**
 * Bundled USDA foods with household portions, fully offline: Standard Reference 28 (~8,800 basic foods)
 * and the survey foods of 2021-2023 (~5,000 meals, drinks and other foods as people eat them).
 */
class Usda(private val context: Context) {
    private var index: List<Item>? = null
    private val lock = Mutex()

    private suspend fun load(): List<Item> = lock.withLock {
        // Finishes even if the search that asked for it is replaced by the next keystroke.
        index ?: withContext(NonCancellable + Dispatchers.IO) {
            FILES.flatMap { context.assets.open(it).bufferedReader().use(::parseUsda) }
        }.also { index = it }
    }

    suspend fun preload() { load() }

    suspend fun search(query: String, limit: Int = 40): List<FoodInfo> {
        val items = load()
        return withContext(Dispatchers.Default) { searchItems(items, query, limit) }
    }

    /** The picture of a food by its number, null when it is not in the list. */
    suspend fun picture(code: String): String? = load().firstOrNull { it.food.code == code }?.food?.image

    companion object { val FILES = listOf("usda.tsv", "dishes.tsv") }

    class Item(val food: FoodInfo, val staple: Boolean) {
        val words: List<String> = tokens(food.name)
    }
}

fun parseUsda(reader: BufferedReader): List<Usda.Item> = reader.lineSequence().mapNotNull { line ->
    val c = line.split('\t')
    if (c.size < 11) return@mapNotNull null
    fun n(i: Int) = c[i].toDoubleOrNull()
    Usda.Item(
        FoodInfo(
            name = c[1],
            source = Source.USDA,
            code = c[0],
            per100 = Nutrients(
                n(2) ?: 0.0, n(3) ?: 0.0, n(4) ?: 0.0, n(5) ?: 0.0, n(6), n(7), n(8), n(9),
            ),
            portions = parsePortions(c[10], ";"),
            image = c.getOrNull(12).orEmpty().let { if (it.isEmpty()) "" else Pictures.BUNDLED + it },
        ),
        staple = c.getOrNull(11) == "1",
    )
}.toList()

/**
 * Lower-cased words with plural endings removed, so "eggs" finds "Egg, whole".
 * Runs once per food when the list loads, so it scans by hand: building a regex each time is slow on Android.
 */
fun tokens(s: String): List<String> {
    val out = ArrayList<String>(8)
    var start = -1
    for (i in 0..s.length) {
        val inWord = i < s.length && (s[i].isLetterOrDigit() || s[i] == '%')
        if (inWord) {
            if (start < 0) start = i
        } else if (start >= 0) {
            out.add(singular(s.substring(start, i).lowercase()))
            start = -1
        }
    }
    return out
}

private fun singular(w: String) = when {
    w.length > 4 && w.endsWith("ies") -> w.dropLast(3) + "y"
    w.length > 4 && w.endsWith("oes") -> w.dropLast(2)
    w.length > 3 && w.endsWith("s") && !w.endsWith("ss") -> w.dropLast(1)
    else -> w
}

fun searchItems(items: List<Usda.Item>, query: String, limit: Int): List<FoodInfo> {
    val q = tokens(query)
    if (q.isEmpty()) return emptyList()
    return items.mapNotNull { item -> score(item.words, q)?.let { (if (item.staple) it - 25 else it) to item } }
        .sortedWith(compareBy({ it.first }, { it.second.food.name.length }))
        .take(limit).map { it.second.food }
}

/** Lower is better; null when some query word is missing. Early, whole-word matches in short names win. */
fun score(words: List<String>, q: List<String>): Double? {
    var s = words.size * 1.0
    for (t in q) {
        val exact = words.indexOf(t)
        val at = if (exact >= 0) exact else words.indexOfFirst { it.startsWith(t) }
        if (at < 0) return null
        s += at * 1.5 + if (exact >= 0) 0.0 else 6.0
    }
    if (words[0] !in q && !words[0].startsWith(q[0])) s += 8
    if ("raw" in words) s -= 2
    if ("cooked" in words || "roasted" in words) s -= 2
    if (words[0] == "babyfood" && "baby" !in q && "babyfood" !in q) s += 30
    return s
}

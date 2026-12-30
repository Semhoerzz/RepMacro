package com.repmacro.app.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** Messages are written for the person using the app. */
class FoodLookupException(message: String) : Exception(message)

class OpenFoodFacts {
    /** Null when the product is not in the database, or has no nutrition facts yet. */
    suspend fun byBarcode(code: String): FoodInfo? {
        val body = get("$BASE/api/v2/product/${enc(code)}.json?fields=$FIELDS", notFoundIsNull = true)
            ?: return null
        val json = JSONObject(body)
        if (json.optInt("status") != 1) return null
        return json.optJSONObject("product")?.let(::parseProduct)
    }

    /** Blank when the product has no photo. */
    suspend fun photo(code: String): String {
        val body = get("$BASE/api/v2/product/${enc(code)}.json?fields=image_front_small_url", notFoundIsNull = true) ?: return ""
        return JSONObject(body).optJSONObject("product")?.photo().orEmpty()
    }

    suspend fun search(query: String): List<FoodInfo> {
        val q = enc(query.trim())
        // Search-a-licious is the current text search; the older endpoint covers its outages.
        val (body, key) = try {
            get("$SEARCH/search?q=$q&page_size=40&fields=$FIELDS")!! to "hits"
        } catch (e: FoodLookupException) {
            get("$BASE/cgi/search.pl?search_terms=$q&search_simple=1&action=process&json=1&page_size=40&fields=$FIELDS")!! to "products"
        }
        return withContext(Dispatchers.Default) { parseList(JSONObject(body).optJSONArray(key)) }
    }

    private suspend fun get(url: String, notFoundIsNull: Boolean = false): String? = withContext(Dispatchers.IO) {
        try {
            val c = URL(url).openConnection() as HttpURLConnection
            try {
                c.connectTimeout = 10_000
                c.readTimeout = 20_000
                c.setRequestProperty("User-Agent", USER_AGENT)
                c.setRequestProperty("Accept", "application/json")
                when (val status = c.responseCode) {
                    200 -> c.inputStream.bufferedReader().readText()
                    404 -> if (notFoundIsNull) null else throw FoodLookupException("Open Food Facts search is unavailable right now.")
                    429 -> throw FoodLookupException("Too many searches in a row. Wait a minute and try again.")
                    else -> throw FoodLookupException("Open Food Facts is having trouble (error $status). Try again shortly.")
                }
            } finally {
                c.disconnect()
            }
        } catch (e: IOException) {
            throw FoodLookupException("Couldn't reach Open Food Facts. Check your connection.")
        }
    }

    companion object {
        private const val BASE = "https://world.openfoodfacts.org"
        private const val SEARCH = "https://search.openfoodfacts.org"
        const val USER_AGENT = "RepMacro/1.05.1 (Android)"
        private const val FIELDS = "code,product_name,product_name_en,generic_name,brands,quantity," +
            "serving_size,serving_quantity,serving_quantity_unit,product_quantity,product_quantity_unit,nutriments,image_front_small_url"

        private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

        fun parseList(a: JSONArray?): List<FoodInfo> =
            if (a == null) emptyList()
            else (0 until a.length()).mapNotNull { a.optJSONObject(it)?.let(::parseProduct) }.distinctBy { it.code }

        fun parseProduct(p: JSONObject): FoodInfo? {
            val name = listOf("product_name", "product_name_en", "generic_name")
                .map { p.text(it) }.firstOrNull { it.isNotBlank() } ?: return null
            val n = p.optJSONObject("nutriments") ?: return null
            val servingSize = p.text("serving_size")
            val servingQty = p.number("serving_quantity")?.takeIf { it > 0 }
            val packQty = p.number("product_quantity")?.takeIf { it > 0 }
            val ml = "ml" in listOf(p.text("serving_quantity_unit"), p.text("product_quantity_unit")).map { it.lowercase() }

            // Some products only list values per serving.
            fun per100(key: String): Double? = n.number("${key}_100g")
                ?: servingQty?.let { q -> n.number("${key}_serving")?.let { it * 100 / q } }

            val protein = per100("proteins")
            val carbs = per100("carbohydrates")
            val fat = per100("fat")
            val kcal = per100("energy-kcal")
                ?: (per100("energy-kj") ?: per100("energy"))?.div(4.184)
                ?: if (protein != null && carbs != null && fat != null) protein * 4 + carbs * 4 + fat * 9 else null
            if (kcal == null) return null

            val portions = buildList {
                if (servingQty != null) {
                    // Labels like "1 pot (150 g)" already read as a unit; bare "15 g" does not.
                    val label = when {
                        servingSize.isBlank() -> "serving (${fmt(servingQty)} ${if (ml) "ml" else "g"})"
                        '(' in servingSize -> servingSize
                        else -> "serving ($servingSize)"
                    }
                    add(Portion(label, servingQty))
                }
                if (packQty != null && packQty != servingQty) {
                    add(Portion("whole pack (${fmt(packQty)} ${if (ml) "ml" else "g"})", packQty))
                }
            }
            return FoodInfo(
                name = name.trim(),
                // The search service prefixes brands with a language, as in "xx:Chobani".
                brand = p.text("brands").split(',').first().trim().replace(Regex("^[a-z]{2}:"), ""),
                source = Source.OFF,
                code = p.text("code"),
                base = if (ml) Base.ML else Base.GRAM,
                per100 = Nutrients(
                    kcal, protein ?: 0.0, carbs ?: 0.0, fat ?: 0.0,
                    per100("fiber"), per100("sugars"), per100("saturated-fat"),
                    (per100("sodium") ?: per100("salt")?.div(2.5))?.times(1000),
                ),
                portions = portions,
                image = p.photo(),
            )
        }

        private fun JSONObject.photo() = text("image_front_small_url").takeIf(Pictures::isProductPhoto).orEmpty()

        /** Fields arrive as a string, a number, or (from the search service) a list of strings. */
        private fun JSONObject.text(key: String): String = when (val v = opt(key)) {
            null, JSONObject.NULL -> ""
            is JSONArray -> if (v.length() > 0) v.optString(0) else ""
            else -> v.toString()
        }

        private fun JSONObject.number(key: String): Double? = when (val v = opt(key)) {
            is Number -> v.toDouble()
            is String -> v.toDoubleOrNull()
            else -> null
        }?.takeIf { it.isFinite() && it >= 0 }
    }
}

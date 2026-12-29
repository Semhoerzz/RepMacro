package com.macrolog.app

import com.macrolog.app.data.*
import com.macrolog.app.ui.amountText
import com.macrolog.app.ui.buildFood
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.time.LocalDate
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class LogicTest {
    private val usda = File("src/main/assets/usda.tsv").bufferedReader().use(::parseUsda)
    private fun top(q: String) = searchItems(usda, q, 40).map { it.name }

    @Test fun amounts() {
        assertEquals(1.5, parseAmount("1.5")!!, 0.0)
        assertEquals(1.5, parseAmount("1,5")!!, 0.0)
        assertEquals(0.5, parseAmount("1/2")!!, 0.0)
        assertEquals(1.25, parseAmount(" 1 1/4 ")!!, 0.0)
        listOf("", "0", "abc", "1/0", "1 2", "-3", "1/2 1", "/", "1..2", "NaN", "1e99").forEach { assertNull(it, parseAmount(it)) }
    }

    @Test fun formatting() {
        assertEquals("2 × 1 cup", amountText(2.0, "1 cup"))
        assertEquals("150 g", amountText(150.0, "g"))
        assertEquals("1 large", amountText(1.0, "1 large"))
        assertEquals("28.35", fmt(28.349523))
        assertEquals("9.5", fmtG(9.51))
        assertEquals("0", fmtG(0.0))
        assertEquals("10", fmtG(9.99).removeSuffix(".0"))
    }

    @Test fun usdaPortionMath() {
        val egg = searchItems(usda, "egg whole raw fresh", 5).first { it.code == "01123" }
        val large = egg.units.first { it.label == "1 large" }
        val n = egg.per100 * (2 * large.size / 100)
        assertEquals(143.0, n.kcal, 0.01)   // two 50 g eggs = 100 g
        assertEquals(12.56, n.protein, 0.01)
        assertTrue(egg.units.any { it.label == "oz" })
        assertFalse(egg.units.any { it.label == "ml" })
    }

    @Test fun usdaSearchFindsEverydayFoods() {
        listOf("eggs", "banana", "chicken breast", "white rice", "oats", "milk", "broccoli", "salmon", "potatoes", "almonds", "olive oil", "apple").forEach {
            val r = top(it)
            println("$it -> ${r.take(4)}")
            assertTrue(it, r.isNotEmpty())
        }
        assertEquals("Bananas, raw", top("banana").first())
        assertTrue(top("chicken breast").first().contains("meat only"))
        assertTrue(top("milk").first().contains("milkfat"))
        assertTrue(top("salmon").first().startsWith("Fish, salmon, Atlantic"))
        assertEquals("Nuts, almonds", top("almonds").first())
        assertTrue(top("egg").first().startsWith("Egg, w"))
        assertTrue(top("zzzz").isEmpty())
        assertTrue(top("  ").isEmpty())
    }

    @Test fun offProduct() {
        val f = OpenFoodFacts.parseProduct(JSONObject("""{"code":"3017620422003","product_name":"Nutella","brands":"Ferrero, Nutella",
            "serving_size":"15 g","serving_quantity":"15","serving_quantity_unit":"g","product_quantity":400,"product_quantity_unit":"g",
            "nutriments":{"energy-kcal_100g":539,"proteins_100g":6.3,"carbohydrates_100g":57.5,"fat_100g":30.9,"sugars_100g":"56.3","salt_100g":0.107}}"""))!!
        assertEquals("Ferrero", f.brand)
        assertEquals(Base.GRAM, f.base)
        assertEquals(80.85, (f.per100 * 0.15).kcal, 0.001)
        assertEquals(42.8, f.per100.sodiumMg!!, 0.001)
        assertNull(f.per100.fiber)
        assertEquals(listOf(Portion("serving (15 g)", 15.0), Portion("whole pack (400 g)", 400.0)), f.portions)
    }

    @Test fun offFallbacks() {
        val kj = OpenFoodFacts.parseProduct(JSONObject("""{"code":"1","product_name":"Juice","brands":["Acme"],"product_quantity":"1000","product_quantity_unit":"ml","nutriments":{"energy_100g":418.4}}"""))!!
        assertEquals(100.0, kj.per100.kcal, 0.001)
        assertEquals(Base.ML, kj.base)
        assertEquals("Acme", kj.brand)
        val perServing = OpenFoodFacts.parseProduct(JSONObject("""{"product_name":"Bar","serving_quantity":50,"nutriments":{"energy-kcal_serving":200,"proteins_serving":10}}"""))!!
        assertEquals(400.0, perServing.per100.kcal, 0.001)
        assertEquals(20.0, perServing.per100.protein, 0.001)
        assertNull(OpenFoodFacts.parseProduct(JSONObject("""{"product_name":"Mystery","nutriments":{}}""")))
        assertNull(OpenFoodFacts.parseProduct(JSONObject("""{"product_name":"","nutriments":{"energy-kcal_100g":1}}""")))
    }

    @Test fun customFoods() {
        val v = Nutrients(200.0, 10.0, 20.0, 5.0)
        val weighed = buildFood("Bar", "", "", true, Base.GRAM, 40.0, v)
        assertEquals(500.0, weighed.per100.kcal, 0.001)
        assertEquals("serving (40 g)", weighed.units.first().label)
        val unweighed = buildFood("Soup", "", "", true, Base.GRAM, null, v)
        assertEquals(listOf(Portion("serving", 100.0)), unweighed.units)
        assertEquals(200.0, (unweighed.per100 * 1.0).kcal, 0.001)
    }

    @Test fun eatenTimes() {
        val z = ZoneId.of("Europe/London")
        val d = LocalDate.of(2026, 3, 10)
        val nine = d.atTime(9, 5).atZone(z).toInstant()
        assertEquals(nine.toEpochMilli(), eatenAt(d, Meal.BREAKFAST, nine, z))
        assertEquals("dinner planned in the morning is not in the future", nine.toEpochMilli(), eatenAt(d, Meal.DINNER, nine, z))
        assertEquals(d.minusDays(1).atTime(19, 0).atZone(z).toInstant().toEpochMilli(), eatenAt(d.minusDays(1), Meal.DINNER, nine, z))
    }

    @Test fun portionsSurviveStorage() {
        val c = Converters()
        val p = listOf(Portion("1 cup", 240.0), Portion("serving (2 | 3)", 30.5))
        assertEquals(listOf(p[0], Portion("serving (2 / 3)", 30.5)), c.portions(c.portions(p)))
        assertEquals(emptyList<Portion>(), c.portions(c.portions(emptyList())))
    }

    /** Responses recorded from the live services, December 2026. */
    @Test fun liveSearchResponses() {
        for ((file, key) in listOf("search.json" to "hits", "cgi.json" to "products")) {
            val a = JSONObject(javaClass.getResource("/$file")!!.readText()).getJSONArray(key)
            val r = OpenFoodFacts.parseList(a)
            println("$file: ${r.size} of ${a.length()} usable")
            r.take(8).forEach { println("  ${it.name} | ${it.brand} | ${it.per100.kcal} | ${it.portions}") }
            assertTrue(r.size > a.length() / 2)
            assertTrue(r.none { it.brand.contains(Regex("^[a-z]{2}:")) })
        }
    }
}

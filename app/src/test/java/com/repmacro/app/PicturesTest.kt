package com.repmacro.app

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.repmacro.app.data.*
import com.repmacro.app.health.Health
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream
import java.io.File
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PicturesTest {
    private val ctx = ApplicationProvider.getApplicationContext<android.app.Application>()
    private val foods = Usda.FILES.flatMap { File("src/main/assets/$it").bufferedReader().use(::parseUsda) }
    private val address = "https://images.openfoodfacts.org/images/products/301/762/401/0701/front_en.100.200.jpg"
    private val jpeg = ByteArrayOutputStream().also { Bitmap.createBitmap(20, 30, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.JPEG, 80, it) }.toByteArray()
    private fun find(q: String) = searchItems(foods, q, 40)

    @Test fun everyPictureIsThereAndCredited() = runTest {
        val pictures = Pictures(ctx) { throw AssertionError("no download needed") }
        val used = foods.mapNotNull { it.food.image }.filter { it.isNotEmpty() }.toSet()
        assertTrue("${used.size}", used.size > 450)
        assertTrue("most foods have one", foods.count { it.food.image != "" } > foods.size * .8)
        val list = File("src/main/assets/licenses/food-pictures.txt").readText()
        for (image in used) {
            val b = BitmapFactory.decodeFile("src/main/assets/food/${image.removePrefix("food:")}.webp")
            assertEquals(image, 200 to 200, b?.let { it.width to it.height })
            val c = pictures.credit(image)
            assertTrue(image, c != null && c.author.isNotBlank() && c.terms.isNotBlank() && c.author in list)
        }
        assertEquals("nothing extra", used.size, File("src/main/assets/food").list()!!.size)
        assertNotNull(pictures.load("food:banana"))
        assertNull(pictures.load("food:nothing")); assertNull(pictures.load("")); assertNull(pictures.load(null)); assertNull(pictures.credit(null))
    }

    @Test fun picturesFitTheFood() {
        fun of(name: String) = foods.first { it.food.name == name }.food.image
        mapOf(
            "Bananas, raw" to "banana", "Cheeseburger" to "cheeseburger", "Strawberries, raw" to "strawberry", "Pineapple juice, canned or bottled, unsweetened, without added ascorbic acid" to "pineapple-juice",
            "Goat milk" to "milk", "Oat milk" to "oat-milk", "Edamame, frozen, prepared" to "edamame", "Egg, whole, raw, fresh" to "egg", "Olive oil" to "olive-oil",
        ).forEach { (name, picture) -> assertEquals(name, "food:$picture", of(name)) }
        assertEquals("", foods.first { it.food.name.startsWith("Waterchestnuts") }.food.image)
        assertTrue(foods.filter { it.food.name.startsWith("Babyfood") }.all { it.food.image == "" })
    }

    @Test fun dishesCanBeFound() {
        for (q in listOf("pizza", "burrito", "cheeseburger", "lasagna", "chicken curry", "pad thai", "sushi", "latte", "falafel", "tiramisu", "fried rice", "ramen", "french fries", "pancakes")) {
            val top = find(q).take(5)
            println("$q -> ${top.map { it.name }}")
            assertTrue(q, top.any { tokens(q).all { w -> tokens(it.name).any { t -> t.startsWith(w) } } } && top.any { it.image != "" && it.portions.isNotEmpty() })
        }
        assertEquals("basic foods still come first", "Bananas, raw", find("banana").first().name)
        assertTrue(find("milk").first().name.contains("milkfat"))
        assertEquals("each number is used once", foods.size, foods.map { it.food.code }.toSet().size)
    }

    @Test fun productPhotosAreKept() = runTest {
        var asked = 0
        val get = { a: String -> assertEquals(address, a); asked++; jpeg }
        assertEquals(20, Pictures(ctx, get).load(address)!!.width)
        assertEquals("from the cache after a restart", 30, Pictures(ctx, get).load(address)!!.height)
        assertEquals(1, asked)
        assertEquals("CC BY-SA 3.0", Pictures(ctx).credit(address)!!.terms)
        assertTrue(Pictures.large(address)!!.endsWith("front_en.100.400.jpg"))
    }

    @Test fun onlyTheOpenFoodFactsPictureServerIsAsked() = runTest {
        val pictures = Pictures(ctx) { throw AssertionError("asked for $it") }
        for (a in listOf("https://example.com/images/products/a.jpg", "http://images.openfoodfacts.org/images/products/a.jpg", "https://images.openfoodfacts.org.example.com/images/products/a.jpg", "file:///data/a.jpg")) assertNull(a, pictures.load(a))
    }

    @Test fun missingAndBrokenPhotosAreNoProblem() = runTest {
        assertNull(Pictures(ctx) { null }.load(address))
        assertNull(Pictures(ctx) { throw java.io.IOException() }.load(address))
        assertNull(Pictures(ctx) { byteArrayOf(1, 2, 3) }.load(address))
        assertNotNull("tried again later", Pictures(ctx) { jpeg }.load(address))
    }

    @Test fun productsBringTheirPhoto() {
        fun product(photo: String) = OpenFoodFacts.parseProduct(JSONObject("""{"code":"1","product_name":"A","nutriments":{"energy-kcal_100g":5}$photo}"""))!!.image
        assertEquals(address, product(""","image_front_small_url":"$address""""))
        assertEquals("", product(""))
        assertEquals("", product(""","image_front_small_url":"https://example.com/a.jpg""""))
    }

    @Test fun olderFoodsGetTheirPicture() = runTest {
        val db = Room.inMemoryDatabaseBuilder(ctx, MacroDb::class.java).build()
        val repo = Repo(db.dao(), db.training(), db.body(), Usda(ctx), OpenFoodFacts(), Health(ctx), SettingsStore(ctx))
        fun old(code: String, source: Source) = Food(info = FoodInfo(code, source = source, code = code, per100 = Nutrients(90.0)))
        for (f in listOf(old("09040", Source.USDA), old("99999", Source.USDA), old("", Source.CUSTOM))) repo.log(f, 1.0, Portion("g", 1.0), Meal.LUNCH, LocalDate.now())
        val before = db.dao().allOn(LocalDate.now())
        repo.addMissingPictures()
        assertEquals(mapOf("09040" to "food:banana", "99999" to "", "" to null), db.dao().allFoods().associate { it.info.code to it.info.image })
        val after = db.dao().entriesOn(LocalDate.now()).first()
        assertEquals("food:banana", after.first { it.info.code == "09040" }.info.image)
        assertEquals("nothing else changed", before, after.map { it.copy(info = it.info.copy(image = null)) })
        assertTrue(db.dao().withoutPicture().isEmpty())
        db.close()
    }
}

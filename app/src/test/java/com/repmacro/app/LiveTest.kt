package com.repmacro.app

import androidx.test.core.app.ApplicationProvider
import com.repmacro.app.data.OpenFoodFacts
import com.repmacro.app.data.Pictures
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Talks to the real service. Skipped unless LIVE=1, so ordinary builds never depend on the network. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
@org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
class LiveTest {
    @Test fun lookups() = runBlocking {
        assumeTrue(System.getenv("LIVE") == "1")
        val off = OpenFoodFacts()
        val p = off.byBarcode("3017620422003")!!
        println("LIVE $p")
        assertTrue(p.per100.kcal in 500.0..580.0)
        val pictures = Pictures(ApplicationProvider.getApplicationContext())
        for (a in listOf(p.image, Pictures.large(p.image), off.photo("3017620422003"))) println("LIVE photo $a ${pictures.load(a)!!.let { "${it.width}x${it.height}" }}")
        assertNull(off.byBarcode("00000000000017"))
        val r = off.search("skyr natural")
        assertTrue("photos in search results", r.count { !it.image.isNullOrEmpty() } > r.size / 3)
        println("LIVE search ${r.size}: ${r.take(5).map { it.name + " / " + it.brand }}")
        assertTrue(r.isNotEmpty())
    }

    @Test fun wikipedia(): Unit = kotlinx.coroutines.runBlocking {
        org.junit.Assume.assumeTrue(System.getenv("LIVE") != null)
        val a = try { com.repmacro.app.ai.Wikipedia().find("creatine kidney") } catch (e: java.io.IOException) {
            // Computers that share an address with many others are often turned away.
            org.junit.Assume.assumeFalse(e.message == "Status 429"); throw e
        }
        a.forEach { println(it) }
        org.junit.Assert.assertTrue(a.first().title, a.first().text.length in 100..2300 && a.any { "kidney" in it.text.lowercase() })
    }
}

package com.repmacro.app

import com.repmacro.app.data.OpenFoodFacts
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
class LiveTest {
    @Test fun lookups() = runBlocking {
        assumeTrue(System.getenv("LIVE") == "1")
        val off = OpenFoodFacts()
        val p = off.byBarcode("3017620422003")!!
        println("LIVE $p")
        assertTrue(p.per100.kcal in 500.0..580.0)
        assertNull(off.byBarcode("00000000000017"))
        val r = off.search("skyr natural")
        println("LIVE search ${r.size}: ${r.take(5).map { it.name + " / " + it.brand }}")
        assertTrue(r.isNotEmpty())
    }
}

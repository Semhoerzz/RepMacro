package com.repmacro.app

import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.test.*
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.repmacro.app.data.*
import com.repmacro.app.ui.*
import org.junit.Assert.*
import org.junit.Test
import java.io.File

@OptIn(ExperimentalTestApi::class)
class WallTest : Driver() {
    private val look get() = app.repo.settings.prefs.value.look
    private fun waitFor(what: () -> Boolean) = rule.waitUntil(10_000) { rule.waitForIdle(); org.robolectric.shadows.ShadowLooper.idleMainLooper(); what() }
    private fun picture(name: String, paint: (Int, Int) -> Int): Uri {
        val b = Bitmap.createBitmap(270, 480, Bitmap.Config.ARGB_8888); for (x in 0 until 270) for (y in 0 until 480) b.setPixel(x, y, paint(x, y))
        return Uri.fromFile(File(app.cacheDir, "$name.png").apply { outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } })
    }
    private fun ink(dark: Boolean, wall: Wall) = Look(if (dark) Background.DARK else Background.LIGHT, wall = wall).let { schemeFor(it, dark, plainAccent(it.theme, dark)) }

    /** Small grey words sit right on it, on many pages. */
    @Test fun wordsStayReadable() {
        val bad = mutableListOf<String>()
        for (wall in Wall.entries.drop(3)) for (dark in listOf(true, false)) {
            val image = ImageBitmap(206, 446); val grey = ink(dark, wall).onSurfaceVariant
            CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(image), Size(206f, 446f)) { scene(wall, dark) }
            val px = image.toPixelMap(); val all = (0 until 206 step 2).flatMap { x -> (0 until 446 step 2).map { y -> px[x, y] } }
            assertTrue("$wall is painted", all.toSet().size > 5 && all.all { it.alpha == 1f })
            val hard = all.count { contrast(it, grey) < READABLE } * 100.0 / all.size
            // The stars themselves are single dots.
            if (hard > if (wall == Wall.STARS) 1.0 else 0.0) bad += "$wall ${if (dark) "dark" else "light"} $hard% worst ${all.minOf { contrast(it, grey) }}"
        }
        assertEquals("", bad.joinToString("\n"))
    }

    @Test fun picturesAreDimmedAsNeeded() {
        fun flat(c: Int) = Bitmap.createBitmap(100, 200, Bitmap.Config.ARGB_8888).apply { eraseColor(c) }
        for (dark in listOf(true, false)) {
            val s = ink(dark, Wall.OWN)
            fun veil(c: Int) = veilFor(flat(c), s.background, s.onSurfaceVariant)
            val white = veil(android.graphics.Color.WHITE); val black = veil(android.graphics.Color.BLACK)
            assertTrue("$dark: $white $black", if (dark) black < .25f && white in .5f.. .85f else white < .25f && black in .5f.. .9f)
            for (c in listOf(android.graphics.Color.WHITE, android.graphics.Color.BLACK, android.graphics.Color.RED, android.graphics.Color.GRAY)) assertTrue(contrast(lerp(Color(c), s.background, veil(c)), s.onSurfaceVariant) >= READABLE)
        }
    }

    @Test fun choose() {
        seed(); tab("Settings"); see("Daily goals"); rule.onNode(hasText("Appearance") and hasClickAction()).performScrollTo().performClick(); see("Menu button"); see("Aurora")
        val vm = androidx.lifecycle.ViewModelProvider(rule.activity)[AppViewModel::class.java]
        for (w in Wall.entries.drop(3)) { rule.onNodeWithText(w.label).performScrollTo().performClick(); waitFor { look.wall == w }; shot("wall-${w.name}") }
        // Its own picture, next to the one on the You tab.
        val gym = picture("gym") { x, y -> android.graphics.Color.rgb(255, 200 - y / 4, x / 2) }; val beach = picture("beach") { _, y -> if (y < 240) android.graphics.Color.rgb(90, 180, 250) else android.graphics.Color.rgb(250, 230, 170) }
        rule.runOnUiThread { vm.setPicture(Picture.BACKGROUND, beach) }; waitFor { app.repo.settings.prefs.value.me.backgroundPicture != null }
        rule.runOnUiThread { vm.setPicture(Picture.WALL, gym) }; waitFor { look.wall == Wall.OWN && look.wallPicture != null }
        val own = look.wallPicture!!; assertNotEquals(own, app.repo.settings.prefs.value.me.backgroundPicture)
        see("dimmed just enough"); waitFor { File(app.filesDir, "profile").list()!!.size == 2 }; Thread.sleep(300); rule.waitForIdle(); shot("wall-own")
        assertEquals("after a restart", look, SettingsStore(app).prefs.value.look)
        // The other way around: the one of the You tab for the whole app. The own picture is kept.
        rule.onNodeWithText("Same as You tab").performScrollTo().performClick(); waitFor { look.wall == Wall.PROFILE }; see("Follows the background"); assertEquals(own, look.wallPicture); Thread.sleep(300); rule.waitForIdle(); shot("wall-profile")
        rule.onNodeWithText("Your picture").performScrollTo().performClick(); waitFor { look.wall == Wall.OWN }
        rule.onNodeWithText("Remove").performScrollTo().performClick(); waitFor { look.wall == Wall.NONE && look.wallPicture == null && File(app.filesDir, "profile").list()!!.size == 1 }
        assertNotNull(app.repo.settings.prefs.value.me.backgroundPicture)
        rule.onNodeWithContentDescription("Back").performClick(); see("Daily goals")
        // On real pages, with words right on it.
        for ((name, l) in listOf("dark" to Look(wall = Wall.MOUNTAINS), "light" to Look(Background.LIGHT, wall = Wall.FOREST), "one" to Look(wall = Wall.AURORA).with(Theme.ONE_UI), "oled" to Look(theme = Theme.OLED, wall = Wall.STARS))) {
            app.repo.settings.update { it.copy(look = l) }; tab("Dashboard"); see("Weekly nutrition"); shot("wall-$name-dash")
            tab("Food"); see("kcal left"); rule.onAllNodes(hasScrollToNodeAction())[0].performScrollToNode(hasContentDescription("Add to breakfast")); rule.onNodeWithContentDescription("Add to breakfast").performClick(); see("Starred and recent"); shot("wall-$name-search")
            rule.onNodeWithContentDescription("Back").performClick(); see("kcal left"); rule.waitForIdle()
        }
    }
}

package com.repmacro.app

import android.net.Uri
import androidx.compose.ui.test.*
import com.repmacro.app.data.*
import org.junit.Assert.*
import org.junit.Test
import org.robolectric.annotation.Config
import java.io.File

@OptIn(ExperimentalTestApi::class)
class FontTest : Driver() {
    override fun prepare() { super.prepare(); org.robolectric.Shadows.shadowOf(app).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS) }
    private val look get() = app.repo.settings.prefs.value.look
    private fun vm() = androidx.lifecycle.ViewModelProvider(rule.activity)[AppViewModel::class.java]
    private fun picked(name: String, bytes: ByteArray) = File(app.cacheDir, name).apply { writeBytes(bytes) }.let(Uri::fromFile)
    private fun asset(name: String) = app.assets.open("fonts/$name.ttf").use { it.readBytes() }
    private fun static() = javaClass.getResource("/static.ttf")!!.readBytes()
    private fun appearance() {
        tab("Settings"); see("Personalize"); rule.onNode(hasText("Appearance") and hasClickAction()).performScrollTo().performClick(); see("Graph colors")
    }

    @Test fun addUseAndRemove() {
        appearance()
        rule.runOnUiThread { vm().addFont(picked("My_Hand.ttf", static())) }; see("Now using My Hand")
        val mine = look.ownFonts.single(); assertEquals(mine.file, look.font); assertFalse(Fonts.hasWeights(Fonts.file(app, mine.file)))
        rule.runOnUiThread { vm().addFont(picked("Wide.ttf", asset("lexend"))) }; see("Now using Wide")
        assertTrue(Fonts.hasWeights(Fonts.file(app, look.font)))
        rule.mainClock.advanceTimeBy(10_000); rule.onNodeWithText("My Hand").performScrollTo().performClick(); assertEquals(mine.file, look.font); shot("font-own")
        // Broken files change nothing and leave nothing behind.
        for (b in listOf("not a font".toByteArray(), ByteArray(0), static().copyOf(300))) {
            val before = look; val files = Fonts.dir(app).list()!!.size
            rule.runOnUiThread { vm().addFont(picked("bad.ttf", b)) }; see("isn't a font Android can use")
            assertEquals(before, look); assertEquals(files, Fonts.dir(app).list()!!.size)
            rule.mainClock.advanceTimeBy(10_000)
        }
        assertEquals("kept after a restart", look, SettingsStore(app).prefs.value.look)
        rule.onNodeWithContentDescription("Remove My Hand").performScrollTo().performClick(); see("Removed My Hand")
        assertEquals(AppFont.DM_SANS.name, look.font); assertFalse(Fonts.file(app, mine.file).exists())
        // A font that went missing, as after moving to a new phone.
        app.repo.settings.update { it.copy(look = it.look.copy(font = it.look.ownFonts.single().file)) }
        Fonts.file(app, look.font).delete()
        assertEquals(Look(), SettingsStore(app).prefs.value.look)
        rule.activityRule.scenario.recreate(); see("Appearance")
    }

    @Test @Config(qualifiers = "w360dp-h740dp") fun everyFont() = fonts("f")
    @Test @Config(qualifiers = "w320dp-h640dp", fontScale = 1.3f) fun everyFontSmall() = fonts("fs")
    private fun fonts(name: String) {
        seed()
        app.repo.settings.update { p -> p.copy(modules = listOf(Module(1, Widget.TODAY), Module(2, Widget.LAST_WORKOUT)) + p.modules) }
        AppFont.entries.forEach { f ->
            app.repo.settings.update { it.copy(look = it.look.copy(font = f.name)) }
            tab("Dashboard"); see("Weekly nutrition"); see("Pull day"); shot("$name-${f.name}-dash")
        }
        tab("Workout"); see("Building up"); scrollTo("Repeat"); tap("Repeat"); see("0 sets done"); app.repo.settings.update { it.copy(look = it.look.copy(font = "LEXEND")) }; shot("$name-session")
    }

    /** Bold has to be bolder in every built-in font. */
    @Test fun everyWeightIsReal() {
        val resolver = androidx.compose.ui.text.font.createFontFamilyResolver(app)
        fun width(f: AppFont, w: Int): Float {
            val t = resolver.resolve(com.repmacro.app.ui.familyFor(app, f.name), androidx.compose.ui.text.font.FontWeight(w)).value as android.graphics.Typeface
            return android.graphics.Paint().apply { textSize = 100f; typeface = t }.measureText("Weekly nutrition")
        }
        // These don't get wider at every step.
        val own = AppFont.entries - setOf(AppFont.PHONE, AppFont.MAYONICE, AppFont.ALTE_HAAS, AppFont.WALKWAY)
        val widths = listOf(600, 400, 700, 500).associateWith { w -> own.associateWith { width(it, w) } }
        for (f in own) for ((a, b) in listOf(400, 500, 600, 700).zipWithNext()) assertTrue("$f $a ${widths[a]!![f]} $b ${widths[b]!![f]}", widths[a]!![f]!! < widths[b]!![f]!!)
        assertTrue(width(AppFont.ALTE_HAAS, 400) < width(AppFont.ALTE_HAAS, 600))
        assertEquals("all different", own.size, own.map { widths[400]!![it] }.toSet().size)
    }

    /** A missing file would silently show another font. */
    @Test fun everyFontIsItself() {
        val resolver = androidx.compose.ui.text.font.createFontFamilyResolver(app)
        val looks = AppFont.entries.associateWith { f ->
            listOf(400, 500, 600, 700).map { w ->
                val t = resolver.resolve(com.repmacro.app.ui.familyFor(app, f.name), androidx.compose.ui.text.font.FontWeight(w)).value as android.graphics.Typeface
                val b = android.graphics.Bitmap.createBitmap(500, 120, android.graphics.Bitmap.Config.ARGB_8888)
                android.graphics.Canvas(b).drawText("Reminders 108", 5f, 80f, android.graphics.Paint().apply { textSize = 60f; typeface = t; color = -1 })
                java.nio.ByteBuffer.allocate(b.byteCount).also(b::copyPixelsToBuffer).array().contentHashCode()
            }
        }
        assertEquals("every font looks different", AppFont.entries.size, looks.values.map { it[0] }.toSet().size)
        for (f in listOf(AppFont.WALKWAY, AppFont.ALTE_HAAS, AppFont.MAYONICE)) assertNotEquals("$f bold", looks.getValue(f)[0], looks.getValue(f)[2])
    }

    @Test fun reminderIsTicked() {
        see("Weekly nutrition"); rule.onNodeWithContentDescription("Reminders").performClick(); see("Evening summary")
        val s = rule.onNodeWithContentDescription("Lunch reminder")
        s.assertIsOff(); shot("sw-0")
        rule.mainClock.autoAdvance = false
        s.performClick(); rule.mainClock.advanceTimeByFrame()
        for (i in 1..5) { rule.mainClock.advanceTimeBy(64); shot("sw-$i") }
        rule.mainClock.autoAdvance = true
        s.assertIsOn(); rule.onNodeWithContentDescription("Dinner reminder").performClick().assertIsOn().performClick().assertIsOff()
    }

    @Test fun ticksStayGreen() {
        fun done(l: Look, dark: Boolean) = com.repmacro.app.ui.paletteFor(l, dark).done
        val pink = Look(colors = Look().colors + (Role.CARBS to Swatch.PINK))
        for (dark in listOf(true, false)) { assertEquals(done(Look(), dark), done(pink, dark)); assertEquals("as it was for sets", com.repmacro.app.ui.paletteFor(Look(), dark).carbs, done(Look(), dark)) }
    }

    @Test fun outlines() {
        appearance(); shot("ol-off"); rule.onNodeWithText("Outlines").performClick(); assertTrue(look.outlines); shot("ol-dark")
        rule.onNodeWithText("Light").performClick(); shot("ol-light")
        rule.onNodeWithText("Lexend").performScrollTo().performClick(); shot("ol-fonts")
        rule.onNodeWithContentDescription("Back").performClick(); rule.onNode(hasText("Units") and hasClickAction()).performScrollTo().performClick(); see("Fluid ounces"); shot("ol-units")
        rule.onNodeWithContentDescription("Back").performClick(); rule.onNode(hasText("Notifications") and hasClickAction()).performScrollTo().performClick(); see("Evening summary")
        rule.onNodeWithContentDescription("Workout reminder").performClick(); see("Training days"); shot("ol-reminders")
    }
}

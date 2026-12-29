package com.repmacro.app

import android.content.Intent
import androidx.compose.ui.test.*
import com.repmacro.app.data.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.IOException
import java.security.MessageDigest

@OptIn(ExperimentalTestApi::class)
class UpdateTest : Driver() {
    private val apk = ByteArray(300_000) { (it * 7).toByte() }
    private val sha = MessageDigest.getInstance("SHA-256").digest(apk).joinToString("") { "%02x".format(it) }
    private val asked = mutableListOf<String>()
    private fun json(code: Int = 9000, sha256: String = sha, file: String = "RepMacro-9.0.apk", size: Int = apk.size) =
        """{"versionCode":$code,"version":"9.0","apk":"$file","size":$size,"sha256":"$sha256","notes":["Water tracking","Faster search"]}"""
    private fun serve(latest: String, file: ByteArray = apk) {
        app.updater.fetch = { url -> asked += url.removePrefix(Updater.BASE); if (url.endsWith("latest.json")) latest.byteInputStream() else file.inputStream() }
    }
    private val s get() = app.updater.state.value
    override fun prepare() {
        // It remembers folders for as long as the process lives, and every test gets a new one.
        androidx.core.content.FileProvider::class.java.getDeclaredField("sCache").apply { isAccessible = true }.let { (it.get(null) as MutableMap<*, *>).clear() }
        serve(json()); super.prepare()
    }
    private fun installs(): Intent? = shadowOf(rule.activity).nextStartedActivity

    @Test fun fromTheDashboard() {
        see("RepMacro 9.0 is available"); see("Water tracking"); shot("update-dash")
        assertEquals(listOf("latest.json"), asked)
        rule.onNodeWithText("Update (0.3 MB)").performClick(); see("Install")
        val i = installs()!!
        assertEquals("application/vnd.android.package-archive", i.type); assertEquals("content", i.data!!.scheme)
        assertTrue(i.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
        assertArrayEquals(apk, app.contentResolver.openInputStream(i.data!!)!!.use { it.readBytes() })
        // Coming back after saying no doesn't download it again.
        rule.onNodeWithText("Install").performClick(); rule.waitUntil(5000) { rule.waitForIdle(); s.progress == null && shadowOf(rule.activity).peekNextStartedActivity() != null }
        assertEquals(listOf("latest.json", "RepMacro-9.0.apk"), asked)
    }

    @Test fun laterHidesItButSettingsKeepsIt() {
        see("RepMacro 9.0 is available"); rule.onNodeWithText("Later").performClick(); rule.waitForIdle()
        rule.onAllNodesWithText("RepMacro 9.0 is available").assertCountEquals(0)
        assertTrue("also after a restart", Updater(app).state.value.let { it.later && it.found?.version == "9.0" })
        tab("Settings"); rule.onNode(hasText("Version 9.0 is available") and hasClickAction()).performScrollTo().performClick()
        see("Water tracking"); see("Check automatically"); shot("update-page")
        rule.onNode(hasText("Check automatically", substring = true) and isToggleable()).performClick(); rule.waitForIdle()
        assertFalse(app.repo.settings.prefs.value.autoUpdate)
    }

    @Test @Config(qualifiers = "w320dp-h640dp", fontScale = 1.5f) fun small() { see("RepMacro 9.0 is available"); shot("update-small") }

    @Test fun damagedDownloadsAreRefused() {
        see("RepMacro 9.0 is available")
        for (bad in listOf(apk.copyOf(1000), apk + 1, apk.clone().also { it[5] = 0 })) {
            serve(json(), bad)
            assertNull(runBlocking { app.updater.get() }); assertEquals("The download was damaged. Try again.", s.problem); assertFalse(s.ready); assertNull(s.progress)
        }
        app.updater.fetch = { throw IOException() }
        assertNull(runBlocking { app.updater.get() }); see("Couldn't reach the update page")
        assertNull(installs())
        serve(json()); assertNotNull(runBlocking { app.updater.get() }); assertNull(s.problem)
    }

    @Test fun checks() = runBlocking {
        see("RepMacro 9.0 is available")
        app.updater.check(asked = false); assertEquals("once a day", 1, asked.size)
        // This version or an older one is not an update.
        for (c in listOf(BuildCode.now(app), 1)) { serve(json(c)); app.updater.check(asked = true); assertNull(s.found); assertTrue(s.checked) }
        // A page that can't be trusted changes nothing.
        for (bad in listOf("<html>", "{}", json(file = "../x.apk"), json(file = "https://x/y.apk"), json(sha256 = "abc"), json(size = 0))) {
            serve(bad); app.updater.check(asked = true); assertNull(bad, s.found); assertNotNull(bad, s.problem); assertFalse(s.checking)
        }
        app.updater.fetch = { throw IOException() }
        app.updater.check(asked = true); assertEquals("Couldn't reach the update page. Check your connection.", s.problem)
    }
}

private object BuildCode { fun now(app: App) = androidx.core.content.pm.PackageInfoCompat.getLongVersionCode(app.packageManager.getPackageInfo(app.packageName, 0)).toInt() }

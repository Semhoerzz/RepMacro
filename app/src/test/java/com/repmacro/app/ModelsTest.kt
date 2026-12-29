package com.repmacro.app

import android.app.ActivityManager
import android.app.DownloadManager
import androidx.compose.ui.test.*
import androidx.lifecycle.ViewModelProvider
import com.repmacro.app.ai.*
import com.repmacro.app.data.Helper
import org.junit.Assert.*
import org.junit.Test
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowBuild
import java.io.RandomAccessFile

/** Getting the model onto the phone, with a pretend download. */
@OptIn(ExperimentalTestApi::class)
class ModelsTest : Driver() {
    override fun prepare() {
        super.prepare()
        ShadowBuild.setSupportedAbis(arrayOf("arm64-v8a"))
        memory(7_600_000_000)
    }
    private fun memory(bytes: Long) = shadowOf(app.getSystemService(ActivityManager::class.java)).setMemoryInfo(ActivityManager.MemoryInfo().apply { totalMem = bytes })
    private val vm get() = ViewModelProvider(rule.activity)[AppViewModel::class.java]
    private val dm get() = shadowOf(app.getSystemService(DownloadManager::class.java))
    private val m = PhoneModel.GEMMA
    /** A file that long, without taking up the space. */
    private fun arrive() = RandomAccessFile(vm.chat.models.file(m)!!.also { it.parentFile!!.mkdirs() }, "rw").use { it.setLength(m.size) }
    private fun set(status: Int, sofar: Long = 0) = shadowOf(dm.getRequest(app.getSharedPreferences("models", 0).getLong("id", -1))).let { it.setStatus(status); it.setBytesSoFar(sofar) }
    /** The app looks every now and then, and the clock of a pretend phone only moves when it is told to. */
    private fun waitFor(ok: () -> Boolean) = rule.waitUntil(60_000) { shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(1)); rule.waitForIdle(); ok() }

    @Test fun downloadWaitCancelFail() {
        rule.runOnUiThread { vm.openAssistant() }; tap("Set it up"); see("Gemma 4 E2B, 2.6 GB"); shot("models")
        tap("Download"); see("Cancel")
        val r = shadowOf(dm.getRequest(app.getSharedPreferences("models", 0).getLong("id", -1)))
        assertEquals(m.url, r.uri.toString())
        set(DownloadManager.STATUS_RUNNING, m.size / 4); waitFor { vm.chat.models.state.value.progress == 0.25f }; see("25%"); shot("models-busy")
        tap("Cancel"); see("Download"); assertEquals(0, dm.requestCount)
        tap("Download"); see("Cancel"); set(DownloadManager.STATUS_FAILED); waitFor { vm.chat.models.state.value.busy == null }; see("The download didn't finish"); shot("models-failed"); assertEquals(0, dm.requestCount)
        assertNull(vm.chat.models.state.value.busy)
    }

    @Test fun damagedFileIsNotUsed() {
        rule.runOnUiThread { vm.open(Screen.AssistantSetup) }; tap("Download"); see("Cancel")
        arrive(); set(DownloadManager.STATUS_SUCCESSFUL, m.size)
        waitFor { vm.chat.models.state.value.problem != null }
        see("The download was damaged"); assertTrue(vm.chat.models.state.value.ready.isEmpty()); assertNull(app.repo.settings.prefs.value.helper)
    }

    @Test fun readyModelIsPickedAndRemoved() {
        arrive(); app.getSharedPreferences("models", 0).edit().putBoolean("ready_GEMMA", true).commit()
        assertEquals(setOf(m), Models(app).state.value.ready)
        rule.activityRule.scenario.onActivity { it.viewModelStore.clear() }
        rule.activityRule.scenario.recreate()
        rule.runOnUiThread { vm.openAssistant() }; see("Make me a push day")
        assertEquals(Helper.GEMMA, app.repo.settings.prefs.value.helper)
        rule.onNodeWithContentDescription("Assistant options").performClick(); see("In use"); shot("models-ready")
        tap("Remove from phone"); see("Download"); assertFalse(vm.chat.models.file(m)!!.exists())
    }

    @Test fun smallPhone() {
        memory(3_700_000_000)
        rule.runOnUiThread { vm.open(Screen.AssistantSetup) }; see("This phone doesn't have enough memory for it"); shot("models-small")
    }
}

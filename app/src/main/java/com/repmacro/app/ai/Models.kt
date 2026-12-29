package com.repmacro.app.ai

import android.app.ActivityManager
import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.Build
import androidx.core.content.edit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest

/** A model to download. The address names one exact version, and what arrives must match the checksum. */
enum class PhoneModel(val label: String, val detail: String, val url: String, val size: Long, val sha256: String, val memory: Long) {
    GEMMA("Gemma 4 E2B", "By Google. Runs best on phones from the last few years.", "https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm/resolve/6b78abd019e61a1ca4cbe3b212d2c9ce8ff38a94/gemma-4-E2B-it.litertlm", 2_588_147_712, "181938105e0eefd105961417e8da75903eacda102c4fce9ce90f50b97139a63c", 5_000_000_000);
    val file get() = name.lowercase() + ".litertlm"
}

/** [progress] is null unless something is being downloaded. */
data class ModelState(val ready: Set<PhoneModel> = emptySet(), val busy: PhoneModel? = null, val progress: Float? = null, val waiting: Boolean = false, val checking: Boolean = false, val problem: String? = null)

/**
 * The models on this phone. Android itself does the downloading, so it goes on while the app is closed and picks up where
 * it stopped when the connection drops.
 */
class Models(private val context: Context) {
    private val sp = context.getSharedPreferences("models", Context.MODE_PRIVATE)
    private val dm get() = context.getSystemService(DownloadManager::class.java)
    /** Left out of backups in res/xml: one model is a hundred times what a backup may hold. */
    private val dir: File? get() = context.getExternalFilesDir(DIR)
    private val watching = Mutex()
    private val _state = MutableStateFlow(ModelState(PhoneModel.entries.filter { sp.getBoolean("ready_${it.name}", false) && file(it)?.length() == it.size }.toSet()))
    val state: StateFlow<ModelState> = _state

    /** The library only comes for 64-bit ARM, which is nearly every phone. */
    val supported get() = "arm64-v8a" in Build.SUPPORTED_ABIS && dir != null
    fun fits(m: PhoneModel) = ActivityManager.MemoryInfo().also { context.getSystemService(ActivityManager::class.java).getMemoryInfo(it) }.totalMem >= m.memory
    fun file(m: PhoneModel): File? = dir?.let { File(it, m.file) }

    fun download(m: PhoneModel, onlyWifi: Boolean) {
        val to = file(m) ?: return
        if (_state.value.busy != null) return
        to.parentFile?.mkdirs()
        if (to.parentFile!!.usableSpace < m.size + 500_000_000) {
            _state.update { it.copy(problem = "Not enough space. ${m.label} needs ${size(m.size + 500_000_000)} free.") }
            return
        }
        to.delete()
        val id = try {
            dm.enqueue(DownloadManager.Request(Uri.parse(m.url)).setTitle(m.label).setDescription("RepMacro assistant").setAllowedOverMetered(!onlyWifi).setDestinationInExternalFilesDir(context, DIR, m.file))
        } catch (e: IllegalArgumentException) {
            // The phone's download service can be switched off in Android's settings.
            _state.update { it.copy(problem = "Android's download service is switched off on this phone.") }
            return
        }
        sp.edit { putLong("id", id); putString("busy", m.name); putBoolean("ready_${m.name}", false) }
        _state.update { it.copy(ready = it.ready - m, busy = m, progress = 0f, waiting = false, problem = null) }
    }

    fun cancel() {
        dm.remove(sp.getLong("id", -1))
        done()
        _state.update { it.copy(busy = null, progress = null, waiting = false, checking = false) }
    }
    fun remove(m: PhoneModel) {
        sp.edit { putBoolean("ready_${m.name}", false) }
        file(m)?.delete()
        _state.update { it.copy(ready = it.ready - m) }
    }
    private fun done() = sp.edit { remove("id"); remove("busy") }

    /** Follows a download until it's finished, also one that began before the app was last closed. */
    suspend fun watch() {
        if (!watching.tryLock()) return
        try {
            while (true) {
                val m = PhoneModel.entries.find { it.name == sp.getString("busy", null) } ?: return
                val id = sp.getLong("id", -1)
                val row = withContext(Dispatchers.IO) {
                    dm.query(DownloadManager.Query().setFilterById(id)).use { c ->
                        if (!c.moveToFirst()) null
                        else {
                            fun at(column: String) = c.getColumnIndexOrThrow(column)
                            Triple(c.getInt(at(DownloadManager.COLUMN_STATUS)), c.getInt(at(DownloadManager.COLUMN_REASON)), c.getLong(at(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR)))
                        }
                    }
                }
                // Cancelled in the meantime.
                if (sp.getLong("id", -1) != id) continue
                when (row?.first) {
                    null -> end("The download was stopped.")
                    DownloadManager.STATUS_FAILED -> { dm.remove(id); end(if (row.second == DownloadManager.ERROR_INSUFFICIENT_SPACE) "The phone ran out of space." else "The download didn't finish. Try again.") }
                    DownloadManager.STATUS_SUCCESSFUL -> {
                        _state.update { it.copy(busy = m, progress = 1f, waiting = false, checking = true) }
                        val good = withContext(Dispatchers.IO) { file(m)!!.let { it.length() == m.size && sha256(it) == m.sha256 } }
                        if (sp.getLong("id", -1) != id) continue
                        if (good) { sp.edit { putBoolean("ready_${m.name}", true) }; _state.update { it.copy(ready = it.ready + m) } } else dm.remove(id)
                        end(if (good) null else "The download was damaged. Try again.")
                    }
                    else -> _state.update { it.copy(busy = m, progress = (row!!.third.toFloat() / m.size).coerceIn(0f, 1f), waiting = row.first == DownloadManager.STATUS_PAUSED) }
                }
                delay(700)
            }
        } finally {
            watching.unlock()
        }
    }
    private fun end(problem: String?) {
        done()
        _state.update { it.copy(busy = null, progress = null, waiting = false, checking = false, problem = problem) }
    }

    private fun sha256(f: File): String {
        val d = MessageDigest.getInstance("SHA-256")
        f.inputStream().use { s -> val b = ByteArray(1024 * 1024); while (true) { val n = s.read(b); if (n < 0) break; d.update(b, 0, n) } }
        return d.digest().joinToString("") { "%02x".format(it) }
    }

    companion object {
        const val DIR = "models"
        fun size(bytes: Long) = String.format(java.util.Locale.getDefault(), "%.1f GB", bytes / 1e9)
    }
}

package com.macrolog.app.data

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import androidx.core.content.edit
import androidx.core.content.pm.PackageInfoCompat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/** What `latest.json` in the `downloads` branch says; `tools/release.py` writes it. */
data class Release(val code: Long, val version: String, val notes: List<String>, val apk: String, val sha256: String, val size: Long) {
    companion object {
        /** Throws when something is missing or wrong. */
        fun parse(text: String): Release {
            val o = JSONObject(text)
            val notes = o.optJSONArray("notes")
            return Release(
                o.getLong("versionCode"), o.getString("version"), (0 until (notes?.length() ?: 0)).map { notes!!.getString(it) },
                o.getString("apk").also { require(Regex("[A-Za-z0-9][A-Za-z0-9._-]*\\.apk").matches(it)) },
                o.getString("sha256").lowercase().also { require(Regex("[0-9a-f]{64}").matches(it)) },
                o.getLong("size").also { require(it in 1..MAX_SIZE) },
            )
        }
        private const val MAX_SIZE = 200_000_000L
    }
}

data class UpdateState(
    /** A version newer than this one. */
    val found: Release? = null,
    /** Hidden from the dashboard with Later. */
    val later: Boolean = false,
    val checking: Boolean = false,
    /** Between 0 and 1 while downloading. */
    val progress: Float? = null,
    /** Downloaded and checked, so only Android's own question is left. */
    val ready: Boolean = false,
    val problem: String? = null,
    /** The last check worked. */
    val checked: Boolean = false,
    val checkedAt: Long = 0,
)

/**
 * Looks for new versions in the `downloads` branch of the app's public repository. Android itself refuses an update that
 * isn't signed with the same key as the installed app.
 */
class Updater(private val context: Context) {
    /** Opens an address; replaced in tests. */
    var fetch: (String) -> InputStream = ::download
    private val sp = context.getSharedPreferences("updates", Context.MODE_PRIVATE)
    private val dir = File(context.cacheDir, "updates")
    private val info = context.packageManager.getPackageInfo(context.packageName, 0)
    private val code = PackageInfoCompat.getLongVersionCode(info)
    val version: String = info.versionName.orEmpty()

    private val _state = MutableStateFlow(sp.getString("latest", null).let { saved ->
        val r = saved?.let { runCatching { Release.parse(it) }.getOrNull() }?.takeIf { it.code > code }
        UpdateState(r, later = r != null && sp.getLong("later", 0) == r.code, checkedAt = sp.getLong("at", 0))
    })
    val state: StateFlow<UpdateState> = _state
    private fun set(change: UpdateState.() -> UpdateState) = _state.update(change)

    /** On its own this happens once a day at most, and stays quiet when it fails. */
    suspend fun check(asked: Boolean) {
        val s = _state.value
        val now = System.currentTimeMillis()
        if (s.checking || s.progress != null || (!asked && now - s.checkedAt in 0 until DAY)) return
        set { copy(checking = true, problem = null) }
        try {
            val (text, r) = withContext(Dispatchers.IO) { fetch(BASE + "latest.json").use { it.readBytes().decodeToString() }.let { it to Release.parse(it) } }
            val found = r.takeIf { it.code > code }
            sp.edit { putString("latest", text); putLong("at", now) }
            if (found == null) withContext(Dispatchers.IO) { dir.deleteRecursively() }
            set { copy(found = found, later = found != null && sp.getLong("later", 0) == found.code, ready = ready && found == this.found, checked = true, checkedAt = now) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Also counts as today's try, or every opening of the app would ask again.
            sp.edit { putLong("at", now) }
            set { copy(checked = false, checkedAt = now, problem = if (asked) problemWith(e, "The update page couldn't be read. Try again later.") else null) }
        } finally {
            set { copy(checking = false) }
        }
    }

    fun later() {
        val r = _state.value.found ?: return
        sp.edit { putLong("later", r.code) }
        set { copy(later = true) }
    }

    /** Downloads what [check] found, unless it is already here. Returns what opens Android's installer, or null if it didn't work. */
    suspend fun get(): Intent? {
        val r = _state.value.found ?: return null
        if (_state.value.progress != null) return null
        set { copy(progress = 0f, problem = null) }
        return try {
            val file = withContext(Dispatchers.IO) {
                File(dir, r.apk).also { if (!it.exists() || sha256(it) != r.sha256) save(r, it) }
            }
            set { copy(ready = true) }
            installer(file)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            set { copy(ready = false, problem = problemWith(e, "The download was damaged. Try again.")) }
            null
        } finally {
            set { copy(progress = null) }
        }
    }

    private fun save(r: Release, to: File) {
        dir.deleteRecursively()
        dir.mkdirs()
        val part = File(dir, "part")
        val digest = MessageDigest.getInstance("SHA-256")
        var done = 0L
        fetch(BASE + r.apk).use { from ->
            part.outputStream().use { out ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val n = from.read(buffer)
                    if (n < 0) break
                    done += n
                    require(done <= r.size)
                    out.write(buffer, 0, n); digest.update(buffer, 0, n)
                    set { copy(progress = done.toFloat() / r.size) }
                }
            }
        }
        require(done == r.size && hex(digest) == r.sha256)
        if (!part.renameTo(to)) throw IOException()
    }

    private fun installer(file: File) = Intent(Intent.ACTION_VIEW)
        .setDataAndType(FileProvider.getUriForFile(context, context.packageName + ".files", file), "application/vnd.android.package-archive")
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)

    private fun sha256(f: File): String {
        val d = MessageDigest.getInstance("SHA-256")
        f.inputStream().use { s -> val b = ByteArray(64 * 1024); while (true) { val n = s.read(b); if (n < 0) break; d.update(b, 0, n) } }
        return hex(d)
    }
    private fun hex(d: MessageDigest) = d.digest().joinToString("") { "%02x".format(it) }

    private fun problemWith(e: Exception, other: String) = when (e) {
        is FileNotFoundException -> "There's nothing to download right now. Try again later."
        is IOException -> "Couldn't reach the update page. Check your connection."
        else -> other
    }

    companion object {
        /**
         * The branch with the downloads. GitHub sends the name the repository had here on to its current one, also after
         * another rename, as long as nobody makes a new repository called macrosandgym on the same account.
         */
        const val BASE = "https://raw.githubusercontent.com/Semhoerzz/macrosandgym/downloads/"
        private const val DAY = 24 * 60 * 60 * 1000L

        private fun download(url: String): InputStream {
            val c = URL(url).openConnection() as HttpURLConnection
            c.connectTimeout = 10_000
            c.readTimeout = 20_000
            c.useCaches = false
            return when (c.responseCode) {
                200 -> c.inputStream
                404 -> { c.disconnect(); throw FileNotFoundException() }
                else -> { c.disconnect(); throw IOException() }
            }
        }
    }
}

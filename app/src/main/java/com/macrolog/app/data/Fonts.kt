package com.macrolog.app.data

import android.content.Context
import android.graphics.Typeface
import android.net.Uri
import android.provider.OpenableColumns
import java.io.File
import java.io.IOException

enum class AppFont(val label: String, val detail: String) {
    DM_SANS("DM Sans", "The original look"),
    ATKINSON("Atkinson Hyperlegible", "Made for people with low vision"),
    LEXEND("Lexend", "Wide and easy to read"),
    NUNITO("Nunito", "Soft and rounded"),
    SPACE_GROTESK("Space Grotesk", "Technical, with character"),
    LORA("Lora", "Classic, with serifs"),
    ALTE_HAAS("Alte Haas Grotesk", "Like an old printed poster"),
    WALKWAY("Walkway", "Thin and airy"),
    MAYONICE("Mayonice", "Handwritten with a brush"),
    PHONE("Phone's font", "Follows the font set in your phone's settings"),
}

/** A font file the user added: its name in [Fonts.dir], and what to call it. */
data class OwnFont(val file: String, val name: String)

class FontException(message: String) : Exception(message)

object Fonts {
    private const val MAX_BYTES = 30L * 1024 * 1024

    /** Kept out of phone backups: a few big fonts would use up the space the diary needs there. */
    fun dir(c: Context) = File(c.noBackupFilesDir, "fonts")
    fun file(c: Context, f: String) = File(dir(c), f)

    /** Whether Android can really draw with this file. */
    fun usable(f: File) = f.isFile && runCatching { Typeface.Builder(f).build() }.getOrNull() != null

    /** Copies a picked file into the app, so it keeps working after the original is moved or deleted. */
    fun add(c: Context, uri: Uri): OwnFont {
        val shown = runCatching {
            c.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null }
        }.getOrNull() ?: uri.lastPathSegment?.substringAfterLast('/')
        val name = shown?.substringBeforeLast('.')?.replace('_', ' ')?.trim()?.take(40)?.ifEmpty { null } ?: "My font"
        dir(c).mkdirs()
        val target = file(c, "${System.currentTimeMillis()}.font")
        try {
            val input = c.contentResolver.openInputStream(uri) ?: throw IOException("No data")
            input.use { from ->
                target.outputStream().use { to ->
                    val buffer = ByteArray(64 * 1024)
                    var sum = 0L
                    while (true) {
                        val n = from.read(buffer)
                        if (n < 0) break
                        sum += n
                        if (sum > MAX_BYTES) throw FontException("That file is too big to be used as a font.")
                        to.write(buffer, 0, n)
                    }
                }
            }
            if (!usable(target)) throw FontException("That isn't a font Android can use. Pick a .ttf or .otf file.")
        } catch (e: FontException) {
            target.delete(); throw e
        } catch (e: Exception) {
            target.delete(); throw FontException("Couldn't read that file. Try again.")
        }
        return OwnFont(target.name, name)
    }

    /** True when one file holds every weight (a "variable" font), so bold doesn't have to be imitated. */
    fun hasWeights(f: File): Boolean = runCatching { FontFile(f).use { it.hasWeights } }.getOrDefault(false)
}

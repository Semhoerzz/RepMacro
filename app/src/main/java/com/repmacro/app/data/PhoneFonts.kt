package com.repmacro.app.data

import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer

/** A font family that is installed on the phone: its files by weight. Stored as text in [Look.font], so using it needs no search. */
data class PhoneFont(val name: String, val files: Map<Int, String>) {
    val id: String get() = PREFIX + (listOf(name) + files.map { (w, f) -> "$w=$f" }).joinToString("|")
    val present: Boolean get() = files.values.all { File(it).isFile } && files.values.firstOrNull()?.let { Fonts.usable(File(it)) } == true

    companion object {
        private const val PREFIX = "phone|"
        fun parse(id: String): PhoneFont? {
            if (!id.startsWith(PREFIX)) return null
            val parts = id.removePrefix(PREFIX).split('|')
            val files = parts.drop(1).mapNotNull { p -> p.substringBefore('=').toIntOrNull()?.let { it to p.substringAfter('=') } }.toMap()
            return if (files.isEmpty()) null else PhoneFont(parts[0], files)
        }
    }
}

/** Finds the fonts that come with the phone and can write everything this app shows. */
object PhoneFonts {
    private val DIRS = listOf("/system/fonts", "/product/fonts", "/system_ext/fonts").map(::File)
    private const val NEEDED = "ABCXYZabcxyz0123456789.,%/()'+-"

    fun all(dirs: List<File> = DIRS): List<PhoneFont> =
        dirs.flatMap { it.listFiles().orEmpty().toList() }
            .filter { it.extension.lowercase() in setOf("ttf", "otf", "ttc") && '|' !in it.path && '=' !in it.path }
            .sortedBy { it.path }
            .mapNotNull { f -> runCatching { FontFile(f).use { x -> if (x.italic || !x.writes(NEEDED)) null else Triple(x.family ?: f.nameWithoutExtension, x.weight, f.path) } }.getOrNull() }
            .groupBy { it.first }
            .map { (name, files) -> PhoneFont(name.replace('|', ' '), files.reversed().associate { it.second to it.third }.toSortedMap()) }
            .filter { it.present }
            .sortedBy { it.name.lowercase() }
}

/** Reads the few parts of a TrueType or OpenType file that Android doesn't tell about. Throws on anything unexpected. */
class FontFile(file: File) : AutoCloseable {
    private val r = RandomAccessFile(file, "r")
    private val tables: Map<String, Pair<Long, Int>>

    init {
        try {
            fun u32() = r.readInt().toLong() and 0xFFFFFFFFL
            fun tag() = ByteArray(4).also(r::readFully).toString(Charsets.ISO_8859_1)
            // A collection holds several fonts; Android uses the first.
            if (tag() == "ttcf") { r.seek(12); r.seek(u32() + 4) }
            val n = r.readUnsignedShort()
            r.skipBytes(6)
            tables = List(n) { val t = tag(); u32(); t to (u32() to r.readInt()) }.toMap()
        } catch (e: Exception) {
            r.close(); throw e
        }
    }

    override fun close() = r.close()

    private fun table(tag: String): ByteBuffer? {
        val (at, size) = tables[tag] ?: return null
        require(size in 0..8_000_000 && at + size <= r.length())
        r.seek(at)
        return ByteBuffer.wrap(ByteArray(size).also(r::readFully))
    }
    private fun ByteBuffer.u16(i: Int) = getShort(i).toInt() and 0xFFFF

    /** True when one file holds every weight, so bold doesn't have to be imitated. */
    val hasWeights: Boolean by lazy {
        val t = table("fvar") ?: return@lazy false
        (0 until t.u16(8)).any { t.getInt(t.u16(4) + it * t.u16(10)) == 0x77676874 /* wght */ }
    }
    private val os2 by lazy { table("OS/2") }
    val weight: Int get() = os2?.u16(4)?.coerceIn(1, 1000) ?: 400
    val italic: Boolean get() = os2?.let { it.u16(62) and 0x201 != 0 } ?: false

    /** The family's name; the one that covers all weights if there is one. */
    val family: String? by lazy {
        val t = table("name") ?: return@lazy null
        val names = (0 until t.u16(2)).map { 6 + it * 12 }.mapNotNull { i ->
            val platform = t.u16(i); val language = t.u16(i + 4); val id = t.u16(i + 6)
            if (id != 1 && id != 16) return@mapNotNull null
            val english = platform == 3 && language == 0x409
            if (!english && !(platform == 1 && language == 0)) return@mapNotNull null
            val at = t.u16(4) + t.u16(i + 10)
            val text = String(t.array(), at, t.u16(i + 8), if (platform == 3) Charsets.UTF_16BE else Charsets.ISO_8859_1)
            Triple(id, english, text.trim())
        }
        names.filter { it.third.isNotEmpty() }.maxWithOrNull(compareBy({ it.first }, { it.second }))?.third
    }

    fun writes(text: String): Boolean {
        val t = table("cmap") ?: return false
        val maps = (0 until t.u16(2)).map { t.getInt(4 + it * 8 + 4) }.distinct()
        fun has(c: Int, m: Int): Boolean = when (t.u16(m)) {
            4 -> {
                val n = t.u16(m + 6) / 2
                val i = (0 until n).firstOrNull { t.u16(m + 14 + it * 2) >= c }
                i != null && t.u16(m + 16 + n * 2 + i * 2) <= c && run {
                    val delta = t.u16(m + 16 + n * 4 + i * 2)
                    val offset = m + 16 + n * 6 + i * 2
                    if (t.u16(offset) == 0) (c + delta) and 0xFFFF != 0
                    else t.u16(offset + t.u16(offset) + (c - t.u16(m + 16 + n * 2 + i * 2)) * 2) != 0
                }
            }
            12 -> (0 until t.getInt(m + 12)).any { val g = m + 16 + it * 12; c in t.getInt(g)..t.getInt(g + 4) }
            else -> false
        }
        return text.all { c -> maps.any { has(c.code, it) } }
    }
}

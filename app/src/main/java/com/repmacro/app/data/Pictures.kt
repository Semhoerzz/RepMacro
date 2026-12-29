package com.repmacro.app.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/** Who made one of the pictures that come with the app. */
data class PictureCredit(val author: String, val terms: String)

/**
 * Food pictures: the ones that come with the app ("food:apple") and product photos from Open Food Facts (a web address).
 * Product photos stay in the cache folder, which Android may empty when the phone runs low on space.
 */
class Pictures(private val context: Context, private val download: (String) -> ByteArray? = ::fetch) {
    private val memory = object : LruCache<String, Bitmap>(12 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }
    private val folder by lazy { File(context.cacheDir, "pictures").apply { mkdirs() } }
    private val few = Semaphore(4)
    private val credits by lazy {
        context.assets.open("food_pictures.tsv").bufferedReader().useLines { lines ->
            lines.map { it.split('\t') }.filter { it.size >= 3 }.associate { BUNDLED + it[0] to PictureCredit(it[1], it[2]) }
        }
    }

    /** What is there right away, so lists don't flicker. */
    fun ready(image: String?): Bitmap? = image?.let(memory::get)

    /** Null when there is no picture, or no connection to get it. */
    suspend fun load(image: String?): Bitmap? {
        if (image.isNullOrEmpty()) return null
        return ready(image) ?: withContext(Dispatchers.IO) {
            val bytes = if (image.startsWith(BUNDLED)) bundled(image) else few.withPermit { photo(image) }
            val picture = bytes?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }
            // A broken download must not stay: the next look asks for it again.
            if (picture != null) memory.put(image, picture) else if (bytes != null && !image.startsWith(BUNDLED)) file(image).delete()
            picture
        }
    }

    suspend fun credit(image: String?): PictureCredit? = when {
        image.isNullOrEmpty() -> null
        image.startsWith(BUNDLED) -> withContext(Dispatchers.IO) { credits[image] }
        else -> PictureCredit("Open Food Facts contributors", "CC BY-SA 3.0")
    }

    private fun bundled(image: String): ByteArray? = try {
        context.assets.open("food/${image.removePrefix(BUNDLED)}.webp").use { it.readBytes() }
    } catch (e: IOException) { null }

    private fun file(address: String) = File(folder, MessageDigest.getInstance("SHA-256").digest(address.toByteArray()).joinToString("") { "%02x".format(it) })

    private fun photo(address: String): ByteArray? {
        if (!isProductPhoto(address)) return null
        val file = file(address)
        return try {
            if (file.exists()) return file.readBytes().also { file.setLastModified(System.currentTimeMillis()) }
            val bytes = download(address) ?: return null
            // Written under another name first, so a broken-off write never counts as a picture.
            val part = File.createTempFile("part", null, folder)
            part.writeBytes(bytes)
            part.renameTo(file)
            tidy()
            bytes
        } catch (e: IOException) { null }
    }

    private fun tidy() {
        val files = folder.listFiles()?.sortedByDescending { it.lastModified() } ?: return
        var sum = 0L
        files.forEach { sum += it.length(); if (sum > MAX_CACHE) it.delete() }
    }

    companion object {
        const val BUNDLED = "food:"
        private const val MAX_CACHE = 30L * 1024 * 1024
        private const val MAX_PHOTO = 2 * 1024 * 1024

        /** Addresses come out of a public database that anyone can edit, so only its own picture server is ever asked. */
        fun isProductPhoto(address: String) = address.startsWith("https://images.openfoodfacts.org/images/products/")

        /** The same photo at twice the size. */
        fun large(image: String?) = image?.replace(Regex("\\.200\\.jpg$"), ".400.jpg")

        private fun fetch(address: String): ByteArray? {
            val c = URL(address).openConnection() as HttpURLConnection
            try {
                c.connectTimeout = 10_000
                c.readTimeout = 15_000
                c.instanceFollowRedirects = false
                c.setRequestProperty("User-Agent", OpenFoodFacts.USER_AGENT)
                if (c.responseCode != 200) return null
                val bytes = c.inputStream.use { it.readNBytesUpTo(MAX_PHOTO + 1) }
                return bytes.takeIf { it.size <= MAX_PHOTO }
            } finally {
                c.disconnect()
            }
        }

        private fun java.io.InputStream.readNBytesUpTo(n: Int): ByteArray {
            val out = java.io.ByteArrayOutputStream()
            val buffer = ByteArray(16 * 1024)
            while (out.size() < n) {
                val got = read(buffer, 0, minOf(buffer.size, n - out.size()))
                if (got < 0) break
                out.write(buffer, 0, got)
            }
            return out.toByteArray()
        }
    }
}

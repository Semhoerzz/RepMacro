package com.repmacro.app.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException

/** What the page can show under the name, in any order. */
enum class Block(val label: String, val detail: String) {
    BADGES("Badges", "Pinned and latest badges, and what comes next"),
    CALENDAR("Training calendar", "The days you trained in the last months"),
    MUSCLES("Top muscles", "The muscles that moved the most weight"),
    RECORDS("Personal records", "Your latest best sets"),
    TRAINING("Training statistics", "Weight lifted, workouts, sets and time"),
    FOOD("Food statistics", "Calories, protein and days logged"),
    WEIGHT("Weight", "Your weigh-ins in a graph"),
    INFO("Personal info", "Age, height, activity and aim"),
}
data class ShownBlock(val block: Block, val on: Boolean = true)
val DEFAULT_BLOCKS = Block.entries.map { ShownBlock(it) }

/** The numbers right below the name. */
enum class Figure(val label: String) {
    WORKOUTS("Workouts"), LIFTED("Lifted"), WEEKS("Weeks in a row"), BADGES("Badges"), RECORDS("Records"), TIME("Time trained"), FOOD_DAYS("Food days in a row"), WEIGHT("Weight"),
}
const val MAX_FIGURES = 3
const val MAX_PINS = 6

/**
 * How someone presents themselves. It stays on the phone. Everything about it is in this one object, [toJson] and the
 * files in [ProfilePictures], apart from weight and other personal info, so it can be sent somewhere as a whole one day.
 */
data class Me(
    val name: String = "", val bio: String = "",
    val photo: String? = null,
    /** Null follows the color of training. A picture goes before a color. */
    val banner: Swatch? = null, val bannerPicture: String? = null,
    /** Behind the whole page. Null is the app's own background. */
    val background: Swatch? = null, val backgroundPicture: String? = null,
    val figures: List<Figure> = listOf(Figure.WORKOUTS, Figure.LIFTED, Figure.WEEKS),
    val blocks: List<ShownBlock> = DEFAULT_BLOCKS,
    /** Ids of badges to show first. */
    val pins: List<String> = emptyList(),
    /** One of [Wall.DRAWN] behind the page. A picture goes before it, and [background] only colors the bubbles then. */
    val scene: Wall? = null,
) {
    val hasBackground get() = background != null || backgroundPicture != null || scene != null
    fun withScene(w: Wall?) = copy(scene = w, backgroundPicture = null)
    /** Bubbles take on the color; the other drawings have their own, so they make room for it. */
    fun withBackground(c: Swatch?) = copy(background = c, backgroundPicture = null, scene = scene.takeIf { it == Wall.BUBBLES })
    val initials get() = name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }.let { w -> if (w.size > 1) listOf(w.first(), w.last()) else w }
        .joinToString("") { String(Character.toChars(it.codePointAt(0))) }.uppercase()
    fun picture(p: Picture) = when (p) { Picture.PHOTO -> photo; Picture.BANNER -> bannerPicture; Picture.BACKGROUND -> backgroundPicture; Picture.WALL -> null }
    fun with(p: Picture, file: String?) = when (p) { Picture.PHOTO -> copy(photo = file); Picture.BANNER -> copy(bannerPicture = file); Picture.BACKGROUND -> copy(backgroundPicture = file); Picture.WALL -> this }
    fun toggle(f: Figure) = copy(figures = if (f in figures) figures - f else (figures + f).takeLast(MAX_FIGURES))
    fun togglePin(id: String) = copy(pins = if (id in pins) pins - id else (pins + id).takeLast(MAX_PINS))
    fun move(b: Block, by: Int): Me {
        val i = blocks.indexOfFirst { it.block == b }
        if (i < 0 || i + by !in blocks.indices) return this
        return copy(blocks = blocks.toMutableList().apply { add(i + by, removeAt(i)) })
    }
    fun show(b: Block, on: Boolean) = copy(blocks = blocks.map { if (it.block == b) it.copy(on = on) else it })
}

fun Me.toJson(): JSONObject = JSONObject().put("name", name).put("bio", bio).put("photo", photo).put("banner", banner?.name).put("bannerPicture", bannerPicture)
    .put("background", background?.name).put("backgroundPicture", backgroundPicture).put("figures", JSONArray(figures.map { it.name }))
    .put("blocks", JSONArray(blocks.map { JSONObject().put("block", it.block.name).put("on", it.on) })).put("pins", JSONArray(pins)).put("scene", scene?.name)

/** Badges for a muscle were once for some of its heads, and are now for all of it. */
private fun pin(id: String) = id.removePrefix("muscle-").takeIf { it != id }?.let { Muscle.read(listOf(it)).firstOrNull() }?.let { "muscle-${it.whole.name}" } ?: id

/** Leaves out what this version doesn't know. Blocks that a newer version added go last. */
fun readMe(json: String?): Me = runCatching {
    val o = JSONObject(json ?: return Me())
    fun text(k: String) = if (o.isNull(k)) null else o.optString(k)
    fun list(k: String) = o.optJSONArray(k)?.let { a -> (0 until a.length()).map { a.get(it) } }
    fun color(k: String) = text(k)?.let { n -> Swatch.entries.find { it.name == n } }
    // A name with a slash in it could point outside the folder.
    fun file(k: String) = text(k)?.takeIf { it.isNotEmpty() && File(it).name == it && it != ".." }
    val blocks = list("blocks").orEmpty().filterIsInstance<JSONObject>()
        .mapNotNull { b -> Block.entries.find { it.name == b.optString("block") }?.let { ShownBlock(it, b.optBoolean("on", true)) } }.distinctBy { it.block }
    Me(
        text("name").orEmpty(), text("bio").orEmpty(), file("photo"), color("banner"), file("bannerPicture"), color("background"), file("backgroundPicture"),
        list("figures")?.mapNotNull { n -> Figure.entries.find { it.name == n } } ?: Me().figures,
        blocks + DEFAULT_BLOCKS.filter { d -> blocks.none { it.block == d.block } }, list("pins").orEmpty().map { pin(it.toString()) }.distinct(),
        text("scene")?.let { n -> Wall.DRAWN.find { it.name == n } },
    )
}.getOrDefault(Me())

/** What a picture is for, and how large its copy gets. Without [crop] it only gets smaller. All are on the profile, except [WALL], which goes behind the app: [Look.wallPicture]. */
enum class Picture(val width: Int, val height: Int, val crop: Boolean) { PHOTO(512, 512, true), BANNER(1280, 512, true), BACKGROUND(1440, 2560, false), WALL(1440, 2560, false) }

/** Copies of the pictures on the profile, so the originals can move or go. */
object ProfilePictures {
    private fun folder(context: Context) = File(context.filesDir, "profile")
    fun file(context: Context, name: String) = File(folder(context), name)
    /** [shrink] by a whole number, for a small preview. */
    fun load(context: Context, name: String, shrink: Int = 1): Bitmap? = BitmapFactory.decodeFile(file(context, name).path, BitmapFactory.Options().apply { inSampleSize = shrink })

    /** Null when the file isn't a picture. */
    fun save(context: Context, uri: Uri, p: Picture): String? = try {
        fun open() = context.contentResolver.openInputStream(uri) ?: throw IOException("no file")
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        open().use { BitmapFactory.decodeStream(it, null, o) }
        val turn = runCatching { open().use { ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1) } }.getOrDefault(1)
        // Cameras save a photo taken upright as one on its side, with a note to turn it.
        val (w, h) = if (turn >= 5) o.outHeight to o.outWidth else o.outWidth to o.outHeight
        fun scale(w: Int, h: Int) = (p.width / w.toFloat() to p.height / h.toFloat()).let { (a, b) -> if (p.crop) maxOf(a, b) else minOf(a, b) }.coerceAtMost(1f)
        if (w <= 0 || h <= 0) null else {
            var sample = 1
            while (scale(w, h) * sample * 2 <= 1f) sample *= 2
            open().use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) }?.let { b ->
                val m = Matrix().apply {
                    when (turn) { 2 -> postScale(-1f, 1f); 3 -> postRotate(180f); 4 -> postScale(1f, -1f); 5 -> { postRotate(90f); postScale(-1f, 1f) }; 6 -> postRotate(90f); 7 -> { postRotate(270f); postScale(-1f, 1f) }; 8 -> postRotate(270f) }
                    val s = if (turn >= 5) scale(b.height, b.width) else scale(b.width, b.height)
                    postScale(s, s)
                }
                var out = Bitmap.createBitmap(b, 0, 0, b.width, b.height, m, true)
                if (p.crop) {
                    // The middle part in the right shape, also when the picture was small.
                    val cw = minOf(out.width, out.height * p.width / p.height).coerceAtLeast(1); val ch = minOf(out.height, out.width * p.height / p.width).coerceAtLeast(1)
                    out = Bitmap.createBitmap(out, (out.width - cw) / 2, (out.height - ch) / 2, cw, ch)
                }
                folder(context).mkdirs()
                val name = "${p.name.lowercase()}-${System.currentTimeMillis()}.jpg"
                file(context, name).outputStream().use { out.compress(Bitmap.CompressFormat.JPEG, 88, it) }
                name
            }
        }
    } catch (_: IOException) { null } catch (_: SecurityException) { null } catch (_: OutOfMemoryError) { null }

    /** Clears every picture that is no longer in use. */
    fun tidy(context: Context, me: Me, wall: String? = null) { val used = Picture.entries.mapNotNull(me::picture) + listOfNotNull(wall); folder(context).listFiles()?.filter { it.name !in used }?.forEach { it.delete() } }
}

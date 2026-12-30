package com.repmacro.app

import android.graphics.Bitmap
import android.graphics.Color
import android.media.ExifInterface
import android.net.Uri
import androidx.compose.ui.test.*
import com.repmacro.app.data.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.time.LocalDate
import java.time.ZoneId

/** Badges follow from the history. */
class BadgeTest {
    private var id = 0L
    private val zone = ZoneId.systemDefault()
    private val today = LocalDate.of(2026, 12, 30) // a Wednesday
    private fun workout(date: LocalDate, hour: Int = 12, minutes: Int = 60, kg: Double? = 50.0, reps: Int = 10, main: List<Muscle> = listOf(Muscle.CHEST_MID), help: List<Muscle> = listOf(Muscle.TRICEPS_LATERAL), key: String = "bench", done: Boolean = true, warmUp: Boolean = false): Workout {
        val at = date.atTime(hour, 0).atZone(zone).toInstant().toEpochMilli()
        val s = Session(id = ++id, name = "W$id", startedAt = at, endedAt = if (done) at + minutes * 60_000L else null, updatedAt = 0)
        return Workout(s, listOf(ExerciseWithSets(SessionExercise(++id, s.id, 0, key, key, main, help), listOf(WorkSet(++id, 0, 0, kg, reps, true, warmUp)))))
    }
    private fun BadgeBook.get(id: String) = all.first { it.id == id }

    @Test fun rules() {
        assertEquals(BadgeBook().all.size, BadgeBook().all.map { it.id }.toSet().size); assertTrue(BadgeBook().earned.isEmpty())
        BadgeBook().all.forEach { b -> assertEquals(b.id, b.steps.sorted(), b.steps); assertTrue(b.names.isEmpty() || b.names.size == b.steps.size) }
        BadgeBook(pounds = true).all.forEach { b -> assertEquals(b.id, b.steps.sorted(), b.steps) }
    }

    @Test fun weeksInARow() {
        // Four weeks, then one missed, then two.
        val dates = listOf(42L, 35, 28, 21, 7, 0).map { today.minusDays(it) }
        val b = BadgeBook(dates.map { workout(it) }, today = today).get("weeks")
        assertEquals(4.0, b.value, 0.0); assertEquals(2, b.level); assertEquals(listOf(today.minusDays(35), today.minusDays(21)), b.reached.map { it.date })
        assertEquals(2, weekStreak(dates, today)); assertEquals("this week isn't over", 1, weekStreak(listOf(today.minusDays(7)), today)); assertEquals(0, weekStreak(listOf(today.minusDays(14)), today))
        // Sunday and the Monday after it are two weeks, also around New Year.
        assertEquals(2.0, BadgeBook(listOf(workout(LocalDate.of(2025, 12, 28)), workout(LocalDate.of(2026, 1, 1))), today = today).get("weeks").value, 0.0)
        assertEquals(1, BadgeBook(listOf(workout(LocalDate.of(2026, 1, 1))), today = today).get("newyear").level)
    }

    @Test fun weightOnAMuscle() {
        val all = (0L..3).map { workout(today.minusDays(it), kg = 50.0) } + workout(today, kg = 500.0, warmUp = true) + workout(today, kg = 500.0, done = false)
        val b = BadgeBook(all, today = today)
        assertEquals(2000.0, b.get("muscle-CHEST").value, 0.0); assertEquals("helpers count half", 1000.0, b.get("muscle-TRICEPS").value, 0.0); assertEquals(0.0, b.get("muscle-LATS").value, 0.0)
        assertEquals(1, b.get("muscle-CHEST").level); assertEquals(listOf("Chest", "Triceps"), b.byMuscle.map { it.name })
        assertEquals(1, b.get("total").level); assertEquals("A small car", b.get("total").names[0]); assertEquals("a warm-up isn't heavy lifting", 0, b.get("plates").level)
        // The third workout, 1,500 kg in all, took it past 1,200.
        assertTrue(all[1].session.id.let { w -> b.earnedIn(w).any { it.first.id == "total" && it.second == 1 } })
        assertEquals("4,409 lb", BadgeBook(all, pounds = true, today = today).get("muscle-CHEST").let { it.amount(it.value) })
    }

    @Test fun fun_() {
        val groups = listOf(Muscle.CHEST_MID, Muscle.LATS, Muscle.SIDE_DELTS, Muscle.BICEPS_LONG, Muscle.QUADS_OUTER, Muscle.ABS_UPPER)
        val b = BadgeBook(
            listOf(workout(today.minusDays(40), hour = 6), workout(today.minusDays(2), hour = 21, minutes = 95), workout(today.minusDays(3), kg = null, reps = 120)) + groups.map { workout(today, main = listOf(it), help = emptyList(), key = it.name) },
            foodDays = listOf(9L, 8, 7, 1).map { today.minusDays(it) } + today.plusDays(1), newFoods = List(12) { today.minusDays(9) }, today = today,
        )
        for (x in listOf("early", "late", "long", "back", "toe", "legs", "bodyweight", "diary", "foods", "full")) assertEquals(x, 1, b.get(x).level)
        assertEquals(3.0, b.get("diary").value, 0.0); assertEquals(7.0, b.get("explorer").value, 0.0); assertEquals(0, b.get("explorer").level); assertEquals(0, b.get("newyear").level)
    }

    @Test fun profileText() {
        assertEquals("AS", Me("  ada  van  Sloot ").initials.uppercase()); assertEquals("", Me(" ").initials); assertEquals("😀", Me("😀").initials)
        assertEquals(listOf(Figure.LIFTED, Figure.WEEKS, Figure.TIME), Me().toggle(Figure.TIME).figures); assertEquals(2, Me().toggle(Figure.WEEKS).figures.size)
        assertEquals(Block.CALENDAR, Me().move(Block.BADGES, 1).blocks[0].block); assertEquals(Me(), Me().move(Block.BADGES, -1))
        assertEquals("1.2M kg", com.repmacro.app.ui.liftedShort(1_234_000.0, false)); assertEquals("88,730 kg", com.repmacro.app.ui.liftedShort(88_730.0, false)); assertEquals("250k kg", com.repmacro.app.ui.liftedShort(250_100.0, false))
    }
}

@OptIn(ExperimentalTestApi::class)
class ProfileTest : Driver() {
    private fun waitFor(what: () -> Boolean) = rule.waitUntil(10_000) { rule.waitForIdle(); org.robolectric.shadows.ShadowLooper.idleMainLooper(); what() }
    private val me get() = app.repo.settings.prefs.value.me
    private fun picture(w: Int, h: Int, turn: Int = 1, paint: (Bitmap) -> Unit): Uri {
        val f = File(app.cacheDir, "p$w-$h-$turn.jpg"); val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); paint(b)
        f.outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 95, it) }
        if (turn != 1) ExifInterface(f.path).apply { setAttribute(ExifInterface.TAG_ORIENTATION, "$turn"); saveAttributes() }
        return Uri.fromFile(f)
    }
    private fun halves(b: Bitmap) { val c = android.graphics.Canvas(b); c.drawColor(Color.rgb(40, 90, 160)); c.drawRect(0f, 0f, b.width / 2f, b.height.toFloat(), android.graphics.Paint().apply { color = Color.rgb(230, 120, 60) }) }

    @Test fun pictures() {
        fun size(p: Picture, uri: Uri) = ProfilePictures.load(app, ProfilePictures.save(app, uri, p)!!)!!
        size(Picture.PHOTO, picture(1600, 1000, paint = ::halves)).let { assertEquals(512 to 512, it.width to it.height) }
        size(Picture.BANNER, picture(3000, 2000, paint = ::halves)).let { assertEquals(2.5, it.width / it.height.toDouble(), .02); assertTrue(it.width in 1270..1290) }
        size(Picture.BANNER, picture(300, 300, paint = ::halves)).let { assertEquals("small ones stay small", 300 to 120, it.width to it.height) }
        // Taken upright: stored on its side, with the left half at the top once turned.
        size(Picture.BACKGROUND, picture(1200, 800, 6, ::halves)).let { assertEquals(800 to 1200, it.width to it.height); assertTrue(Color.red(it.getPixel(400, 100)) > 200); assertTrue(Color.red(it.getPixel(400, 1100)) < 80) }
        val text = File(app.cacheDir, "no.jpg").apply { writeText("not a picture") }
        assertNull(ProfilePictures.save(app, Uri.fromFile(text), Picture.PHOTO)); assertNull(ProfilePictures.save(app, Uri.fromFile(File("gone")), Picture.PHOTO))
        val wall = ProfilePictures.save(app, picture(500, 900, paint = ::halves), Picture.WALL)!!; ProfilePictures.tidy(app, Me(), wall); assertEquals(listOf(wall), File(app.filesDir, "profile").list()!!.toList())
        ProfilePictures.tidy(app, Me()); assertEquals(0, File(app.filesDir, "profile").list()!!.size)
    }

    @Test fun savedAsAWhole() {
        val m = Me("Ada", "Lifts \"things\"", "photo-1.jpg", Swatch.TEAL, null, Swatch.RUST, "background-2.jpg", listOf(Figure.TIME), DEFAULT_BLOCKS.reversed().map { it.copy(on = it.block == Block.INFO) }, listOf("weeks"), Wall.BUBBLES)
        assertEquals(m, readMe(m.toJson().toString())); assertEquals(Me(), readMe(null)); assertEquals(Me(), readMe("{oops"))
        app.repo.settings.update { it.copy(me = m) }; assertEquals(m, SettingsStore(app).prefs.value.me)
        val odd = readMe("""{"name":"x","photo":"../settings.xml","blocks":[{"block":"INFO","on":false},{"block":"LATER"}],"figures":[]}""")
        assertNull(odd.photo); assertEquals(ShownBlock(Block.INFO, false), odd.blocks[0]); assertEquals(Block.entries.size, odd.blocks.size); assertTrue(odd.figures.isEmpty())
    }

    @Test fun profile() {
        seed(); tab("You"); see("Add your name"); see("Edit profile"); see("Badges"); shot("profile-1")
        tap("Edit profile"); see("Choose photo"); shot("profile-edit-1")
        rule.onNode(hasSetTextAction() and hasText("Name")).performTextInput("Ada Sloot"); rule.onNode(hasSetTextAction() and hasText("About you")).performTextInput("Push, pull, legs and a lot of oats")
        scrollTo("Numbers under your name"); shot("profile-edit-2"); scrollTo("Badges"); rule.onAllNodes(hasText("Records") and hasClickAction())[0].performClick(); waitFor { Figure.RECORDS in me.figures }; assertEquals(3, me.figures.size)
        scrollTo("Food statistics"); tap("Food statistics"); waitFor { me.blocks.none { it.block == Block.FOOD && it.on } }; shot("profile-edit-3")
        app.repo.settings.update { it.copy(me = it.me.move(Block.CALENDAR, -1)) }
        val photo = ProfilePictures.save(app, picture(800, 800, paint = ::halves), Picture.PHOTO); val banner = ProfilePictures.save(app, picture(1500, 700, paint = ::halves), Picture.BANNER); val back = ProfilePictures.save(app, picture(900, 1900, paint = { halves(it) }), Picture.BACKGROUND)
        app.repo.settings.update { it.copy(me = it.me.copy(photo = photo, bannerPicture = banner, backgroundPicture = back)) }
        rule.onNodeWithContentDescription("Back").performClick(); see("Ada Sloot"); see("Push, pull"); see("Training since"); Thread.sleep(300); rule.waitForIdle(); shot("profile-2")
        scrollTo("Top muscles"); shot("profile-3"); scrollTo("Training statistics"); shot("profile-4")
        rule.onAllNodes(hasText("Food statistics")).assertCountEquals(0)
        scrollTo("Badges"); rule.onAllNodes(hasText("All") and hasClickAction())[0].performClick(); see("earned"); shot("badges-1"); scrollTo("Just for fun"); shot("badges-2")
        scrollTo("Showing up"); tap("Showing up"); see("Finish workouts."); System.getenv("SHOTS")?.let { d -> rule.runOnUiThread {
            val v = org.robolectric.shadows.ShadowDialog.getLatestDialog().window!!.decorView; val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888); v.draw(android.graphics.Canvas(b)); File(d, "badges-3.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        } }
        tap("Pin to profile"); waitFor { me.pins == listOf("workouts") }
        tap("Showing up"); tap("Unpin from profile"); waitFor { me.pins.isEmpty() }
        app.repo.settings.update { it.copy(me = it.me.copy(photo = null, bannerPicture = null, backgroundPicture = null, banner = Swatch.TEAL, background = Swatch.TEAL)) }
        rule.onNodeWithContentDescription("Back").performClick(); see("Ada Sloot"); shot("profile-5")
        app.repo.settings.update { it.copy(look = Look(background = Background.entries.first { b -> b.name.contains("LIGHT") }, outlines = true)) }; see("Ada Sloot"); shot("profile-6")
    }
}

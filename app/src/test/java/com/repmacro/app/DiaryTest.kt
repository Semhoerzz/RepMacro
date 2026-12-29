package com.repmacro.app

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.repmacro.app.data.*
import com.repmacro.app.health.Health
import com.repmacro.app.health.toRecord
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class DiaryTest {
    private val ctx = ApplicationProvider.getApplicationContext<android.app.Application>()
    private val db = Room.inMemoryDatabaseBuilder(ctx, MacroDb::class.java).build()
    private val repo = Repo(db.dao(), db.training(), db.body(), Usda(ctx), OpenFoodFacts(), Health(ctx), SettingsStore(ctx))
    private val today = LocalDate.now()
    private val oats = Food(info = FoodInfo("Oats", source = Source.USDA, code = "1", per100 = Nutrients(380.0, 13.0, 67.0, 7.0), portions = listOf(Portion("1 cup", 80.0))))
    private suspend fun day(d: LocalDate = today) = repo.dao.entriesOn(d).first()

    @Test fun logEditDeleteUndo() = runTest {
        repo.log(oats, 0.5, Portion("1 cup", 80.0), Meal.BREAKFAST, today)
        val e = day().single()
        assertEquals(152.0, e.nutrients.kcal, 0.001)
        repo.edit(e, 100.0, Portion("g", 1.0), Meal.LUNCH)
        val edited = day().single()
        assertEquals(380.0, edited.nutrients.kcal, 0.001)
        assertEquals(e.uuid, edited.uuid)
        assertTrue(edited.updatedAt > e.updatedAt && edited.dirty)
        repo.remove(edited)
        assertTrue(day().isEmpty())
        assertEquals(listOf(e.uuid), repo.dao.deletedUuids())
        repo.restore(edited)
        assertEquals(1, day().size)
        assertTrue(repo.dao.deletedUuids().isEmpty())
    }

    @Test fun loggingRemembersFoodOnce() = runTest {
        repeat(2) { repo.log(repo.asFood(oats.info), 2.0, Portion("1 cup", 80.0), Meal.SNACK, today) }
        val f = repo.dao.recentFoods().first().single()
        assertEquals(2.0, f.lastAmount!!, 0.0)
        assertEquals("1 cup", f.lastUnit)
        val (mine, generic) = repo.searchLocal("oats")
        assertEquals("Oats", mine.single().info.name)
        assertTrue(generic.isNotEmpty())
    }

    @Test fun quickAddIsNotRemembered() = runTest {
        repo.log(Food(info = FoodInfo("Quick add", source = Source.QUICK, base = Base.SERVING, per100 = Nutrients(250.0))), 1.0, Portion("serving", 100.0), Meal.DINNER, today)
        assertEquals(250.0, day().single().nutrients.kcal, 0.001)
        assertTrue(repo.dao.recentFoods().first().isEmpty())
    }

    @Test fun copyingMakesIndependentEntries() = runTest {
        repo.log(oats, 100.0, Portion("g", 1.0), Meal.BREAKFAST, today.minusDays(1))
        assertEquals(1, repo.copyMeal(today.minusDays(1), today, Meal.BREAKFAST))
        assertEquals(0, repo.copyMeal(today.minusDays(1), today, Meal.DINNER))
        assertNotEquals(day(today.minusDays(1)).single().uuid, day().single().uuid)
    }

    @Test fun ownVersionOfBarcodeWins() = runTest {
        repo.saveFood(Food(info = oats.info.copy(name = "Mine", source = Source.CUSTOM, code = "5000")))
        assertEquals("Mine", repo.lookupBarcode("5000")!!.info.name)
    }

    @Test fun healthRecord() = runTest {
        repo.log(oats, 50.0, Portion("g", 1.0), Meal.SNACK, today)
        val e = day().single()
        val r = e.toRecord()
        assertEquals(190.0, r.energy!!.inKilocalories, 0.001)
        assertEquals(6.5, r.protein!!.inGrams, 0.001)
        assertNull(r.dietaryFiber)
        assertEquals(e.uuid, r.metadata.clientRecordId)
        assertTrue(r.startTime < r.endTime)
        assertFalse(r.endTime.toEpochMilli() > System.currentTimeMillis())
    }
}

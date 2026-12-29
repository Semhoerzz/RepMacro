package com.macrolog.app

import com.macrolog.app.data.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class PlanTest {
    private val man = Profile(Sex.MALE, 1996, 180.0, 80.0, ActivityLevel.ACTIVE, Aim.MAINTAIN)

    @Test fun formula() {
        // 10*80 + 6.25*180 - 5*30 + 5 = 1780, times 1.55 = 2759
        val p = planFor(man, 2026)!!
        assertEquals(2759.0, p.maintenance, 0.01); assertEquals(2760.0, p.goals.kcal, 0.0); assertNull(p.note)
        assertEquals(144.0, p.goals.protein, 0.0)
        assertEquals(p.goals.kcal, p.goals.protein * 4 + p.goals.carbs * 4 + p.goals.fat * 9, 5.0)
        // Half a kilo a week is 550 kcal a day.
        assertEquals(2210.0, planFor(man.copy(aim = Aim.LOSE), 2026)!!.goals.kcal, 0.0)
        assertEquals(2980.0, planFor(man.copy(aim = Aim.GAIN), 2026)!!.goals.kcal, 0.0)
        listOf(man.copy(sex = null), man.copy(birthYear = null), man.copy(heightCm = null), man.copy(weightKg = null), man.copy(activity = null), man.copy(aim = null))
            .forEach { assertNull(planFor(it, 2026)) }
    }

    @Test fun staysOnTheSafeSide() {
        val small = Profile(Sex.FEMALE, 1960, 152.0, 52.0, ActivityLevel.SITTING, Aim.LOSE, 2)
        val p = planFor(small, 2026)!!
        assertTrue(p.goals.kcal >= minOf(1200.0, p.maintenance) - 5); assertNotNull(p.note)
        val teen = planFor(man.copy(birthYear = 2010, aim = Aim.LOSE), 2026)!!
        assertEquals(teen.maintenance, teen.goals.kcal, 5.0); assertNotNull(teen.note)
        val thin = planFor(man.copy(weightKg = 55.0, aim = Aim.LOSE), 2026)!!
        assertEquals(thin.maintenance, thin.goals.kcal, 5.0); assertNotNull(thin.note)
        // Every combination gives something that can be eaten.
        for (s in Sex.entries) for (a in ActivityLevel.entries) for (aim in Aim.entries) for (pace in 0..2) for (kg in listOf(30.0, 50.0, 90.0, 200.0, 350.0)) for (cm in listOf(100.0, 150.0, 200.0, 250.0)) for (y in listOf(1926, 1980, 2013)) {
            val g = planFor(Profile(s, y, cm, kg, a, aim, pace), 2026)!!.goals
            assertTrue("$s $a $aim $kg $cm $y: $g", g.carbs > 0 && g.protein > 0 && g.fat > 0)
        }
    }

    @Test fun units() {
        val i = Measures.IMPERIAL
        assertEquals("8,368 kJ", Measures(kilojoules = true).energyText(2000.0)); assertEquals("2,000 kcal", i.energyText(2000.0))
        assertEquals("5.3 oz", i.quantityText(150.0, Base.GRAM)); assertEquals("11.2 fl oz", i.quantityText(330.0, Base.ML)); assertEquals("150 g", Measures().quantityText(150.0, Base.GRAM))
        assertEquals("165 lb", i.bodyText(75.0)); assertEquals("11 st 11 lb", Measures(body = BodyUnit.STONE).bodyText(75.0)); assertEquals("1.1 lb", i.changeText(0.5))
        assertEquals("oz", Units.optionsFor(Base.GRAM, emptyList(), i).first().label); assertEquals("fl oz", Units.optionsFor(Base.ML, emptyList(), i).first().label)
        assertEquals("g", Units.optionsFor(Base.GRAM, emptyList()).first().label)
        // Each kind switches on its own.
        assertEquals("ml", Units.optionsFor(Base.ML, emptyList(), Measures(foodOunces = true)).first().label)
    }

    @Test fun cards() {
        assertEquals(DEFAULT_MODULES, readModules(writeModules(DEFAULT_MODULES)))
        assertEquals(emptyList<Module>(), readModules("[]")); assertNull(readModules("junk")); assertNull(readModules(null))
        val odd = readModules("""[{"w":"GONE"},{"w":"PROTEIN","s":"NOPE","d":99}]""")!!
        assertEquals(listOf(Module(2, Widget.PROTEIN)), odd)
        fun m(id: Int, wide: Boolean) = Module(id, Widget.FAT, wide = wide)
        assertEquals(listOf(listOf(1), listOf(2), listOf(3, 4), listOf(5)), rowsOf(listOf(m(1, false), m(2, true), m(3, false), m(4, false), m(5, false))).map { r -> r.map { it.id } })
        val d = LocalDate.of(2026, 3, 10)
        fun ago(vararg n: Long) = n.map { d.minusDays(it) }.toSet()
        assertEquals(3, streak(ago(0, 1, 2, 4), d)); assertEquals(2, streak(ago(1, 2), d)); assertEquals(0, streak(ago(2, 3), d))
    }
}

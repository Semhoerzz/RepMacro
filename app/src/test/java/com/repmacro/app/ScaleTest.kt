package com.repmacro.app

import com.repmacro.app.data.*
import com.repmacro.app.scale.*
import org.junit.Assert.*
import org.junit.Test
import java.time.ZoneOffset

/** Messages that real scales sent, as recorded by openScale and ha-fitdays, and what they have to turn into. */
class ScaleTest {
    private fun hex(s: String) = s.filter { !it.isWhitespace() }.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
    private fun ByteArray.text() = joinToString(" ") { "%02X".format(it) }
    private val me = Profile(sex = Sex.MALE, birthYear = 1996, heightCm = 180.0, weightKg = 80.0)
    private val person = Person(me, 2026, zone = ZoneOffset.UTC, now = { 1_790_000_000_000 })
    private fun Weighing.hear(vararg a: Act?) = apply { a.forEach { it?.let(::take) } }
    private fun talk(name: String, service: Int, vararg chars: Int, maker: Map<Int, ByteArray> = emptyMap()) = Talk.with(Heard("C0:00:00:00:00:01", name, makers = maker), mapOf(service to chars.toSet()), person)!!
    private fun Talk.hear(vararg s: String, from: Int = listen[0]) = s.flatMap { heard(from, hex(it)) }
    private fun Weighing.hear(t: Talk, vararg s: String, from: Int = t.listen[0]) = apply { t.hear(*s, from = from).forEach(::take) }
    private fun List<Act>.sent() = filterIsInstance<Act.Send>().map { it.bytes.text() }

    @Test fun fitdaysBroadcast() {
        fun heard(tail: String) = Heard("C0:FF:EE:12:34:56", "AAA002", makers = mapOf(0xA0AC to hex("563412EEFFC0$tail")))
        assertTrue(Air.broadcasts(heard("20CD84580DB6")))
        assertFalse("settling", Air.hear(heard("A0CD84660DA4")) is Act.Final)
        val w = Weighing().hear(Air.hear(heard("A0CD84660DA4")), Air.hear(heard("20CD84580DB6")))
        assertEquals(75.0, w.result!!.kg, 1e-9); assertFalse(w.complete)
        // From ha-fitdays: 528 ohm.
        val z = Heard("C0:A2:00:00:00:01", "AAA002", makers = mapOf(0xA0AC to hex("010000000002a2b0a0a206ba")))
        w.hear(Air.hear(z)); assertEquals(528.0, w.result!!.ohm!!, 0.0); assertEquals(75.0, w.result!!.kg, 1e-9); assertTrue(w.complete)
        // Damaged on the way, and someone else's device.
        assertNull(Air.hear(heard("20CD84590DB6")))
        assertNull(Air.hear(Heard("C0:FF:EE:12:34:57", "", makers = mapOf(0xA0AC to hex("563412EEFFC020CD84580DB6")))))
    }

    @Test fun okok() {
        fun heard(s: String, name: String = "OMIYA-C39-HW") = Air.hear(Heard("0C:11:22:33:44:55", name, makers = mapOf(0x4AC0 to hex(s))))
        assertNull(heard("0000 0000 0000 20 0C1122334455"))
        assertEquals(Act.Live(70.0), heard("02BC 1194 0000 20 0C1122334455"))
        assertEquals(Act.Final(Reading(70.0, 450.0), true), heard("02BC 1194 0000 21 0C1122334455"))
        assertEquals(Act.Final(Reading(19.91, 500.0), true), heard("07C7 1388 0000 25 E9CAE7DF2315", "Bb-AM-D6-4"))
        assertNull("another device", heard("02BC 1194 0000 21 0C1122334466"))
    }

    @Test fun renphoBroadcast() {
        fun heard(s: String) = Air.hear(Heard("A0:00:00:00:00:01", "", makers = mapOf(0xFFFF to hex(s))))
        assertEquals(70.35, (heard("aabb00005e005301ef000000ffffff14007b1b510e034900") as Act.Live).kg, 1e-9)
        assertEquals(70.35, (heard("aabb00005e005301f0000000ffffff15007b1b510e034400") as Act.Final).reading.kg, 1e-9)
        assertNull(heard("aabb00005e00530100f09f6affffff15a00000510e03500f"))
        assertTrue("other model, other bit", heard("aabb00005e005301f0000000ffffff15007b1b0000004400") is Act.Live)
        assertTrue(heard("aabb00005e005301f0000000ffffff20007b1b0000004400") is Act.Final)
    }

    @Test fun xiaomi() {
        fun heard(id: Int, s: String) = Air.hear(Heard("A0:00:00:00:00:01", "MIBFS", serviceData = mapOf(id to hex(s))))
        // 80 kg = 16000 = 3E80, 500 ohm = 01F4.
        assertEquals(Act.Final(Reading(80.0, 500.0), true), heard(0x181B, "02 26 EA07 01 01 0A 00 00 F401 803E"))
        assertEquals(Act.Final(Reading(80.0), false), heard(0x181B, "02 24 EA07 01 01 0A 00 00 0000 803E"))
        assertEquals(Act.Live(80.0), heard(0x181B, "02 04 EA07 01 01 0A 00 00 0000 803E"))
        assertNull("stepped off", heard(0x181B, "02 A6 EA07 01 01 0A 00 00 F401 803E"))
        assertEquals(80.0, (heard(0x181D, "22 803E EA07 01 01 0A 00 00") as Act.Final).reading.kg, 1e-9)
    }

    @Test fun fitdaysShort() {
        val t = talk("icomon", 0xFFB0, 0xFFB1, 0xFFB2)
        assertEquals(listOf("F7", "FA", "FB", "FD", "FC", "FE"), t.start().sent().map { it.split(" ")[2] })
        assertEquals("AC 02 FB 01 1E B4 CC 9A", t.start().sent()[2])
        val w = Weighing().hear(t, "AC 02 26 B6 00 00 CA A6"); assertEquals(99.10, w.result!!.kg, 1e-9); assertFalse(w.complete)
        w.hear(t, "AC 02 FD 01 02 05 CB D0"); assertTrue(w.complete); assertEquals(517.0, w.result!!.ohm!!, 0.0)
        // The same message means ten times as much from another model.
        val swan = talk("SWAN", 0xFFB0, 0xFFB1, 0xFFB2, maker = mapOf(0x02AC to hex("12A291ECB303")))
        assertEquals(81.0, Weighing().hear(swan, "AC 02 03 29 00 00 CE FA", "AC 02 03 2A 00 00 CA F7").result!!.kg, 1e-9)
        assertTrue("damaged", t.hear("AC 02 26 B6 00 00 CA A7").isEmpty())
    }

    @Test fun fitdaysLong() {
        val taylor = talk("5331891 BIA Scale", 0xFFB0, 0xFFB1, 0xFFB2)
        val w = Weighing().hear(taylor, "AC 27 00 8C 00 00 02 00 00 01 00 00 00 00 00 00 00 24 D5 28"); assertNull(w.live)
        w.hear(taylor, "AC 27 00 8D 12 CE 02 00 00 01 00 00 00 00 00 00 00 24 D5 29"); assertEquals(70.35, w.live!!, 1e-9); assertNull(w.result)
        w.hear(taylor, "AC 27 80 8D 32 40 02 00 00 01 00 00 00 00 00 00 00 24 D5 3B"); assertEquals(78.4, w.result!!.kg, 1e-9)
        w.hear(taylor, "AC 27 01 00 02 10 01 80 8D 32 40 00 00 00 00 00 00 24 D6 2D"); assertEquals(Reading(78.4, 528.0), w.result); assertTrue(w.complete)

        // The Fitdays app's own first message, byte for byte.
        val old = Person(me.copy(birthYear = 1995, heightCm = 165.0, sex = Sex.FEMALE), 2026, zone = ZoneOffset.ofHours(2), now = { 0x6AB05077L * 1000 })
        val alpha = Talk.with(Heard("C0:00:00:00:00:01", "MY_SCALE"), mapOf(0xFFB0 to setOf(0xFFB1, 0xFFB2)), old)!!
        val first = alpha.start().sent()
        assertEquals("AC 27 6A B0 50 77 08 00 00 A5 00 00 1F 02 00 00 03 00 D0 82", first[0]); assertEquals(3, first.size)
        val a = alpha.hear("AC 27 80 69 5B 8A 02 00 30 01 00 00 00 00 00 00 00 24 D5 1A", "AC 27 01 00 01 D5 01 80 69 5B 8A 00 00 00 00 00 00 24 D6 00")
        assertEquals("results are confirmed", listOf("04 D6"), a.sent().map { it.substring(6, 11) })
        assertEquals(Reading(88.97, 469.0), Weighing().apply { a.forEach(::take) }.result)

        // Here the result leaves out the weight.
        val aero = talk("Aero I", 0xFFB0, 0xFFB1, 0xFFB2); aero.start()
        assertEquals(Reading(80.7, 552.0).copy(kg = 80.7), Weighing().hear(aero, "AC 27 80 8D 3B 3C 00 00 00 00 00 00 00 00 00 00 00 00 D5 19", "AC 27 01 00 02 28 00 00 00 00 00 00 00 00 00 00 00 07 D6 08").result)

        // A scale under a name nobody has seen: it settles by itself.
        val other = talk("Some scale", 0xFFB0, 0xFFB1, 0xFFB2)
        val x = Weighing().hear(other, *Array(5) { "AC 27 00 8D 32 40 02 00 00 01 00 00 00 00 00 00 00 24 D5 3B" }); assertEquals(78.4, x.result!!.kg, 1e-9)
    }

    @Test fun fitdaysBlocks() {
        val r6 = talk("Runstar-R6", 0xFFB0, 0xFFB1, 0xFFB2, 0xFFB3)
        assertTrue(r6.start().isEmpty())
        val out = r6.hear("f3 08 00 a3 00 01 03 2e 4b 02 45 00 00 00 00 00 00 00 00 07", from = 0xFFB3)
        assertEquals(Reading(66.35, 581.0), out.filterIsInstance<Act.Final>().single().reading)
        assertTrue("confirmed", out.sent().single().startsWith("00 03 00 B0 F3 00"))
        // Flags hide in the top bits of the weight.
        assertEquals(9.45, r6.hear("36 08 00 a3 00 68 24 ea 00 02 2e 00 00 00 00 00 00 00 00 09").filterIsInstance<Act.Final>().single().reading.kg, 1e-9)

        // A handle: ten impedances in two parts.
        val sacoma = talk("SACOMA SCALE", 0xFFB0, 0xFFB1, 0xFFB2, 0xFFB3)
        val w = Weighing().hear(sacoma, "02 1a 00 a3 25 01 1a d0 00 00 f0 0d 48 0d ac 0a f0 0b 22 18"); assertFalse(w.complete)
        w.hear(sacoma, "02 1a 01 00 be 0b b8 0c 1c 09 c4 09 f6 00 00 00 00 00 00 15"); assertTrue(w.complete)
        assertEquals(72.4, w.result!!.kg, 1e-9)
        assertEquals(listOf(24.0, 340.0, 350.0, 280.0, 285.0, 19.0, 300.0, 310.0, 250.0, 255.0), w.result!!.limbs)
        val c = composition(w.result!!, me, 2026)!!
        assertTrue("$c", c.fat in 10.0..25.0 && c.water in 50.0..68.0)

        // Who is there, byte for byte.
        val she = Person(Profile(Sex.FEMALE, 1995, 165.0), 2026, zone = ZoneOffset.UTC, now = { 0x6AC17516L * 1000 })
        val hoffen = Talk.with(Heard("C0:00:00:00:00:01", "Hoffen"), mapOf(0xFFB0 to setOf(0xFFB1, 0xFFB2, 0xFFB3)), she)!!
        val intro = hoffen.heard(0xFFB3, hex("01 08 00 a1 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 01")).sent()
        assertEquals("BA 6A C1 75 16 01 4A 00 00 00 00 A5 00 00 1F 2F 0E", intro[1].substring(9))

        val robi = talk("Robi S9", 0xFFB0, 0xFFB1, 0xFFB2, 0xFFB3); assertEquals(11, robi.start().size)
        assertEquals(77.25, Weighing().hear(robi, "1d0700a20400012c000000000000000000000013", "030800a300012dc2000000000000000000000013").result!!.kg, 1e-9)
    }

    @Test fun vitafit() {
        val t = talk("Vitafit VT701", 0xFFF0, 0xFFF1, 0xFFF2)
        assertEquals(listOf("A5 05 26 33 00 10 AA", "A5 04 26 44 66 AA", "A5 05 26 17 01 35 AA"), t.start().sent())
        val w = Weighing().hear(t, "5a 0a 26 10 01 00 00 21 21 43 7e aa"); assertNull(w.result)
        w.hear(t, "5a 0a 26 10 02 00 00 21 21 34 0a aa", "5a 0b 26 11 00 00 00 00 00 01 89 b4 aa")
        assertTrue(w.complete); assertEquals(393.0, w.result!!.ohm!!, 0.0); assertEquals(85.0, w.result!!.kg, .5)
    }

    @Test fun renpho() {
        val t = talk("QN-Scale", 0xFFF0, 0xFFF1, 0xFFF2)
        val hello = t.hear("12 0F FF 00 00 00 00 00 00 00 00 00 00 00 00").sent()
        assertEquals("13 09 FF 01 10 00 00 00 2C", hello[0]); assertTrue(hello[1].startsWith("02 "))
        val asks = t.hear("21 05 FF 00 25").sent(); assertEquals(listOf("A0", "A0", "22"), asks.map { it.take(2) }); assertEquals("22 06 FF 00 03 2A", asks[2])
        assertEquals(Act.Live(70.0), t.hear("10 0E FF 01 00 1B 58 00 00 00 00 00 00 00").single())
        val end = t.hear("10 0E FF 01 02 1B 58 01 F4 01 F4 00 00 00")
        assertEquals(listOf("1F 05 FF 10 33"), end.sent()); assertEquals(Reading(70.0, 500.0), end.filterIsInstance<Act.Final>().single().reading)
        // The first kind, with the numbers in other places.
        val old = talk("QN-Scale", 0xFFE0, 0xFFE1, 0xFFE2, 0xFFE3, 0xFFE4); old.hear("12 0F 07 00 00 00 00 00 00 00 01 00 00 00 00")
        assertEquals(Reading(70.0, 500.0), old.hear("10 0B 07 1B 58 01 01 F4 01 F0 00").filterIsInstance<Act.Final>().single().reading)
        // Newer Renphos swap bits: 10FE stands for 01EF.
        val va = talk("Renpho-Scale", 0xFFF0, 0xFFF1, 0xFFF2, maker = mapOf(0x1234 to ByteArray(16).also { it[15] = 4 })); va.hear("12 0F FF 00 00 00 00 00 00 00 00 00 00 00 00")
        assertEquals(495.0, va.hear("10 0E FF 01 02 1B 58 10 FE 10 FE 00 00 00").filterIsInstance<Act.Final>().single().reading.ohm!!, 0.0)
    }

    @Test fun standard() {
        val t = talk("Any brand", 0x181D, 0x2A9D)
        assertEquals(Act.Final(Reading(80.0), true), t.hear("00 803E").single())
        assertEquals(16000 * .01 * LB, (t.hear("01 803E").single() as Act.Final).reading.kg, 1e-9)
        val before = t.hear("02 803E E907 08 1D 0A 03 16").single() as Act.Stored
        assertEquals("2025-08-29T10:03:22Z", java.time.Instant.ofEpochMilli(before.reading.at!!).toString())
        val b = talk("Any brand", 0x181B, 0x2A9C)
        assertEquals(Reading(80.0, 500.0, fat = 22.5), (b.hear("0006 E100 8813 803E").single() as Act.Final).reading)
        assertTrue("cut short", t.hear("02 80").isEmpty())
    }

    /** Values from openScale's own tests of the same formulas. */
    @Test fun bodyFat() {
        val c = composition(Reading(80.0, 527.0), me, 2026)!!
        assertEquals(24.222, c.fat, .001); assertEquals(53.819, c.water, .01); assertEquals(39.313, c.muscle, .01)
        val noon = java.time.Instant.parse("2026-06-01T12:00:00Z").toEpochMilli()
        val w = Reading(80.0, 527.0).toWeighIn(me, "Scale", noon)
        assertEquals(24.2, w.fat!!, 0.0); assertEquals("Scale", w.source); assertEquals(noon, w.at)
        // Not without knowing who it is about, and not from a hand on the scale.
        assertNull(composition(Reading(80.0, 527.0), me.copy(heightCm = null), 2026)); assertNull(composition(Reading(80.0, 20.0), me, 2026))
        assertEquals(w.fat!!, Reading(80.0, 527.0, fat = 24.2).toWeighIn(me, "", noon).fat!!, 0.0); assertNull(Reading(80.0).toWeighIn(me, "", noon).fat)
    }

    @Test fun nothingBreaksIt() {
        val r = java.util.Random(7)
        val talks = listOf("icomon", "MY_SCALE", "hoffen").map { talk(it, 0xFFB0, 0xFFB1, 0xFFB2) } + talk("Vitafit", 0xFFF0, 0xFFF1, 0xFFF2) + talk("qn-scale", 0xFFF0, 0xFFF1, 0xFFF2) + talk("x", 0x181D, 0x2A9D) + talk("x", 0x181B, 0x2A9C)
        repeat(20_000) {
            val d = ByteArray(r.nextInt(24)).also(r::nextBytes)
            if (d.isNotEmpty()) d[0] = listOf(0xAC, 0x10, 0x12, 0x23, 0x5A, d[0].toInt()).random().toByte()
            talks.forEach { t -> t.heard(t.listen[0], d) }
            listOf(0xFFFF, 0x20CA, 0x11CA, 0x10C0, 0xA0AC).forEach { Air.hear(Heard("bad", "ADV", makers = mapOf(it to d), serviceData = mapOf(0x181B to d, 0x181D to d))) }
        }
    }
}

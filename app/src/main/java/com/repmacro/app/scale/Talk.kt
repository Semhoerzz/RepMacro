/*
 * What the bytes of these scales mean comes from openScale (https://github.com/oliexdev/openScale):
 * Copyright (C) 2025 olie.xdev and the openScale contributors. Rewritten for RepMacro in 2026.
 * GNU General Public License, version 3 or (at your option) any later version.
 */
package com.repmacro.app.scale

import com.repmacro.app.data.BodyUnit
import com.repmacro.app.data.LB
import com.repmacro.app.data.Profile
import com.repmacro.app.data.Reading
import com.repmacro.app.data.Sex
import java.time.DateTimeException
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

/** Who is on the scale, as far as scales want to know. */
class Person(p: Profile, year: Int, unit: BodyUnit = BodyUnit.KG, val zone: ZoneId = ZoneId.systemDefault(), val now: () -> Long = System::currentTimeMillis) {
    /** Scales insist on an answer, so gaps are filled in. The app does its own sums, and never with these. */
    val complete = p.sex in setOf(Sex.MALE, Sex.FEMALE) && p.heightCm != null && p.birthYear != null
    val male = p.sex != Sex.FEMALE
    val cm = (p.heightCm?.toInt() ?: 170).coerceIn(100, 220)
    val age = (p.birthYear?.let { year - it } ?: 30).coerceIn(10, 99)
    /** kg, lb or st for the display. */
    val unit = unit.ordinal
    val seconds get() = now() / 1000
    fun local(): LocalDateTime = LocalDateTime.ofInstant(Instant.ofEpochMilli(now()), zone)
    /** A time from the scale's own clock, unless that clock is clearly wrong. */
    fun past(ms: Long) = ms.takeIf { it in 1_420_070_400_000..now() }
}

/** A conversation with a scale after connecting to it. */
abstract class Talk(val service: Int, val listen: List<Int>) {
    open fun start(): List<Act> = emptyList()
    abstract fun heard(from: Int, d: ByteArray): List<Act>

    companion object {
        private val NAMES = listOf(
            "swan", "icomon", "yg", "my_scale", "aero i", "meditive", "ssw526", "5331891", "runstar", "hoffen", "sacoma scale", "lescale", "relaxmedic",
            "vitafit", "qn-scale", "renpho-scale", "seb-scale", "fit plus",
        )
        private val PARTS = listOf("bia scale", "robi")
        private val SERVICES = setOf(0xFFB0, 0x181D, 0x181B)

        /** Whether a device that was heard looks like a scale to connect to. */
        fun knows(h: Heard) = h.name.trim().lowercase().let { n -> NAMES.any(n::startsWith) || PARTS.any { it in n } } || h.services.any { it in SERVICES }

        /** [has] holds the characteristics the scale turned out to have, by service. */
        fun with(h: Heard, has: Map<Int, Set<Int>>, p: Person): Talk? {
            val n = h.name.trim().lowercase()
            return when {
                0xFFB0 in has -> Icomon(n, 0x02AC in h.makers, 0xFFB3 in has.getValue(0xFFB0), p)
                n.startsWith("vitafit") && 0xFFF0 in has -> Vitafit()
                0xFFE0 in has && 0xFFE3 in has.getValue(0xFFE0) -> Qn(0xFFE0, n, h.makers.values.firstOrNull(), p)
                0xFFF0 in has && 0xFFF2 in has.getValue(0xFFF0) -> Qn(0xFFF0, n, h.makers.values.firstOrNull(), p)
                0x181B in has -> Standard(0x181B, 0x2A9C, p)
                0x181D in has -> Standard(0x181D, 0x2A9D, p)
                else -> null
            }
        }
    }
}

private fun bytes(vararg v: Int) = ByteArray(v.size) { v[it].toByte() }
private fun ByteArray.sum(from: Int, to: Int) = (from..to).sumOf { u8(it) }

/**
 * Scales made by Icomon, which go with the Fitdays app and are sold under dozens of names. They share a service but speak
 * three languages, that can be told apart by the first message.
 */
class Icomon(private val name: String, private val tenths: Boolean, private val block: Boolean, private val p: Person) : Talk(0xFFB0, listOf(0xFFB2, 0xFFB3)) {
    private var held = 0.0
    private var same = 0
    private var last = -1
    private var introduced = false
    private var seq = 0
    private var part: ByteArray? = null
    private var composite: Reading? = null

    override fun start(): List<Act> = when {
        listOf("my_scale", "aero i", "meditive", "ssw526").any(name::startsWith) && !block -> introduce()
        "robi" in name -> ROBI.map { hex -> Act.Send(0xFFB1, ByteArray(20) { hex.substring(2 * it, 2 * it + 2).toInt(16).toByte() }) }
        // The kind that speaks in blocks starts by itself.
        block -> emptyList()
        else -> {
            val t = p.local()
            listOf(
                config(0xF7, 0, 0, 0), config(0xFA, 0, 0, 0), config(0xFB, if (p.male) 1 else 2, p.age, p.cm),
                config(0xFD, t.year - 2000, t.monthValue, t.dayOfMonth), config(0xFC, t.hour, t.minute, t.second), config(0xFE, 6, p.unit, 0),
            )
        }
    }

    private fun config(a: Int, b: Int, c: Int, d: Int) = Act.Send(0xFFB1, bytes(0xAC, 0x02, a, b, c, d, 0xCC, a + b + c + d + 0xCC))

    private fun introduce(): List<Act> {
        introduced = true
        val quarters = p.zone.rules.getOffset(Instant.ofEpochMilli(p.now())).totalSeconds / 900
        val s = p.seconds
        val profile = bytes((s shr 24).toInt(), (s shr 16).toInt(), (s shr 8).toInt(), s.toInt(), quarters, p.unit, if (name.startsWith("my_scale")) 0 else 1, p.cm, 0, 0, p.age, if (p.male) 1 else 2, 0, 0, 3, 0)
        return listOf(phone(profile, 0xD0), phone(bytes(1), 0xDF), phone(profile, 0xD0))
    }
    private fun phone(body: ByteArray, type: Int): Act {
        val f = bytes(0xAC, 0x27) + body.copyOf(16) + bytes(type, 0)
        f[19] = f.sum(2, 18).toByte()
        return Act.Send(0xFFB1, f)
    }

    override fun heard(from: Int, d: ByteArray): List<Act> = when {
        d.size == 8 && d.u8(0) == 0xAC && d.u8(1) == 2 && d.sum(2, 6) and 0xFF == d.u8(7) -> short(d)
        d.size != 20 -> emptyList()
        d.u8(0) == 0xAC && d.u8(1) == 0x27 -> if (d.sum(2, 18) and 0x1F == d.u8(19) and 0x1F) long(d) else emptyList()
        d.u8(0) == 0xAC && d.u8(1) in 2..3 && d.u8(2) == 0xFF -> {
            composite = Reading(d.u16(12) / 10.0, fat = (d.u16(16) / 10.0).takeIf { p.complete && it in 3.0..70.0 })
            listOf(Act.Final(composite!!, false))
        }
        composite != null && d.u8(0) == 1 && d.u8(1) == 0 -> {
            val r = composite!!; composite = null
            listOf(Act.Final(r.copy(water = (d.u16le(8) / 10.0).takeIf { r.fat != null && it in 20.0..85.0 }), true))
        }
        d.sum(3, 18) and 0x1F == d.u8(19) and 0x1F || d.u8(2) == 1 -> block(d)
        else -> emptyList()
    }

    /** Eight bytes at a time: the weight, then the impedance. */
    private fun short(d: ByteArray): List<Act> {
        val kg = d.u16(2) / if (tenths && name.startsWith("swan")) 10.0 else 100.0
        return when (d.u8(6)) {
            0xCE -> if (kg > 0) listOf(Act.Live(kg)) else emptyList()
            0xCA -> if (kg > 0) { held = kg; listOf(Act.Final(Reading(kg), false)) } else emptyList()
            0xCB -> if (d.u16(2) == 0xFD01 && held > 0) listOf(Act.Final(Reading(held, ohm = d.u16(4).toDouble().takeIf { it > 0 }), true)) else emptyList()
            else -> emptyList()
        }
    }

    private fun grams(d: ByteArray, at: Int) = d.u24(at) and 0x3FFFF

    private fun long(d: ByteArray): List<Act> {
        val out = mutableListOf<Act>()
        // Some of these measure without being told who is there, so this comes after the first message instead of before.
        if (!introduced && "5331891" !in name && "bia scale" !in name && !name.startsWith("runstar")) out += introduce()
        when (d.u8(18)) {
            0xD5 -> {
                val g = grams(d, 3)
                same = if (g == last) same + 1 else 1
                last = g
                val locked = d.u8(2) and 0x80 != 0
                // Not every scale says when the weight is settled; then it is when it stops changing.
                if (g > 0) out += if (locked || same >= 5) { held = g / 1000.0; Act.Final(Reading(held), false) } else Act.Live(g / 1000.0)
            }
            0xD6 -> {
                if (introduced) out += phone(bytes(4, 0xD6), 0xDF)
                val kg = (grams(d, 8) / 1000.0).takeIf { it > 0 } ?: held
                if (kg > 0) out += Act.Final(Reading(kg, ohm = d.u16(4).toDouble().takeIf { it > 0 }), true)
            }
            0xD8 -> {
                if (introduced) out += phone(bytes(4, 0xD8), 0xDF)
                val at = p.past(d.u32(3) * 1000)
                if (grams(d, 8) > 0 && at != null) out += Act.Stored(Reading(grams(d, 8) / 1000.0, at = at))
            }
        }
        return out
    }

    private fun send(type: Int, body: ByteArray): Act {
        val f = bytes(seq++ and 0xFF, body.size + 1, 0, type) + body.copyOf(16)
        f[19] = (f.sum(3, 18) and 0x1F).toByte()
        return Act.Send(0xFFB1, f)
    }
    private fun ack(d: ByteArray) = send(0xB0, bytes(d.u8(0), 0))

    /** Numbered blocks. Results have to be confirmed, or the scale keeps repeating them. */
    private fun block(d: ByteArray): List<Act> {
        if (d.u8(2) == 1) {
            val a = part ?: return emptyList(); part = null
            val valid = d.u8(0) == a.u8(0) && d.sum(3, 18) and 0x1F == d.u8(19) and 0x1F
            val z = a.copyOfRange(9, 19) + d.copyOfRange(3, 13)
            return listOf(Act.Final(Reading(grams(a, 5) / 1000.0, limbs = if (valid) List(10) { z.u16(2 * it) / 10.0 } else null), true), ack(a))
        }
        if (d.u8(2) != 0) return emptyList()
        return when (d.u8(3)) {
            0xA1 -> listOfNotNull(ack(d), if (listOf("hoffen", "lescale", "sacoma").any(name::startsWith)) person() else null)
            0xA2 -> { val kg = grams(d, 6) / 1000.0; if (kg <= 0) emptyList() else listOf(if (d.u8(4) == 2) Act.Final(Reading(kg), false) else Act.Live(kg)) }
            0xA3 -> {
                val kg = grams(d, 5) / 1000.0
                if (kg <= 0) listOf(ack(d))
                else if (d.u8(1) > 0x10) { part = d; listOf(Act.Final(Reading(kg), false)) }
                else listOf(Act.Final(Reading(kg, ohm = d.u16(9).toDouble().takeIf { it > 0 }), true), ack(d))
            }
            0xA4 -> { val at = p.past(d.u32(4) * 1000); val kg = grams(d, 9) / 1000.0; listOfNotNull(if (at != null && kg > 0) Act.Stored(Reading(kg, at = at)) else null, ack(d)) }
            else -> emptyList()
        }
    }
    private fun person(): Act {
        val s = p.seconds
        return send(0xBA, bytes((s shr 24).toInt(), (s shr 16).toInt(), (s shr 8).toInt(), s.toInt(), 1, 0x4A, 0, 0, 0, 0, p.cm, 0, 0, (if (p.male) 0x80 else 0) or p.age, 0x2F))
    }

    private companion object {
        /** What the Robi app says first. Nobody knows yet what it means, so it is repeated word for word. */
        val ROBI = listOf(
            "000300b000000000000000000000000000000010", "011000b16a2eefa9003c01aa1e55b20f1b581403", "021000b16a2eefa9003c01aa1e55b20f1b581403",
            "030600b201aa1e55b20000000000000000000002", "040200bd09000000000000000000000000000006", "051000b16a2eefa9003c01aa1e55b20f1b581403",
            "061000b16a2eefa9003c01aa1e55b20f1b581403", "070600b201aa1e55b20000000000000000000002", "081000b16a2eefa9003c01aa1e55b20f1b581403",
            "090300b001000000000000000000000000000011", "0a0300b002000000000000000000000000000012",
        )
    }
}

class Vitafit : Talk(0xFFF0, listOf(0xFFF1)) {
    private var held = 0.0
    private fun say(type: Int, vararg data: Int): Act {
        val f = bytes(0xA5, data.size + 4, 0x26, type, *data)
        return Act.Send(0xFFF2, f + bytes(f.drop(1).fold(0) { a, b -> a xor (b.toInt() and 0xFF) }, 0xAA))
    }
    override fun start() = listOf(say(0x33, 0), say(0x44), say(0x17, 1))
    override fun heard(from: Int, d: ByteArray): List<Act> {
        if (d.size < 7 || d.u8(0) != 0x5A || d.u8(1) != d.size - 2 || (1..d.size - 3).fold(0) { a, i -> a xor d.u8(i) } != d.u8(d.size - 2)) return emptyList()
        return when {
            d.u8(3) == 0x10 && d.size >= 12 -> {
                val kg = d.u16(8) / 100.0
                if (kg <= 0) emptyList() else if (d.u8(4) != 2) listOf(Act.Live(kg)) else { held = kg; listOf(Act.Final(Reading(kg), false), say(0x10, 2)) }
            }
            d.u8(3) == 0x11 && d.size >= 13 && held > 0 -> listOf(Act.Final(Reading(held, ohm = d.u16(9).toDouble().takeIf { it > 0 }), true), say(0x11, 0))
            else -> emptyList()
        }
    }
}

/** Renpho, GE Fit Plus and other scales with "QN" inside. */
class Qn(service: Int, name: String, maker: ByteArray?, private val p: Person) : Talk(service, if (service == 0xFFE0) listOf(0xFFE1, 0xFFE2) else listOf(0xFFF1)) {
    private val config = if (service == 0xFFE0) 0xFFE3 else 0xFFF2
    private val clock = if (service == 0xFFE0) 0xFFE4 else 0xFFF2
    private val renpho = name == "renpho-scale"
    private val scrambled = maker != null && maker.size > 15 && maker.u8(15) and 4 != 0
    private var type = 0
    private var div = 100.0
    private var ready = false
    private var done = false
    private var asked = 0

    private fun say(vararg v: Int) = Act.Send(config, bytes(*v, v.sum()))
    private fun time() = (p.seconds - 946_702_800).let { t -> IntArray(4) { (t shr (8 * it)).toInt() and 0xFF } }
    private fun ask(): Act? = if (done || asked++ >= 6) null else say(0x22, 6, type, 0, 3)

    /** Newer Renphos swap a few bits of the impedance. */
    private fun ohm(d: ByteArray, at: Int): Double? {
        fun swap(v: Int) = if (renpho && type == 0xFF && scrambled) v and 0xC6 or (v and 1 shl 4) or (v and 0x10 shr 4) or (v and 8 shl 2) or (v and 0x20 shr 2) else v
        return (swap(d.u8(at)) shl 8 or swap(d.u8(at + 1))).toDouble().takeIf { it > 0 }
    }

    override fun heard(from: Int, d: ByteArray): List<Act> {
        if (d.size < 3 || from == 0xFFE2) return emptyList()
        if (type == 0) type = d.u8(2)
        return when (d.u8(0)) {
            0x12 -> {
                if (d.size <= 10) return emptyList()
                div = if (d.u8(10) == 1) 100.0 else 10.0
                if (ready) emptyList() else { ready = true; listOf(say(0x13, 9, type, if (p.unit == 0) 1 else 2, 0x10, 0, 0, 0), Act.Send(clock, bytes(2, *time()))) }
            }
            0x14 -> listOf(say(0x20, 8, type, *time()))
            0x21 -> if (renpho && type == 0xFF) {
                val mm = p.cm * 10
                listOfNotNull(say(0xA0, 0x0D, 2, 0xFE, 0xFF, 0xEE, if (p.male) 0 else 1, p.age, mm shr 8, mm and 0xFF, 4, 2), ask())
            } else listOfNotNull(say(0xA0, 0x0D, 4, 0xFE, 0, 0, 0, 0, 0, 0, 0, 0), say(0xA0, 0x0D, 2, 1, 0, 8, 0, 0x21, 6, 0xB8, 4, 2), ask())
            0x10 -> live(d)
            0x23 -> stored(d)
            else -> emptyList()
        }
    }

    private fun kg(raw: Int, div: Double) = (raw / div).let { if (it <= 5 || it >= 250) it / 10 else it }

    private fun live(d: ByteArray): List<Act> {
        if (d.size < 10) return emptyList()
        val small = d.u8(4) <= 2 && div == 10.0
        if (small && d.size < 11) return emptyList()
        val kg = kg(d.u16(if (small) 5 else 3), if (small && type == 0xFF) 100.0 else div)
        val stable = if (!small) d.u8(5) == 1 else d.u8(4) == 2 || d.u8(4) == 1 && type != 0xFF
        if (!stable) return if (kg > 0 && !done) listOf(Act.Live(kg)) else emptyList()
        val fat = if (renpho && type == 0xFF && small && d.size >= 14 && p.complete) (d.u16(11) / 10.0).takeIf { it in 3.0..70.0 } else null
        done = kg > 0
        return listOfNotNull(if (type == 0xFF) say(0x1F, 5, type, 0x10) else null, if (kg > 0) Act.Final(Reading(kg, ohm = ohm(d, if (small) 7 else 6), fat = fat), true) else null)
    }

    /** The answer to [ask]: the weigh-in just now, for scales that don't send it by themselves. */
    private fun stored(d: ByteArray): List<Act> {
        val again = listOf(Act.Later(2500) { listOfNotNull(ask()) })
        if (done) return emptyList()
        if (d.size < 17 || renpho && type == 0xFF && (d.size < 19 || d.u8(3) == 0)) return again
        val kg = d.u16(10) / 100.0
        val at = (d.u16le(6).toLong() or (d.u16le(8).toLong() shl 16)) + 946_702_800
        if (kg !in 5.0..300.0 || at < p.seconds - 120) return again
        done = true
        return listOf(Act.Final(Reading(kg, ohm = if (renpho && type == 0xFF) ohm(d, 12) else d.u16le(13).toDouble().takeIf { it > 0 }), true))
    }
}

/** The way the Bluetooth standard describes, used by scales of all kinds of brands. */
class Standard(service: Int, private val char: Int, private val p: Person) : Talk(service, listOf(char)) {
    override fun heard(from: Int, d: ByteArray): List<Act> = runCatching { if (char == 0x2A9D) weight(d) else body(d) }.getOrDefault(emptyList())

    private fun kg(raw: Int, pounds: Boolean) = if (pounds) raw * .01 * LB else raw * .005
    private fun time(d: ByteArray, i: Int) = try {
        p.past(LocalDateTime.of(d.u16le(i), d.u8(i + 2), d.u8(i + 3), d.u8(i + 4), d.u8(i + 5), d.u8(i + 6)).atZone(p.zone).toInstant().toEpochMilli())
    } catch (_: DateTimeException) { null }
    /** Scales also hand over what they kept from before. */
    private fun result(r: Reading) = if (r.kg <= 0) emptyList() else listOf(if (r.at != null && r.at < p.now() - 10 * 60_000) Act.Stored(r) else Act.Final(r.copy(at = null), true))

    private fun weight(d: ByteArray): List<Act> {
        val f = d.u8(0)
        return result(Reading(kg(d.u16le(1), f and 1 != 0), at = if (f and 2 != 0) time(d, 3) else null))
    }

    private fun body(d: ByteArray): List<Act> {
        val f = d.u16le(0)
        var i = 2
        fun next() = d.u16le(i).also { i += 2 }
        val pounds = f and 1 != 0
        val fat = next().takeIf { it != 0xFFFF }?.div(10.0)
        val at = if (f and 2 != 0) time(d, i).also { i += 7 } else null
        if (f and 4 != 0) i++
        for (bit in listOf(8, 0x10, 0x20, 0x40, 0x80)) if (f and bit != 0) i += 2
        val water = if (f and 0x100 != 0) kg(next(), pounds) else null
        val ohm = if (f and 0x200 != 0) next() / 10.0 else null
        val kg = if (f and 0x400 != 0) kg(next(), pounds) else return emptyList()
        return result(Reading(kg, ohm?.takeIf { it > 0 }, fat = fat?.takeIf { it in 3.0..70.0 }, water = water?.let { it / kg * 100 }?.takeIf { it in 20.0..85.0 }, at = at))
    }
}

/** Puts together what a scale says into one weigh-in. */
class Weighing {
    var live: Double? = null; private set
    var result: Reading? = null; private set
    var complete = false; private set
    val stored = mutableListOf<Reading>()

    fun take(a: Act) {
        when (a) {
            is Act.Live -> if (!complete) {
                live = a.kg
                // Stepping on again, after a weight that was never completed.
                result?.let { if (a.kg > 10 && kotlin.math.abs(a.kg - it.kg) > 1) result = null }
            }
            is Act.Final -> {
                val r = a.reading
                when {
                    // Only an impedance: it belongs to the weight from before.
                    r.kg <= 0 -> result?.let { if (!complete) { result = it.copy(ohm = r.ohm); complete = true } }
                    complete && !a.complete -> Unit
                    else -> { result = r; live = r.kg; complete = a.complete }
                }
            }
            is Act.Stored -> if (stored.none { it.at == a.reading.at }) stored += a.reading
            else -> Unit
        }
    }
}

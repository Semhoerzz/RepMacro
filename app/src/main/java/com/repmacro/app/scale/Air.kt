/*
 * What the bytes of these scales mean comes from openScale (https://github.com/oliexdev/openScale):
 * Copyright (C) 2025 olie.xdev and the openScale contributors. Rewritten for RepMacro in 2026.
 * GNU General Public License, version 3 or (at your option) any later version.
 */
package com.repmacro.app.scale

import com.repmacro.app.data.LB
import com.repmacro.app.data.Reading

/*
 * How bathroom scales talk. What the bytes mean was worked out by the people of openScale
 * (https://github.com/oliexdev/openScale, GPL-3.0-or-later); this file and Talk.kt are rewritten from their handlers.
 * The impedance in Fitdays broadcasts comes from ha-fitdays by s-bed (https://github.com/s-bed/ha-fitdays, Apache-2.0).
 */

/** What to do after hearing something from a scale. */
sealed interface Act {
    /** The weight while it is still settling. */
    data class Live(val kg: Double) : Act
    /** The result. More may follow, such as body fat, unless it is [complete]. */
    data class Final(val reading: Reading, val complete: Boolean) : Act
    /** An earlier weigh-in the scale kept until a phone came by. */
    data class Stored(val reading: Reading) : Act
    /** Bytes for the scale. [to] is the short id of the characteristic. */
    class Send(val to: Int, val bytes: ByteArray) : Act
    class Later(val ms: Long, val then: () -> List<Act>) : Act
}

/** One Bluetooth advertisement, with short ids for the services. */
class Heard(
    val address: String, val name: String, val services: Set<Int> = emptySet(),
    val makers: Map<Int, ByteArray> = emptyMap(), val serviceData: Map<Int, ByteArray> = emptyMap(),
)

internal fun ByteArray.u8(i: Int) = this[i].toInt() and 0xFF
internal fun ByteArray.u16(i: Int) = u8(i) shl 8 or u8(i + 1)
internal fun ByteArray.u16le(i: Int) = u8(i + 1) shl 8 or u8(i)
internal fun ByteArray.u24(i: Int) = u8(i) shl 16 or u16(i + 1)
internal fun ByteArray.u32(i: Int) = u16(i).toLong() shl 16 or u16(i + 2).toLong()

/** Scales that call out the weight to everyone, so there is nothing to connect to. */
object Air {
    private val AAA = setOf("AAA002", "AAA007", "AAA013", "AAA07A")
    private val OKOK = listOf("ADV", "Chipsea-BLE", "Yoda0", "Yoda1", "Bb-AM-D6")

    /** Whether this scale only broadcasts. Some of these also offer a service that looks like that of another kind. */
    fun broadcasts(h: Heard) = hear(h) != null || h.name.trim() in AAA || h.makers[0xFFFF]?.let(::isQn) == true || isXiaomi(h)

    fun hear(h: Heard): Act? = h.makers.firstNotNullOfOrNull { (id, d) -> fitdays(h, id, d) ?: okok(h, id, d) ?: (if (id == 0xFFFF) qn(d) else null) }
        ?: h.serviceData[0x181B]?.let(::xiaomi2) ?: h.serviceData[0x181D]?.let(::xiaomi1)

    private fun isXiaomi(h: Heard) = h.name.uppercase().let { it.startsWith("MIBCS") || it.startsWith("MIBFS") || it.startsWith("MI_SCALE") || it.startsWith("MI SCALE") }

    private fun mac(address: String) = address.split(':').mapNotNull { it.toIntOrNull(16) }.takeIf { it.size == 6 }

    /** Fitdays "AAA" scales: the address backwards, then six bytes hidden behind the maker's number. */
    private fun fitdays(h: Heard, id: Int, d: ByteArray): Act? {
        if (d.size < 12) return null
        val own = mac(h.address)?.let { m -> (0..5).all { d.u8(it) == m[5 - it] } } == true
        if (!own && h.name.trim() !in AAA) return null
        val key = id shr 8 and 0xFF
        val p = ByteArray(6) { (d.u8(6 + it) xor key).toByte() }
        if ((0..4).sumOf { p.u8(it) } and 0x1F != p.u8(5) and 0x1F) return null
        return when (p.u8(4)) {
            0xAD -> {
                val kg = (p.u24(1) and 0x3FFFF) / 1000.0
                if (kg <= 0) null else if (p.u8(0) and 0x80 != 0) Act.Final(Reading(kg), false) else Act.Live(kg)
            }
            // Comes after the weight, which whoever listens has kept.
            0xA6 -> p.u16(0).takeIf { it > 0 }?.let { Act.Final(Reading(0.0, ohm = it.toDouble()), true) }
            else -> null
        }
    }

    /** Scales for the OKOK app. */
    private fun okok(h: Heard, id: Int, d: ByteArray): Act? {
        fun check(start: Int, end: Int) = (0 until end).fold(start) { a, i -> a xor d.u8(i) } and 0xFF == d.u8(end)
        when {
            id == 0x20CA && d.size == 19 && check(0x20, 12) -> {
                val kg = d.u16(8) / if (d.u8(6) and 4 != 0) 100.0 else 10.0
                return if (kg <= 0) null else if (d.u8(6) and 1 == 0) Act.Live(kg) else Act.Final(Reading(kg, ohm = (d.u16(10) / 10.0).takeIf { it > 0 }), true)
            }
            id == 0x11CA && d.size == 23 && check(0xCA xor 0x11, 16) -> {
                val props = d.u8(9)
                val kg = weight(d, 3, props shr 1 and 3, props shr 3 and 3) ?: return null
                return Act.Final(Reading(kg), true)
            }
            id and 0xFF == 0xC0 && d.size >= 13 -> {
                val own = mac(h.address)?.let { m -> (0..5).all { d.u8(7 + it) == m[it] } } == true
                if (!own && OKOK.none { h.name.startsWith(it, true) }) return null
                val kg = weight(d, 0, d.u8(6) shr 1 and 3, d.u8(6) shr 3 and 3) ?: return null
                return if (d.u8(6) and 1 == 0) Act.Live(kg) else Act.Final(Reading(kg, ohm = (d.u16(2) / 10.0).takeIf { it > 0 }), true)
            }
        }
        return null
    }

    private fun weight(d: ByteArray, at: Int, digits: Int, unit: Int): Double? {
        val div = when (digits) { 1 -> 1.0; 2 -> 100.0; else -> 10.0 }
        return when (unit) {
            0 -> d.u16(at) / div
            1 -> d.u16(at) / div / 2
            2 -> d.u16(at) / div * LB
            else -> (d.u8(at) * 14 + d.u8(at + 1) / div) * LB
        }.takeIf { it > 0 }
    }

    private fun isQn(d: ByteArray) = d.size >= 19 && d.u8(0) == 0xAA && d.u8(1) == 0xBB

    /** Renpho and others that can't be connected to. */
    private fun qn(d: ByteArray): Act? {
        if (!isQn(d)) return null
        val kg = d.u16le(17) / 100.0
        if (kg !in .5..300.0) return null
        // One family marks a settled weight with another bit, and can be told by three bytes that never change.
        val ft26 = d.size >= 22 && d.u24(19) == 0x510E03
        return if (d.u8(15) and (if (ft26) 0x21 else 0x20) != 0) Act.Final(Reading(kg), true) else Act.Live(kg)
    }

    /** Mi Body Composition Scale. */
    private fun xiaomi2(d: ByteArray): Act? {
        if (d.size != 13 || d.u8(1) and 0x80 != 0) return null
        val pounds = d.u8(0) and 1 != 0
        val jin = d.u8(1) and 0x40 != 0
        val kg = mi(d.u16le(11), pounds, jin) ?: return null
        val ohm = d.u16le(9).takeIf { d.u8(1) and 2 != 0 && it in 1..2999 }?.toDouble()
        return if (d.u8(1) and 0x20 == 0) Act.Live(kg) else Act.Final(Reading(kg, ohm), ohm != null)
    }

    /** Mi Smart Scale. */
    private fun xiaomi1(d: ByteArray): Act? {
        if (d.size != 10 || d.u8(0) and 0x80 != 0) return null
        val kg = mi(d.u16le(1), d.u8(0) and 1 != 0, d.u8(0) and 0x10 != 0) ?: return null
        return if (d.u8(0) and 0x20 == 0) Act.Live(kg) else Act.Final(Reading(kg), true)
    }

    private fun mi(raw: Int, pounds: Boolean, jin: Boolean) = (if (pounds) raw / 100.0 * LB else if (jin) raw / 100.0 / 2 else raw / 200.0).takeIf { it > 0 }
}

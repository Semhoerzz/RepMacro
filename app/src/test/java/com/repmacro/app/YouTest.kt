package com.repmacro.app

import android.bluetooth.*
import android.bluetooth.le.*
import android.content.Context
import android.content.pm.PackageManager
import androidx.compose.ui.test.*
import com.repmacro.app.data.*
import com.repmacro.app.scale.ScaleReader
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowBluetoothDevice
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

/** Records follow from finished workouts. */
class RecordTest {
    private var id = 0L
    private fun workout(day: Int, vararg ex: Pair<String, List<Pair<Double?, Int>>>, done: Boolean = true, warmUp: Boolean = false): Workout {
        val s = Session(id = ++id, name = "W$id", startedAt = day * 86_400_000L, endedAt = if (done) day * 86_400_000L + 3_600_000 else null, updatedAt = 0)
        return Workout(s, ex.mapIndexed { i, (n, sets) -> ExerciseWithSets(SessionExercise(++id, s.id, i, n, n, emptyList(), emptyList()), sets.mapIndexed { j, (kg, r) -> WorkSet(++id, 0, j, kg, r, true, warmUp) }) })
    }

    @Test fun records() {
        val first = workout(1, "bench" to listOf(80.0 to 5, 80.0 to 4), "pull-up" to listOf(null to 8))
        val same = workout(2, "bench" to listOf(80.0 to 5), "pull-up" to listOf(null to 8))
        val reps = workout(3, "bench" to listOf(80.0 to 6), "pull-up" to listOf(null to 10))
        val heavy = workout(4, "bench" to listOf(90.0 to 1), "pull-up" to listOf(10.0 to 3))
        val warm = workout(5, "bench" to listOf(200.0 to 1), warmUp = true)
        val b = RecordBook(listOf(heavy, warm, reps, same, first))
        // The first time is something to beat, not a record.
        assertEquals(setOf(reps.session.id, heavy.session.id), b.broken.keys)
        assertEquals(listOf(RecordKind.ONE_REP), b.broken.getValue(reps.session.id).single { it.key == "bench" }.kinds)
        assertEquals(10, b.broken.getValue(reps.session.id).single { it.key == "pull-up" }.set.reps)
        assertEquals("weights instead of bodyweight is another thing", listOf("bench"), b.broken.getValue(heavy.session.id).map { it.key })
        val bench = b.bests.single { it.key == "bench" }
        assertEquals(90.0, bench.top.value, 0.0); assertEquals(96.0, bench.best.getValue(RecordKind.ONE_REP).value, 1e-9)
        // The one in progress is compared with what is finished, and doesn't count itself yet.
        val now = workout(6, "bench" to listOf(92.5 to 2), done = false)
        assertEquals(listOf(RecordKind.WEIGHT, RecordKind.ONE_REP), b.compare(now).single().kinds)
        assertEquals(90.0, RecordBook(listOf(heavy, now)).bests.first { it.key == "bench" }.top.value, 0.0)
        // Without the heavy one, the older record stands again.
        assertEquals(80.0, RecordBook(listOf(first, same, reps)).bests.single { it.key == "bench" }.top.value, 0.0)
        val sum = lifted(listOf(first, heavy, now)); assertEquals(2, sum.workouts); assertEquals(80.0 * 9 + 90 + 30, sum.kg, 1e-9); assertEquals(first, sum.heaviest)
    }

    @Test fun units() {
        assertEquals("80.2 kg", Measures().weighText(80.24)); assertEquals("176.9 lb", Measures(body = BodyUnit.LB).weighText(80.24))
        assertEquals("12 st 8.9 lb", Measures(body = BodyUnit.STONE).weighText(80.24)); assertEquals("13 st 0 lb", Measures(body = BodyUnit.STONE).weighText(182 * LB))
        assertEquals("−1.2 kg", Measures().changeSigned(-1.2)); assertEquals("+2.2 lb", Measures(body = BodyUnit.LB).changeSigned(1.0)); assertEquals("0 kg", Measures().changeSigned(.01))
    }
}

@OptIn(ExperimentalTestApi::class)
class YouTest : Driver() {
    override fun prepare() { super.prepare(); app.repo.settings.update { it.copy(profile = me) } }
    private val me = Profile(Sex.MALE, 1996, 180.0, 82.0, ActivityLevel.entries[1], Aim.entries[0])
    private fun saved() = runBlocking { app.repo.body.weighIns().first() }
    private fun field(label: String) = rule.onNode(hasSetTextAction() and hasText(label))
    private fun waitFor(what: () -> Boolean) = rule.waitUntil(10_000) { rule.waitForIdle(); org.robolectric.shadows.ShadowLooper.idleMainLooper(); what() }
    private val kg get() = app.repo.settings.prefs.value.profile.weightKg

    private fun months() = runBlocking {
        val day = { back: Long -> LocalDate.now().minusDays(back).atTime(7, 30).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli() }
        listOf(80L to 84.6, 71L to 84.1, 60L to 83.7, 49L to 83.9, 37L to 83.0, 28L to 82.8, 20L to 82.1, 13L to 82.3, 6L to 81.4, 1L to 81.2)
            .forEach { (b, w) -> app.repo.saveWeighIn(WeighIn(at = day(b), kg = w, fat = if (b < 30) 20 + b / 20.0 * 2 else null, source = if (b < 30) "MY_SCALE" else "")) }
    }

    @Test fun page() {
        seed(); months(); tab("You"); see("Edit profile"); scrollTo("Personal info"); see("180 cm"); see("81.2 kg"); shot("you-1")
        assertEquals(81.2, kg!!, 0.0)
        scrollTo("25.1"); see("Last 30 days")
        scrollTo("Total weight lifted"); shot("you-2"); scrollTo("Personal records"); shot("you-3")
        rule.onAllNodes(hasScrollToNodeAction())[0].performTouchInput { repeat(4) { swipeUp() } }; shot("you-4")
        scrollTo("All weigh-ins"); tap("All weigh-ins"); see("MY_SCALE"); shot("weight")
        rule.onNodeWithContentDescription("Back").performClick()
        tab("Workout"); see("lifted"); scrollTo("Sessions"); shot("you-workouts")
    }

    @Test fun byHand() {
        tab("You"); see("Edit profile"); scrollTo("Add weight"); see("82 kg"); tap("Add weight"); see("Body fat (optional)"); field("Weight").performTextInput("81,5"); field("Body fat (optional)").performTextInput("21"); shot("weigh-add")
        tap("Save"); see("81.5 kg"); waitFor { saved().size == 1 }; assertEquals(21.0, saved()[0].fat!!, 0.0); waitFor { kg == 81.5 }
        tap("All weigh-ins"); tap("Today"); see("Weigh-in"); field("Weight").performTextReplacement("80"); tap("Save"); waitFor { saved().single().kg == 80.0 && kg == 80.0 }
        see("80 kg"); tap("Today"); tap("Delete"); waitFor { saved().isEmpty() }; tap("Undo"); waitFor { saved().size == 1 }
        // A weight typed in with the personal info counts too.
        rule.onNodeWithContentDescription("Back").performClick(); see("All weigh-ins"); scrollTo("Personal info"); tap("Edit"); see("Year you were born"); field("Weight").performTextReplacement("79"); rule.waitForIdle()
        tap("Cancel"); waitFor { saved().size == 2 }; assertEquals(79.0, saved()[0].kg, 0.0)
    }

    @Test fun fromOtherApps() = runBlocking {
        val now = System.currentTimeMillis()
        app.repo.saveWeighIn(WeighIn(at = now - 60_000, kg = 80.0))
        fun other(id: String, ago: Long, kg: Double) = WeighIn(uuid = IMPORT_PREFIX + id, at = now - ago, kg = kg, source = "Fitdays", dirty = false)
        val all = listOf(other("a", 90_000, 80.05), other("b", 86_400_000, 80.6))
        assertTrue(app.repo.takeWeighIns(all, now - 9 * 86_400_000, now))
        assertEquals("the same moment counts once", listOf(80.0, 80.6), saved().map { it.kg })
        // Removed here, it stays away; removed there, it goes here too.
        app.repo.removeWeighIn(saved()[1]); assertFalse(app.repo.takeWeighIns(all, now - 9 * 86_400_000, now)); assertEquals(1, saved().size)
        assertTrue(app.repo.takeWeighIns(all + other("c", 2 * 86_400_000, 81.0), now - 9 * 86_400_000, now)); assertEquals(2, saved().size)
        assertTrue(app.repo.takeWeighIns(all, now - 9 * 86_400_000, now)); assertEquals(1, saved().size)
        assertTrue("only its own go out", app.repo.body.dirty().all { it.kg == 80.0 })
    }

    @Test fun newRecord() {
        runBlocking {
            val x = app.library.search("barbell curl", emptyList(), null).first { it.name == "Barbell Curl" }
            suspend fun workout(ago: Int, kg: Double, end: Boolean) {
                val start = System.currentTimeMillis() - ago * 86_400_000L
                val id = app.repo.training.insert(Session(name = "Arms", startedAt = start, endedAt = if (end) start + 2_400_000 else null, updatedAt = start))
                app.repo.addExercise(id, x, 2)
                app.repo.training.workout(id)!!.exercises[0].sets.forEach { app.repo.saveSet(it.copy(weightKg = kg, reps = 8, done = end)) }
            }
            workout(9, 30.0, true); workout(0, 32.5, false)
        }
        tab("Workout"); tap("Continue workout"); see("Barbell Curl")
        rule.onAllNodes(hasText("New record", substring = true)).assertCountEquals(0)
        rule.onNodeWithContentDescription("Done", substring = true, useUnmergedTree = false).let { runCatching { it.performClick() } }
        rule.onAllNodes(isToggleable())[0].performClick(); see("New record: 32.5 kg × 8"); see("260 kg"); shot("record-1")
        tap("Finish"); see("Total weight lifted"); see("520 kg"); see("1 new record"); shot("record-2")
        rule.onNodeWithContentDescription("Back").performClick(); see("My workouts"); scrollTo("1 new record"); see("520 kg lifted"); shot("record-3")
        tap("1 new record"); see("Total weight lifted"); see("New record: 32.5 kg × 8"); shot("record-4")
        tab("You".also { rule.onNodeWithContentDescription("Back").performClick() }); see("Edit profile"); scrollTo("One-rep max about"); see("32.5 kg × 8")
    }

    // --- a pretend scale ---

    private val adapter get() = app.getSystemService(BluetoothManager::class.java).adapter
    private fun hex(s: String) = s.filter { !it.isWhitespace() }.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
    private fun bluetooth() {
        shadowOf(app.packageManager).setSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE, true); shadowOf(adapter).setEnabled(true)
        shadowOf(app).grantPermissions(*ScaleReader.NEEDED.toTypedArray())
    }
    private fun advertise(address: String, name: String, payload: ByteArray) {
        val n = name.toByteArray(); val raw = byteArrayOf((n.size + 1).toByte(), 9) + n + payload
        val rec = ScanRecord::class.java.getMethod("parseFromBytes", ByteArray::class.java).invoke(null, raw) as ScanRecord
        val r = ScanResult(adapter.getRemoteDevice(address), 0, 1, 0, 0, 0, -50, 0, rec, 0L)
        rule.runOnUiThread { shadowOf(adapter.bluetoothLeScanner).scanCallbacks.forEach { it.onScanResult(1, r) } }
    }

    @Test fun broadcast() {
        tab("You"); waitFor { rule.onAllNodes(hasScrollToNodeAction()).fetchSemanticsNodes().isNotEmpty() && rule.onAllNodes(hasText("All") or hasText("Edit profile")).fetchSemanticsNodes().isNotEmpty() }; bluetooth(); scrollTo("Use a scale"); tap("Use a scale"); see("Looking for your scale"); shot("scale-1")
        fun fitdays(tail: String) = byteArrayOf(15, 0xFF.toByte(), 0xAC.toByte(), 0xA0.toByte()) + hex("563412EEFFC0$tail")
        advertise("11:22:33:44:55:66", "Headphones", byteArrayOf())
        advertise("C0:FF:EE:12:34:56", "AAA002", fitdays("A0CD84660DA4")); see("Stand still"); shot("scale-2")
        advertise("C0:FF:EE:12:34:56", "AAA002", fitdays("20CD84580DB6")); see("75 kg"); see("Stay on the scale")
        // 528 ohm, the same way: 0210 xor A0A0.
        advertise("C0:FF:EE:12:34:56", "AAA002", fitdays("A2B0A0A206BA")); see("Body fat"); shot("scale-3")
        tap("Save"); waitFor { saved().size == 1 }
        val w = saved()[0]; assertEquals(75.0, w.kg, 0.0); assertEquals("AAA002", w.source); assertTrue("${w.fat}", w.fat!! in 10.0..30.0); see("75 kg")
        waitFor { shadowOf(adapter.bluetoothLeScanner).scanCallbacks.isEmpty() }
    }

    /** Before Android 12, permissions and Bluetooth calls were different. */
    @Test @Config(sdk = [29]) fun connectedOnOlderAndroid() {
        shadowOf(app.getSystemService(android.location.LocationManager::class.java)).setLocationEnabled(false)
        tab("You"); waitFor { rule.onAllNodes(hasScrollToNodeAction()).fetchSemanticsNodes().isNotEmpty() && rule.onAllNodes(hasText("All") or hasText("Edit profile")).fetchSemanticsNodes().isNotEmpty() }; bluetooth(); scrollTo("Use a scale"); tap("Use a scale"); see("Location is off"); rule.onNodeWithContentDescription("Back").performClick()
        shadowOf(app.getSystemService(android.location.LocationManager::class.java)).setLocationEnabled(true)
        weighConnected()
    }
    @Test fun connected() = weighConnected()
    private fun weighConnected() {
        tab("You"); waitFor { rule.onAllNodes(hasScrollToNodeAction()).fetchSemanticsNodes().isNotEmpty() && rule.onAllNodes(hasText("All") or hasText("Edit profile")).fetchSemanticsNodes().isNotEmpty() }; bluetooth(); scrollTo("Use a scale"); tap("Use a scale"); see("Looking for your scale")
        advertise("C0:00:00:00:00:07", "icomon", byteArrayOf()); waitFor { shadowOf(adapter.getRemoteDevice("C0:00:00:00:00:07")).bluetoothGatts.isNotEmpty() }
        see("Connecting to icomon")
        val gatt = shadowOf(adapter.getRemoteDevice("C0:00:00:00:00:07")).bluetoothGatts[0]; val line = shadowOf(gatt)
        fun id(s: Int) = UUID.fromString("0000%04x-0000-1000-8000-00805f9b34fb".format(s))
        val out = BluetoothGattCharacteristic(id(0xFFB1), BluetoothGattCharacteristic.PROPERTY_WRITE, BluetoothGattCharacteristic.PERMISSION_WRITE)
        val into = BluetoothGattCharacteristic(id(0xFFB2), BluetoothGattCharacteristic.PROPERTY_NOTIFY, 0).also { it.addDescriptor(BluetoothGattDescriptor(id(0x2902), BluetoothGattDescriptor.PERMISSION_WRITE)) }
        line.addDiscoverableService(BluetoothGattService(id(0xFFB0), 0).also { it.addCharacteristic(out); it.addCharacteristic(into) })
        line.allowCharacteristicNotification(into)
        rule.runOnUiThread { line.gattCallback.onConnectionStateChange(gatt, 0, BluetoothProfile.STATE_CONNECTED) }
        see("Connected to icomon"); shot("scale-4")
        waitFor { line.latestWrittenBytes?.let { it.size == 8 && it[2] == 0xFE.toByte() } == true }
        @Suppress("DEPRECATION") fun says(s: String) = rule.runOnUiThread {
            if (android.os.Build.VERSION.SDK_INT >= 33) line.gattCallback.onCharacteristicChanged(gatt, into, hex(s)) else { into.value = hex(s); line.gattCallback.onCharacteristicChanged(gatt, into) }
        }
        says("AC 02 1F 40 00 00 CE 2D"); see("80 kg"); see("Stand still"); says("AC 02 1F 40 00 00 CA 29"); says("AC 02 FD 01 02 05 CB D0"); see("Body fat")
        tap("Save"); waitFor { saved().size == 1 }; assertEquals("icomon", saved()[0].source)
    }

    @Test fun problems() {
        tab("You"); see("Edit profile"); scrollTo("Use a scale"); tap("Use a scale"); see("No Bluetooth here"); rule.onNodeWithContentDescription("Back").performClick()
        shadowOf(app.packageManager).setSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE, true); tap("Use a scale"); see("Connect your scale"); see("devices nearby"); shot("scale-5"); rule.onNodeWithContentDescription("Back").performClick()
        bluetooth(); shadowOf(adapter).setEnabled(false); tap("Use a scale"); see("Bluetooth is off")
    }
}

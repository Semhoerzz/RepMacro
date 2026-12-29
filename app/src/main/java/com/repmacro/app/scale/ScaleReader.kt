package com.repmacro.app.scale

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.BluetoothStatusCodes
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.core.location.LocationManagerCompat
import com.repmacro.app.data.Reading
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.UUID

enum class ScaleStep { IDLE, SEARCHING, CONNECTING, WEIGHING }
enum class ScaleProblem { NO_BLUETOOTH, NOT_ALLOWED, OFF, LOCATION_OFF, FAILED }

data class ScaleState(
    val step: ScaleStep = ScaleStep.IDLE, val problem: ScaleProblem? = null, val name: String = "",
    val live: Double? = null, val result: Reading? = null, val complete: Boolean = false, val stored: List<Reading> = emptyList(),
)

private fun short(id: UUID): Int? = id.toString().takeIf { it.startsWith("0000") && it.endsWith("-0000-1000-8000-00805f9b34fb") }?.substring(4, 8)?.toInt(16)
private val SWITCH: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")

/** Looks for scales nearby and listens to them, only while its screen is open. Everything here runs on the main thread. */
@SuppressLint("MissingPermission") // start() checks.
class ScaleReader(private val context: Context) {
    private val now = MutableStateFlow(ScaleState())
    val state: StateFlow<ScaleState> = now

    private val main = Handler(Looper.getMainLooper())
    private val adapter get() = context.getSystemService(BluetoothManager::class.java)?.adapter
    private var person: Person? = null
    private var weighing = Weighing()
    private var chosen: String? = null
    private var scanning = false
    private var gatt: BluetoothGatt? = null
    private var talk: Talk? = null
    /** Looked like a scale, but turned out to speak something unknown. */
    private val strangers = mutableSetOf<String>()

    fun start(p: Person) {
        stop()
        person = p
        weighing = Weighing(); chosen = null; strangers.clear()
        val problem = when {
            !context.packageManager.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE) || adapter == null -> ScaleProblem.NO_BLUETOOTH
            NEEDED.any { context.checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED } -> ScaleProblem.NOT_ALLOWED
            adapter?.isEnabled != true -> ScaleProblem.OFF
            // Older versions of Android treat looking for Bluetooth devices as looking for a place.
            Build.VERSION.SDK_INT < 31 && context.getSystemService(LocationManager::class.java)?.let(LocationManagerCompat::isLocationEnabled) == false -> ScaleProblem.LOCATION_OFF
            else -> null
        }
        now.value = ScaleState(if (problem == null) ScaleStep.SEARCHING else ScaleStep.IDLE, problem)
        if (problem == null) scan()
    }

    /** Leaves the result standing. */
    fun stop() {
        main.removeCallbacksAndMessages(null)
        stopScan(); hangUp()
        if (now.value.step != ScaleStep.IDLE) now.value = now.value.copy(step = ScaleStep.IDLE)
    }

    // --- listening to everything around ---

    private fun scan() {
        val s = adapter?.bluetoothLeScanner ?: return fail(ScaleProblem.OFF)
        if (scanning) return
        scanning = true
        // Without a filter, because many scales don't say what they are.
        s.startScan(null, ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build(), found)
    }
    private fun stopScan() {
        if (!scanning) return
        scanning = false
        // Gone when Bluetooth was switched off in the meantime.
        runCatching { adapter?.bluetoothLeScanner?.stopScan(found) }
    }
    private fun fail(p: ScaleProblem) { stop(); now.value = ScaleState(problem = p) }

    private val found = object : ScanCallback() {
        override fun onScanResult(type: Int, r: ScanResult) { main.post { if (scanning) heard(r) } }
        override fun onBatchScanResults(all: List<ScanResult>) = all.forEach { onScanResult(0, it) }
        override fun onScanFailed(code: Int) { if (code != SCAN_FAILED_ALREADY_STARTED) main.post { if (scanning) fail(ScaleProblem.FAILED) } }
    }

    private fun heard(r: ScanResult) {
        val rec = r.scanRecord ?: return
        val h = Heard(
            r.device.address, rec.deviceName ?: r.device.name ?: "", rec.serviceUuids.orEmpty().mapNotNull { short(it.uuid) }.toSet(),
            rec.manufacturerSpecificData?.let { m -> (0 until m.size()).associate { m.keyAt(it) to m.valueAt(it) } }.orEmpty(),
            rec.serviceData.orEmpty().mapNotNull { (id, d) -> short(id.uuid)?.let { it to d } }.toMap(),
        )
        // Once a scale has a result, the ones of neighbors no longer matter.
        if (chosen != null && chosen != h.address && weighing.result != null) return
        if (Air.broadcasts(h)) {
            val a = Air.hear(h) ?: return
            if (chosen != h.address) { chosen = h.address; weighing = Weighing() }
            take(a, h.name)
        } else if (gatt == null && weighing.result == null && h.address !in strangers && Talk.knows(h)) connect(r.device, h)
    }

    private fun take(a: Act, name: String) {
        weighing.take(a)
        val w = weighing
        now.value = ScaleState(ScaleStep.WEIGHING, null, name.trim(), w.live, w.result, w.complete, w.stored.toList())
        if (w.complete) main.postDelayed({ stop() }, 1500)
    }

    // --- talking to one scale ---

    private val waiting = ArrayDeque<(BluetoothGatt) -> Boolean>()
    private var busy = false
    private val giveUp = Runnable { busy = false; next() }

    private fun connect(d: BluetoothDevice, h: Heard) {
        stopScan()
        now.value = now.value.copy(step = ScaleStep.CONNECTING, name = h.name.trim())
        chosen = h.address
        gatt = d.connectGatt(context, false, Line(h), BluetoothDevice.TRANSPORT_LE)
        main.postDelayed(noAnswer, 20_000)
    }
    private val noAnswer = Runnable { if (talk == null) searchOn() }

    private fun hangUp() {
        talk = null; waiting.clear(); busy = false
        gatt?.let { runCatching { it.disconnect(); it.close() } }
        gatt = null
    }
    private fun searchOn() {
        main.removeCallbacksAndMessages(null)
        hangUp()
        if (weighing.result != null) return stop()
        chosen = null
        now.value = now.value.copy(step = ScaleStep.SEARCHING, name = "", live = null)
        scan()
    }

    /** Bluetooth does one thing at a time; what comes too early is silently dropped. */
    private fun queue(what: (BluetoothGatt) -> Boolean) { waiting += what; next() }
    private fun next() {
        val g = gatt ?: return
        while (!busy && waiting.isNotEmpty()) if (waiting.removeFirst()(g)) { busy = true; main.postDelayed(giveUp, 3000) }
    }
    private fun done() { main.removeCallbacks(giveUp); busy = false; next() }

    private fun follow(acts: List<Act>, h: Heard) {
        for (a in acts) when (a) {
            is Act.Send -> queue { g -> write(g, a) }
            is Act.Later -> main.postDelayed({ if (talk != null) follow(a.then(), h) }, a.ms)
            else -> take(a, h.name)
        }
    }

    private fun char(g: BluetoothGatt, id: Int) = g.services.find { short(it.uuid) == talk?.service }?.characteristics?.find { short(it.uuid) == id }

    @Suppress("DEPRECATION")
    private fun write(g: BluetoothGatt, a: Act.Send): Boolean {
        val c = char(g, a.to) ?: return false
        val type = if (c.properties and BluetoothGattCharacteristic.PROPERTY_WRITE != 0) BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT else BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
        if (Build.VERSION.SDK_INT >= 33) return g.writeCharacteristic(c, a.bytes, type) == BluetoothStatusCodes.SUCCESS
        c.writeType = type; c.value = a.bytes
        return g.writeCharacteristic(c)
    }

    @Suppress("DEPRECATION")
    private fun listen(g: BluetoothGatt, id: Int): Boolean {
        val c = char(g, id) ?: return false
        if (!g.setCharacteristicNotification(c, true)) return false
        val d = c.getDescriptor(SWITCH) ?: return false
        val on = if (c.properties and BluetoothGattCharacteristic.PROPERTY_NOTIFY != 0) BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE else BluetoothGattDescriptor.ENABLE_INDICATION_VALUE
        if (Build.VERSION.SDK_INT >= 33) return g.writeDescriptor(d, on) == BluetoothStatusCodes.SUCCESS
        d.value = on
        return g.writeDescriptor(d)
    }

    private inner class Line(private val h: Heard) : BluetoothGattCallback() {
        private fun here(g: BluetoothGatt, what: () -> Unit) { main.post { if (g === gatt) what() } }

        override fun onConnectionStateChange(g: BluetoothGatt, status: Int, new: Int) = here(g) {
            if (new == BluetoothProfile.STATE_CONNECTED) g.discoverServices() else if (new == BluetoothProfile.STATE_DISCONNECTED) searchOn()
        }
        override fun onServicesDiscovered(g: BluetoothGatt, status: Int) = here(g) {
            val has = g.services.mapNotNull { s -> short(s.uuid)?.let { it to s.characteristics.mapNotNull { c -> short(c.uuid) }.toSet() } }.toMap()
            val t = Talk.with(h, has, person!!)
            if (t == null) { strangers += h.address; return@here searchOn() }
            talk = t
            main.removeCallbacks(noAnswer)
            now.value = now.value.copy(step = ScaleStep.WEIGHING)
            t.listen.forEach { id -> queue { listen(it, id) } }
            follow(t.start(), h)
        }
        override fun onDescriptorWrite(g: BluetoothGatt, d: BluetoothGattDescriptor, status: Int) = here(g) { done() }
        override fun onCharacteristicWrite(g: BluetoothGatt, c: BluetoothGattCharacteristic, status: Int) = here(g) { done() }
        override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic, value: ByteArray) = here(g) {
            val from = short(c.uuid) ?: return@here
            // Whatever a scale sends, it must not be able to stop the app.
            talk?.let { t -> follow(runCatching { t.heard(from, value) }.getOrDefault(emptyList()), h) }
        }
        @Suppress("DEPRECATION") @Deprecated("For Android 12 and lower")
        override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic) { c.value?.let { onCharacteristicChanged(g, c, it.copyOf()) } }
    }

    companion object {
        val NEEDED = if (Build.VERSION.SDK_INT >= 31) listOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT) else listOf(Manifest.permission.ACCESS_FINE_LOCATION)
    }
}

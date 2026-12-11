package com.h4control.ble

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothGattService
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.os.Build
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** One device in the diagnose scan (every BLE device, no filter). */
data class DiagDevice(val mac: String, val advert: AdvertData) {
    /** Family guess from the advertisement alone, before connecting. */
    val hint: FamilyMatch by lazy { BulbFingerprint.match(advert, null).first() }
}

data class DiagState(
    val scanning: Boolean = false,
    val devices: List<DiagDevice> = emptyList(),
    /** MAC being diagnosed right now. */
    val busy: String? = null,
    val step: String = "",
    val report: BulbReport? = null,
)

/**
 * "Diagnose a bulb": scans every BLE device and, for the one the user taps, connects and reads the
 * whole GATT table. It never writes: no commands, no CCCD (notification) enable, no MTU request,
 * no bonding. Only reads, so an unknown bulb cannot be put into a strange mode.
 */
@SuppressLint("MissingPermission")
class BulbDiagnoser(private val context: Context, private val scope: CoroutineScope, private val header: () -> String) {
    private val _state = MutableStateFlow(DiagState())
    val state: StateFlow<DiagState> = _state

    private var scanTimeout: Job? = null
    private var job: Job? = null

    private val adapter get() =
        (context.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager).adapter

    /** Screenshots: show this list and report, no Bluetooth. */
    fun demo(devices: List<DiagDevice>, report: BulbReport?) {
        _state.value = DiagState(devices = devices, report = report)
    }

    // ---------------------------------------------------------------- scan

    private val scanCallback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) = add(result)
        override fun onBatchScanResults(results: MutableList<ScanResult>) = results.forEach(::add)
        override fun onScanFailed(errorCode: Int) {
            BleLog.err(null, "diagnose scan failed, error $errorCode")
            _state.update { it.copy(scanning = false) }
        }
    }

    private fun add(r: ScanResult) {
        val rec = r.scanRecord
        val mfr = buildMap {
            rec?.manufacturerSpecificData?.let { m -> for (k in 0 until m.size()) put(m.keyAt(k), m.valueAt(k)) }
        }
        val advert = AdvertData(
            name = rec?.deviceName ?: try { r.device.name } catch (_: SecurityException) { null },
            rssi = r.rssi,
            connectable = if (Build.VERSION.SDK_INT >= 26) r.isConnectable else null,
            txPower = rec?.txPowerLevel?.takeIf { it != Int.MIN_VALUE },
            serviceUuids = rec?.serviceUuids.orEmpty().map { it.uuid },
            manufacturerData = mfr,
            serviceData = rec?.serviceData.orEmpty().mapKeys { it.key.uuid },
            raw = rec?.bytes,
        )
        _state.update { s ->
            val i = s.devices.indexOfFirst { it.mac == r.device.address }
            if (i < 0) s.copy(devices = s.devices + DiagDevice(r.device.address, advert))
            else {
                val old = s.devices[i].advert
                // Advert and scan response arrive separately: keep what the other one had.
                val merged = advert.copy(
                    name = advert.name ?: old.name,
                    txPower = advert.txPower ?: old.txPower,
                    serviceUuids = (old.serviceUuids + advert.serviceUuids).distinct(),
                    manufacturerData = old.manufacturerData + advert.manufacturerData,
                    serviceData = old.serviceData + advert.serviceData,
                )
                s.copy(devices = s.devices.toMutableList().also { it[i] = DiagDevice(r.device.address, merged) })
            }
        }
    }

    fun startScan() {
        val scanner = adapter?.takeIf { it.isEnabled }?.bluetoothLeScanner ?: return
        stopScan()
        _state.update { it.copy(devices = emptyList(), report = null) }
        val settings = ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build()
        try {
            scanner.startScan(emptyList(), settings, scanCallback)
        } catch (_: SecurityException) {
            return
        }
        _state.update { it.copy(scanning = true) }
        scanTimeout = scope.launch {
            delay(20_000)
            stopScan()
        }
    }

    fun stopScan() {
        scanTimeout?.cancel()
        scanTimeout = null
        if (!_state.value.scanning) return
        try {
            adapter?.bluetoothLeScanner?.stopScan(scanCallback)
        } catch (_: Exception) {
        }
        _state.update { it.copy(scanning = false) }
    }

    fun sortBySignal() = _state.update { s -> s.copy(devices = s.devices.sortedByDescending { it.advert.rssi }) }

    fun closeReport() = _state.update { it.copy(report = null) }

    fun cancel() {
        job?.cancel()
        _state.update { it.copy(busy = null, step = "") }
    }

    // ---------------------------------------------------------------- GATT dump

    /** Results of the one GATT operation in flight (Android allows only one at a time). */
    private class Pending {
        var connect = CompletableDeferred<Int>()
        var services = CompletableDeferred<Int>()
        var read = CompletableDeferred<Pair<Int, ByteArray?>>()
    }

    fun diagnose(mac: String) {
        if (_state.value.busy != null) return
        stopScan()
        val advert = _state.value.devices.firstOrNull { it.mac == mac }?.advert
        _state.update { it.copy(busy = mac, step = "Connecting…", report = null) }
        job = scope.launch {
            val started = System.currentTimeMillis()
            val p = Pending()
            var gatt: BluetoothGatt? = null
            var services: List<ServiceDump>? = null
            var failure: String? = null
            val cb = object : BluetoothGattCallback() {
                override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
                    if (newState == BluetoothProfile.STATE_CONNECTED) p.connect.complete(status)
                    else {
                        p.connect.complete(if (status == 0) -1 else status)
                        // Fail whatever was waiting.
                        p.services.complete(-1)
                        p.read.complete(-1 to null)
                    }
                }
                override fun onServicesDiscovered(g: BluetoothGatt, status: Int) { p.services.complete(status) }

                override fun onCharacteristicRead(g: BluetoothGatt, c: BluetoothGattCharacteristic, value: ByteArray, status: Int) {
                    p.read.complete(status to value)
                }
                @Deprecated("API < 33")
                @Suppress("DEPRECATION")
                override fun onCharacteristicRead(g: BluetoothGatt, c: BluetoothGattCharacteristic, status: Int) {
                    p.read.complete(status to c.value)
                }
                override fun onDescriptorRead(g: BluetoothGatt, d: BluetoothGattDescriptor, status: Int, value: ByteArray) {
                    p.read.complete(status to value)
                }
                @Deprecated("API < 33")
                @Suppress("DEPRECATION")
                override fun onDescriptorRead(g: BluetoothGatt, d: BluetoothGattDescriptor, status: Int) {
                    p.read.complete(status to d.value)
                }
            }
            try {
                val device: BluetoothDevice = adapter!!.getRemoteDevice(mac)
                BleLog.conn(mac, "diagnose: connecting (read-only)")
                gatt = device.connectGatt(context, false, cb, BluetoothDevice.TRANSPORT_LE)
                val c = withTimeoutOrNull(15_000) { p.connect.await() }
                if (c == null) error("connect timeout (15 s); is the bulb powered and not connected to another phone?")
                if (c != 0) error("connect failed, ${BleLog.gattStatus(c)}")
                step("Discovering services…")
                delay(300)
                if (gatt?.discoverServices() != true) error("discoverServices refused")
                val d = withTimeoutOrNull(15_000) { p.services.await() }
                if (d == null) error("service discovery timeout")
                if (d != 0) error("service discovery failed, ${BleLog.gattStatus(d)}")
                val list = gatt!!.services.orEmpty()
                val total = list.sumOf { it.characteristics.size }
                var n = 0
                services = list.map { s ->
                    ServiceDump(
                        s.uuid, s.type == BluetoothGattService.SERVICE_TYPE_PRIMARY,
                        s.characteristics.map { ch ->
                            n++
                            step("Reading $n / $total: ${BulbFingerprint.shortName(ch.uuid)}")
                            dumpCharacteristic(gatt!!, p, ch)
                        },
                    )
                }
            } catch (e: IllegalStateException) {
                failure = e.message
            } catch (e: SecurityException) {
                failure = "no Bluetooth permission: ${e.message}"
            } catch (e: IllegalArgumentException) {
                failure = "bad address: ${e.message}"
            } finally {
                try { gatt?.disconnect(); gatt?.close() } catch (_: Exception) {}
            }
            val report = BulbReport(
                header = header(), mac = mac, advert = advert, services = services, error = failure,
                durationMs = System.currentTimeMillis() - started,
            )
            BleLog.conn(mac, "diagnose: done, ${services?.size ?: 0} services" + (failure?.let { ", error: $it" } ?: ""))
            _state.update { it.copy(busy = null, step = "", report = report) }
        }
    }

    private fun step(text: String) = _state.update { it.copy(step = text) }

    private suspend fun dumpCharacteristic(g: BluetoothGatt, p: Pending, ch: BluetoothGattCharacteristic): CharacteristicDump {
        var value: ByteArray? = null
        var err: String? = null
        if ((ch.properties and BluetoothGattCharacteristic.PROPERTY_READ) != 0) {
            val (st, v) = read(p) {
                g.readCharacteristic(ch)
            }
            if (st == 0) value = v else err = readError(st)
        } else err = "not readable"
        val descriptors = ch.descriptors.map { d ->
            val (st, v) = read(p) {
                g.readDescriptor(d)
            }
            DescriptorDump(d.uuid, if (st == 0) v else null, if (st == 0) null else readError(st))
        }
        return CharacteristicDump(ch.uuid, ch.properties, value, err, descriptors)
    }

    private suspend fun read(p: Pending, start: () -> Boolean): Pair<Int, ByteArray?> {
        p.read = CompletableDeferred()
        if (!start()) return READ_REFUSED to null
        return withTimeoutOrNull(5_000) { p.read.await() } ?: (READ_TIMEOUT to null)
    }

    private fun readError(st: Int) = when (st) {
        READ_REFUSED -> "read refused by Android"
        READ_TIMEOUT -> "read timeout"
        -1 -> "disconnected"
        2 -> "read not permitted"
        5, 15 -> "needs pairing/encryption (${BleLog.gattStatus(st)})"
        else -> BleLog.gattStatus(st)
    }

    private fun error(msg: String): Nothing = throw IllegalStateException(msg)

    private companion object {
        const val READ_REFUSED = -2
        const val READ_TIMEOUT = -3
    }
}

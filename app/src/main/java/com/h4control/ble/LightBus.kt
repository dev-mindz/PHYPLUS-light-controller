package com.h4control.ble

import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.os.ParcelUuid
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

data class ScannedDevice(
    val mac: String,
    val name: String?,
    val rssi: Int,
    /** Advertises a lamp service we know (FF01, or a Kingto signature). */
    val advertisesService: Boolean,
    /** Looks like a Kingto lamp (FFD5/FFD0 service or manufacturer id 0xD707). */
    val kingto: Boolean = false,
)

/** Owns every lamp connection and the BLE scanner. */
@SuppressLint("MissingPermission")
class LightBus(
    private val context: Context,
    private val scope: CoroutineScope,
    private val onMaxDetected: (mac: String) -> Unit,
    private val onReady: (mac: String) -> Unit,
    private val onName: (mac: String, name: String) -> Unit = { _, _ -> },
) {
    private val connections = ConcurrentHashMap<String, LightConnection>()

    /** PIN per MAC for Kingto lamps that ask for one; the vendor default is "1234". */
    @Volatile var kingtoPins: Map<String, String> = emptyMap()

    fun kingtoPin(mac: String): String = kingtoPins[mac] ?: DEFAULT_KINGTO_PIN

    /** Send the (new) PIN to this lamp now, if it is connected. */
    fun resendKingtoPin(mac: String) {
        connections[mac]?.resendPin()
    }

    private val _links = MutableStateFlow<Map<String, LinkInfo>>(emptyMap())
    val links: StateFlow<Map<String, LinkInfo>> = _links

    private val _scanResults = MutableStateFlow<List<ScannedDevice>>(emptyList())
    val scanResults: StateFlow<List<ScannedDevice>> = _scanResults

    private val _scanning = MutableStateFlow(false)
    val scanning: StateFlow<Boolean> = _scanning

    private var scanTimeout: Job? = null

    private val adapter get() =
        (context.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager).adapter

    val bluetoothEnabled: Boolean get() = demo || adapter?.isEnabled == true

    /**
     * Demo mode (screenshots): no Bluetooth at all, every assigned lamp shows as connected and
     * the scan list shows [demoScan].
     */
    @Volatile var demo = false

    fun demoScan(list: List<ScannedDevice>) {
        _scanResults.value = list
    }

    /** Connect to exactly these MACs; drop everything else. */
    @Synchronized
    fun sync(macs: Set<String>, knownMax: Set<String>) {
        if (demo) {
            connections.values.forEach { it.stop() }
            connections.clear()
            _links.value = macs.associateWith { LinkInfo(it, LinkState.READY, deviceName = "KLightPlus" + it.takeLast(5).replace(":", "")) }
            return
        }
        (connections.keys - macs).forEach { mac ->
            connections.remove(mac)?.stop()
            _links.update { it - mac }
        }
        macs.forEach { mac ->
            if (!connections.containsKey(mac)) {
                val conn = LightConnection(context, mac, scope, mac in knownMax, onInfo = { info -> onInfo(info) }, kingtoPin = { kingtoPin(mac) })
                connections[mac] = conn
                _links.update { it + (mac to conn.info.value) }
                conn.start()
            } else {
                connections[mac]?.start() // restarts if it had given up (e.g. BT was off)
            }
        }
    }

    private fun onInfo(info: LinkInfo) {
        val prev = _links.value[info.mac]
        _links.update { it + (info.mac to info) }
        if (info.isMax && prev?.isMax != true) onMaxDetected(info.mac)
        if (info.deviceName != null && info.deviceName != prev?.deviceName) onName(info.mac, info.deviceName)
        if (info.state == LinkState.READY && prev?.state != LinkState.READY) onReady(info.mac)
    }

    fun sendColor(mac: String, cmd: ColorCmd) {
        connections[mac]?.sendColor(cmd)
    }

    fun sendControl(mac: String, builder: (isMax: Boolean) -> ByteArray) {
        connections[mac]?.sendControl(builder)
    }

    /**
     * Blink twice: off/on/off/on, then [restore] (or full white if null). Uses the existing link
     * when the lamp is assigned, otherwise opens a short temporary one.
     */
    suspend fun identify(mac: String, knownMax: Boolean, offByte: Int, restore: ColorCmd?, onBlinking: () -> Unit): Boolean {
        val existing = connections[mac]
        val conn = existing ?: LightConnection(context, mac, scope, knownMax, onInfo = { }, kingtoPin = { kingtoPin(mac) }).also { it.start() }
        BleLog.info("blink $mac (${if (existing != null) "assigned" else "temporary link"})")
        try {
            val ready = withTimeoutOrNull(15_000) { conn.info.first { it.state == LinkState.READY } } != null
            if (!ready) {
                BleLog.err(mac, "blink: could not connect")
                return false
            }
            if (existing == null) delay(400) // let the handshake frames go first
            onBlinking()
            repeat(2) {
                conn.sendColor(ColorCmd(100f, 0f, offByte)); delay(350)
                conn.sendColor(ColorCmd(100f, 100f, offByte)); delay(350)
            }
            conn.sendColor(restore ?: ColorCmd(100f, 100f, offByte))
            delay(300)
            return true
        } finally {
            if (existing == null) conn.stop()
        }
    }

    /**
     * Start/stop the lamps' built-in flash at the same moment. Each lamp runs its own timer from
     * the moment the command arrives, so: let every link go quiet, send OFF (resets a running
     * flash), let them go quiet again, then send ON to all lamps back to back.
     */
    suspend fun hwFlashSynced(macs: Collection<String>, on: Boolean) {
        val (kingto, all) = connections.filterKeys { it in macs }.values.toList().partition { it.info.value.kind == LampKind.KINGTO }
        kingto.forEach { it.setKingtoFlash(on) }
        all.forEach { it.awaitIdle() }
        if (on) {
            all.forEach { c -> c.sendControl { max -> Protocol.firmwareFlash(max, false) } }
            all.forEach { it.awaitIdle() }
        }
        all.forEach { c -> c.sendControl { max -> Protocol.firmwareFlash(max, on) } }
        BleLog.info("hw flash ${if (on) "ON" else "OFF"} (synced, ${all.size} PHYPLUS + ${kingto.size} Kingto lamps)")
    }

    fun sendRaw(mac: String, bytes: ByteArray) {
        connections[mac]?.sendRaw(bytes) ?: BleLog.err(mac, "not connected: raw frame dropped")
    }

    /** PHYPLUS control frame to every PHYPLUS lamp (Kingto lamps do not understand them). */
    fun sendControlAll(builder: (isMax: Boolean) -> ByteArray) {
        connections.values.filter { it.info.value.kind == LampKind.PHYPLUS }.forEach { it.sendControl(builder) }
    }

    // ---------------------------------------------------------------- scanning

    private val scanCallback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) = add(result)
        override fun onBatchScanResults(results: MutableList<ScanResult>) = results.forEach(::add)
        override fun onScanFailed(errorCode: Int) {
            BleLog.err(null, "scan failed, error $errorCode")
            _scanning.value = false
        }
    }

    private fun add(r: ScanResult) {
        val uuids = r.scanRecord?.serviceUuids.orEmpty()
        val kingto = uuids.any { it.uuid == KingtoProtocol.WRITE_SERVICE_UUID || it.uuid == KingtoProtocol.NOTIFY_SERVICE_UUID } ||
            r.scanRecord?.getManufacturerSpecificData(KingtoProtocol.MANUFACTURER_ID) != null
        val dev = ScannedDevice(
            mac = r.device.address,
            name = r.scanRecord?.deviceName ?: try { r.device.name } catch (_: SecurityException) { null },
            rssi = r.rssi,
            advertisesService = kingto || uuids.any { it.uuid == Protocol.SERVICE_UUID },
            kingto = kingto,
        )
        if (BleLog.verbose && _scanResults.value.none { it.mac == dev.mac }) {
            val rec = r.scanRecord
            val mfr = rec?.manufacturerSpecificData?.let { m ->
                (0 until m.size()).joinToString(" ") { k -> "%04X:".format(m.keyAt(k)) + Protocol.hex(m.valueAt(k)).replace(" ", "") }
            }
            BleLog.scan(
                dev.mac,
                "\"${dev.name}\" ${dev.rssi}dBm uuids=${uuids.joinToString(",") { it.uuid.toString().substring(4, 8) }}" +
                    (if (!mfr.isNullOrEmpty()) " mfr=$mfr" else "") +
                    " raw=${rec?.bytes?.let { Protocol.hex(it).replace(" ", "").trimEnd('0') } ?: "-"}",
            )
        }
        _scanResults.update { list ->
            val i = list.indexOfFirst { it.mac == dev.mac }
            val merged = if (i >= 0) dev.copy(name = dev.name ?: list[i].name,
                advertisesService = dev.advertisesService || list[i].advertisesService,
                kingto = dev.kingto || list[i].kingto) else dev
            // Stable order: update in place, append new devices at the bottom. Re-sorting on
            // every advertisement made the list jump around and rows hard to tap.
            if (i >= 0) list.toMutableList().also { it[i] = merged } else list + merged
        }
    }

    /** One-shot sort (strongest first); the order then stays fixed again. */
    fun sortBySignal() = _scanResults.update { it.sortedByDescending { d -> d.rssi } }

    /**
     * @param filtered only lamps: devices advertising the FF01 service (same filter as the
     * SPM LED app), or a Kingto signature (service FFD5/FFD0, or manufacturer id 0xD707 that the
     * AI Tricolor app checks). Filters stay on service/manufacturer data, never on the name.
     */
    fun startScan(filtered: Boolean) {
        if (demo) return
        val scanner = adapter?.takeIf { it.isEnabled }?.bluetoothLeScanner ?: return
        stopScan()
        _scanResults.value = emptyList()
        val filters = if (filtered) {
            listOf(
                ScanFilter.Builder().setServiceUuid(ParcelUuid(Protocol.SERVICE_UUID)).build(),
                ScanFilter.Builder().setServiceUuid(ParcelUuid(KingtoProtocol.WRITE_SERVICE_UUID)).build(),
                ScanFilter.Builder().setServiceUuid(ParcelUuid(KingtoProtocol.NOTIFY_SERVICE_UUID)).build(),
                ScanFilter.Builder().setManufacturerData(KingtoProtocol.MANUFACTURER_ID, ByteArray(0)).build(),
            )
        } else emptyList()
        val settings = ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build()
        try {
            scanner.startScan(filters, settings, scanCallback)
            _scanning.value = true
        } catch (_: SecurityException) {
            return
        }
        scanTimeout = scope.launch {
            delay(20_000)
            stopScan()
        }
    }

    fun stopScan() {
        scanTimeout?.cancel()
        scanTimeout = null
        if (!_scanning.value) return
        try {
            adapter?.bluetoothLeScanner?.stopScan(scanCallback)
        } catch (_: Exception) {
        }
        _scanning.value = false
    }
}

const val DEFAULT_KINGTO_PIN = "1234"

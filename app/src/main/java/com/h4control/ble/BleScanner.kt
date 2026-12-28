package com.h4control.ble

import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Most devices in a scan list. */
internal const val MAX_FOUND = 100

/** Adds a newly found device at the bottom; in a full list it takes the place of the weakest one, if it is stronger. */
internal fun <T> List<T>.plusFound(item: T, rssi: (T) -> Int): List<T> {
    if (size < MAX_FOUND) return this + item
    val weakest = indices.minBy { rssi(this[it]) }
    return if (rssi(item) > rssi(this[weakest])) toMutableList().also { it[weakest] = item } else this
}

/**
 * One BLE scan at a time, low latency, stopped after 20 s. Shared by [LightBus] (lamp list) and
 * [BulbDiagnoser] (every device); each owner keeps its own result list and "scanning" state.
 *
 * @param name for the log ("scan failed" / "diagnose scan failed").
 * @param isScanning / [setScanning] the owner's scanning flag.
 */
@SuppressLint("MissingPermission")
internal class BleScanner(
    private val context: Context,
    private val scope: CoroutineScope,
    private val name: String,
    private val isScanning: () -> Boolean,
    private val setScanning: (Boolean) -> Unit,
    private val onResult: (ScanResult) -> Unit,
) {
    private var timeout: Job? = null

    private val adapter get() =
        (context.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager).adapter

    private val callback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) = onResult(result)
        override fun onBatchScanResults(results: MutableList<ScanResult>) = results.forEach(onResult)
        override fun onScanFailed(errorCode: Int) {
            BleLog.err(null, "$name failed, error $errorCode")
            setScanning(false)
        }
    }

    /**
     * Stops a running scan, calls [beforeStart] (clear the old list), then scans with [filters]
     * (empty = every device). Does nothing when Bluetooth is off.
     */
    fun start(filters: List<ScanFilter>, beforeStart: () -> Unit) {
        val scanner = adapter?.takeIf { it.isEnabled }?.bluetoothLeScanner ?: return
        stop()
        beforeStart()
        val settings = ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build()
        try {
            scanner.startScan(filters, settings, callback)
        } catch (_: SecurityException) {
            return
        }
        setScanning(true)
        timeout = scope.launch {
            delay(20_000)
            stop()
        }
    }

    fun stop() {
        timeout?.cancel()
        timeout = null
        if (!isScanning()) return
        try {
            adapter?.bluetoothLeScanner?.stopScan(callback)
        } catch (_: Exception) {
        }
        setScanning(false)
    }
}

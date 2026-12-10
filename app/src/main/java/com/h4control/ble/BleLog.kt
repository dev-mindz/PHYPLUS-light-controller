package com.h4control.ble

import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

/**
 * In-memory ring buffer of everything that happens on Bluetooth: every frame sent (TX),
 * every notify received (RX), connection events and errors. Always on (cheap); with
 * [verbose] it is also mirrored to logcat (tag "H4BLE", for adb) and scan adverts are logged.
 */
object BleLog {
    enum class Kind { TX, RX, CONN, SCAN, ERR, INFO }

    data class Entry(val seq: Long, val time: Long, val mac: String?, val kind: Kind, val msg: String)

    /** Per-lamp counters, shown on the debug screen. */
    class Stats {
        val tx = AtomicLong()
        val txFail = AtomicLong()
        val rx = AtomicLong()
        val latencySumMs = AtomicLong()
        val latencyCount = AtomicLong()
        val noCallback = AtomicLong()
        @Volatile var lastRx: String? = null
        @Volatile var lastDisconnectStatus: Int? = null
        @Volatile var services: String? = null
        val avgLatencyMs: Double
            get() = latencyCount.get().let { if (it == 0L) 0.0 else latencySumMs.get().toDouble() / it }
    }

    private const val CAPACITY = 8_000
    private const val TAG = "H4BLE"

    @Volatile var verbose = false

    private val buf = ArrayDeque<Entry>(CAPACITY)
    private var seq = 0L
    val stats = ConcurrentHashMap<String, Stats>()

    /** Bumped on every new entry; the UI samples it. */
    private val _version = MutableStateFlow(0L)
    val version: StateFlow<Long> = _version

    fun stats(mac: String): Stats = stats.getOrPut(mac) { Stats() }

    fun tx(mac: String, data: ByteArray, latencyMs: Long?, ok: Boolean) {
        val s = stats(mac)
        if (ok) s.tx.incrementAndGet() else s.txFail.incrementAndGet()
        if (latencyMs != null) {
            s.latencySumMs.addAndGet(latencyMs)
            s.latencyCount.incrementAndGet()
        } else if (ok) {
            s.noCallback.incrementAndGet()
        }
        val lat = when {
            !ok -> "  FAILED"
            latencyMs == null -> "  (no ack)"
            else -> "  ${latencyMs}ms"
        }
        add(mac, if (ok) Kind.TX else Kind.ERR, "${Protocol.hex(data)}  ${Protocol.describe(data)}$lat")
    }

    fun rx(mac: String, data: ByteArray) {
        val s = stats(mac)
        s.rx.incrementAndGet()
        val line = "${Protocol.hex(data)}  ${Protocol.describe(data, fromLamp = true)}"
        s.lastRx = line
        add(mac, Kind.RX, line)
    }

    fun conn(mac: String?, msg: String) = add(mac, Kind.CONN, msg)
    fun err(mac: String?, msg: String) = add(mac, Kind.ERR, msg)
    fun info(msg: String) = add(null, Kind.INFO, msg)
    fun scan(mac: String, msg: String) { if (verbose) add(mac, Kind.SCAN, msg) }

    @Synchronized
    fun add(mac: String?, kind: Kind, msg: String) {
        if (buf.size >= CAPACITY) buf.removeFirst()
        val e = Entry(++seq, System.currentTimeMillis(), mac, kind, msg)
        buf.addLast(e)
        _version.value = seq
        if (verbose) Log.d(TAG, format(e))
    }

    @Synchronized
    fun snapshot(): List<Entry> = buf.toList()

    @Synchronized
    fun clear() {
        buf.clear()
        stats.clear()
        _version.value = ++seq
    }

    private val timeFmt = ThreadLocal.withInitial { SimpleDateFormat("HH:mm:ss.SSS", Locale.US) }

    fun format(e: Entry): String {
        val mac = e.mac?.takeLast(5) ?: "  -  "
        return "${timeFmt.get()!!.format(Date(e.time))} ${e.kind.name.padEnd(4)} $mac  ${e.msg}"
    }

    fun export(header: String): String = buildString {
        appendLine(header)
        appendLine("---- stats ----")
        stats.forEach { (mac, s) ->
            appendLine(
                "$mac tx=${s.tx.get()} fail=${s.txFail.get()} noAck=${s.noCallback.get()} rx=${s.rx.get()} " +
                    "avgAck=${"%.1f".format(s.avgLatencyMs)}ms lastDisc=${s.lastDisconnectStatus} services=${s.services}",
            )
        }
        appendLine("---- log (${snapshot().size} lines) ----")
        snapshot().forEach { appendLine(format(it)) }
    }

    /** Human-readable names for common GATT status codes in disconnect events. */
    fun gattStatus(status: Int): String = when (status) {
        0 -> "0 SUCCESS"
        8 -> "8 CONN_TIMEOUT (out of range / lamp off)"
        19 -> "19 PEER_TERMINATED (lamp closed link)"
        22 -> "22 LOCAL_HOST_TERMINATED"
        34 -> "34 LMP_RESPONSE_TIMEOUT"
        62 -> "62 FAILED_ESTABLISH"
        133 -> "133 GATT_ERROR (generic, often busy stack / out of range)"
        257 -> "257 GATT_FAILURE"
        else -> "$status"
    }
}

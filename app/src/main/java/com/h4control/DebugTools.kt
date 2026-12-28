package com.h4control

import com.h4control.ble.BleLog
import com.h4control.ble.ColorCmd
import com.h4control.ble.logHex
import com.h4control.ble.shortMac
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

/** [DebugTools.rateTest] while the write speed test runs. */
const val RATE_RUNNING = "running…"

/** Debug screen tools: the raw console, the write-rate test and the header of a log export. */
class DebugTools(private val c: LightController) {
    /** Send exact bytes to one lamp (or every assigned lamp when mac is null). */
    fun sendRaw(mac: String?, bytes: ByteArray) {
        BleLog.info("console → ${mac ?: "ALL"}: ${logHex(bytes)}")
        val targets = mac?.let { listOf(it) } ?: c.config.value.assignedMacs.toList()
        targets.forEach { c.bus.sendRaw(it, bytes) }
    }

    val rateTest = MutableStateFlow<String?>(null)

    data class RateResult(val mac: String, val framesPerSec: Float, val failed: Long, val noAck: Long, val avgAckMs: Double) {
        fun line() =
            "…${mac.takeLast(5)}: ${"%.0f".format(framesPerSec)} frames/s, $failed failed, $noAck no-ack, avg ack ${"%.1f".format(avgAckMs)}ms"
    }

    /**
     * Write-rate test: toggles the lamps on/off as fast as the link accepts for [seconds] and
     * measures how many frames per second actually went out (and how many failed).
     */
    suspend fun measureRate(seconds: Int, macs: Set<String> = c.config.value.assignedMacs): List<RateResult> {
        val before = macs.associateWith { m -> BleLog.stats(m).let { Triple(it.tx.get(), it.txFail.get(), it.noCallback.get()) } }
        val lat0 = macs.associateWith { m -> BleLog.stats(m).let { it.latencySumMs.get() to it.latencyCount.get() } }
        BleLog.info("rate test start (${seconds}s, ${macs.size} lamps)")
        val end = System.currentTimeMillis() + seconds * 1000L
        var on = true
        val offByte = c.config.value.offByte
        while (System.currentTimeMillis() < end) {
            macs.forEach { c.bus.sendColor(it, ColorCmd(100f, if (on) 100f else 0f, offByte)) }
            on = !on
            delay(2) // the writer drops superseded frames, so this just keeps it saturated
        }
        delay(300)
        return macs.map { m ->
            val s = BleLog.stats(m)
            val (tx0, f0, n0) = before.getValue(m)
            val (ls, lc) = lat0.getValue(m)
            val dc = s.latencyCount.get() - lc
            RateResult(
                m, (s.tx.get() - tx0) / seconds.toFloat(), s.txFail.get() - f0, s.noCallback.get() - n0,
                if (dc > 0) (s.latencySumMs.get() - ls).toDouble() / dc else 0.0,
            )
        }.also { r -> BleLog.info("rate test result: " + r.joinToString(" | ") { it.line() }) }
    }

    fun runRateTest(seconds: Int = 5) {
        if (rateTest.value == RATE_RUNNING) return
        c.scope.launch {
            c.stopAllForTest()
            if (c.config.value.assignedMacs.isEmpty()) { rateTest.value = "No lamps assigned"; return@launch }
            rateTest.value = RATE_RUNNING
            rateTest.value = measureRate(seconds).joinToString("\n") { it.line() }
            c.restoreSolid()
        }
    }

    /** First lines of a log export: app, phone, grid and every slot. */
    fun exportHeader(): String = buildString {
        val cfg = c.config.value
        appendLine("${BuildConfig.APP_NAME} v${BuildConfig.VERSION_NAME} (build ${BuildConfig.VERSION_CODE})")
        appendLine("Android ${android.os.Build.VERSION.RELEASE} (SDK ${android.os.Build.VERSION.SDK_INT}), ${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}")
        appendLine("Exported ${java.util.Date()}")
        appendLine("Grid ${cfg.rows}x${cfg.cols}, power=${cfg.powerOn}, offByte=0x%02X, effect=${c.engine.running.value}, pads=${c.engine.padMode.value}".format(cfg.offByte))
        cfg.slots.forEach { s ->
            val l = s.mac?.let { c.bus.links.value[it] }
            appendLine("slot ${s.index} '${s.name}' mac=${s.mac?.let(::shortMac)} state=${l?.state} max=${l?.isMax} highlight=${l?.supportsHighLight} color=${s.state.color} bright=${s.state.brightness}")
        }
    }
}

package com.h4control

import com.h4control.ble.BleLog
import com.h4control.ble.ColorCmd
import com.h4control.ble.LinkState
import com.h4control.ble.Protocol
import com.h4control.ble.shortMac
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.util.Date

/**
 * Fixed test sequence, always the same steps, so reports from different days / lamps / firmware
 * can be compared. Steps that need human eyes pause with a question while the lamp is held
 * in the state being asked about. Produces a plain-text report.
 */
class TestRunner(private val c: LightController) {

    data class Question(val text: String, val options: List<String>)

    data class State(
        val running: Boolean = false,
        val step: String = "",
        val progress: Float = 0f,
        val question: Question? = null,
        val report: String? = null,
    )

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state

    private var job: Job? = null
    private var answer: CompletableDeferred<String>? = null

    private val yesNo = listOf("YES", "NO", "NOT SURE")

    companion object {
        const val REPEAT = "REPEAT"
    }

    fun answer(a: String) {
        answer?.complete(a)
    }

    fun cancel() {
        job?.cancel()
        job = null
        answer = null
        _state.value = State(report = _state.value.report)
        c.restoreSolid()
        BleLog.info("test sequence cancelled")
    }

    fun start() {
        if (job?.isActive == true) return
        job = c.scope.launch {
            try {
                val report = run()
                lastReportFile().writeText(report)
                _state.value = State(report = report)
            } finally {
                answer = null
                if (_state.value.running) _state.update { it.copy(running = false, question = null) }
                c.restoreSolid()
            }
        }
    }

    fun lastReportFile(): File = File(c.appContext.filesDir, "last-test-report.txt")

    // ------------------------------------------------------------------ steps

    private val totalSteps = 9
    private var stepNo = 0
    private val out = StringBuilder()
    private val answers = mutableListOf<Pair<String, String>>()

    private fun step(name: String) {
        stepNo++
        _state.update { it.copy(step = "$stepNo/$totalSteps  $name", progress = (stepNo - 1f) / totalSteps, question = null) }
        out.appendLine()
        out.appendLine("== STEP $stepNo: $name")
        BleLog.info("TEST step $stepNo: $name")
    }

    private fun note(line: String) {
        out.appendLine("   $line")
    }

    /**
     * Runs [action], then asks. "REPEAT" runs the action again and asks again
     * (e.g. when you were not looking). The number of repeats goes into the report.
     */
    private suspend fun check(
        id: String,
        text: String,
        options: List<String> = yesNo,
        action: suspend () -> Unit,
    ): String {
        var repeats = 0
        while (true) {
            action()
            val d = CompletableDeferred<String>()
            answer = d
            _state.update { it.copy(question = Question(text, options + REPEAT)) }
            val a = d.await()
            answer = null
            _state.update { it.copy(question = null) }
            if (a == REPEAT) {
                repeats++
                note("Q $id: repeat #$repeats")
                BleLog.info("TEST repeat $id")
                continue
            }
            answers += id to a
            note("Q $id: $text -> $a" + if (repeats > 0) "  (after $repeats repeats)" else "")
            BleLog.info("TEST answer $id = $a")
            return a
        }
    }

    private fun send(macs: Collection<String>, color: Float, bright: Float, offByte: Int = c.config.value.offByte) =
        macs.forEach { c.bus.sendColor(it, ColorCmd(color, bright, offByte)) }

    private fun errorsSince(seq: Long) = BleLog.snapshot().filter { it.seq > seq && it.kind == BleLog.Kind.ERR }
    private fun rxSince(seq: Long) = BleLog.snapshot().filter { it.seq > seq && it.kind == BleLog.Kind.RX }

    private suspend fun run(): String {
        stepNo = 0
        out.clear()
        answers.clear()
        _state.value = State(running = true, step = "starting…")
        c.stopAllForTest()
        val startSeq = BleLog.version.value
        val t0 = System.currentTimeMillis()

        val cfg = c.config.value
        val macs = cfg.assignedMacs
        val links = c.bus.links.value
        val ready = macs.filter { links[it]?.state == LinkState.READY }

        out.appendLine("${BuildConfig.APP_NAME.uppercase()} TEST REPORT (sequence v2)")
        out.appendLine(c.debugTools.exportHeader())
        macs.forEach { m ->
            val s = BleLog.stats(m)
            out.appendLine("lamp $m name='${cfg.deviceNames[m]}' ready=${m in ready} services=${s.services}")
        }

        if (ready.isEmpty()) {
            out.appendLine()
            out.appendLine("ABORTED: no assigned lamp is connected.")
            return out.toString()
        }

        // 1 -----------------------------------------------------------------
        step("Handshake / model query")
        val seq1 = BleLog.version.value
        ready.forEach { m ->
            c.bus.sendRaw(m, Protocol.QUERY_HIGHLIGHT)
            c.bus.sendRaw(m, Protocol.QUERY_MODEL)
        }
        delay(1_500)
        val rx = rxSince(seq1)
        note("replies: ${rx.size}")
        rx.forEach { note("RX ${it.mac?.let(::shortMac)}  ${it.msg}") }
        ready.forEach { m -> note("${shortMac(m)} isMax=${c.bus.links.value[m]?.isMax} highlight=${c.bus.links.value[m]?.supportsHighLight}") }

        // 2 -----------------------------------------------------------------
        step("Smooth brightness ramp 0 to 100 % per color")
        val seq2 = BleLog.version.value
        check("ramp", "Did the brightness rise smoothly from dark to full on all 3 colors?",
            listOf("SMOOTH", "STEPPY", "JUMPY", "NOT SURE")) {
            for ((label, color) in listOf("6000K" to 100f, "4300K" to 50f, "3000K" to 0f)) {
                _state.update { it.copy(step = "$stepNo/$totalSteps  Ramp $label") }
                send(ready, color, 0f); delay(400)
                // 3 s per colour, one frame every 40 ms; the link sends what the lamp can take.
                for (k in 1..75) {
                    send(ready, color, k * 100f / 75f)
                    delay(40)
                }
                delay(600)
            }
        }
        note("errors during ramp: ${errorsSince(seq2).size}")

        // 3 -----------------------------------------------------------------
        step("Low end")
        for (b in listOf(1, 3, 5)) {
            check("low_$b", "Brightness is now $b %. Is the lamp visibly on?") {
                send(ready, 100f, 0f); delay(500)
                send(ready, 100f, b.toFloat()); delay(300)
            }
        }

        // 4 -----------------------------------------------------------------
        step("Off byte 0x00 vs 0x01")
        check("off_00", "Sent brightness byte 0x00. Is the lamp completely off?", listOf("OFF", "DIM", "STILL ON", "NOT SURE")) {
            send(ready, 100f, 100f); delay(600)
            send(ready, 100f, 0f, 0x00); delay(400)
        }
        check("off_01", "Sent brightness byte 0x01. Is the lamp completely off?", listOf("OFF", "DIM", "STILL ON", "NOT SURE")) {
            send(ready, 100f, 100f); delay(600)
            send(ready, 100f, 0f, 0x01); delay(400)
        }

        // 5 -----------------------------------------------------------------
        step("Color check")
        check("mix", "4300K mix at 100 %. Does it look between white and yellow?") {
            send(ready, 50f, 100f); delay(400)
        }
        check("yellow", "3000K yellow at 100 %. Is it clearly yellow?") {
            send(ready, 0f, 100f); delay(400)
        }

        // 6 -----------------------------------------------------------------
        step("Write speed (5 s)")
        val rx0 = ready.associateWith { BleLog.stats(it).rx.get() }
        val rate = c.debugTools.measureRate(5, ready.toSet())
        rate.forEach { r -> note(r.line()) }
        // How long the lamp keeps answering after we stop = its internal queue.
        val stopAt = System.currentTimeMillis()
        var lastRx = stopAt
        val seenRx = ready.associateWith { BleLog.stats(it).rx.get() }.toMutableMap()
        while (System.currentTimeMillis() - lastRx < 600 && System.currentTimeMillis() - stopAt < 15_000) {
            delay(100)
            ready.forEach { m ->
                val n = BleLog.stats(m).rx.get()
                if (n != seenRx[m]) { seenRx[m] = n; lastRx = System.currentTimeMillis() }
            }
        }
        ready.forEach { m ->
            note("…${m.takeLast(5)}: acks/s ${"%.1f".format((BleLog.stats(m).rx.get() - rx0.getValue(m)) / 5f)}")
        }
        note("lamp still answering ${lastRx - stopAt} ms after the test stopped (queue drain)")

        // 7 -----------------------------------------------------------------
        step("Strobe at fixed rates")
        val offByte = cfg.offByte
        for (hz in listOf(5, 10, 20)) {
            _state.update { it.copy(step = "$stepNo/$totalSteps  Strobe $hz Hz") }
            val half = 500L / hz
            check("strobe_$hz", "That was $hz flashes per second. Did you see clean, even flashes?",
                listOf("CLEAN", "UNEVEN", "MISSED", "NOT SURE")) {
                val end = System.currentTimeMillis() + 3_000
                while (System.currentTimeMillis() < end) {
                    send(ready, 100f, 100f, offByte); delay(half)
                    send(ready, 100f, 0f, offByte); delay(half)
                }
                send(ready, 100f, 0f, offByte)
                delay(300)
            }
        }

        // 8 -----------------------------------------------------------------
        step("Built-in firmware flash")
        check("hwflash_on", "HW flash on sent. Is the lamp flashing by itself?") {
            send(ready, 100f, 100f); delay(600)
            ready.forEach { m -> c.bus.sendControl(m) { max -> Protocol.firmwareFlash(max, true) } }
            delay(2_000)
        }
        check("hwflash_off", "HW flash off sent. Did it stop flashing?") {
            ready.forEach { m -> c.bus.sendControl(m) { max -> Protocol.firmwareFlash(max, false) } }
            delay(1_000)
        }

        // 9 -----------------------------------------------------------------
        step("Summary")
        c.restoreSolid()
        delay(300)
        val errs = errorsSince(startSeq)
        out.appendLine()
        out.appendLine("== SUMMARY")
        out.appendLine("duration ${(System.currentTimeMillis() - t0) / 1000}s, errors ${errs.size}")
        out.appendLine("answers: " + answers.joinToString(", ") { "${it.first}=${it.second}" })
        rate.forEach { r -> out.appendLine("speed ${r.line()}") }
        ready.forEach { m ->
            val s = BleLog.stats(m)
            out.appendLine("stats ${shortMac(m)} tx=${s.tx.get()} fail=${s.txFail.get()} noAck=${s.noCallback.get()} rx=${s.rx.get()} lastDisc=${s.lastDisconnectStatus}")
        }
        if (errs.isNotEmpty()) {
            out.appendLine()
            out.appendLine("== ERRORS")
            errs.take(100).forEach { out.appendLine(BleLog.format(it)) }
        }
        out.appendLine()
        out.appendLine("== CONNECTION EVENTS + REPLIES DURING TEST")
        BleLog.snapshot().filter {
            it.seq > startSeq && it.kind != BleLog.Kind.TX && it.kind != BleLog.Kind.SCAN && !it.msg.contains("ACK 31")
        }.takeLast(300).forEach { out.appendLine(BleLog.format(it)) }
        out.appendLine()
        out.appendLine("finished ${Date()}")
        _state.update { it.copy(progress = 1f) }
        return out.toString()
    }
}

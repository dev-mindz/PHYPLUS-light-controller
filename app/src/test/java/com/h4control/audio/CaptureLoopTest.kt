package com.h4control.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Music mode stays on when the recording breaks: the capture is opened again until sound is back. */
class CaptureLoopTest {
    private val log = mutableListOf<String>()
    private val waits = mutableListOf<Long>()
    private var alive = true

    private inner class Session(val name: String, val body: (onData: () -> Unit) -> Unit) : CaptureSession {
        override fun run(alive: () -> Boolean, onData: () -> Unit) { log += "run $name"; body(onData) }
        override fun close() { log += "close $name" }
    }

    private fun play(first: CaptureSession, reopen: () -> CaptureSession) = keepCapturing(
        first, reopen, alive = { alive }, onLost = { log += "lost" }, onBack = { log += "back" }, sleep = { waits += it },
    )

    @Test fun brokenCaptureIsOpenedAgain() {
        play(Session("a") { data -> data(); error("dead") }) {
            Session("b") { data -> data(); data(); alive = false }
        }
        assertEquals(listOf("run a", "lost", "close a", "run b", "back", "close b"), log)
        assertEquals(listOf(RETRY_FIRST_MS), waits)
    }

    @Test fun keepsTryingWithLongerWaitsAndReportsTheOutageOnce() {
        var tries = 0
        play(Session("a") { error("dead") }) {
            if (++tries < 8) error("busy")
            Session("b") { data -> data(); alive = false }
        }
        assertEquals(1, log.count { it == "lost" })
        assertEquals(1, log.count { it == "back" })
        assertEquals(listOf(250L, 500L, 1_000L, 2_000L, 4_000L, 5_000L, 5_000L, 5_000L), waits)
    }

    @Test fun stopIsNotAnOutage() {
        play(Session("a") { alive = false; error("closed while stopping") }) { error("must not reopen") }
        assertEquals(listOf("run a", "close a"), log)
        assertTrue(waits.isEmpty())
    }

    @Test fun interruptEndsTheCapture() {
        play(Session("a") { throw InterruptedException() }) { error("must not reopen") }
        assertEquals(listOf("run a", "close a"), log)
    }
}

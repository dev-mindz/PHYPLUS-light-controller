package com.h4control.ble

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Frames are stored as bytes and only become text when read: the text must stay what it always was. */
class BleLogTest {
    private val mac = "AA:BB:CC:DD:EE:FF"

    @Test fun frameLinesReadAsBefore() {
        BleLog.clear()
        val frame = Protocol.setColor(false, 100f, 100f)
        val text = "${Protocol.hex(frame)}  ${Protocol.describe(frame)}"
        val ack = Protocol.withCrc(byteArrayOf(0x31, 0x02, 0x00))
        BleLog.tx(mac, frame, 12L, true)
        BleLog.tx(mac, frame, null, true)
        BleLog.tx(mac, frame, null, false)
        BleLog.rx(mac, ack)
        BleLog.info("hello")
        val log = BleLog.snapshot()
        val rx = "${Protocol.hex(ack)}  ${Protocol.describe(ack, fromLamp = true)}"
        assertEquals(listOf("$text  12ms", "$text  (no ack)", "$text  FAILED", rx, "hello"), log.map { it.msg })
        assertEquals(listOf("TX", "TX", "ERR", "RX", "INFO"), log.map { it.kind.name })
        assertEquals(rx, BleLog.stats(mac).lastRx)
        assertTrue(BleLog.export("top").contains("---- log (5 lines) ----"))
        BleLog.clear()
    }

    @Test fun logNeverGrowsPastItsLimit() {
        BleLog.clear()
        repeat(20_000) { BleLog.info("line $it") }
        val log = BleLog.snapshot()
        assertEquals(8_000, log.size)
        assertEquals("line 19999", log.last().msg)
        BleLog.clear()
    }

    @Test fun hexIsUpperCaseWithSpaces() {
        assertEquals("", Protocol.hex(ByteArray(0)))
        assertEquals("00 0F 7F 80 FF", Protocol.hex(byteArrayOf(0, 15, 127, -128, -1)))
    }
}

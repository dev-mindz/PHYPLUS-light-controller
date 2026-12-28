package com.h4control.ble

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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

    @Test fun noPinAndNoFullAddress() {
        BleLog.clear()
        val lamp = "D4:36:39:1A:2B:3C"
        BleLog.tx(lamp, KingtoProtocol.pin("9876")!!, 5L, true)
        BleLog.tx(lamp, KingtoProtocol.changePin("1234", "9876")!!, null, false)
        BleLog.rx(lamp, KingtoProtocol.pin("9876")!!)
        assertEquals("CF ** ** ** ** **  K PIN  5ms", BleLog.snapshot().first().msg)
        BleLog.info("blink $lamp (assigned)")
        BleLog.conn(lamp, "device name \"KLightPlus1A2B3C\"")
        // Name as hex, address as hex in both directions.
        BleLog.conn(lamp, "raw=0C09 4B314132423343 FFD436391A2B3C FF3C2B1A3936D4")
        val text = BleLog.export("top")
        listOf("09 08 07 06", "D4:36", "39:1A", "1A2B3C", "314132423343", "D43639", "3936D4").forEach {
            assertFalse("$it in\n$text", it in text)
        }
        assertTrue("…2B:3C tx=1" in text)
        assertTrue("blink …2B:3C (assigned)" in text)
        BleLog.clear()
    }

    @Test fun filesOfOlderVersionsAreCleanedWhenShared() {
        val old = "slot 0 'Left' mac=D4:36:39:1A:2B:3C state=READY\n" +
            "12:00:01.123 TX   2B:3C  CF 09 08 07 06 FC  K PIN  5ms\n" +
            "12:00:02.123 TX   2B:3C  DF 01 02 03 04 09 08 07 06 FD  K CHANGE PIN  5ms\n" +
            "12:00:03.123 CONN 2B:3C  device name \"KLightPlus1A2B3C\"\n" +
            "12:00:04.123 TX   2B:3C  31 02 01 FE 5B  COLOR 6000K bright=100%  5ms"
        assertEquals(
            "slot 0 'Left' mac=…2B:3C state=READY\n" +
                "12:00:01.123 TX   2B:3C  CF ** ** ** ** FC  K PIN  5ms\n" +
                "12:00:02.123 TX   2B:3C  DF ** ** ** ** ** ** ** ** FD  K CHANGE PIN  5ms\n" +
                "12:00:03.123 CONN 2B:3C  device name \"KLightPlus******\"\n" +
                "12:00:04.123 TX   2B:3C  31 02 01 FE 5B  COLOR 6000K bright=100%  5ms",
            hidePrivate(old),
        )
    }

    @Test fun aNameCannotAddLines() {
        BleLog.clear()
        BleLog.conn(mac, "device name \"Lamp\r\n12:00 ERR\u2028x\"")
        assertEquals("device name \"Lamp\\u000d\\u000a12:00 ERR\\u2028x\"", BleLog.snapshot().single().msg)
        assertEquals("H4 – 6000K …", oneLine("H4 – 6000K …"))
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

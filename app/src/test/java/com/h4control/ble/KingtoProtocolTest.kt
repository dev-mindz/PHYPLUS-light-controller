package com.h4control.ble

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Every expected value here is a byte array hard-coded in (or built the same way as) the
 * DRIVELIGHT 1.2.6 / AI Tricolor 1.2.1 APKs (class com.fl.light.utils BleOperateFLTool).
 */
class KingtoProtocolTest {
    private fun h(b: ByteArray) = Protocol.hex(b)

    @Test fun fixedFramesMatchVendor() {
        assertEquals("DD 23 33", h(KingtoProtocol.POWER_ON))   // {-35, 35, 51}
        assertEquals("DD 24 33", h(KingtoProtocol.POWER_OFF))  // bArr[1] = 36
        assertEquals("EF 01 77", h(KingtoProtocol.QUERY_STATE)) // {-17, 1, 119}
        assertEquals("C5 F0 5C", h(KingtoProtocol.QUERY_SETTINGS)) // {-59, -16, 92}
        assertEquals(
            "FB 02 05 05 10 08 23 01 02 00 05 55 22 01 12 13 14 FA",
            h(KingtoProtocol.CHALLENGE_FIXED),
        )
    }

    @Test fun dimMatchesVendorLayout() {
        // DimmingFragment white preset: seekbar 100 -> n(0, 100, 0) -> {86, 0, 100, 100, 0, 0, -86}
        assertEquals("56 00 64 64 00 00 AA", h(KingtoProtocol.dim(100f, 100f)))
        // yellow preset 75 %: n(100, 75, 0)
        assertEquals("56 64 00 4B 00 00 AA", h(KingtoProtocol.dim(0f, 75f)))
        // mix flash preset: n(50, BR, 3)
        assertEquals("56 32 32 64 03 00 AA", h(KingtoProtocol.dim(50f, 100f, KingtoProtocol.MODE_FLASH_MIX)))
        // vendor clamps brightness to >= 5
        assertEquals("56 32 32 05 00 00 AA", h(KingtoProtocol.dim(50f, 1f)))
    }

    @Test fun pinFrames() {
        assertEquals("CF 01 02 03 04 FC", h(KingtoProtocol.pin("1234")!!))
        assertEquals("DF 01 02 03 04 09 08 07 06 FD", h(KingtoProtocol.changePin("1234", "9876")!!))
        assertEquals("F2 00 00 00 00 00 00 00 01 00 00 2F", h(KingtoProtocol.pinRequired(true)))
        assertNull(KingtoProtocol.pin("12a4"))
        assertNull(KingtoProtocol.pin("123"))
        assertTrue(KingtoProtocol.wantsPin(Protocol.parseHex("2F 00 00 00 00 00 00 00 01 00 00 00")!!))
        assertFalse(KingtoProtocol.wantsPin(Protocol.parseHex("2F 00 00 00 00 00 00 00 00 00 00 00")!!))
    }

    @Test fun challengeShape() {
        val c = KingtoProtocol.challenge()
        assertEquals(18, c.size)
        assertEquals(0xFB.toByte(), c[0])
        assertEquals(0xFA.toByte(), c[17])
        for (i in 1..16) assertTrue((c[i].toInt() and 0xFF) in 1..90)
        val answer = ByteArray(18).also { it[0] = 0xF9.toByte(); it[17] = 0xF8.toByte() }
        assertTrue(KingtoProtocol.isChallengeAnswer(answer))
    }

    @Test fun flashModeFollowsColour() {
        assertEquals(KingtoProtocol.MODE_FLASH_WHITE, KingtoProtocol.flashModeFor(100f))
        assertEquals(KingtoProtocol.MODE_FLASH_YELLOW, KingtoProtocol.flashModeFor(0f))
        assertEquals(KingtoProtocol.MODE_FLASH_MIX, KingtoProtocol.flashModeFor(50f))
    }

    @Test fun describeRoutesToTheRightProtocol() {
        assertEquals("K DIM yellow=0% white=100% bright=100%", Protocol.describe(KingtoProtocol.dim(100f, 100f)))
        assertEquals("K POWER OFF", Protocol.describe(KingtoProtocol.POWER_OFF))
        assertEquals("K PIN OK", Protocol.describe(Protocol.parseHex("A0 F0 00 00")!!, fromLamp = true))
        // PHYPLUS frames still decode as before
        assertEquals("COLOR 6000K bright=100%", Protocol.describe(Protocol.setColor(false, 100f, 100f)))
        assertEquals("ACK 31", Protocol.describe(Protocol.parseHex("31 02 00 35")!!, fromLamp = true))
    }
}

package com.h4control.ble

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Every expected value here is a constant hard-coded in the vendor APK. */
class ProtocolTest {
    private fun h(b: ByteArray) = Protocol.hex(b)

    @Test fun firmwareFlashMatchesVendor() {
        assertEquals("33 01 01 2E", h(Protocol.firmwareFlash(false, true)))
        assertEquals("33 01 00 E7", h(Protocol.firmwareFlash(false, false)))
        assertEquals("60 33 01 01 9B", h(Protocol.firmwareFlash(true, true)))
        assertEquals("60 33 01 00 52", h(Protocol.firmwareFlash(true, false)))
    }

    @Test fun miscMatchesVendor() {
        assertEquals("40 16", h(Protocol.reboot(false)))
        assertEquals("60 40 01 01 39", h(Protocol.reboot(true)))
        assertEquals("60 61 01 01 D5", h(Protocol.highLight(true)))
        assertEquals("60 61 01 00 1C", h(Protocol.highLight(false)))
        assertEquals("60 63 01 01 71", h(Protocol.QUERY_HIGHLIGHT))
        assertEquals("60 66 00 0A", h(Protocol.QUERY_MODEL))
    }

    @Test fun setColorLayout() {
        assertEquals("31 02 01 FE 5B", h(Protocol.setColor(false, 100f, 100f)))
        assertEquals("31 02 FE 80 F2", h(Protocol.setColor(false, 0f, 50f)))
        assertEquals("60 31 02 80 FE 7A", h(Protocol.setColor(true, 50f, 100f)))
        // vendor status-response sample "32 02 C0 40 E5" has a valid CRC
        assertTrue(Protocol.verify(byteArrayOf(0x32, 0x02, 0xC0.toByte(), 0x40, 0xE5.toByte())))
    }

    @Test fun debugHelpers() {
        assertEquals("31 02 01 FE 5B", h(Protocol.withCrc(Protocol.parseHex("31 02 01 fe")!!)))
        assertEquals("31 02 01 FE", h(Protocol.parseHex("0x31,0x02,0x01,0xFE")!!))
        assertEquals(null, Protocol.parseHex("31 0"))
        assertEquals("COLOR 6000K bright=100%", Protocol.describe(Protocol.setColor(false, 100f, 100f)))
        assertEquals("MAX COLOR 4300K bright=100%", Protocol.describe(Protocol.setColor(true, 50f, 100f)))
        assertEquals("COLOR 3000K bright=OFF(0x00)", Protocol.describe(Protocol.setColor(false, 0f, 0f)))
        assertEquals("HW FLASH ON", Protocol.describe(Protocol.firmwareFlash(false, true)))
        assertEquals("QUERY model", Protocol.describe(Protocol.QUERY_MODEL))
        assertEquals("text \"150w\"", Protocol.describe("150w".toByteArray(), fromLamp = true))
        assertTrue(Protocol.describe(byteArrayOf(0x31, 0x02, 0x01, 0xFE.toByte(), 0x00)).endsWith("[CRC BAD]"))
        // Measured on KLightPlus lamps: every frame is answered with "31 02 00 35".
        assertEquals("ACK 31", Protocol.describe(byteArrayOf(0x31, 0x02, 0x00, 0x35), fromLamp = true))
        assertEquals("REJECTED / unknown command", Protocol.describe(byteArrayOf(0xFF.toByte(), 0x00, 0x06, 0xF9.toByte()), fromLamp = true))
    }

    @Test fun customEffectRoundTrip() {
        val e = com.h4control.effects.CustomEffect(
            "id1", "My\teffect",
            listOf(
                com.h4control.effects.Step(com.h4control.effects.StepType.FLASH, com.h4control.effects.Target.All, 3),
                com.h4control.effects.Step(com.h4control.effects.StepType.WAIT, com.h4control.effects.Target.All, 500),
                com.h4control.effects.Step(com.h4control.effects.StepType.FLASH, com.h4control.effects.Target.Left, 5),
                com.h4control.effects.Step(com.h4control.effects.StepType.ON, com.h4control.effects.Target.Slot(2), 0),
                com.h4control.effects.Step(com.h4control.effects.StepType.COLOR, com.h4control.effects.Target.Right, -1),
            ),
        )
        val back = com.h4control.effects.CustomCodec.decode(com.h4control.effects.CustomCodec.encode(listOf(e, e.copy(id = "id2"))))
        assertEquals(2, back.size)
        assertEquals(e.copy(name = "My effect"), back[0])
        assertEquals(emptyList<com.h4control.effects.CustomEffect>(), com.h4control.effects.CustomCodec.decode(""))
    }
}

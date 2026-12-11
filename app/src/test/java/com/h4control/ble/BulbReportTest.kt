package com.h4control.ble

import com.h4control.ble.BulbFingerprint.short
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.UUID

class BulbReportTest {
    private fun adv(uuids: List<UUID> = emptyList(), mfr: Map<Int, ByteArray> = emptyMap()) =
        AdvertData("Lamp \"1\"", -60, true, null, uuids, mfr, emptyMap(), byteArrayOf(2, 1, 6, 0, 0, 0))

    private fun ch(id: Int, props: Int = 0x02, value: ByteArray? = null) =
        CharacteristicDump(short(id), props, value, if (value == null) "not readable" else null, emptyList())

    private fun svc(id: Int, vararg chars: CharacteristicDump) = ServiceDump(short(id), true, chars.toList())

    private fun families(a: AdvertData?, s: List<ServiceDump>?) = BulbFingerprint.match(a, s).map { it.family }

    @Test fun kvdLampIsSupported() {
        val m = BulbFingerprint.match(adv(listOf(short(0xFF01))), listOf(svc(0xFF01, ch(0xFF02, 0x0C), ch(0xFF03, 0x10))))
        assertEquals(BulbFingerprint.SUPPORTED, m.first().beamCtl)
        assertTrue(m.first().family.startsWith("KVD"))
    }

    @Test fun pwmLightWithoutFf03() {
        assertEquals(listOf("PHYPLUS pwmLight-derived firmware"),
            families(null, listOf(svc(0xFF01, ch(0xFF02), ch(0xFF10)))))
    }

    @Test fun kingtoByManufacturerId() {
        val m = BulbFingerprint.match(adv(mfr = mapOf(0xD707 to byteArrayOf(1))), null)
        assertEquals(Confidence.STRONG, m.first().confidence)
        assertTrue(m.first().family.startsWith("Kingto"))
    }

    @Test fun ffd5WithoutMfrIsKingtoOrTriones() {
        assertEquals(listOf("Kingto or Triones (FFD5 / FFD0)"), families(adv(listOf(short(0xFFD5))), null))
    }

    @Test fun zenggeIsNotPhyplus() {
        // FF01/FF02 as characteristics under FFFF must not look like a PHYPLUS lamp.
        assertEquals(listOf("Zengge / Magic Home BLE"), families(null, listOf(svc(0xFFFF, ch(0xFF01), ch(0xFF02)))))
    }

    @Test fun elkAndNordicAndUnknown() {
        assertEquals(listOf("ELK-BLEDOM"), families(null, listOf(svc(0xFFF0, ch(0xFFF3), ch(0xFFF4)))))
        assertEquals(listOf("Nordic UART"),
            families(adv(listOf(UUID.fromString("6e400001-b5a3-f393-e0a9-e50e24dcca9e"))), null))
        assertEquals(listOf("Unknown"), families(adv(), emptyList()))
    }

    @Test fun reportFormats() {
        val r = BulbReport(
            "BeamCtl v0.19\nAndroid 15", "AA:BB:CC:DD:EE:FF", adv(listOf(short(0xFF01))),
            listOf(svc(0x180A, ch(0x2A26, 0x02, "V1.2\u0000".toByteArray())), svc(0xFF01, ch(0xFF02, 0x0C), ch(0xFF03, 0x10))),
            null, 1234,
        )
        val text = BulbReportFormat.text(r)
        assertTrue(text.contains("char 2A26 (Firmware Revision)  [READ]"))
        assertTrue(text.contains("value: 56 31 2E 32 00  \"V1.2\""))
        assertTrue(text.contains("raw: 02 01 06\n"))
        val json = BulbReportFormat.json(r)
        assertTrue(json.contains("\"name\":\"Lamp \\\"1\\\"\""))
        assertTrue(json.contains("\"properties\":[\"WRITE_NO_RESPONSE\",\"WRITE\"]"))
        assertTrue(json.contains("\"value\":\"56312E3200\",\"text\":\"V1.2\""))
        assertTrue(json.startsWith("{") && json.endsWith("}"))
    }
}

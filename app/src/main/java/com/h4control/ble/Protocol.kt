package com.h4control.ble

import java.util.UUID
import kotlin.math.roundToInt

/**
 * KLightPlus / SPM LED wire protocol, as recovered from the original vendor APK.
 * See docs/BLE_PROTOCOL.md for the full write-up.
 *
 *   NORMAL lamp:        CMD LEN DATA… CRC8
 *   MAX lamp:    0x60   CMD LEN DATA… CRC8
 */
object Protocol {
    val SERVICE_UUID: UUID = UUID.fromString("0000ff01-0000-1000-8000-00805f9b34fb")
    val WRITE_UUID: UUID = UUID.fromString("0000ff02-0000-1000-8000-00805f9b34fb")
    val NOTIFY_UUID: UUID = UUID.fromString("0000ff03-0000-1000-8000-00805f9b34fb")
    val CCCD_UUID: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")

    private const val V2_PREFIX: Byte = 0x60
    private const val CMD_SET: Int = 0x31
    private const val CMD_FLASH: Int = 0x33

    /** Mix byte values: colorValue 100 = 6000K white, 50 = 4300K, 0 = 3000K yellow. */
    const val COLOR_WHITE = 100
    const val COLOR_MIX = 50
    const val COLOR_YELLOW = 0

    /** CRC-8, poly 0xC9, init 0x99, MSB first, no final XOR. */
    fun crc8(data: ByteArray, length: Int = data.size): Byte {
        var crc = 0x99
        for (i in 0 until length) {
            crc = crc xor (data[i].toInt() and 0xFF)
            repeat(8) {
                crc = if (crc and 0x80 != 0) ((crc shl 1) xor 0xC9) and 0xFF else (crc shl 1) and 0xFF
            }
        }
        return crc.toByte()
    }

    fun verify(frame: ByteArray): Boolean =
        frame.size >= 2 && crc8(frame, frame.size - 1) == frame.last()

    /** Same mapping as the vendor app: 0..100 % → 0x01..0xFE. */
    fun duty(percent: Float): Int =
        (1f + percent.coerceIn(0f, 100f) * 255f / 100f).toInt().coerceIn(0, 254)

    private fun frame(max: Boolean, vararg body: Int): ByteArray {
        val raw = ByteArray(body.size + if (max) 1 else 0)
        var i = 0
        if (max) raw[i++] = V2_PREFIX
        for (b in body) raw[i++] = b.toByte()
        return raw + crc8(raw)
    }

    /**
     * Colour + brightness.
     * @param colorValue 0 (3000K yellow) .. 100 (6000K white)
     * @param brightness 0..100 %
     * @param offByte raw brightness byte used when brightness <= 0 (0x00 or 0x01; unverified on hardware)
     */
    fun setColor(max: Boolean, colorValue: Float, brightness: Float, offByte: Int = 0x00): ByteArray {
        val ct = duty(100f - colorValue)
        val br = if (brightness <= 0f) offByte else duty(brightness)
        return frame(max, CMD_SET, 0x02, ct, br)
    }

    fun firmwareFlash(max: Boolean, on: Boolean): ByteArray = frame(max, CMD_FLASH, 0x01, if (on) 1 else 0)

    fun highLight(on: Boolean): ByteArray = frame(true, 0x61, 0x01, if (on) 1 else 0)

    fun reboot(max: Boolean): ByteArray = if (max) frame(true, 0x40, 0x01, 0x01) else frame(false, 0x40)

    /** Handshake queries sent (always in V2 form) right after notifications are enabled. */
    val QUERY_HIGHLIGHT: ByteArray = frame(true, 0x63, 0x01, 0x01)
    val QUERY_MODEL: ByteArray = frame(true, 0x66, 0x00)

    fun hex(bytes: ByteArray): String = buildString(bytes.size * 3) {
        for (b in bytes) {
            if (isNotEmpty()) append(' ')
            append(HEX[(b.toInt() shr 4) and 0xF]).append(HEX[b.toInt() and 0xF])
        }
    }

    private const val HEX = "0123456789ABCDEF"

    /** "31 02 01 fe" / "310201FE" / "0x31,0x02" → bytes; null if not valid hex. */
    fun parseHex(text: String): ByteArray? {
        val clean = text.replace("0x", "", ignoreCase = true).filter { !it.isWhitespace() && it != ',' && it != ':' }
        if (clean.isEmpty() || clean.length % 2 != 0) return null
        return try {
            ByteArray(clean.length / 2) { clean.substring(it * 2, it * 2 + 2).toInt(16).toByte() }
        } catch (_: NumberFormatException) {
            null
        }
    }

    /** Append the CRC-8 byte. */
    fun withCrc(body: ByteArray): ByteArray = body + crc8(body)

    /** Short human-readable meaning of a frame, for the debug log. */
    fun describe(frame: ByteArray, fromLamp: Boolean = false): String {
        if (frame.isEmpty()) return "(empty)"
        if (KingtoProtocol.looksLikeOurs(frame)) return KingtoProtocol.describe(frame, fromLamp)
        val u = frame.map { it.toInt() and 0xFF }
        val crc = if (frame.size >= 2) (if (verify(frame)) "" else "  [CRC BAD]") else ""
        val text = String(frame, Charsets.UTF_8)
        if (fromLamp && text.all { it.code in 0x20..0x7E }) return "text \"$text\""
        if (fromLamp && u.size == 4 && u[1] == 0x02 && u[2] == 0x00) return "ACK %02X".format(u[0]) + crc
        if (fromLamp && u[0] == 0xFF) return "REJECTED / unknown command"
        // 0x60 is the MAX / V2 prefix in front of the normal commands.
        val max = u[0] == 0x60 && u.size >= 2 && u[1] in listOf(CMD_SET, CMD_FLASH, 0x40, 0x32)
        val b = if (max) u.drop(1) else u
        val pre = if (max) "MAX " else ""
        val what = when {
            (b[0] == CMD_SET || b[0] == 0x32) && b.size >= 4 -> {
                val color = (100f - (b[2] - 1) * 100f / 253f).coerceIn(0f, 100f)
                val bright = if (b[3] == 0) "OFF(0x00)" else "${((b[3] - 1) * 100f / 253f).roundToInt().coerceIn(0, 100)}%"
                "$pre${if (b[0] == 0x32) "STATUS" else "COLOR"} ${colorName(color)} bright=$bright"
            }
            b[0] == CMD_FLASH && b.size >= 3 -> "${pre}HW FLASH ${if (b[2] == 1) "ON" else "OFF"}"
            b[0] == 0x40 -> "${pre}REBOOT"
            u[0] == 0x60 && u.size >= 4 && u[1] == 0x61 -> "HIGHLIGHT ${if (u[3] == 1) "ON" else "OFF"}"
            u[0] == 0x60 && u.size >= 2 && u[1] == 0x63 -> "QUERY highlight"
            u[0] == 0x60 && u.size >= 2 && u[1] == 0x66 ->
                if (fromLamp && u.size >= 4 && u[3] == 1) "HIGHLIGHT supported" else "QUERY model"
            else -> "?"
        }
        return what + crc
    }

    private fun colorName(c: Float): String = "${kelvinOf(c)}K"
}

/** Colour value → nominal kelvin: 0 = 3000K, 50 = 4300K, 100 = 6000K, linear in between. Rounded to 100K. */
fun kelvinOf(colorValue: Float): Int {
    val v = colorValue.coerceIn(0f, 100f)
    val k = if (v <= 50f) 3000f + v / 50f * 1300f else 4300f + (v - 50f) / 50f * 1700f
    return (k / 100f).roundToInt() * 100
}

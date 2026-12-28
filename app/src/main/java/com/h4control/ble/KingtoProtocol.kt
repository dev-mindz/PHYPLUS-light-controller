package com.h4control.ble

import java.util.UUID
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * Wire protocol of the second lamp family (Shenzhen Kingto, apps DRIVELIGHT `com.dl.drivelight`
 * and AI Tricolor `com.lcsx.light`, both built on the same `com.fl.light` code base).
 * Recovered from the APKs, NOT verified on hardware. See docs/BLE_PROTOCOL_KINGTO.md.
 *
 * Frames are fixed-layout byte strings with a start and an end marker; there is no CRC.
 */
object KingtoProtocol {
    /** Write: service FFD5, characteristic FFD9. */
    val WRITE_SERVICE_UUID: UUID = UUID.fromString("0000ffd5-0000-1000-8000-00805f9b34fb")
    val WRITE_UUID: UUID = UUID.fromString("0000ffd9-0000-1000-8000-00805f9b34fb")

    /** Notify: service FFD0, characteristic FFD4 (most lamps). */
    val NOTIFY_SERVICE_UUID: UUID = UUID.fromString("0000ffd0-0000-1000-8000-00805f9b34fb")
    val NOTIFY_UUID: UUID = UUID.fromString("0000ffd4-0000-1000-8000-00805f9b34fb")

    /** Notify on "D36_…" lamps (AI Tricolor only): service FFE0, characteristic FFE1. */
    val ALT_NOTIFY_SERVICE_UUID: UUID = UUID.fromString("0000ffe0-0000-1000-8000-00805f9b34fb")
    val ALT_NOTIFY_UUID: UUID = UUID.fromString("0000ffe1-0000-1000-8000-00805f9b34fb")

    /**
     * Manufacturer id the AI Tricolor scanner looks for in the advertisement (bytes `07 D7`,
     * little endian). Used as an extra hardware scan filter next to the service UUIDs.
     */
    const val MANUFACTURER_ID = 0xD707

    /** Brightness floor of the vendor apps (they never send less than 5 %). */
    const val MIN_BRIGHTNESS = 5

    /** Value of the "mode" byte in [dim]. 0 = steady; 1/2/3 = the lamp's own flash patterns. */
    const val MODE_STEADY = 0
    const val MODE_FLASH_WHITE = 1
    const val MODE_FLASH_YELLOW = 2
    const val MODE_FLASH_MIX = 3

    private fun b(vararg v: Int) = ByteArray(v.size) { v[it].toByte() }

    /** Lamp on / off (all lamps). */
    val POWER_ON: ByteArray = b(0xDD, 0x23, 0x33)
    val POWER_OFF: ByteArray = b(0xDD, 0x24, 0x33)

    /** Asks for the state frame `66 … 23|24 …` (on/off). */
    val QUERY_STATE: ByteArray = b(0xEF, 0x01, 0x77)

    /** Asks for the 12-byte settings frame `2F …`; byte 8 = 1 means the lamp wants a PIN. */
    val QUERY_SETTINGS: ByteArray = b(0xC5, 0xF0, 0x5C)

    /** Fixed challenge AI Tricolor sends (also every 15 s as keep-alive). */
    val CHALLENGE_FIXED: ByteArray = b(0xFB, 2, 5, 5, 16, 8, 35, 1, 2, 0, 5, 85, 34, 1, 18, 19, 20, 0xFA)

    /**
     * Challenge `FB <16 bytes> FA`. DRIVELIGHT fills the 16 bytes with random values 1..90 on
     * every connect; the lamp answers `F9 <AES-128-ECB of those 16 bytes> F8`. The vendor app
     * uses that answer only to check that the lamp is genuine, so we do not need the key.
     */
    fun challenge(random: (Int) -> Int = { Random.nextInt(it) }): ByteArray =
        ByteArray(18).also { f ->
            f[0] = 0xFB.toByte()
            for (i in 1..16) f[i] = (random(90) + 1).toByte()
            f[17] = 0xFA.toByte()
        }

    fun isChallengeAnswer(v: ByteArray) = v.size == 18 && v[0] == 0xF9.toByte() && v[17] == 0xF8.toByte()

    /**
     * White/yellow mix + brightness, exactly as the vendor `n()` / `t()` builds it:
     * `56 Y W BR MODE 00 AA` with Y + W = 100 (yellow % and white %), BR = 5..100 %.
     * @param colorValue our scale: 0 = yellow .. 100 = white
     * @param brightness 0..100 %, raised to [MIN_BRIGHTNESS] (use [POWER_OFF] for off)
     */
    fun dim(colorValue: Float, brightness: Float, mode: Int = MODE_STEADY): ByteArray {
        val yellow = (100f - colorValue.coerceIn(0f, 100f)).roundToInt()
        val br = brightness.roundToInt().coerceIn(MIN_BRIGHTNESS, 100)
        return b(0x56, yellow, 100 - yellow, br, mode, 0x00, 0xAA)
    }

    /** Flash mode that fits a colour: white, yellow or the alternating white/yellow pattern. */
    fun flashModeFor(colorValue: Float): Int = when {
        colorValue >= 67f -> MODE_FLASH_WHITE
        colorValue <= 33f -> MODE_FLASH_YELLOW
        else -> MODE_FLASH_MIX
    }

    /** PIN login `CF d d d d FC` (one digit per byte). Vendor default PIN is "1234". */
    fun pin(pin: String): ByteArray? {
        if (pin.length != 4 || !pin.all { it.isDigit() }) return null
        return byteArrayOf(0xCF.toByte()) + ByteArray(4) { (pin[it] - '0').toByte() } + byteArrayOf(0xFC.toByte())
    }

    /** Change PIN `DF o o o o n n n n FD` (old, new). */
    fun changePin(old: String, new: String): ByteArray? {
        val o = pin(old) ?: return null
        val n = pin(new) ?: return null
        return byteArrayOf(0xDF.toByte()) + o.copyOfRange(1, 5) + n.copyOfRange(1, 5) + byteArrayOf(0xFD.toByte())
    }

    /** Switch "PIN required on connect" on/off: `F2 00 00 00 00 00 00 00 X 00 00 2F`. */
    fun pinRequired(on: Boolean): ByteArray = b(0xF2, 0, 0, 0, 0, 0, 0, 0, if (on) 1 else 0, 0, 0, 0x2F)

    /** Settings frame `2F …` (12 bytes): does the lamp want a PIN? */
    fun wantsPin(v: ByteArray) = v.size == 12 && v[0] == 0x2F.toByte() && v[8] == 1.toByte()

    /** PIN login or change PIN, also when it is not complete: its digits stay out of the log. */
    fun holdsPin(frame: ByteArray) = frame.isNotEmpty() && (frame[0] == 0xCF.toByte() || frame[0] == 0xDF.toByte())

    /** Byte values that start a frame of this protocol (used to pick the right decoder). */
    private val STARTS = setOf(0x56, 0xDD, 0xEF, 0xC5, 0xFB, 0xF9, 0xCF, 0xDF, 0xF2, 0x2F, 0x66, 0xA0, 0xB0, 0x70, 0x78, 0x01)

    fun looksLikeOurs(frame: ByteArray) = frame.isNotEmpty() && (frame[0].toInt() and 0xFF) in STARTS

    /** Short human-readable meaning of a frame, for the debug log. */
    fun describe(frame: ByteArray, fromLamp: Boolean = false): String {
        if (frame.isEmpty()) return "(empty)"
        val u = frame.map { it.toInt() and 0xFF }
        return when {
            u.size == 7 && u[0] == 0x56 && u[6] == 0xAA -> {
                val mode = when (u[4]) {
                    0 -> ""; 1 -> " FLASH white"; 2 -> " FLASH yellow"; 3 -> " FLASH white/yellow"
                    else -> " mode=${u[4]}"
                }
                "K DIM yellow=${u[1]}% white=${u[2]}% bright=${u[3]}%$mode"
            }
            u.size == 3 && u[0] == 0xDD -> "K POWER ${if (u[1] == 0x23) "ON" else "OFF"}"
            u.size == 3 && u[0] == 0xEF -> "K QUERY state"
            u.size == 3 && u[0] == 0xC5 -> "K QUERY settings"
            u.size == 18 && u[0] == 0xFB -> "K CHALLENGE"
            isChallengeAnswer(frame) -> "K CHALLENGE answer"
            u.size == 6 && u[0] == 0xCF -> "K PIN"
            u.size == 10 && u[0] == 0xDF -> "K CHANGE PIN"
            u.size == 12 && u[0] == 0xF2 -> "K SET pin-required=${u[8] == 1}"
            u.size == 12 && u[0] == 0x2F -> "K SETTINGS pin-required=${u[8] == 1}"
            fromLamp && u[0] == 0x66 && u.size >= 3 ->
                "K STATE ${when (u[2]) { 0x23 -> "ON"; 0x24 -> "OFF"; else -> "?" }}"
            fromLamp && u[0] == 0xA0 && u.size >= 2 -> if (u[1] == 0xF0) "K PIN OK" else "K PIN WRONG"
            u.size == 7 && u[0] == 0x78 -> "K RGB ${u[1]},${u[2]},${u[3]}"
            else -> "K ?"
        }
    }
}

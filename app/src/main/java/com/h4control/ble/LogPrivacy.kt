package com.h4control.ble

/*
 * What may be in a text that people share (debug log, crash report, test report): never a lamp's
 * PIN or its full Bluetooth address, and never a line that a device made up through its name.
 */

private val MAC = Regex("(?:[0-9A-Fa-f]{2}:){4}([0-9A-Fa-f]{2}:[0-9A-Fa-f]{2})")

/** A PIN frame as [Protocol.hex] writes it: files saved by 0.22 and older still have them. */
private val PIN_FRAME = Regex("\\b(CF|DF)((?: 0[0-9]){4,8})\\b")

/** The last two bytes, enough to tell the lamps apart: "…EE:FF". */
fun shortMac(mac: String): String = "…" + mac.takeLast(5)

/** [Protocol.hex], with everything after the start byte of a PIN or change-PIN frame as "**". */
fun logHex(frame: ByteArray): String =
    if (KingtoProtocol.holdsPin(frame)) "%02X".format(frame[0]) + " **".repeat(frame.size - 1) else Protocol.hex(frame)

/**
 * Shortens every full address in [text]. Of the device itself ([mac]) it also hides the address where
 * it is written without colons: lamps have the end of it in their name ("KLightPlus1A2B3C"), and
 * the raw advertisement has that name and sometimes the whole address as hex.
 */
fun hideAddress(text: String, mac: String?): String {
    var out = MAC.replace(text, "…$1")
    val bytes = mac?.takeIf(MAC::matches)?.uppercase()?.split(":") ?: return out
    val end = bytes.takeLast(3)
    val name = end.joinToString("")
    listOf(bytes, bytes.reversed(), end, end.reversed()).map { it.joinToString("") }
        .plus(listOf(name, name.lowercase()).map { Protocol.hex(it.toByteArray()).replace(" ", "") })
        .forEach { out = out.replace(it, "*".repeat(it.length), ignoreCase = true) }
    return out
}

/** For a saved file, which can be from an older version that did not hide anything yet. */
fun hidePrivate(text: String): String =
    MAC.findAll(text).map { it.value }.distinct().toList()
        .fold(text) { t, mac -> hideAddress(t, mac) }
        .let { t -> PIN_FRAME.replace(t) { m -> m.groupValues[1] + " **".repeat(m.groupValues[2].length / 3) } }

/** One line stays one line: line breaks and other invisible characters (from a device's name) as \u000a. */
fun oneLine(text: String): String =
    if (text.none(::invisible)) text
    else buildString { text.forEach { if (invisible(it)) append("\\u%04x".format(it.code)) else append(it) } }

private fun invisible(c: Char) = c.isISOControl() ||
    c.category.let { it == CharCategory.LINE_SEPARATOR || it == CharCategory.PARAGRAPH_SEPARATOR || it == CharCategory.FORMAT }

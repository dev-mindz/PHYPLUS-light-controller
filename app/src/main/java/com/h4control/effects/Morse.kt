package com.h4control.effects

/** Start of the title of a running Morse message; the text after it stays in capitals. */
const val MORSE_TITLE = "MORSE · "

/**
 * International Morse code, as on/off timing for the lamps.
 *
 * Timing in units: dot = 1 on, dash = 3 on, gap inside a letter = 1 off,
 * between letters = 3 off, between words = 7 off. One unit = 1200 / WPM ms.
 */
object Morse {
    const val MAX_LENGTH = 60
    const val MIN_WPM = 5
    const val MAX_WPM = 30
    const val DEFAULT_WPM = 12

    // '=' is left out on purpose: presets store the text in a key=value format.
    val TABLE: Map<Char, String> = mapOf(
        'A' to ".-", 'B' to "-...", 'C' to "-.-.", 'D' to "-..", 'E' to ".", 'F' to "..-.",
        'G' to "--.", 'H' to "....", 'I' to "..", 'J' to ".---", 'K' to "-.-", 'L' to ".-..",
        'M' to "--", 'N' to "-.", 'O' to "---", 'P' to ".--.", 'Q' to "--.-", 'R' to ".-.",
        'S' to "...", 'T' to "-", 'U' to "..-", 'V' to "...-", 'W' to ".--", 'X' to "-..-",
        'Y' to "-.--", 'Z' to "--..",
        '0' to "-----", '1' to ".----", '2' to "..---", '3' to "...--", '4' to "....-",
        '5' to ".....", '6' to "-....", '7' to "--...", '8' to "---..", '9' to "----.",
        '.' to ".-.-.-", ',' to "--..--", '?' to "..--..", '!' to "-.-.--", '/' to "-..-.",
        '-' to "-....-", '@' to ".--.-.", '&' to ".-...", '\'' to ".----.", '(' to "-.--.",
        ')' to "-.--.-", '+' to ".-.-.",
    )

    /** False for a character that is left out when sending (a space is known: the gap between words). */
    fun knows(ch: Char): Boolean = ch.isWhitespace() || ch.uppercase().any { it in TABLE }

    /** Upper case, only characters Morse knows, single spaces, at most [MAX_LENGTH]. */
    fun sanitize(text: String): String =
        text.uppercase()
            .map { if (it.isWhitespace()) ' ' else it }
            .filter { it == ' ' || it in TABLE }
            .joinToString("")
            .replace(Regex(" +"), " ")
            .trim()
            .take(MAX_LENGTH)
            .trim()

    /** Readable code, e.g. "... --- ..." with " / " between words. */
    fun code(text: String): String =
        sanitize(text).split(' ').filter { it.isNotEmpty() }.joinToString(" / ") { word ->
            word.map { TABLE.getValue(it) }.joinToString(" ")
        }

    /** One stretch of light or dark; [charIndex] = position in the sanitized text. */
    data class Segment(val on: Boolean, val units: Int, val charIndex: Int)

    /** The whole message once, ending after the last dot or dash (no trailing gap). */
    fun timeline(text: String): List<Segment> {
        val clean = sanitize(text)
        val out = ArrayList<Segment>()
        clean.forEachIndexed { i, ch ->
            if (ch == ' ') {
                // The 3-unit letter gap is already there: add 4 to reach the 7-unit word gap.
                out += Segment(false, 4, i)
                return@forEachIndexed
            }
            val symbols = TABLE.getValue(ch)
            symbols.forEachIndexed { k, s ->
                out += Segment(true, if (s == '-') 3 else 1, i)
                if (k < symbols.lastIndex) out += Segment(false, 1, i)
            }
            if (i < clean.lastIndex) out += Segment(false, 3, i)
        }
        return out
    }

    fun unitMs(wpm: Int): Long = 1200L / wpm.coerceIn(MIN_WPM, MAX_WPM)
}

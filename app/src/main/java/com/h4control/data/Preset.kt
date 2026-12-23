package com.h4control.data

/**
 * A saved snapshot of the whole app state: power, colour + brightness for every slot, what runs
 * (a built-in effect, a custom effect by id, or music mode) and the effect settings.
 *
 * Stored as `v2|states=0:100.0:75.0;1:0.0:75.0|power=1|fx=WIG_WAG|speed=0.4|...`.
 * The pre-0.19 format (`0:100.0:75.0;1:...`, colour + brightness only) still decodes.
 */
data class Preset(
    val states: Map<Int, SlotState>,
    val power: Boolean = true,
    /** Effect enum name (e.g. "WIG_WAG", "CUSTOM", "MUSIC") or null = solid light. */
    val effect: String? = null,
    /** Custom effect id when [effect] is "CUSTOM". */
    val customId: String? = null,
    /** MusicMode / MusicInput.Source names when [effect] is "MUSIC". */
    val musicMode: String? = null,
    val musicSource: String? = null,
    /** Morse text (already sanitized: no '|' or '='), repeat and speed when [effect] is "MORSE". */
    val morseText: String? = null,
    val morseRepeat: Boolean = true,
    val morseWpm: Int? = null,
    /** Effect settings; null = keep whatever is set now (old presets). */
    val settings: EffectSettings? = null,
) {
    fun encode(): String = buildList {
        add("v2")
        add("states=" + states.entries.joinToString(";") { (i, s) -> "$i:${s.color}:${s.brightness}" })
        add("power=" + if (power) "1" else "0")
        effect?.let { add("fx=$it") }
        customId?.let { add("custom=" + it.replace("|", "").replace("=", "")) }
        musicMode?.let { add("music=$it") }
        musicSource?.let { add("source=$it") }
        morseText?.let {
            add("morse=" + it.replace("|", "").replace("=", ""))
            add("mrep=" + if (morseRepeat) "1" else "0")
            morseWpm?.let { w -> add("wpm=$w") }
        }
        settings?.let {
            add("speed=${it.speed}")
            add("mode=${it.mode}")
            add("multi=" + if (it.multicolor) "1" else "0")
            add("alt=" + if (it.alternate) "1" else "0")
            add("inv=" + if (it.invert) "1" else "0")
            add("count=${it.flashCount}")
        }
    }.joinToString("|")

    companion object {
        private fun decodeStates(text: String): Map<Int, SlotState> = text.split(";").mapNotNull { part ->
            val f = part.split(":")
            if (f.size != 3) return@mapNotNull null
            val i = f[0].toIntOrNull() ?: return@mapNotNull null
            val c = f[1].toFloatOrNull() ?: return@mapNotNull null
            val b = f[2].toFloatOrNull() ?: return@mapNotNull null
            i to SlotState(c.coerceIn(0f, 100f), b.coerceIn(1f, 100f))
        }.toMap()

        fun decode(text: String?): Preset? {
            if (text.isNullOrBlank()) return null
            if (!text.startsWith("v2|")) {
                val m = decodeStates(text)
                return if (m.isEmpty()) null else Preset(m)
            }
            val kv = text.split("|").drop(1).mapNotNull { part ->
                val e = part.indexOf('=')
                if (e <= 0) null else part.substring(0, e) to part.substring(e + 1)
            }.toMap()
            val states = decodeStates(kv["states"].orEmpty())
            if (states.isEmpty()) return null
            val settings = kv["speed"]?.toFloatOrNull()?.let { speed ->
                EffectSettings(
                    speed = speed.coerceIn(0f, 1f),
                    mode = kv["mode"] ?: "INDEPENDENT",
                    multicolor = kv["multi"] == "1",
                    alternate = kv["alt"] == "1",
                    invert = kv["inv"] == "1",
                    flashCount = (kv["count"]?.toIntOrNull() ?: 3).coerceIn(1, 10),
                )
            }
            val effect = kv["fx"]?.takeIf { it.isNotBlank() }
            // Double tap was removed: N× strobe with 2 flashes does the same.
            val wasDoubleTap = effect == "DOUBLE_TAP"
            return Preset(
                states = states,
                power = kv["power"] != "0",
                effect = if (wasDoubleTap) "TRIPLE_STROBE" else effect,
                customId = kv["custom"]?.takeIf { it.isNotBlank() },
                musicMode = kv["music"]?.takeIf { it.isNotBlank() },
                musicSource = kv["source"]?.takeIf { it.isNotBlank() },
                morseText = kv["morse"]?.takeIf { it.isNotBlank() },
                morseRepeat = kv["mrep"] != "0",
                morseWpm = kv["wpm"]?.toIntOrNull(),
                settings = if (wasDoubleTap) settings?.copy(flashCount = 2) else settings,
            )
        }
    }
}

package com.h4control.data

import com.h4control.effects.BACKGROUND_RANGE

/**
 * A saved copy of the whole app state: on/off, colour + brightness for every slot, what runs on
 * which lamps (a built-in effect, a custom effect by id, or music mode) and the effect settings.
 *
 * Stored as `v2|states=0:100.0:75.0;1:0.0:75.0|power=1|off=1|fx=WIG_WAG|fxlamps=0|speed=0.4|...`.
 * Presets from before `off` / `fxlamps` were stored still decode (null = every lamp on, effect on all).
 * The pre-0.19 format (`0:100.0:75.0;1:...`, colour + brightness only) still decodes.
 */
data class Preset(
    val states: Map<Int, SlotState>,
    /** At least one lamp is on. */
    val power: Boolean = true,
    /** Lamps that are switched off; null = not stored (older preset): all follow [power]. */
    val off: Set<Int>? = null,
    /** Effect enum name (e.g. "WIG_WAG", "CUSTOM", "MUSIC") or null = solid light. */
    val effect: String? = null,
    /** Lamps [effect] runs on; null = not stored (older preset): every lamp. */
    val effectLamps: Set<Int>? = null,
    /** Custom effect id when [effect] is "CUSTOM". */
    val customId: String? = null,
    /** MusicMode / MusicInput.Source names when [effect] is "MUSIC". */
    val musicMode: String? = null,
    val musicSource: String? = null,
    val musicHitMs: Float? = null,
    /** Morse text (already sanitized: no '|' or '='), repeat and speed when [effect] is "MORSE". */
    val morseText: String? = null,
    val morseRepeat: Boolean = true,
    val morseWpm: Int? = null,
    /** Effect settings; null = keep whatever is set now (old presets). */
    val settings: EffectSettings? = null,
    /**
     * More effects that ran at the same time on other lamps, each with its own settings. Only their
     * effect part counts; light and power are in this preset.
     */
    val others: List<Preset> = emptyList(),
) {
    /** Lamps that are off when this preset is on. */
    val offLamps: Set<Int> get() = off ?: if (power) emptySet() else states.keys

    /** Lamps the effect runs on (empty = solid light only). */
    val runsOn: Set<Int> get() = if (effect == null || !power) emptySet() else effectLamps ?: states.keys

    fun encode(): String = buildList {
        add("v2")
        add("states=" + states.entries.joinToString(";") { (i, s) -> "$i:${s.color}:${s.brightness}" })
        add("power=" + if (power) "1" else "0")
        off?.let { add("off=" + it.sorted().joinToString(";")) }
        effect?.let { add("fx=$it") }
        effectLamps?.let { add("fxlamps=" + it.sorted().joinToString(";")) }
        customId?.let { add("custom=" + it.replace("|", "").replace("=", "")) }
        musicMode?.let { add("music=$it") }
        musicSource?.let { add("source=$it") }
        musicHitMs?.let { add("hit=$it") }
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
            add("bg=" + if (it.background) "1" else "0")
            it.backgroundLevel?.let { l -> add("bglevel=$l") }
        }
        // A whole preset inside this one: hex, so its own '|' and '=' cannot be mixed up with ours.
        if (others.isNotEmpty()) add("others=" + others.joinToString(";") { it.encode().encodeToByteArray().toHexString() })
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

        private fun decodeLamps(text: String?): Set<Int>? = text?.split(";")?.mapNotNull { it.toIntOrNull() }?.toSet()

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
                    background = kv["bg"] == "1",
                    backgroundLevel = kv["bglevel"]?.toIntOrNull()?.coerceIn(BACKGROUND_RANGE),
                )
            }
            val effect = kv["fx"]?.takeIf { it.isNotBlank() }
            // Double tap was removed: N× strobe with 2 flashes does the same.
            val wasDoubleTap = effect == "DOUBLE_TAP"
            return Preset(
                states = states,
                power = kv["power"] != "0",
                off = decodeLamps(kv["off"]),
                effect = if (wasDoubleTap) "TRIPLE_STROBE" else effect,
                effectLamps = decodeLamps(kv["fxlamps"]),
                customId = kv["custom"]?.takeIf { it.isNotBlank() },
                musicMode = kv["music"]?.takeIf { it.isNotBlank() },
                musicSource = kv["source"]?.takeIf { it.isNotBlank() },
                musicHitMs = kv["hit"]?.toFloatOrNull(),
                morseText = kv["morse"]?.takeIf { it.isNotBlank() },
                morseRepeat = kv["mrep"] != "0",
                morseWpm = kv["wpm"]?.toIntOrNull(),
                settings = if (wasDoubleTap) settings?.copy(flashCount = 2) else settings,
                others = kv["others"]?.split(";").orEmpty()
                    .mapNotNull { hex -> decode(runCatching { hex.hexToByteArray().decodeToString() }.getOrNull()) },
            )
        }
    }
}

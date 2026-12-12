package com.h4control.data

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.store by preferencesDataStore(name = "h4control")

const val MAX_DIM = 4

data class SlotState(val color: Float = 100f, val brightness: Float = 100f)

const val PRESET_COUNT = 4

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
            return Preset(
                states = states,
                power = kv["power"] != "0",
                effect = kv["fx"]?.takeIf { it.isNotBlank() },
                customId = kv["custom"]?.takeIf { it.isNotBlank() },
                musicMode = kv["music"]?.takeIf { it.isNotBlank() },
                musicSource = kv["source"]?.takeIf { it.isNotBlank() },
                morseText = kv["morse"]?.takeIf { it.isNotBlank() },
                morseRepeat = kv["mrep"] != "0",
                morseWpm = kv["wpm"]?.toIntOrNull(),
                settings = settings,
            )
        }
    }
}

/** Effect page settings stored in a preset (enum values as names, so this file stays UI-free). */
data class EffectSettings(
    val speed: Float,
    val mode: String,
    val multicolor: Boolean,
    val alternate: Boolean,
    val invert: Boolean,
    val flashCount: Int,
)

data class Slot(
    val index: Int,
    val row: Int,
    val col: Int,
    val name: String,
    val customName: Boolean,
    val mac: String?,
    val state: SlotState,
)

data class AppConfig(
    val rows: Int = 1,
    val cols: Int = 2,
    val slots: List<Slot> = buildSlots(1, 2, emptyMap(), emptyMap(), emptyMap()),
    val maxMacs: Set<String> = emptySet(),
    val offByte: Int = 0x00,
    /** Lamps (slot indices) switched off with the power button; the others are on. */
    val offLamps: Set<Int> = emptySet(),
    val debug: Boolean = false,
    /** App accent (Material 3 primary) colour as ARGB; null = the default amber. */
    val accent: Int? = null,
    /** The one-time gesture tips card on the main screen was dismissed. */
    val tipsSeen: Boolean = false,
    /** Advertised BLE name per MAC, remembered at assign time (connected lamps stop advertising). */
    val deviceNames: Map<String, String> = emptyMap(),
    /** PIN per MAC for Kingto lamps that are locked with a code (default "1234" when absent). */
    val kingtoPins: Map<String, String> = emptyMap(),
    /** User-made effects (kept across app updates: stored in the app's settings). */
    val customEffects: List<com.h4control.effects.CustomEffect> = emptyList(),
    /** User presets on the main screen; null = empty. */
    val presets: List<Preset?> = List(PRESET_COUNT) { null },
    val loaded: Boolean = false,
) {
    /** Lamp [index] is switched on (the power button works per lamp, on the selection). */
    fun isOn(index: Int): Boolean = index !in offLamps

    /** At least one lamp is switched on. */
    val powerOn: Boolean get() = slots.any { isOn(it.index) }

    val assignedMacs: Set<String> get() = slots.mapNotNull { it.mac }.toSet()
}

fun defaultName(rows: Int, cols: Int, r: Int, c: Int): String = when {
    cols == 2 && rows == 1 -> listOf("Left", "Right")[c]
    cols == 2 && rows == 2 -> listOf(listOf("Front L", "Front R"), listOf("Aux L", "Aux R"))[r][c]
    rows == 1 -> "Light ${c + 1}"
    else -> "R${r + 1} C${c + 1}"
}

fun buildSlots(
    rows: Int,
    cols: Int,
    names: Map<Int, String>,
    macs: Map<Int, String>,
    states: Map<Int, SlotState>,
): List<Slot> = List(rows * cols) { i ->
    val r = i / cols
    val c = i % cols
    val custom = names[i]
    Slot(i, r, c, custom ?: defaultName(rows, cols, r, c), custom != null, macs[i], states[i] ?: SlotState())
}

class SettingsRepository(private val context: Context) {
    private object K {
        val rows = intPreferencesKey("rows")
        val cols = intPreferencesKey("cols")
        val maxMacs = stringSetPreferencesKey("max_macs")
        val offByte = intPreferencesKey("off_byte")
        /** Old app-wide power flag: only read to migrate to [offLamps]. */
        val power = booleanPreferencesKey("power")
        val offLamps = stringSetPreferencesKey("off_lamps")
        val debug = booleanPreferencesKey("debug")
        val accent = intPreferencesKey("accent_color")
        val tipsSeen = booleanPreferencesKey("tips_seen")
        val custom = stringPreferencesKey("custom_effects_v1")
        fun mac(i: Int) = stringPreferencesKey("slot_${i}_mac")
        fun name(i: Int) = stringPreferencesKey("slot_${i}_name")
        fun color(i: Int) = floatPreferencesKey("slot_${i}_color")
        fun bright(i: Int) = floatPreferencesKey("slot_${i}_bright")
        const val DEV_PREFIX = "devname_"
        fun devName(mac: String) = stringPreferencesKey(DEV_PREFIX + mac)
        const val PIN_PREFIX = "kingto_pin_"
        fun pin(mac: String) = stringPreferencesKey(PIN_PREFIX + mac)
        fun preset(n: Int) = stringPreferencesKey("preset_$n")
    }

    private val allIdx = 0 until MAX_DIM * MAX_DIM

    val config: Flow<AppConfig> = context.store.data.map { p -> p.toConfig() }

    private fun Preferences.toConfig(): AppConfig {
        val rows = (this[K.rows] ?: 1).coerceIn(1, MAX_DIM)
        val cols = (this[K.cols] ?: 2).coerceIn(1, MAX_DIM)
        val names = allIdx.mapNotNull { i -> this[K.name(i)]?.let { i to it } }.toMap()
        val macs = allIdx.mapNotNull { i -> this[K.mac(i)]?.let { i to it } }.toMap()
        val states = allIdx.associateWith { i ->
            SlotState(this[K.color(i)] ?: 100f, this[K.bright(i)] ?: 100f)
        }
        return AppConfig(
            rows = rows,
            cols = cols,
            slots = buildSlots(rows, cols, names, macs, states),
            maxMacs = this[K.maxMacs] ?: emptySet(),
            offByte = this[K.offByte] ?: 0x00,
            // Before per-lamp power: power off = every lamp off.
            offLamps = this[K.offLamps]?.mapNotNull { it.toIntOrNull() }?.toSet()
                ?: if (this[K.power] == false) allIdx.toSet() else emptySet(),
            debug = this[K.debug] ?: false,
            accent = this[K.accent],
            tipsSeen = this[K.tipsSeen] ?: false,
            customEffects = com.h4control.effects.CustomCodec.decode(this[K.custom]),
            presets = List(PRESET_COUNT) { n -> Preset.decode(this[K.preset(n)]) },
            deviceNames = asMap().entries.filter { it.key.name.startsWith(K.DEV_PREFIX) }
                .associate { it.key.name.removePrefix(K.DEV_PREFIX) to it.value.toString() },
            kingtoPins = asMap().entries.filter { it.key.name.startsWith(K.PIN_PREFIX) }
                .associate { it.key.name.removePrefix(K.PIN_PREFIX) to it.value.toString() },
            loaded = true,
        )
    }

    suspend fun setGrid(rows: Int, cols: Int) = context.store.edit {
        it[K.rows] = rows.coerceIn(1, MAX_DIM)
        it[K.cols] = cols.coerceIn(1, MAX_DIM)
    }

    /** Assign a MAC to a slot; the MAC is removed from any other slot first. */
    suspend fun assign(index: Int, mac: String?, deviceName: String? = null) = context.store.edit { p ->
        if (mac != null) allIdx.filter { p[K.mac(it)] == mac }.forEach { p.remove(K.mac(it)) }
        if (mac == null) p.remove(K.mac(index)) else p[K.mac(index)] = mac
        if (mac != null && !deviceName.isNullOrBlank()) p[K.devName(mac)] = deviceName
    }

    /** Swap the lamps of two slots (an empty slot = move). Names and colours stay with the position. */
    suspend fun swap(a: Int, b: Int) = context.store.edit { p ->
        val ma = p[K.mac(a)]
        val mb = p[K.mac(b)]
        if (mb == null) p.remove(K.mac(a)) else p[K.mac(a)] = mb
        if (ma == null) p.remove(K.mac(b)) else p[K.mac(b)] = ma
    }

    suspend fun rename(index: Int, name: String?) = context.store.edit { p ->
        if (name.isNullOrBlank()) p.remove(K.name(index)) else p[K.name(index)] = name.trim()
    }

    suspend fun saveStates(states: Map<Int, SlotState>) = context.store.edit { p ->
        states.forEach { (i, s) ->
            p[K.color(i)] = s.color
            p[K.bright(i)] = s.brightness
        }
    }

    suspend fun markMax(mac: String) = context.store.edit { p ->
        p[K.maxMacs] = (p[K.maxMacs] ?: emptySet()) + mac
    }

    suspend fun setOffByte(v: Int) = context.store.edit { it[K.offByte] = v }

    suspend fun setOffLamps(off: Set<Int>) = context.store.edit { it[K.offLamps] = off.map { i -> i.toString() }.toSet() }

    suspend fun setDeviceName(mac: String, name: String) = context.store.edit { it[K.devName(mac)] = name }

    suspend fun saveCustomEffects(list: List<com.h4control.effects.CustomEffect>) =
        context.store.edit { it[K.custom] = com.h4control.effects.CustomCodec.encode(list) }

    /** Store the PIN of a Kingto lamp; null or blank = back to the default "1234". */
    suspend fun setKingtoPin(mac: String, pin: String?) = context.store.edit {
        if (pin.isNullOrBlank()) it.remove(K.pin(mac)) else it[K.pin(mac)] = pin
    }

    suspend fun setDebug(on: Boolean) = context.store.edit { it[K.debug] = on }

    suspend fun setTipsSeen() = context.store.edit { it[K.tipsSeen] = true }

    /** null = back to the default accent. */
    suspend fun setAccent(argb: Int?) = context.store.edit {
        if (argb == null) {
            it.remove(K.accent)
        } else {
            it[K.accent] = argb
        }
    }

    suspend fun savePreset(n: Int, preset: Preset?) = context.store.edit {
        if (preset == null) it.remove(K.preset(n)) else it[K.preset(n)] = preset.encode()
    }
}

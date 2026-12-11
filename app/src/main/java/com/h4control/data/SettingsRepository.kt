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

/** A saved look: colour + brightness for every slot. */
data class Preset(val states: Map<Int, SlotState>) {
    fun encode(): String = states.entries.joinToString(";") { (i, s) -> "$i:${s.color}:${s.brightness}" }

    companion object {
        fun decode(text: String?): Preset? {
            if (text.isNullOrBlank()) return null
            val m = text.split(";").mapNotNull { part ->
                val f = part.split(":")
                if (f.size != 3) return@mapNotNull null
                val i = f[0].toIntOrNull() ?: return@mapNotNull null
                val c = f[1].toFloatOrNull() ?: return@mapNotNull null
                val b = f[2].toFloatOrNull() ?: return@mapNotNull null
                i to SlotState(c.coerceIn(0f, 100f), b.coerceIn(1f, 100f))
            }.toMap()
            return if (m.isEmpty()) null else Preset(m)
        }
    }
}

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
    val powerOn: Boolean = true,
    val debug: Boolean = false,
    /** Advertised BLE name per MAC, remembered at assign time (connected lamps stop advertising). */
    val deviceNames: Map<String, String> = emptyMap(),
    /** User-made effects (kept across app updates: stored in the app's settings). */
    val customEffects: List<com.h4control.effects.CustomEffect> = emptyList(),
    /** User presets on the main screen; null = empty. */
    val presets: List<Preset?> = List(PRESET_COUNT) { null },
    val loaded: Boolean = false,
) {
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
        val power = booleanPreferencesKey("power")
        val debug = booleanPreferencesKey("debug")
        val custom = stringPreferencesKey("custom_effects_v1")
        fun mac(i: Int) = stringPreferencesKey("slot_${i}_mac")
        fun name(i: Int) = stringPreferencesKey("slot_${i}_name")
        fun color(i: Int) = floatPreferencesKey("slot_${i}_color")
        fun bright(i: Int) = floatPreferencesKey("slot_${i}_bright")
        const val DEV_PREFIX = "devname_"
        fun devName(mac: String) = stringPreferencesKey(DEV_PREFIX + mac)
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
            powerOn = this[K.power] ?: true,
            debug = this[K.debug] ?: false,
            customEffects = com.h4control.effects.CustomCodec.decode(this[K.custom]),
            presets = List(PRESET_COUNT) { n -> Preset.decode(this[K.preset(n)]) },
            deviceNames = asMap().entries.filter { it.key.name.startsWith(K.DEV_PREFIX) }
                .associate { it.key.name.removePrefix(K.DEV_PREFIX) to it.value.toString() },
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

    suspend fun setPower(on: Boolean) = context.store.edit { it[K.power] = on }

    suspend fun setDeviceName(mac: String, name: String) = context.store.edit { it[K.devName(mac)] = name }

    suspend fun saveCustomEffects(list: List<com.h4control.effects.CustomEffect>) =
        context.store.edit { it[K.custom] = com.h4control.effects.CustomCodec.encode(list) }

    suspend fun setDebug(on: Boolean) = context.store.edit { it[K.debug] = on }

    suspend fun savePreset(n: Int, preset: Preset?) = context.store.edit {
        if (preset == null) it.remove(K.preset(n)) else it[K.preset(n)] = preset.encode()
    }
}

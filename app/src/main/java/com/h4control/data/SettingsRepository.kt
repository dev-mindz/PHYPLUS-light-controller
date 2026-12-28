package com.h4control.data

import android.content.Context
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.h4control.ble.BleLog
import com.h4control.effects.CustomCodec
import com.h4control.effects.CustomEffect
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** A damaged settings file (it cannot be read) starts over with the defaults instead of crashing every start. */
internal fun resetWhenDamaged(name: String) = ReplaceFileCorruptionHandler {
    BleLog.err(null, "settings file $name was damaged, back to defaults: $it")
    emptyPreferences()
}

private val Context.store by preferencesDataStore(name = "h4control", corruptionHandler = resetWhenDamaged("h4control"))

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
        val theme = stringPreferencesKey("theme")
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
            theme = ThemeMode.entries.firstOrNull { it.name == this[K.theme] } ?: ThemeMode.SYSTEM,
            tipsSeen = this[K.tipsSeen] ?: false,
            customEffects = CustomCodec.decode(this[K.custom]),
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

    suspend fun setMax(mac: String, max: Boolean) = context.store.edit { p ->
        val old = p[K.maxMacs] ?: emptySet()
        p[K.maxMacs] = if (max) old + mac else old - mac
    }

    suspend fun setOffByte(v: Int) = context.store.edit { it[K.offByte] = v }

    suspend fun setOffLamps(off: Set<Int>) = context.store.edit { it[K.offLamps] = off.map { i -> i.toString() }.toSet() }

    /** Switch lamps [on]; the others keep their state (one edit, so it cannot undo another change). */
    suspend fun switchOn(on: Set<Int>) = context.store.edit { p ->
        p[K.offLamps] = p.toConfig().offLamps.minus(on).map { it.toString() }.toSet()
    }

    suspend fun setDeviceName(mac: String, name: String) = context.store.edit { it[K.devName(mac)] = name }

    suspend fun saveCustomEffects(list: List<CustomEffect>) =
        context.store.edit { it[K.custom] = CustomCodec.encode(list) }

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

    suspend fun setTheme(mode: ThemeMode) = context.store.edit { it[K.theme] = mode.name }

    suspend fun savePreset(n: Int, preset: Preset?) = context.store.edit {
        if (preset == null) it.remove(K.preset(n)) else it[K.preset(n)] = preset.encode()
    }
}

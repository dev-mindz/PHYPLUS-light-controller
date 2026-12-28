package com.h4control.data

import com.h4control.effects.CustomEffect

const val MAX_DIM = 4

data class SlotState(val color: Float = 100f, val brightness: Float = 100f)

const val PRESET_COUNT = 4

/** Effect page settings stored in a preset (enum values as names, so this file stays UI-free). */
data class EffectSettings(
    val speed: Float,
    val mode: String,
    val multicolor: Boolean,
    val alternate: Boolean,
    val invert: Boolean,
    val flashCount: Int,
    val background: Boolean = false,
    /** Background brightness in %; null = not stored (older preset): keep what is set now. */
    val backgroundLevel: Int? = null,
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

/** The app's look: follow the phone, or always light / dark. Stored by name. */
enum class ThemeMode { SYSTEM, LIGHT, DARK }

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
    val theme: ThemeMode = ThemeMode.SYSTEM,
    /** The one-time gesture tips card on the main screen was dismissed. */
    val tipsSeen: Boolean = false,
    /** Advertised BLE name per MAC, remembered at assign time (connected lamps stop advertising). */
    val deviceNames: Map<String, String> = emptyMap(),
    /** PIN per MAC for Kingto lamps that are locked with a code (default "1234" when absent). */
    val kingtoPins: Map<String, String> = emptyMap(),
    /** User-made effects (kept across app updates: stored in the app's settings). */
    val customEffects: List<CustomEffect> = emptyList(),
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

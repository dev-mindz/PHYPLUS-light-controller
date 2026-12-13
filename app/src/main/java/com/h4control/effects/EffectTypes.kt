package com.h4control.effects

/** In title/subtitle, "#" is replaced by the flash count set on the effects page. */
enum class Effect(val title: String, val subtitle: String, val builtIn: Boolean = true) {
    WIG_WAG("WIG-WAG", "Left / right flash"),
    TRIPLE_STROBE("#x STROBE", "#x left, #x right"),
    STACK("STACK", "#x on, then #x off"),
    GRID_SWEEP("SWEEP", "Knight Rider"),
    CHECKERBOARD("CHECKER", "Diagonal flash"),
    PULSE("PULSE", "Breathing"),
    COLOR_SHIFT("COLOR SHIFT", "White to yellow fade"),
    RAPID_STROBE("RAPID STROBE", "All lights"),
    HW_FLASH("HW FLASH", "Built-in firmware"),
    DEMO("DEMO", "Showcase of everything"),
    CUSTOM("CUSTOM", "Your own blocks", builtIn = false),
    MUSIC("MUSIC", "Follows the beat", builtIn = false),
    MORSE("MORSE", "Flashes a text in Morse code", builtIn = false);

    fun title(count: Int) = title.replace("#", count.toString())
    fun subtitle(count: Int) = subtitle.replace("#", count.toString())
}

enum class EffectMode { INDEPENDENT, SYNCHRONIZED }

/** What music mode does with the sound. */
enum class MusicMode(val title: String, val subtitle: String) {
    BASS_FLASH("BASS FLASH", "All flash on the kick"),
    BASS_PULSE("BASS PULSE", "Brightness = bass"),
    BOUNCE("BOUNCE", "Kick: left, right, …"),
    BASS_HATS("BASS + HATS", "Kick yellow, hi-hat white"),
    SPLIT("SPLIT", "Left bass, right hi-hats"),
    METER("LEVEL METER", "More volume, more lights"),
}

data class EffectTarget(val index: Int, val row: Int, val col: Int)

/** What the engine drives. Brightness 0 means "off". */
interface EffectOutput {
    fun frame(index: Int, color: Float, brightness: Float)
    /** Firmware flash on / off for the lamps at these slot indices. */
    suspend fun hwFlash(indices: List<Int>, on: Boolean)

    /** The lamp's current solid colour (read every frame, so it can change mid-effect). */
    fun colorOf(index: Int): Float

    /** The lamp's own brightness setting: effects never go brighter than this. */
    fun brightnessOf(index: Int): Float

    /** What the lamp shows without an effect (0 when the lights are switched off on the main screen). */
    fun restBrightnessOf(index: Int): Float = brightnessOf(index)
}

data class PreviewFrame(val color: Float, val brightness: Float)

const val DEFAULT_HIT_MS = 180f

internal const val WHITE = 100f
internal const val YELLOW = 0f

/** Effect speed at start: 0.625 = 240 ms per on/off cycle. */
const val DEFAULT_SPEED = 0.625f

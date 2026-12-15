package com.h4control.effects

/**
 * In title/subtitle, "#" is replaced by the flash count set on the effects page.
 * [iconName] matches the exact name in `androidx.compose.material.icons.Icons.Rounded`.
 */
enum class Effect(
    val title: String,
    val subtitle: String,
    val iconName: String,
    val builtIn: Boolean = true,
) {
    WIG_WAG("WIG-WAG", "Left / right flash", "SwapHoriz"),
    TRIPLE_STROBE("#x STROBE", "#x left, #x right", "FlashOn"),
    STACK("STACK", "#x on, then #x off", "Layers"),
    GRID_SWEEP("SWEEP", "Knight Rider", "LinearScale"),
    CHECKERBOARD("CHECKER", "Diagonal flash", "GridOn"),
    CENTER_OUT("CENTER OUT", "Inner / outer symmetry", "OpenInFull"),
    ROW_ALTERNATE("TOP / BOTTOM", "Headlights / fogs", "SwapVert"),
    CROSSFIRE("CROSSFIRE", "Diagonal X-pattern", "Close"),
    DOUBLE_TAP("DOUBLE TAP", "Heartbeat twin flash", "DoubleArrow"),
    CRUISE_STROBE("CRUISE STROBE", "Marker glow + flash", "Flare"),
    HALOGEN_GLOW("HALOGEN GLOW", "Warm filament fade", "WbIncandescent"),
    DUAL_TONE("DUAL TONE", "White / yellow split", "Contrast"),
    TURBO_RAMP("TURBO RAMP", "Accelerating strobe", "Speed"),
    PULSE("PULSE", "Breathing", "Waves"),
    COLOR_SHIFT("COLOR SHIFT", "White to yellow fade", "Tonality"),
    RAPID_STROBE("RAPID STROBE", "All lights", "Bolt"),
    HW_FLASH("HW FLASH", "Built-in firmware", "Memory"),
    DEMO("DEMO", "Showcase of everything", "PlayCircle"),
    CUSTOM("CUSTOM", "Your own blocks", "Tune", builtIn = false),
    MUSIC("MUSIC", "Follows the beat", "MusicNote", builtIn = false),
    MORSE("MORSE", "Flashes a text in Morse code", "Code", builtIn = false);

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

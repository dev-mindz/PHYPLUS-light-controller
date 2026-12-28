package com.h4control.effects

import com.h4control.util.enumOrNull

/*
 * Effect (the list of every effect, by its stable name) is GENERATED at build time by the Gradle
 * task generateEffectRegistry (app/build.gradle.kts) from every `object X : EffectSpec(...)` /
 * `LightEffect(...)` in effects/builtin/ and effects/modes/. Entry name = the object name in
 * UPPER_SNAKE (WigWag -> WIG_WAG); presets save that name, so never rename an effect object.
 * Entry order = EffectSpec.order (tile order, DEMO order). New effect = one new file, nothing else.
 * Its members (title, subtitle, builtIn, title(count) …) are in the generator's template.
 */

enum class EffectMode { INDEPENDENT, SYNCHRONIZED }

/**
 * What music mode does with the sound. Like an effect, each mode names its icon and the colour
 * toggles it is built around (Bass + hats = Multicolor: kick yellow, hi-hat white).
 *
 * Tile order: simple first (all lamps together), then the ones that move over the lamps, then bass
 * against hi-hats, then the ones that wait for something in the song. Auto mix is always last.
 * Presets save the name: when one goes, name its replacement in [ofName].
 */
enum class MusicMode(
    val title: String,
    val subtitle: String,
    val glyph: Glyph,
    val flags: ColorFlags = ColorFlags(),
) {
    BASS_FLASH("BASS FLASH", "All flash on the kick", Glyph.SPEAKER),
    BASS_PULSE("BASS PULSE", "Brightness = bass", Glyph.ECG_HEART),
    GLOW("GLOW", "Soft light, kick lifts it", Glyph.SUNNY),
    BEAT_CHASE("BEAT CHASE", "Every kick one lamp on", Glyph.STEPPERS),
    BEAT_ROULETTE("BEAT ROULETTE", "Kick: a random lamp", Glyph.POKER_CHIP),
    METER("LEVEL METER", "More volume, more lights", Glyph.EQUALIZER),
    BASS_HATS("BASS + HATS", "Kick yellow, hi-hat white", Glyph.ALBUM, ColorFlags(multicolor = true)),
    HAT_SPARKLE("HAT SPARKLE", "Left bass, right hi-hat ticks", Glyph.STAR, ColorFlags(multicolor = true)),
    SPLIT("SPLIT", "Left bass, right hi-hats", Glyph.VERTICAL_SPLIT),
    DOUBLE_HIT("DOUBLE HIT", "Hard kick: 2 or 3 flashes", Glyph.LOOKS_TWO),
    DROP("DROP", "Dims in the break, then bang", Glyph.EXPLOSION),
    COLOR_FADE("COLOR FADE", "More treble = whiter", Glyph.TONALITY, ColorFlags(multicolor = true)),
    AUTO_MIX("AUTO MIX", "Another effect now and then", Glyph.AUTORENEW, ColorFlags(multicolor = true)),
    ;

    companion object {
        /** The mode saved as [name]; Bounce (up to 0.21) lives on as Beat chase. null = unknown. */
        fun ofName(name: String?): MusicMode? = if (name == "BOUNCE") BEAT_CHASE else enumOrNull<MusicMode>(name)
    }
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

/** Half an on/off cycle of HW FLASH in the preview: about 7 flashes per second. */
internal const val FIRMWARE_BLINK_MS = 71L

/** Background: how bright a lamp glows between the flashes, in % of its own brightness. */
const val DEFAULT_BACKGROUND = 10
val BACKGROUND_RANGE = 1..50

/** Below this level (%) a lamp counts as switched off: a fade does not always hit 0 exactly. */
internal const val DARK_LEVEL = 3f

/** Effect speed at start: 0.625 = 240 ms per on/off cycle. */
const val DEFAULT_SPEED = 0.625f

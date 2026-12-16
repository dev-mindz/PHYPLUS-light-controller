package com.h4control.effects

import com.h4control.effects.builtin.CenterOut
import com.h4control.effects.builtin.Checkerboard
import com.h4control.effects.builtin.ColorShift
import com.h4control.effects.builtin.Crossfire
import com.h4control.effects.builtin.CruiseStrobe
import com.h4control.effects.builtin.Demo
import com.h4control.effects.builtin.DoubleTap
import com.h4control.effects.builtin.DualTone
import com.h4control.effects.builtin.GridSweep
import com.h4control.effects.builtin.HalogenGlow
import com.h4control.effects.builtin.HwFlash
import com.h4control.effects.builtin.Pulse
import com.h4control.effects.builtin.RapidStrobe
import com.h4control.effects.builtin.RowAlternate
import com.h4control.effects.builtin.Stack
import com.h4control.effects.builtin.TripleStrobe
import com.h4control.effects.builtin.TurboRamp
import com.h4control.effects.builtin.WigWag

/**
 * Every effect, by its stable name (presets save the name, so never rename an entry). The order
 * is the tile order on the Effects tab and the DEMO's order; what each effect is and does lives in
 * its [EffectSpec] (built-in ones: one file each in effects/builtin/). New effect = new file there
 * + one line here.
 */
enum class Effect(val spec: EffectSpec) {
    WIG_WAG(WigWag),
    TRIPLE_STROBE(TripleStrobe),
    STACK(Stack),
    COLOR_SHIFT(ColorShift),
    RAPID_STROBE(RapidStrobe),
    PULSE(Pulse),
    GRID_SWEEP(GridSweep),
    CHECKERBOARD(Checkerboard),
    HW_FLASH(HwFlash),
    CENTER_OUT(CenterOut),
    ROW_ALTERNATE(RowAlternate),
    CROSSFIRE(Crossfire),
    DOUBLE_TAP(DoubleTap),
    CRUISE_STROBE(CruiseStrobe),
    HALOGEN_GLOW(HalogenGlow),
    DUAL_TONE(DualTone),
    TURBO_RAMP(TurboRamp),
    DEMO(Demo),
    CUSTOM(CustomMode),
    MUSIC(MusicModeSpec),
    MORSE(MorseMode);

    val title: String get() = spec.title
    val subtitle: String get() = spec.subtitle

    /** A built-in tile on the Effects tab (not Custom / Music / Morse). */
    val builtIn: Boolean get() = spec.tile

    fun title(count: Int) = spec.title(count)
    fun subtitle(count: Int) = spec.subtitle(count)
}

enum class EffectMode { INDEPENDENT, SYNCHRONIZED }

/**
 * What music mode does with the sound. Like an effect, each mode names its icon and the colour
 * toggles it is built around (Bass + hats = Multicolor: kick yellow, hi-hat white).
 */
enum class MusicMode(
    val title: String,
    val subtitle: String,
    val glyph: Glyph,
    val flags: ColorFlags = ColorFlags(),
) {
    BASS_FLASH("BASS FLASH", "All flash on the kick", Glyph.BOLT),
    BASS_PULSE("BASS PULSE", "Brightness = bass", Glyph.WAVES),
    BOUNCE("BOUNCE", "Kick: left, right, …", Glyph.SWAP_HORIZ),
    BASS_HATS("BASS + HATS", "Kick yellow, hi-hat white", Glyph.CONTRAST, ColorFlags(multicolor = true)),
    SPLIT("SPLIT", "Left bass, right hi-hats", Glyph.VERTICAL_SPLIT),
    METER("LEVEL METER", "More volume, more lights", Glyph.EQUALIZER),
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

package com.h4control.effects

import kotlinx.coroutines.flow.MutableStateFlow

/**
 * The four colour toggles above the effect tiles (and the music modes). An effect or music mode
 * names the ones it is built around (e.g. Cruise strobe = Multicolor); selecting it switches the
 * unlocked toggles to these values, and the user can still change them afterwards.
 */
data class ColorFlags(
    val multicolor: Boolean = false,
    val alternate: Boolean = false,
    val invert: Boolean = false,
    val background: Boolean = false,
)

/**
 * Icon of an effect or music mode, by Material Symbols name. Plain data here (no Android): the
 * app maps it to its vector in ui/BeamIcons.kt, a web app can map it to the same symbol font.
 * Every effect and music mode has its own icon; the ones not used yet are there for new effects.
 */
enum class Glyph {
    SWAP_HORIZ, SWAP_VERT, FLASH_ON, LAYERS, LINEAR_SCALE, GRID_ON, VERTICAL_SPLIT, AUTO_AWESOME, BOLT,
    WAVES, CONTRAST, SPEED, MEMORY, TUNE, MUSIC_NOTE, MORE_HORIZ, EQUALIZER, LIGHTBULB, CLOSE, REPEAT,
    OPEN_IN_FULL, FLARE, WB_INCANDESCENT, DOUBLE_ARROW,
    PALETTE, CASINO, SPEAKER, ECG_HEART, SPORTS_BASKETBALL, ALBUM, SHUFFLE, BLUR_ON, BUBBLE_CHART,
    CELEBRATION, ROCKET_LAUNCH, STAIRS, AUTORENEW, HUB, SENSORS, GRADIENT, DEBLUR, FLUORESCENT,
    HIGHLIGHT, FLASHLIGHT_ON, WB_TWILIGHT, LOCAL_FIRE_DEPARTMENT, CANDLE, HEAT, VITAL_SIGNS,
    STEPPERS, TOLL, ANIMATION, STAR, FLIP, SWAP_CALLS, AC_UNIT, ALL_INCLUSIVE, BOMB, CYCLONE,
    EXPLOSION, SIREN, TARGET, THUNDERSTORM, TIMER, TORNADO, TRAFFIC, SUNNY, DIAMOND, GRAIN,
    TRENDING_UP, POKER_CHIP, LOOKS_TWO, TONALITY,
}

/**
 * The lamp grid as plain slot numbers (slot = row * cols + col), for [EffectSpec.pattern].
 * [sync] = SYNCHRONIZED mode: every lamp is on side 0.
 */
class GridCells(val rows: Int, val cols: Int, val sync: Boolean) {
    val all: Set<Int> = (0 until rows * cols).toSet()
    fun row(i: Int) = i / cols
    fun col(i: Int) = i % cols
    fun side(i: Int) = if (sync) 0 else physicalSide(row(i), col(i), rows, cols)
    fun targets(): List<EffectTarget> = all.map { EffectTarget(it, row(it), col(it)) }
}

/**
 * What one run of an effect works with: the lamps it drives and the grid they sit in.
 * [a] / [b] = left / right half (everything in [a] when synced), [half] = half an on/off cycle
 * at the current speed (read live, so the speed slider works while it runs).
 */
class EffectRun(
    private val engine: EffectsEngine,
    val t: List<EffectTarget>,
    val rows: Int,
    val cols: Int,
) {
    val sync: Boolean = engine.mode.value == EffectMode.SYNCHRONIZED
    fun side(x: EffectTarget): Int = if (sync) 0 else physicalSide(x.row, x.col, rows, cols)
    val a: List<EffectTarget> = t.filter { side(it) == 0 }
    val b: List<EffectTarget> = t.filter { side(it) == 1 }
    fun half(): Long = (engine.periodMs() / 2).coerceAtLeast(30)
}

/**
 * One effect: its tile (title, subtitle, icon), the colour toggles it is built around, and the
 * animation itself. Effects live one per file in effects/builtin/. The build generates [Effect]
 * from every `object X : EffectSpec` / `LightEffect` it finds there (task generateEffectRegistry),
 * so adding an effect = dropping one file in: the Effects tab, the DEMO, the duplicate check and
 * the icons all read from here. New effects should extend [LightEffect] (docs/effects/).
 *
 * Pure Kotlin (coroutines only, no Android), so the animations can move to a web app as they are.
 *
 * In [title] / [subtitle], "#" is replaced by the flash count set on the effects page.
 */
abstract class EffectSpec(
    val title: String,
    val subtitle: String,
    val glyph: Glyph,
    /** Colour toggles this effect is built around (see [ColorFlags]). */
    val flags: ColorFlags = ColorFlags(),
    /** A tile on the Effects tab (false: Custom / Music / Morse, started from their own tab). */
    val tile: Boolean = true,
    /** How long the DEMO shows it; null = not in the DEMO. */
    val demoMs: Long? = 5_000L,
    /** Glide in from what the lamps showed before (smooth effects); strobes start hard. */
    val blendInMs: Long = 0L,
    /** Uses "Flashes per burst": a change of it restarts the effect. */
    val usesFlashCount: Boolean = false,
    /** Runs on the lamps' own firmware flash (needs switching off on stop). */
    val firmware: Boolean = false,
    /**
     * Tile order: lower comes first. The generated [Effect] list is sorted by it (then by name),
     * so it is also the DEMO order and decides which of two look-alike effects is greyed out
     * (the later one). Simple effects first, look-alikes side by side: 10 on/off patterns,
     * 100 strobes, 200 runners, 300 fades, 400 flicker; effects with Multicolor in their [flags]
     * all sit together from 510 on. DEMO 900, the app's own modes 1000+.
     */
    val order: Int = DEFAULT_ORDER,
) {
    /** The animation; loops until cancelled. Runs with the engine as receiver (show, emit, delay …). */
    abstract suspend fun EffectsEngine.play(r: EffectRun)

    /**
     * One cycle of lit-lamp sets (one entry per half-period step) for the duplicate check: two
     * effects with the same cycle on a grid look the same there. null = never compared.
     */
    open fun pattern(g: GridCells): List<Set<Int>>? = null

    fun title(count: Int) = title.replace("#", count.toString())
    fun subtitle(count: Int) = subtitle.replace("#", count.toString())

    companion object {
        /** Order of an effect that names none: after the built-ins, before DEMO. */
        const val DEFAULT_ORDER = 500
    }
}

/** One of the four colour toggles. */
enum class ColorToggle(val label: String) {
    MULTICOLOR("Multicolor"), ALTERNATE("Alternate"), INVERT("Invert"), BACKGROUND("Background")
}

/**
 * One Multicolor / Alternate / Invert / Background bar (the Effects tab and the Music tab each have one) with
 * its locks. Unlocked toggles follow the [ColorFlags] of the effect or music mode that is picked;
 * a locked toggle (hold it) keeps its value until it is unlocked again.
 */
class ColorToggleBar(
    val multicolor: MutableStateFlow<Boolean>,
    val alternate: MutableStateFlow<Boolean>,
    val invert: MutableStateFlow<Boolean>,
    val background: MutableStateFlow<Boolean>,
) {
    val locked = MutableStateFlow<Set<ColorToggle>>(emptySet())

    fun flow(t: ColorToggle): MutableStateFlow<Boolean> = when (t) {
        ColorToggle.MULTICOLOR -> multicolor
        ColorToggle.ALTERNATE -> alternate
        ColorToggle.INVERT -> invert
        ColorToggle.BACKGROUND -> background
    }

    fun isLocked(t: ColorToggle) = t in locked.value

    /**
     * Switch [t] by hand. A locked toggle does not change (returns false): a lock really locks,
     * until it is held again. Multicolor and Alternate are one colour mode at a time, so switching
     * one on is refused too while the other is locked on.
     */
    fun set(t: ColorToggle, on: Boolean): Boolean {
        if (isLocked(t)) return false
        val other = when (t) {
            ColorToggle.MULTICOLOR -> ColorToggle.ALTERNATE
            ColorToggle.ALTERNATE -> ColorToggle.MULTICOLOR
            ColorToggle.INVERT, ColorToggle.BACKGROUND -> null
        }
        if (on && other != null && isLocked(other) && flow(other).value) return false
        flow(t).value = on
        if (on && other != null) flow(other).value = false
        return true
    }

    /** A preset's toggles: like [set], every locked toggle keeps its value. */
    fun apply(f: ColorFlags) {
        if (!isLocked(ColorToggle.INVERT)) invert.value = f.invert
        if (!isLocked(ColorToggle.BACKGROUND)) background.value = f.background
        if (!isLocked(ColorToggle.MULTICOLOR)) multicolor.value = f.multicolor && !(alternate.value && isLocked(ColorToggle.ALTERNATE))
        if (!isLocked(ColorToggle.ALTERNATE)) alternate.value = f.alternate && !multicolor.value
    }

    fun toggleLock(t: ColorToggle) {
        locked.value = if (t in locked.value) locked.value - t else locked.value + t
    }

    /** An effect or music mode was picked: every unlocked toggle takes its value from [f]. */
    fun follow(f: ColorFlags) = apply(f)
}

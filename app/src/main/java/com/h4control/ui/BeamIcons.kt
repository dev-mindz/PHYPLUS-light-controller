package com.h4control.ui

import androidx.compose.ui.graphics.vector.ImageVector
import com.h4control.effects.Effect
import com.h4control.effects.MusicMode

/**
 * Material Symbols (rounded) for every effect and music mode. The app shows no emoji or text
 * glyphs as icons: M3 icons only, so they render the same on every phone font.
 */
val Effect.icon: ImageVector
    get() = when (this) {
        Effect.WIG_WAG -> Sym.SwapHoriz
        Effect.TRIPLE_STROBE -> Sym.FlashOn
        Effect.STACK -> Sym.Layers
        Effect.GRID_SWEEP -> Sym.LinearScale
        Effect.CHECKERBOARD -> Sym.GridOn
        Effect.CENTER_OUT -> Sym.OpenInFull
        Effect.ROW_ALTERNATE -> Sym.SwapVert
        Effect.CROSSFIRE -> Sym.Close
        Effect.DOUBLE_TAP -> Sym.DoubleArrow
        Effect.CRUISE_STROBE -> Sym.Flare
        Effect.HALOGEN_GLOW -> Sym.WbIncandescent
        Effect.DUAL_TONE -> Sym.Contrast
        Effect.TURBO_RAMP -> Sym.Speed
        Effect.PULSE -> Sym.Waves
        Effect.COLOR_SHIFT -> Sym.Tonality
        Effect.RAPID_STROBE -> Sym.Bolt
        Effect.HW_FLASH -> Sym.Memory
        Effect.DEMO -> Sym.AutoAwesome
        Effect.CUSTOM -> Sym.Tune
        Effect.MUSIC -> Sym.MusicNote
        Effect.MORSE -> Sym.MoreHoriz
    }

val MusicMode.icon: ImageVector
    get() = when (this) {
        MusicMode.BASS_FLASH -> Sym.Bolt
        MusicMode.BASS_PULSE -> Sym.Waves
        MusicMode.BOUNCE -> Sym.SwapHoriz
        MusicMode.BASS_HATS -> Sym.Contrast
        MusicMode.SPLIT -> Sym.VerticalSplit
        MusicMode.METER -> Sym.Equalizer
    }

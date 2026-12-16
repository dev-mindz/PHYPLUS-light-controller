package com.h4control.ui

import androidx.compose.ui.graphics.vector.ImageVector
import com.h4control.effects.Effect
import com.h4control.effects.Glyph
import com.h4control.effects.MusicMode

/**
 * Material Symbols (rounded) for every effect and music mode. The app shows no emoji or text
 * glyphs as icons: M3 icons only, so they render the same on every phone font. Each effect / music
 * mode names its own [Glyph]; this only maps the glyph to its vector.
 */
val Glyph.vector: ImageVector
    get() = when (this) {
        Glyph.SWAP_HORIZ -> Sym.SwapHoriz
        Glyph.SWAP_VERT -> Sym.SwapVert
        Glyph.FLASH_ON -> Sym.FlashOn
        Glyph.LAYERS -> Sym.Layers
        Glyph.LINEAR_SCALE -> Sym.LinearScale
        Glyph.GRID_ON -> Sym.GridOn
        Glyph.VERTICAL_SPLIT -> Sym.VerticalSplit
        Glyph.AUTO_AWESOME -> Sym.AutoAwesome
        Glyph.BOLT -> Sym.Bolt
        Glyph.WAVES -> Sym.Waves
        Glyph.CONTRAST -> Sym.Contrast
        Glyph.SPEED -> Sym.Speed
        Glyph.MEMORY -> Sym.Memory
        Glyph.TUNE -> Sym.Tune
        Glyph.MUSIC_NOTE -> Sym.MusicNote
        Glyph.MORE_HORIZ -> Sym.MoreHoriz
        Glyph.EQUALIZER -> Sym.Equalizer
        Glyph.LIGHTBULB -> Sym.Lightbulb
        Glyph.CLOSE -> Sym.Close
        Glyph.REPEAT -> Sym.Repeat
        Glyph.OPEN_IN_FULL -> Sym.OpenInFull
        Glyph.FLARE -> Sym.Flare
        Glyph.WB_INCANDESCENT -> Sym.WbIncandescent
        Glyph.DOUBLE_ARROW -> Sym.DoubleArrow
    }

val Effect.icon: ImageVector get() = spec.glyph.vector

val MusicMode.icon: ImageVector get() = glyph.vector

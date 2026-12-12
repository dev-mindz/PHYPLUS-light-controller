package com.h4control.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.Gradient
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.LinearScale
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VerticalSplit
import androidx.compose.material.icons.rounded.Waves
import androidx.compose.ui.graphics.vector.ImageVector
import com.h4control.effects.Effect
import com.h4control.effects.MusicMode

/**
 * Material Symbols (rounded) for every effect and music mode. The app shows no emoji or text
 * glyphs as icons: M3 icons only, so they render the same on every phone font.
 */
val Effect.icon: ImageVector
    get() = when (this) {
        Effect.WIG_WAG -> Icons.Rounded.SwapHoriz
        Effect.TRIPLE_STROBE -> Icons.Rounded.FlashOn
        Effect.STACK -> Icons.Rounded.Layers
        Effect.GRID_SWEEP -> Icons.Rounded.LinearScale
        Effect.CHECKERBOARD -> Icons.Rounded.GridOn
        Effect.PULSE -> Icons.Rounded.Waves
        Effect.COLOR_SHIFT -> Icons.Rounded.Gradient
        Effect.RAPID_STROBE -> Icons.Rounded.Bolt
        Effect.HW_FLASH -> Icons.Rounded.Memory
        Effect.DEMO -> Icons.Rounded.AutoAwesome
        Effect.CUSTOM -> Icons.Rounded.Tune
        Effect.MUSIC -> Icons.Rounded.MusicNote
        Effect.MORSE -> Icons.Rounded.MoreHoriz
    }

val MusicMode.icon: ImageVector
    get() = when (this) {
        MusicMode.BASS_FLASH -> Icons.Rounded.Bolt
        MusicMode.BASS_PULSE -> Icons.Rounded.Waves
        MusicMode.BOUNCE -> Icons.Rounded.SwapHoriz
        MusicMode.BASS_HATS -> Icons.Rounded.Gradient
        MusicMode.SPLIT -> Icons.Rounded.VerticalSplit
        MusicMode.METER -> Icons.Rounded.Equalizer
    }

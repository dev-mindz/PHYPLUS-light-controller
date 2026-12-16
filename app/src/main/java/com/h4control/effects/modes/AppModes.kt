package com.h4control.effects.modes

import com.h4control.effects.EffectRun
import com.h4control.effects.EffectSpec
import com.h4control.effects.EffectsEngine
import com.h4control.effects.Glyph
import com.h4control.effects.runMusic
import kotlinx.coroutines.awaitCancellation

// The app's own modes: no tile on the Effects tab, each started from its own tab. They sit in this
// package (not effects/) only so their object names give the generated Effect entries CUSTOM,
// MUSIC and MORSE without clashing with the Morse helper object.

/** Custom effects (user-made blocks): started through [EffectsEngine.startCustom]. */
internal object Custom : EffectSpec("CUSTOM", "Your own blocks", Glyph.TUNE, tile = false, demoMs = null, order = 1000) {
    override suspend fun EffectsEngine.play(r: EffectRun) = awaitCancellation()
}

/** Music mode (Music tab): the lamps follow the beat, see MusicLoop.kt. */
internal object Music : EffectSpec("MUSIC", "Follows the beat", Glyph.MUSIC_NOTE, tile = false, demoMs = null, order = 1010) {
    override suspend fun EffectsEngine.play(r: EffectRun) = runMusic(r.t, r.rows, r.cols)
}

/** Morse (Morse tab): flashes a text in Morse code. */
internal object Morse : EffectSpec("MORSE", "Flashes a text in Morse code", Glyph.MORE_HORIZ, tile = false, demoMs = null, order = 1020) {
    override suspend fun EffectsEngine.play(r: EffectRun) = runMorse(r.t)
}

package com.h4control.effects

import kotlinx.coroutines.awaitCancellation

/** Custom effects (user-made blocks): started through [EffectsEngine.startCustom]. */
internal object CustomMode : EffectSpec("CUSTOM", "Your own blocks", Glyph.TUNE, tile = false, demoMs = null) {
    override suspend fun EffectsEngine.play(r: EffectRun) = awaitCancellation()
}

/** Music mode (Music tab): the lamps follow the beat, see MusicLoop.kt. */
internal object MusicModeSpec : EffectSpec("MUSIC", "Follows the beat", Glyph.MUSIC_NOTE, tile = false, demoMs = null) {
    override suspend fun EffectsEngine.play(r: EffectRun) = runMusic(r.t, r.rows, r.cols)
}

/** Morse (Morse tab): flashes a text in Morse code. */
internal object MorseMode : EffectSpec("MORSE", "Flashes a text in Morse code", Glyph.MORE_HORIZ, tile = false, demoMs = null) {
    override suspend fun EffectsEngine.play(r: EffectRun) = runMorse(r.t)
}

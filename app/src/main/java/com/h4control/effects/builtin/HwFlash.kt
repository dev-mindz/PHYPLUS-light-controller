package com.h4control.effects.builtin

import com.h4control.effects.EffectRun
import com.h4control.effects.EffectSpec
import com.h4control.effects.EffectsEngine
import com.h4control.effects.Glyph

/** The lamps' own firmware flash (the app only switches it on and off). */
internal object HwFlash : EffectSpec(
    title = "HW FLASH", subtitle = "Built-in firmware", glyph = Glyph.MEMORY, order = 120, demoMs = null, firmware = true,
) {
    override suspend fun EffectsEngine.play(r: EffectRun) = holdFirmwareFlash(r.t)
}

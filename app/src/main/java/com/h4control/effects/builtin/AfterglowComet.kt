package com.h4control.effects.builtin

import com.h4control.effects.*

/**
 * Bouncing scanner beam with a smooth fading tail. Multicolor: a white head with a yellow tail.
 */
internal object AfterglowComet : LightEffect(
    title = "AFTERGLOW",
    subtitle = "Scanner with fading tail",
    glyph = Glyph.BLUR_ON,
    order = 220,
    blendInMs = 300L,
) {
    override suspend fun Lights.play() {
        val steps = if (synced) listOf(lamps) else path.map { listOf(it) }
        // One lamp (or Synced): a flash that fades, then again; -1 = the beam is away.
        val bounce = if (steps.size <= 1) listOf(0, -1, -1, -1, -1, -1) else {
            steps.indices.toList() + (steps.size - 2 downTo 1).toList()
        }
        val tail = mutableMapOf<Int, Float>()
        var cursor = 0

        forever {
            for (lamp in steps.getOrNull(bounce[cursor]).orEmpty()) tail[lamp.index] = 100f
            for (lamp in lamps) {
                val level = tail[lamp.index] ?: 0f
                when {
                    level <= 1f -> off(lamp)
                    multicolor -> paint(lamp, if (level >= 100f) WHITE else YELLOW, level)
                    else -> on(lamp, level)
                }
                tail[lamp.index] = level * 0.58f
            }
            cursor = (cursor + 1) % bounce.size
            wait((half / 2).coerceAtLeast(40L))
        }
    }
}

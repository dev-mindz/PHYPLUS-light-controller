package com.h4control.effects.builtin

import com.h4control.effects.*

// Rename MyEffect (here AND the file name: MyEffect.kt). The object name is the effect's permanent
// id: once an effect is released, never rename it (saved presets refer to it).
// Colour = one number 0f (warm yellow) … 100f (cool white), every value in between is valid; no RGB.
// Read EFFECT_AUTHORING.md for every rule. Delete these comment lines when done.

/** One line: what the effect looks like. */
internal object MyEffect : LightEffect(
    title = "MY EFFECT",            // UPPER CASE, max 14 characters, unique
    subtitle = "What it does",      // max 26 characters
    glyph = Glyph.STAR,             // icon, pick a free one from the list in the guide
    order = 500,                    // tile position: 1..899, next to look-alikes, see the guide
    // flags = ColorFlags(multicolor = true),  // toggles this effect switches on (optional)
    // usesFlashCount = true,                  // uses "Flashes per burst" (optional)
    // blendInMs = 700L,                       // soft effects: glide in (optional)
    // invertible = false,                     // Invert leaves this effect alone (optional)
    // demoMs = 5_000L,                        // time in the DEMO, null = not in it (optional)
) {
    override suspend fun Lights.play() {
        forever {
            on(left); off(right)
            wait(half)
            off(left); on(right)
            wait(half)
        }
    }
}

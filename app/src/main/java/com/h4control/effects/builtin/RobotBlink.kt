package com.h4control.effects.builtin

import com.h4control.effects.*

/** Clumsy robot learning to blink: awkward winks, freezes, then a proud blink. */
internal object RobotBlink : LightEffect(
    title = "ROBOT BLINK",
    subtitle = "Learning how to wink",
    glyph = Glyph.LIGHTBULB,
    order = 390,
    blendInMs = 150L,
) {
    override suspend fun Lights.play() {
        forever {
            val leftEye = if (synced || right.isEmpty()) lamps else left
            val rightEye = if (synced || right.isEmpty()) emptyList() else right

            // Idle stare
            on(lamps, 85f)
            wait((half * 2).coerceAtLeast(220L))

            // First awkward blink: left closes too early
            off(leftEye)
            wait(70L)
            off(rightEye)
            wait(120L)
            on(leftEye, 85f)
            wait(90L)
            on(rightEye, 85f)
            wait((half * 2).coerceAtLeast(200L))

            // Glitchy rapid double-wink on one side
            val winkEye = if (rightEye.isEmpty() || random.nextBoolean()) leftEye else rightEye
            repeat(2) {
                off(winkEye); wait(40L)
                on(winkEye, 100f); wait(55L)
            }
            wait((half * 2).coerceAtLeast(200L))

            // Finally nails a crisp synchronized blink
            off(lamps)
            wait(85L)
            on(lamps, 100f)
            wait((half * 3).coerceAtLeast(280L))
        }
    }
}

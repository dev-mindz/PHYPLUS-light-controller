package com.h4control.effects

/**
 * The short glide a lamp makes when its colour or brightness is changed on the main screen
 * (e.g. 25 % -> 100 %): a few frames instead of a hard cut. The screen itself reacts at once.
 */
object SolidFade {
    const val STEPS = 8
    const val STEP_MS = 25L // 8 x 25 ms = 0.2 s

    /** Frames (colour, brightness) from [from] to [to], smoothstep eased; the last one is [to] exactly. */
    fun frames(from: Pair<Float, Float>, to: Pair<Float, Float>, steps: Int = STEPS): List<Pair<Float, Float>> =
        (1..steps).map { i ->
            if (i == steps) to
            else {
                val k = i / steps.toFloat()
                val e = k * k * (3 - 2 * k)
                (from.first + (to.first - from.first) * e) to (from.second + (to.second - from.second) * e)
            }
        }
}

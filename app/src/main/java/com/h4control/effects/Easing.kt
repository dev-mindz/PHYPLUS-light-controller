package com.h4control.effects

/** Smoothstep ease (0 → 1, slow at both ends) for fades and blends; [k] in 0..1. */
internal fun smoothstep(k: Float): Float = k * k * (3 - 2 * k)

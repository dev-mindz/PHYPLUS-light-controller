package com.h4control.effects

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Main screen 25 % -> 100 %: a short glide, no hard cut, ending exactly on the new value. */
class SolidFadeTest {
    @Test fun glidesUpAndEndsExactly() {
        val f = SolidFade.frames(50f to 25f, 50f to 100f)
        assertEquals(SolidFade.STEPS, f.size)
        assertEquals(50f to 100f, f.last())
        val b = f.map { it.second }
        assertTrue("not rising: $b", b.zipWithNext().all { (a, c) -> c >= a })
        assertTrue("first step is already a hard cut: $b", b.first() < 40f)
    }

    @Test fun colourGlidesToo() {
        val f = SolidFade.frames(0f to 80f, 100f to 80f)
        assertTrue(f.dropLast(1).all { it.first in 0f..100f && it.second == 80f })
        assertEquals(100f, f.last().first)
    }

    @Test fun isShort() {
        assertTrue(SolidFade.STEPS * SolidFade.STEP_MS <= 250L)
    }
}

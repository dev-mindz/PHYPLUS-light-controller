package com.h4control.effects

import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The effect list as the single source: tiles, duplicates last, colour flags and locks. */
class EffectRegistryTest {
    private fun bar() = ColorToggleBar(MutableStateFlow(false), MutableStateFlow(false), MutableStateFlow(false), MutableStateFlow(false))

    @Test fun tilesAreEveryBuiltInEffectWithDuplicatesLast() {
        val tiles = effectTiles(1, 2, EffectMode.INDEPENDENT)
        assertEquals(Effect.entries.filter { it.builtIn }.toSet(), tiles.map { it.first }.toSet())
        val firstDup = tiles.indexOfFirst { it.second != null }
        assertTrue("1x2 has duplicates", firstDup > 0)
        assertTrue("duplicates come last", tiles.drop(firstDup).all { it.second != null })
        assertEquals("DEMO closes the normal tiles", Effect.DEMO, tiles[firstDup - 1].first)
        assertEquals(Effect.WIG_WAG, tiles.first { it.first == Effect.GRID_SWEEP }.second)
    }

    @Test fun multicolorEffectsSitTogetherAfterTheOthers() {
        val multi = Effect.entries.filter { it.builtIn && it != Effect.DEMO }.map { it.spec.flags.multicolor }
        assertEquals("give the effect an `order` in its own range (EFFECT_AUTHORING.md, chapter 4)", multi.sorted(), multi)
    }

    @Test fun onABigGridNothingIsADuplicateOfWigWag() {
        assertNull(duplicateEffectOf(Effect.GRID_SWEEP, 2, 2, EffectMode.INDEPENDENT))
        assertTrue(effectTiles(3, 3, EffectMode.INDEPENDENT).none { it.second == Effect.WIG_WAG && it.first == Effect.GRID_SWEEP })
    }

    @Test fun pickingAnEffectSetsTheUnlockedToggles() {
        val b = bar()
        b.follow(Effect.CRUISE_STROBE.spec.flags)
        assertTrue(b.multicolor.value)
        b.follow(Effect.WIG_WAG.spec.flags)
        assertFalse("unlocked: back to Wig-wag's own (off)", b.multicolor.value)
    }

    @Test fun aLockedToggleKeepsItsValue() {
        val b = bar()
        b.set(ColorToggle.INVERT, true)
        b.toggleLock(ColorToggle.INVERT)
        b.follow(Effect.CRUISE_STROBE.spec.flags)
        assertTrue(b.invert.value)
        assertTrue(b.multicolor.value)
        b.toggleLock(ColorToggle.MULTICOLOR)
        b.follow(Effect.WIG_WAG.spec.flags)
        assertTrue("locked Multicolor stays on", b.multicolor.value)
        assertTrue(b.invert.value)
    }

    @Test fun multicolorAndAlternateStayOneAtATime() {
        val b = bar()
        b.set(ColorToggle.ALTERNATE, true)
        b.toggleLock(ColorToggle.ALTERNATE)
        b.follow(ColorFlags(multicolor = true))
        assertFalse(b.multicolor.value)
        assertTrue(b.alternate.value)
        assertFalse("Alternate is locked on: Multicolor cannot come on", b.set(ColorToggle.MULTICOLOR, true))
        assertTrue(b.alternate.value)
        b.toggleLock(ColorToggle.ALTERNATE)
        assertTrue(b.set(ColorToggle.MULTICOLOR, true))
        assertFalse(b.alternate.value)
    }

    @Test fun aLockedToggleCannotBeSwitchedByHand() {
        val b = bar()
        b.toggleLock(ColorToggle.INVERT)
        assertFalse(b.set(ColorToggle.INVERT, true))
        assertFalse(b.invert.value)
        b.apply(ColorFlags(invert = true))
        assertFalse("a preset does not change it either", b.invert.value)
    }

    @Test fun bassAndHatsIsBuiltAroundMulticolor() {
        assertTrue(MusicMode.BASS_HATS.flags.multicolor)
        assertFalse(MusicMode.BASS_FLASH.flags.multicolor)
    }
}

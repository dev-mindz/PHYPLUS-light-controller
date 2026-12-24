package com.h4control

import com.h4control.data.EffectSettings
import com.h4control.data.Preset
import com.h4control.data.SlotState
import com.h4control.effects.Morse
import com.h4control.ui.displayName
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MorseTest {
    @Test fun sosCode() = assertEquals("... --- ...", Morse.code("sos"))

    @Test fun wordsAndUnknownCharacters() {
        assertEquals("HI THERE", Morse.sanitize("  hi   th#ere\n"))
        assertEquals(".... .. / -", Morse.code("hi t"))
    }

    @Test fun knownCharacters() {
        assertTrue("aZ 5?\nß".all { Morse.knows(it) })
        assertTrue("#€=é".none { Morse.knows(it) })
    }

    @Test fun titleKeepsCapitals() = assertEquals("Morse · HELP ME…", displayName("MORSE · HELP ME…"))

    @Test fun timingOfSos() {
        val t = Morse.timeline("SOS")
        // S = 3 dots (1 on, 1 off ...), letter gaps 3, O = 3 dashes.
        val units = t.sumOf { it.units }
        // S: 1+1+1+1+1 = 5, gap 3, O: 3+1+3+1+3 = 11, gap 3, S: 5  -> 27
        assertEquals(27, units)
        assertTrue(t.first().on)
        assertTrue(t.last().on) // no trailing gap
        assertEquals(listOf(0, 1, 2), t.map { it.charIndex }.distinct())
    }

    @Test fun wordGapIsSevenUnits() {
        val t = Morse.timeline("E E")
        // E (1 on), letter gap 3, space adds 4 -> 7 off, E (1 on)
        assertEquals(listOf(true to 1, false to 3, false to 4, true to 1), t.map { it.on to it.units })
    }

    @Test fun speed() = assertEquals(100L, Morse.unitMs(12))

    @Test fun presetKeepsMorse() {
        val p = Preset(
            mapOf(0 to SlotState(0f, 50f)), effect = "MORSE", morseText = "HELP ME", morseRepeat = false, morseWpm = 18,
            settings = EffectSettings(0.6f, "INDEPENDENT", false, false, false, 3),
        )
        assertEquals(p, Preset.decode(p.encode()))
    }
}

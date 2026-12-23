package com.h4control

import com.h4control.data.EffectSettings
import com.h4control.data.Preset
import com.h4control.data.SlotState
import com.h4control.effects.Effect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PresetTest {
    private val states = mapOf(0 to SlotState(100f, 75f), 1 to SlotState(0f, 40f))

    @Test fun fullStateRoundTrip() {
        val p = Preset(
            states = states,
            power = true,
            effect = "MUSIC",
            musicMode = "BASS_HATS",
            musicSource = "PHONE",
            settings = EffectSettings(0.7f, "SYNCHRONIZED", multicolor = false, alternate = true, invert = true, flashCount = 5),
        )
        assertEquals(p, Preset.decode(p.encode()))
    }

    @Test fun customEffectRoundTrip() {
        val p = Preset(states, effect = "CUSTOM", customId = "abc-123",
            settings = EffectSettings(0.4f, "INDEPENDENT", true, false, false, 3))
        assertEquals(p, Preset.decode(p.encode()))
    }

    @Test fun lightsOffRoundTrip() {
        val p = Preset(states, power = false, settings = EffectSettings(0.4f, "INDEPENDENT", false, false, false, 3))
        val d = Preset.decode(p.encode())!!
        assertEquals(false, d.power)
        assertNull(d.effect)
    }

    @Test fun oldPresetsStillLoad() {
        // Format of 0.18: colour + brightness only.
        val d = Preset.decode("0:100.0:75.0;1:0.0:40.0")!!
        assertEquals(states, d.states)
        assertTrue(d.power)
        assertNull(d.effect)
        assertNull(d.settings) // keep the current effect settings when applied
    }

    @Test fun doubleTapPresetBecomesTwoFlashStrobe() {
        // Double tap was removed; presets saved with it in a test build must still play something.
        val d = Preset.decode("v2|states=0:100.0:75.0|power=1|fx=DOUBLE_TAP|speed=0.6|mode=SYNCHRONIZED|multi=1|alt=0|inv=0|count=5")!!
        assertEquals(Effect.TRIPLE_STROBE.name, d.effect)
        assertEquals(EffectSettings(0.6f, "SYNCHRONIZED", multicolor = true, alternate = false, invert = false, flashCount = 2), d.settings)
        assertEquals(d, Preset.decode(d.encode()))
    }

    @Test fun garbageIsEmpty() {
        assertNull(Preset.decode(""))
        assertNull(Preset.decode("v2|power=1"))
        assertNull(Preset.decode("nonsense"))
    }
}

package com.h4control

import com.h4control.data.EffectSettings
import com.h4control.data.Preset
import com.h4control.data.SlotState
import com.h4control.effects.CustomCodec
import com.h4control.effects.CustomEffect
import com.h4control.effects.Step
import com.h4control.effects.StepType
import com.h4control.effects.Target
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Safety net for refactoring: the exact text that presets and custom effects are saved as
 * (main 0.21). A change here changes what is stored on the phone.
 */
class StorageFormatTest {
    private val states = mapOf(0 to SlotState(100f, 75f), 1 to SlotState(0f, 40.5f))

    @Test fun presetText() {
        val full = Preset(
            states = states,
            power = true,
            effect = "MORSE",
            customId = "a|b=c",
            musicMode = "BASS_HATS",
            musicSource = "PHONE",
            morseText = "SOS|=73",
            morseRepeat = false,
            morseWpm = 18,
            settings = EffectSettings(0.7f, "SYNCHRONIZED", multicolor = true, alternate = false, invert = true, flashCount = 5, background = true, backgroundLevel = 25),
        )
        assertEquals(
            "v2|states=0:100.0:75.0;1:0.0:40.5|power=1|fx=MORSE|custom=abc|music=BASS_HATS|source=PHONE" +
                "|morse=SOS73|mrep=0|wpm=18|speed=0.7|mode=SYNCHRONIZED|multi=1|alt=0|inv=1|count=5|bg=1|bglevel=25",
            full.encode(),
        )
        assertEquals("v2|states=0:100.0:75.0;1:0.0:40.5|power=0", Preset(states, power = false).encode())
    }

    @Test fun customEffectText() {
        val list = listOf(
            CustomEffect("id1", "Tab\tname", listOf(
                Step(StepType.FLASH, Target.Left, 4), Step(StepType.WAIT), Step(StepType.COLOR, Target.Slot(2), 50),
                Step(StepType.ON, Target.Right), Step(StepType.OFF),
            )),
            CustomEffect("id2", "empty", emptyList()),
        )
        val text = "id1\tTab name\tFLASH:L:4,WAIT:A:500,COLOR:S2:50,ON:R:0,OFF:A:0\nid2\tempty\t"
        assertEquals(text, CustomCodec.encode(list))
        assertEquals(list.map { it.copy(name = it.name.replace('\t', ' ')) }, CustomCodec.decode(text))
    }
}

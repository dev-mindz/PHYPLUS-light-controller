package com.h4control.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AccentColorTest {
    @Test fun colorCodesParse() {
        assertEquals(DefaultAccent.toArgb(), parseColorCode("#FACC15"))
        assertEquals(DefaultAccent.toArgb(), parseColorCode("facc15"))
        for (wrong in listOf("", "#", "#FACC1", "#FACC155", "#FACC1G", "##FACC1", "+FACC1", "-FACC1", "#٣٣٣٣٣٣")) {
            assertNull(wrong, parseColorCode(wrong))
        }
        for ((name, color) in AccentPresets) assertEquals(name, color.toArgb(), parseColorCode(colorCode(color.toArgb())))
    }

    @Test fun darkColorsAreRefused() {
        assertTrue(isTooDark(0xFF000000.toInt()))
        assertTrue(isTooDark(0xFF401010.toInt()))
        assertFalse(isTooDark(0xFF590000.toInt())) // the darkest the brightness slider gives
        for ((name, color) in AccentPresets) assertFalse(name, isTooDark(color.toArgb()))
    }

    /** Every accent preset is light enough for black text; dark colours still get white. */
    @Test fun textOnAccent() {
        for ((name, color) in AccentPresets) assertEquals(name, Color.Black, contentColorOn(color))
        assertEquals(Color.White, contentColorOn(Color(0xFF590000)))
        assertEquals(Color.White, contentColorOn(Color(0xFF1C1C22)))
    }
}

package com.h4control.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.h4control.data.ThemeMode
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeColorsTest {
    /**
     * A colour written down in a screen looks right in one theme only. All of them live in ui/Theme.kt,
     * with a value for dark and one for light; screens use MaterialTheme.colorScheme or H4.
     */
    @Test fun noLooseColors() {
        val loose = Regex(
            """\bColor\(\s*(0x|\d|red\s*=)|\bColor\.(White|Black|Gray|DarkGray|LightGray|Red|Green|Blue|Yellow|Cyan|Magenta|WHITE|BLACK|rgb|argb|parseColor|hsv|hsl)\b|\b(light|dark)ColorScheme\(""",
        )
        val sources = File("src/main/java").walk().filter { it.extension == "kt" }.toList()
        assertTrue("sources not found", sources.size > 50)
        val found = sources.filter { it.name != "Theme.kt" }.flatMap { f ->
            f.readLines().mapIndexedNotNull { i, line -> if (loose.containsMatchIn(line)) "${f.name}:${i + 1} ${line.trim()}" else null }
        }
        assertEquals("Put these colours in ui/Theme.kt, for the dark and the light theme:", emptyList<String>(), found)
    }

    /** Material's own colours for a filled button are the dark accent in the light theme: see [accentButtonColors]. */
    @Test fun filledButtonsGetTheAccent() {
        val plain = File("src/main/java").walk().filter { it.extension == "kt" }.flatMap { f ->
            val text = f.readText()
            Regex("""(?<!fun )\bButton\(""").findAll(text).filter { m ->
                "colors = " !in text.substring(m.range.last, minOf(text.length, m.range.last + 400))
            }.map { "${f.name}:${text.take(it.range.first).count { c -> c == '\n' } + 1}" }
        }.toList()
        assertEquals("Give these buttons colors = accentButtonColors():", emptyList<String>(), plain)
    }

    /** Text needs 4.5:1 on what it stands on, icons and lines 3:1 (WCAG), with every accent, also a custom one. */
    @Test fun lightThemeIsReadable() {
        val accents = AccentPresets + listOf(
            "pale yellow" to Color(0xFFFFFFC8), "pure yellow" to Color(0xFFFFFF00), "white" to Color(0xFFFFFFFF),
            "navy" to Color(0xFF000059), "dark red" to Color(0xFF590000), "lime" to Color(0xFF00FF00),
        )
        for ((name, accent) in accents) {
            val s = beamLightScheme(accent)
            fun atLeast(min: Float, what: String, a: Color, b: Color) =
                assertTrue("$name: $what ${contrast(a, b)}", contrast(a, b) >= min)
            for (bg in listOf(s.background, s.surfaceContainerLow, s.surfaceContainer, s.surfaceContainerHigh, s.surfaceContainerHighest)) {
                atLeast(4.5f, "text", s.onSurface, bg)
                atLeast(4.5f, "muted text", s.onSurfaceVariant, bg)
                atLeast(4.5f, "accent text", s.primary, bg)
                atLeast(3f, "outline", s.outline, bg)
            }
            atLeast(4.5f, "error text", s.error, s.background)
            atLeast(4.5f, "on error", s.onError, s.error)
            atLeast(4.5f, "on primary", s.onPrimary, s.primary)
            atLeast(4.5f, "on primary container", s.onPrimaryContainer, s.primaryContainer)
            atLeast(4.5f, "on secondary container", s.onSecondaryContainer, s.secondaryContainer)
            atLeast(4.5f, "on tertiary container", s.onTertiaryContainer, s.tertiaryContainer)
            atLeast(4.5f, "on error container", s.onErrorContainer, s.errorContainer)
        }
    }

    /** Dark icons (they end at 80% of the bar, 3:1) stay readable on the shade, and it ends above the title row, without an edge. */
    @Test fun statusBarShadeIsReadable() {
        assertTrue(ShadeTail.value < 12f)
        for (dp in listOf(24f, 27f, 32f, 48f)) {
            val bar = dp / (dp + ShadeTail.value)
            val stops = shadeStops(bar)
            for ((at, color) in stops) if (at <= 0.8f * bar) {
                val a = color.alpha
                fun mix(c: Float, bg: Float) = c * a + bg * (1 - a)
                val shown = Color(mix(color.red, 0.04f), mix(color.green, 0.04f), mix(color.blue, 0.05f))
                assertTrue("bar $dp at $at: ${contrast(Color.Black, shown)}", contrast(Color.Black, shown) >= if (at <= 0.7f * bar) 4.5f else 3f)
            }
            assertEquals(1f, stops.first().second.alpha, 0f)
            assertEquals(0f, stops.last().second.alpha, 0f)
        }
    }

    /** Lamp light on the light theme: yellow, white and off differ clearly from what is behind them. */
    @Test fun lampsOnLight() {
        val before = BeamColors.theme
        BeamColors.theme = ThemeMode.LIGHT
        try {
            val card = BeamColors.scheme.surfaceContainerHighest
            // Preview: the pill is darker than its card, a dot without light lighter than the pill, lit ones lighter still.
            assertTrue(H4.LampPill.luminance() < H4.LampOff.luminance() && H4.LampOff.luminance() < card.luminance())
            assertTrue(contrast(H4.LampPill, card) > 1.8f)
            for (c in listOf(H4.Lamp, H4.CoolWhite)) assertTrue("lit dot", contrast(c, H4.LampPill) > 1.6f)
            assertTrue(contrast(H4.LampLine, card) >= 3f)
            for (c in listOf(H4.Lamp, H4.WhiteFill)) assertTrue("lit bar", contrast(c, H4.lampTrack(card)) > 1.1f)
            for (v in listOf(0f, 50f, 100f)) assertTrue("bulb line at $v", contrast(H4.BulbLine, H4.selectedLamp(v, 1f)) >= 7f)
            for (v in listOf(0f, 50f, 100f)) assertTrue("icon at $v", contrast(H4.lampInk(v), BeamColors.scheme.surfaceContainerHighest) >= 3f)
            for (c in listOf(H4.Green, H4.Red)) assertTrue("status dot", contrast(c, BeamColors.scheme.surfaceContainerHighest) >= 3f)
            // Clear orange: any darker and it is brown (owner 2026-12-27). Its text is WarnText.
            assertTrue("connecting dot", contrast(H4.Warn, BeamColors.scheme.surfaceContainerHighest) >= 2f)
            assertTrue("connecting text", contrast(H4.WarnText, BeamColors.scheme.surfaceContainerHighest) >= 4.5f)
        } finally {
            BeamColors.theme = before
        }
    }
}

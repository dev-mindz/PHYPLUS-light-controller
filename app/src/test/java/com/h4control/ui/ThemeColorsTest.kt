package com.h4control.ui

import androidx.compose.ui.graphics.Color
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

    /** Dark icons stay readable on the shade over the whole status bar, and it ends without an edge. */
    @Test fun statusBarShadeIsReadable() {
        for (bar in listOf(24f, 32f, 48f)) {
            val stops = shadeStops(bar / (bar + 26f))
            for ((at, color) in stops) if (at <= bar / (bar + 26f)) {
                val a = color.alpha
                fun mix(c: Float, bg: Float) = c * a + bg * (1 - a)
                val shown = Color(mix(color.red, 0.04f), mix(color.green, 0.04f), mix(color.blue, 0.05f))
                assertTrue("bar $bar at $at: ${contrast(Color.Black, shown)}", contrast(Color.Black, shown) >= 4.5f)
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
            assertTrue(contrast(H4.Lamp, H4.LampPanel) > 7f)
            assertTrue(contrast(H4.CoolWhite, H4.LampPanel) > 7f)
            assertTrue(contrast(H4.LampPanel, H4.Bg) > 7f)
            for (v in listOf(0f, 50f, 100f)) assertTrue("icon at $v", contrast(H4.lampInk(v), BeamColors.scheme.surfaceContainerHighest) >= 3f)
            for (c in listOf(H4.Green, H4.Warn, H4.Red)) assertTrue("status dot", contrast(c, BeamColors.scheme.surfaceContainerHighest) >= 3f)
        } finally {
            BeamColors.theme = before
        }
    }
}

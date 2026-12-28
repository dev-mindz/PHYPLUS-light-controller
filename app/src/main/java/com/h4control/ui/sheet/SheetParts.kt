@file:OptIn(ExperimentalMaterial3Api::class)

package com.h4control.ui.sheet

import com.h4control.ui.accentButtonColors
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import com.h4control.effects.ColorToggleBar
import com.h4control.effects.BACKGROUND_RANGE
import com.h4control.effects.ColorToggle
import com.h4control.ui.BeamSlider
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.h4control.effects.Effect
import com.h4control.effects.Morse
import com.h4control.effects.PreviewFrame
import com.h4control.ui.BeamToggleGroup
import com.h4control.ui.Gap
import com.h4control.ui.GroupToggle
import com.h4control.ui.H4
import com.h4control.ui.LocalSnackbar
import com.h4control.ui.MainViewModel
import com.h4control.ui.MiniGrid
import com.h4control.ui.SectionHeader
import com.h4control.ui.Space
import com.h4control.ui.Sym
import com.h4control.ui.card
import com.h4control.ui.displayName
import com.h4control.ui.icon
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.StateFlow

/** Fixed height of the preview card, the same on every tab. */
private val PreviewHeight = 88.dp

/** Landscape: a little lower, so the tab's settings under it fit without scrolling. */
internal val PreviewHeightLandscape = 76.dp

/** Room inside the preview card, the same in both orientations. */
private val PreviewInner = 64.dp

/** Height of the preview card in the current layout. */
internal val LocalPreviewHeight = compositionLocalOf { PreviewHeight }

/**
 * Height the settings pane under the preview has in landscape (portrait: no limit, they scroll with
 * the tab). A tab with many settings sets its rows closer together to fit.
 */
internal val LocalSettingsRoom = compositionLocalOf { Dp.Infinity }

/**
 * Height of the setting buttons under the preview (toggles, per light / synced, sound source): the
 * M3 small button size (40 dp; the touch target stays 48 dp), the same on Effects, Pads and Music
 * in both orientations. Start and stop buttons are 56 dp.
 */
internal val ControlHeight = 40.dp

/** Live preview: one dot per light, laid out like the real grid. Pinned above the scrolling part. */
@Composable
internal fun EffectPreviewCard(
    vm: MainViewModel,
    rows: Int,
    cols: Int,
    preview: Map<Int, PreviewFrame>,
    running: Effect?,
    hasLights: Boolean,
    morseTab: Boolean = false,
    padsTab: Boolean = false,
) {
    val runningTitle by vm.runningTitle.collectAsStateWithLifecycle()
    val morseCursor by vm.c.engine.morseCursor.collectAsStateWithLifecycle()
    val morseText by vm.c.engine.morseText.collectAsStateWithLifecycle()
    if (running == Effect.MORSE && morseText.isNotEmpty()) {
        // Morse: the preview card shows what is being sent, the current letter lit up.
        PreviewShell(rows, cols, preview) {
            Text("Sending", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            // M3 three-line pattern (overline, headline, supporting line), inside the same 88 dp card:
            // 16 + 24 + 20 dp of text fits the 64 dp the card has inside.
            // Long text: it slides along so the letter being sent stays the third one shown.
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val style = MaterialTheme.typography.titleMedium.copy(fontFamily = FontFamily.Monospace)
                val measurer = rememberTextMeasurer()
                val fits = remember(morseText, style, constraints.maxWidth) {
                    measurer.measure(morseText, style, maxLines = 1).size.width <= constraints.maxWidth
                }
                val start = if (fits || morseCursor < 0) 0 else (morseCursor - 2).coerceAtLeast(0)
                Text(
                    buildAnnotatedString {
                        for (i in start until morseText.length) {
                            val ch = morseText[i]
                            if (i == morseCursor) {
                                withStyle(SpanStyle(color = H4.Accent, fontWeight = FontWeight.Black, textDecoration = TextDecoration.Underline)) { append(ch) }
                            } else {
                                withStyle(SpanStyle(color = if (morseCursor in 0 until i) H4.Muted else H4.Text)) { append(ch) }
                            }
                        }
                    },
                    style = style, maxLines = 1, overflow = TextOverflow.Ellipsis, softWrap = false,
                )
            }
            // The code of the letter being sent, on its own line under the text.
            val code = morseText.getOrNull(morseCursor)?.let { Morse.TABLE[it] }
            Text(
                code?.map { if (it == '-') "−" else "·" }?.joinToString(" ") ?: " ",
                color = H4.Accent, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Black,
                letterSpacing = 2.sp, maxLines = 1,
            )
        }
        return
    }
    PreviewShell(rows, cols, preview) {
        Text("Preview", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        val pads by vm.padMode.collectAsStateWithLifecycle()
        val padsStrobe by vm.c.engine.padsStrobe.collectAsStateWithLifecycle()
        val dark by vm.c.darkLamps.collectAsStateWithLifecycle()
        val lightsOff = dark.isNotEmpty()
        // The label, and a shorter word for where it does not fit (landscape next to a wide grid).
        val (label, short) = when {
            // Only on the Pads tab: leaving it fades the pads out, the label switches at once.
            pads && padsTab -> if (padsStrobe) "Pads · strobe" to "Strobe" else "Pads" to "Pads"
            running != null && !pads -> (runningTitle?.let(::displayName) ?: displayName(running.title)).let { it to it }
            padsTab -> "Press a pad" to "Press"
            // What the lamps do.
            morseTab -> if (lightsOff) "Lights off" to "Off" else "Lights on" to "On"
            else -> "Tap an effect" to "Tap"
        }
        PreviewLabel(label, short, if ((running != null && !pads) || (pads && padsTab)) H4.Accent else H4.Muted)
        if (!hasLights) Text("No lights assigned", style = MaterialTheme.typography.labelSmall, color = H4.Muted, maxLines = 1)
    }
}

/** [text], or [short] where the whole text does not fit; a name without a shorter word shrinks a little first. */
@Composable
private fun PreviewLabel(text: String, short: String, color: Color) {
    BoxWithConstraints {
        val style = MaterialTheme.typography.titleMedium
        val measurer = rememberTextMeasurer()
        val fits = remember(text, style, constraints.maxWidth) {
            measurer.measure(text, style, maxLines = 1, softWrap = false).size.width <= constraints.maxWidth
        }
        Text(
            if (fits) text else short, color = color, style = style, maxLines = 1, overflow = TextOverflow.Ellipsis,
            autoSize = TextAutoSize.StepBased(minFontSize = 12.sp, maxFontSize = style.fontSize),
        )
    }
}

/**
 * The light preview card at the top of every tab: same size, dots and padding everywhere
 * (effects, pads and Morse show the effect name; music shows the bass / hi-hat meters).
 */
@Composable
internal fun PreviewShell(
    rows: Int,
    cols: Int,
    preview: Map<Int, PreviewFrame>,
    content: @Composable ColumnScope.() -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().height(LocalPreviewHeight.current).card(fill = MaterialTheme.colorScheme.surfaceContainerHighest)
            // 88 dp - 2 x 12 or 76 dp - 2 x 6: the same room inside for three lines of text.
            .padding(horizontal = Space.L, vertical = (LocalPreviewHeight.current - PreviewInner) / 2),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Many rows: smaller dots and gaps, so every row fits the card.
        val dot = if (rows * cols > 8) 14.dp else 20.dp
        val dotGap = 12.dp
        val fit = (PreviewInner / (dot * rows + dotGap * (rows - 1))).coerceAtMost(1f)
        MiniGrid(rows, cols, preview, dot = dot * fit, gap = dotGap * fit)
        Gap(Space.L)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.Center, content = content)
    }
}

/**
 * A Multicolor / Alternate / Invert / Background bar (the Effects tab and the Music tab each have their own
 * [ColorToggleBar]). Tap = on / off; hold = lock: a locked toggle cannot be switched (not by a tap,
 * an effect, a music mode or a preset) until it is held again; an unlocked one follows what the
 * picked effect is built around. Icons only: four names do not fit next to each other.
 */
@Composable
internal fun ColorToggles(bar: ColorToggleBar, height: Dp = ControlHeight, onSet: (ColorToggle, Boolean) -> Boolean) {
    val multicolor by bar.multicolor.collectAsStateWithLifecycle()
    val alternate by bar.alternate.collectAsStateWithLifecycle()
    val invert by bar.invert.collectAsStateWithLifecycle()
    val background by bar.background.collectAsStateWithLifecycle()
    val locked by bar.locked.collectAsStateWithLifecycle()
    val haptics = LocalHapticFeedback.current
    fun lock(t: ColorToggle): () -> Unit = {
        bar.toggleLock(t)
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
    }
    val snackbar = LocalSnackbar.current
    // A tap on a locked toggle changes nothing: a "no" buzz and a hint which lock is in the way
    // (switching Multicolor on is also refused while Alternate is locked on, and the other way round).
    fun set(t: ColorToggle, on: Boolean) {
        if (onSet(t, on)) return
        haptics.performHapticFeedback(HapticFeedbackType.Reject)
        val lock = if (t in locked) t else locked.firstOrNull { it == ColorToggle.MULTICOLOR || it == ColorToggle.ALTERNATE } ?: t
        snackbar.show("${lock.label} is locked. Hold it to unlock")
    }
    BeamToggleGroup(listOf(
        multicolorToggle(multicolor, ColorToggle.MULTICOLOR in locked, lock(ColorToggle.MULTICOLOR), BarIcon) { set(ColorToggle.MULTICOLOR, it) },
        iconToggle(ColorToggle.ALTERNATE.label, alternate, Sym.SyncAlt, ColorToggle.ALTERNATE in locked, lock(ColorToggle.ALTERNATE), BarIcon) { set(ColorToggle.ALTERNATE, it) },
        iconToggle(ColorToggle.INVERT.label, invert, Sym.InvertColors, ColorToggle.INVERT in locked, lock(ColorToggle.INVERT), BarIcon) { set(ColorToggle.INVERT, it) },
        iconToggle(ColorToggle.BACKGROUND.label, background, Sym.Layers, ColorToggle.BACKGROUND in locked, lock(ColorToggle.BACKGROUND), BarIcon) { set(ColorToggle.BACKGROUND, it) },
    ), height = height, iconOnly = true)
}

/** Icon size in a bar without labels. */
private val BarIcon = 24.dp

/** Flash rate of one [periodMs] round, e.g. "6.5 Hz". */
internal fun hertz(periodMs: Long): String = "${String.format(Locale.US, "%.1f", 1000.0 / periodMs)} Hz"

/** Effect speed; shared by the effects and the pad strobe. */
@Composable
internal fun SpeedSlider(
    vm: MainViewModel, label: String = "Effect speed", top: Dp = Space.L, strobe: Boolean = false, ends: Boolean = true,
) {
    val speed by vm.speed.collectAsStateWithLifecycle()
    // Strobe: one flash = on + off, so the numbers show the real flash rate (as Rapid strobe).
    val period = if (strobe) vm.c.engine.strobeFlashMs(speed) * 2 else vm.c.engine.periodMs(speed)
    SectionHeader(label, supporting = "${hertz(period)} · $period ms", top = top)
    BeamSlider(
        value = speed,
        onValueChange = { vm.speed.value = it },
    )
    if (ends) SliderEnds("Slow", "Fast")
}

/** Effect speed on a single line (landscape). */
@Composable
internal fun SpeedRow(vm: MainViewModel) {
    val speed by vm.speed.collectAsStateWithLifecycle()
    SliderRow("Speed", hertz(vm.c.engine.periodMs(speed))) { m ->
        BeamSlider(value = speed, onValueChange = { vm.speed.value = it }, modifier = m)
    }
}

/** Background brightness of the Effects or the Music tab: [row] = on a single line (landscape). */
@Composable
internal fun BackgroundSlider(level: StateFlow<Int>, row: Boolean, top: Dp = Space.S, onChange: (Int) -> Unit) {
    val percent by level.collectAsStateWithLifecycle()
    val slider: @Composable (Modifier) -> Unit = { m ->
        BeamSlider(
            value = percent.toFloat(), onValueChange = { onChange(it.roundToInt()) }, modifier = m,
            valueRange = BackgroundSliderRange,
        )
    }
    if (row) SliderRow("Background", "$percent%", slider)
    else {
        SectionHeader("Background opacity", supporting = "$percent%", top = top)
        slider(Modifier)
    }
}

private val BackgroundSliderRange = BACKGROUND_RANGE.first.toFloat()..BACKGROUND_RANGE.last.toFloat()

/** Name, slider and value on one line. */
@Composable
private fun SliderRow(label: String, value: String, slider: @Composable (Modifier) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
        Gap(Space.M)
        slider(Modifier.weight(1f))
        Text(
            value,
            style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.End, maxLines = 1, modifier = Modifier.width(56.dp),
        )
    }
}

/** A button-group toggle with a Material icon. */
internal fun iconToggle(
    label: String,
    on: Boolean,
    icon: ImageVector,
    locked: Boolean = false,
    onLongPress: (() -> Unit)? = null,
    size: Dp = 18.dp,
    onChange: (Boolean) -> Unit,
) = GroupToggle(label, on, icon = { Icon(icon, null, Modifier.size(size)) }, locked, onLongPress, onChange)

/**
 * Big start / stop action, coloured like an effect tile: quiet surface while off, the accent colour
 * while it runs (owner's rule: what starts something also stops it). The M3 Expressive toggle button,
 * so it also changes shape. The red Stop effects button stays the one that stops everything.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun PlayStopButton(
    running: Boolean, label: String, modifier: Modifier, height: Dp = 56.dp, enabled: Boolean = true, onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    ToggleButton(
        checked = running,
        onCheckedChange = { onClick() },
        modifier = modifier.height(height),
        enabled = enabled,
        colors = ToggleButtonDefaults.colors(
            containerColor = scheme.surfaceContainerHighest,
            contentColor = scheme.onSurface,
            checkedContainerColor = H4.AccentFill,
            checkedContentColor = H4.OnAccentFill,
        ),
        contentPadding = PaddingValues(horizontal = Space.L),
    ) {
        Icon(if (running) Sym.Stop else Sym.PlayArrow, null, Modifier.size(ButtonDefaults.IconSize))
        Gap(ButtonDefaults.IconSpacing)
        // Shrinks a little instead of being cut in the narrow landscape pane or with a large font.
        val style = MaterialTheme.typography.titleMedium
        Text(label, style = style, maxLines = 1, autoSize = TextAutoSize.StepBased(minFontSize = 11.sp, maxFontSize = style.fontSize))
    }
}

/**
 * On/off toggle that sits next to a 56 dp action button: same height and full shape, outlined when
 * off and filled with the accent and a check when on.
 */
@Composable
internal fun RepeatToggleButton(on: Boolean, modifier: Modifier, onChange: (Boolean) -> Unit) {
    val content: @Composable RowScope.() -> Unit = {
        Icon(if (on) Sym.Check else Sym.Repeat, null, Modifier.size(ButtonDefaults.IconSize))
        Gap(ButtonDefaults.IconSpacing)
        Text("Repeat", style = MaterialTheme.typography.titleMedium, maxLines = 1)
    }
    val m = modifier.height(56.dp).semantics { stateDescription = if (on) "On" else "Off" }
    if (on) {
        Button(onClick = { onChange(false) }, modifier = m, colors = accentButtonColors(), content = content)
    } else {
        OutlinedButton(
            onClick = { onChange(true) },
            modifier = m,
            colors = unselectedButtonColors(),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            content = content,
        )
    }
}

/** An outlined button that is not chosen: the normal text colour instead of M3's accent text. */
@Composable
internal fun unselectedButtonColors() =
    ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onSurface)

/** "Slow … Fast" labels under a slider. */
@Composable
internal fun SliderEnds(start: String, end: String) {
    Row(Modifier.fillMaxWidth()) {
        Text(start, style = MaterialTheme.typography.labelMedium, color = H4.Muted)
        Spacer(Modifier.weight(1f))
        Text(end, style = MaterialTheme.typography.labelMedium, color = H4.Muted)
    }
}

/**
 * Multicolor toggle: a two-tone dot in the button's own text colour, like the icons next to it
 * (dark on a light accent, light on a dark button).
 */
internal fun multicolorToggle(
    on: Boolean,
    locked: Boolean = false,
    onLongPress: (() -> Unit)? = null,
    size: Dp = 18.dp,
    onChange: (Boolean) -> Unit,
) =
    GroupToggle("Multicolor", on, locked = locked, onLongPress = onLongPress, icon = {
        val color = LocalContentColor.current
        Box(
            Modifier.size(size * 14 / 18).clip(CircleShape) // as big as the round part of an icon
                .background(Brush.horizontalGradient(0.5f to color, 0.5f to color.copy(alpha = 0.45f))),
        )
    }, onChange = onChange)

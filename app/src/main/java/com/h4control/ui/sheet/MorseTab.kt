@file:OptIn(ExperimentalMaterial3Api::class)

package com.h4control.ui.sheet

import com.h4control.ui.accentButtonColors
import androidx.compose.foundation.layout.ColumnScope
import com.h4control.ui.BeamSlider
import com.h4control.ui.BeamSnackbar
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.foundation.BorderStroke
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.h4control.effects.Effect
import com.h4control.effects.Morse
import com.h4control.ui.Gap
import com.h4control.ui.H4
import com.h4control.ui.LocalSnackbar
import com.h4control.ui.MainViewModel
import com.h4control.ui.SectionHeader
import com.h4control.ui.Space
import com.h4control.ui.SupportingText
import com.h4control.ui.Sym
import com.h4control.ui.VGap
import com.h4control.ui.beamTextFieldColors
import kotlin.math.roundToInt

private fun sendMorse(vm: MainViewModel, snackbar: BeamSnackbar, t: String, typed: Boolean) {
    if (!vm.c.startMorse(t, typed = typed)) snackbar.show("Nothing to send: use letters, digits or . , ? ! / -")
}

/** Characters Morse does not know are red. They stay in the text, but are skipped when sending. */
internal class UnknownInRed(private val red: Color) : VisualTransformation {
    override fun filter(text: AnnotatedString) = TransformedText(
        buildAnnotatedString {
            append(text)
            text.forEachIndexed { i, ch -> if (!Morse.knows(ch)) addStyle(SpanStyle(color = red), i, i + 1) }
        },
        OffsetMapping.Identity,
    )
}

/** SOS: one tap starts it, the next one stops it. Bright red either way; keeps the typed text (left pane in landscape, top of the Morse tab in portrait). */
@Composable
internal fun SosButton(vm: MainViewModel, running: Effect?) {
    val snackbar = LocalSnackbar.current
    val sos by vm.c.engine.morseSos.collectAsStateWithLifecycle()
    val sosOn = running == Effect.MORSE && sos
    val scheme = MaterialTheme.colorScheme
    Button(
        // Stops like Stop Morse: lamps switched off with Lights off stay dark.
        onClick = { if (sosOn) vm.c.stopMorse() else sendMorse(vm, snackbar, "SOS", typed = false) },
        modifier = Modifier.fillMaxWidth().height(88.dp).semantics { stateDescription = if (sosOn) "On" else "Off" },
        shape = MaterialTheme.shapes.extraLarge,
        colors = ButtonDefaults.buttonColors(containerColor = scheme.error, contentColor = scheme.onError),
    ) {
        if (sosOn) {
            Icon(Sym.Stop, null, Modifier.size(32.dp))
            Gap(Space.M)
            Text("Stop SOS", style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Black, maxLines = 1)
            return@Button
        }
        Text("SOS", style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Black)
        Gap(Space.L)
        Text("· · ·  − − −  · · ·", style = MaterialTheme.typography.titleLarge)
    }
}

/**
 * Lights off, under SOS: the selected lamps go dark so the Morse flashes can be counted. They stay
 * dark after Stop Morse; the red Stop effects button (or this button again) turns them back on.
 */
@Composable
internal fun LightsOffButton(vm: MainViewModel) {
    val dark by vm.c.darkLamps.collectAsStateWithLifecycle()
    val off = dark.isNotEmpty()
    val content: @Composable RowScope.() -> Unit = {
        Icon(if (off) Sym.Check else Sym.LightOff, null, Modifier.size(ButtonDefaults.IconSize))
        Gap(ButtonDefaults.IconSpacing)
        Text("Lights off", style = MaterialTheme.typography.titleMedium, maxLines = 1)
    }
    val m = Modifier.fillMaxWidth().padding(top = Space.M).height(ControlHeight)
        .semantics { stateDescription = if (off) "On" else "Off" }
    if (off) Button(onClick = { vm.c.setLightsOff(false) }, modifier = m, colors = accentButtonColors(), content = content)
    else OutlinedButton(
        onClick = { vm.c.setLightsOff(true) }, modifier = m, content = content,
        colors = unselectedButtonColors(),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline), // the default outline-variant is hardly visible here
    )
    SupportingText(
        if (off) "Lights stay off, also after Stop Morse. Stop effects turns them back on."
        else "Turn the lights off first, so you can count the Morse flashes.",
        Modifier.padding(top = Space.S),
    )
}

/** Morse speed, right under the SOS button (both orientations). */
@Composable
internal fun MorseSpeed(vm: MainViewModel) {
    val wpm by vm.c.engine.morseWpm.collectAsStateWithLifecycle()
    SectionHeader("Speed", supporting = "$wpm WPM · dot ${Morse.unitMs(wpm)} ms", top = Space.M)
    BeamSlider(
        value = wpm.toFloat(),
        onValueChange = { vm.c.setMorseWpm(it.roundToInt()) },
        valueRange = Morse.MIN_WPM.toFloat()..Morse.MAX_WPM.toFloat(),
    )
    // Landscape: left out, so SOS, Lights off and the speed fit without scrolling (S9).
    if (LocalSettingsRoom.current == Dp.Infinity) SliderEnds("Slow", "Fast")
}

@Composable
internal fun MorseTab(vm: MainViewModel, running: Effect?, first: Boolean = false) {
    val c = vm.c
    val snackbar = LocalSnackbar.current
    val text by c.morseText.collectAsStateWithLifecycle()
    val repeat by c.engine.morseRepeat.collectAsStateWithLifecycle()
    val dark by c.darkLamps.collectAsStateWithLifecycle()
    val lightsOff = dark.isNotEmpty()
    // SOS has its own button: while it runs, Flash text stays what it is and sends the text instead.
    val sos by c.engine.morseSos.collectAsStateWithLifecycle()
    val sending = running == Effect.MORSE && !sos
    fun send(t: String) = sendMorse(vm, snackbar, t, typed = true)
    val scheme = MaterialTheme.colorScheme

    if (!first) VGap(Space.XL)
    OutlinedTextField(
        value = text,
        onValueChange = { c.setMorseText(it) },
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
        label = { Text("Your text") },
        placeholder = { Text("Type a message") },
        visualTransformation = remember(scheme.error) { UnknownInRed(scheme.error) },
        colors = beamTextFieldColors(),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, imeAction = ImeAction.Send),
        keyboardActions = KeyboardActions(onSend = { send(text) }),
    )
    // Shown with real dot / dash glyphs: "-" and "." are too small to read at a glance.
    val code = Morse.code(text).map { when (it) { '.' -> '·'; '-' -> '−'; else -> it } }.joinToString("")
    Text(
        code.ifEmpty { "Letters, digits and . , ? ! / - @ & ' ( ) +" },
        color = if (code.isEmpty()) H4.Muted else H4.Text.copy(alpha = 0.8f),
        style = MaterialTheme.typography.titleMedium, letterSpacing = 1.sp,
        maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = Space.S, start = Space.L),
    )
    VGap(Space.L)

    Row(verticalAlignment = Alignment.CenterVertically) {
        PlayStopButton(sending, if (sending) "Stop Morse" else "Flash text", Modifier.weight(1f)) {
            // Stop Morse leaves lamps switched off with Lights off dark (only the red Stop brings them back).
            if (sending) c.stopMorse() else send(text)
        }
        Gap(Space.M)
        RepeatToggleButton(repeat, Modifier.width(132.dp)) { c.setMorseRepeat(it) }
    }

    SupportingText(
        when {
            repeat -> "Repeats until you stop it."
            lightsOff -> "Sends the text once, then the lights stay off."
            else -> "Sends the text once, then back to the normal light."
        },
        Modifier.padding(top = Space.S),
    )
    VGap(Space.L)
}

/** The Morse tab: SOS, Lights off and speed; then the text to send. */
internal object MorseSheetTab : SheetTab {
    override val label = "Morse"
    override fun owns(running: Effect, padMode: Boolean) = running == Effect.MORSE

    @Composable
    override fun Preview(s: SheetContext) =
        EffectPreviewCard(s.vm, s.cfg.rows, s.cfg.cols, s.preview, s.running, s.hasLights, morseTab = true)

    @Composable
    override fun ColumnScope.Settings(s: SheetContext, landscape: Boolean) {
        SosButton(s.vm, s.running)
        LightsOffButton(s.vm)
        MorseSpeed(s.vm)
    }

    @Composable
    override fun ColumnScope.Body(s: SheetContext, landscape: Boolean) = MorseTab(s.vm, s.running, first = landscape)
}

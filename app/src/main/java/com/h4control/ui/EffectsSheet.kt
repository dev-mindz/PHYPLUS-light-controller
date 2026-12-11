package com.h4control.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import android.widget.Toast
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import com.h4control.effects.Morse
import kotlin.math.roundToInt
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.h4control.audio.MusicInput
import com.h4control.data.Slot
import com.h4control.effects.MusicMode
import com.h4control.effects.Effect
import com.h4control.effects.EffectMode
import com.h4control.effects.PreviewFrame
import java.util.Locale
import kotlin.math.floor

private const val TAB_EFFECTS = 0
private const val TAB_PADS = 1
private const val TAB_MUSIC = 2
private const val TAB_MORSE = 3

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EffectsSheet(
    vm: MainViewModel,
    onDismiss: () -> Unit,
    onEditCustom: (id: String?) -> Unit,
    onStartMusic: (MusicInput.Source) -> Unit,
) {
    val running by vm.running.collectAsStateWithLifecycle()
    val cfg by vm.config.collectAsStateWithLifecycle()
    val preview by vm.preview.collectAsStateWithLifecycle()
    val multicolor by vm.multicolor.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableStateOf(TAB_EFFECTS) }
    val hasLights = cfg.slots.any { it.mac != null }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = H4.Surface,
        scrimColor = Color.Black.copy(alpha = 0.25f), // keep the grid visible as live preview
    ) {
        // Full height on every tab, so switching tabs never makes the sheet jump.
        Column(Modifier.fillMaxWidth().fillMaxHeight().padding(horizontal = 20.dp).navigationBarsPadding()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("⚡", color = H4.Accent, fontSize = 22.sp)
                Gap(12.dp)
                PrimaryTabRow(
                    selectedTabIndex = tab,
                    modifier = Modifier.weight(1f),
                    containerColor = Color.Transparent,
                    divider = {},
                ) {
                    listOf("EFFECTS", "PADS", "MUSIC", "MORSE").forEachIndexed { i, label ->
                        // Content slot instead of text = …: no 16 dp side padding, so EFFECTS fits.
                        Tab(
                            selected = tab == i,
                            onClick = { tab = i },
                            modifier = Modifier.height(48.dp),
                            unselectedContentColor = H4.Muted,
                        ) { Text(label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false) }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            if (tab != TAB_MUSIC) { // MUSIC has its own card with the dots and the meters
                // Stays in view while the list scrolls (e.g. down to the speed slider).
                EffectPreviewCard(vm, cfg.rows, cfg.cols, preview, running, hasLights)
                Spacer(Modifier.height(10.dp))
            }

            if (tab == TAB_PADS) {
                // No scrolling here: the pads take all the room that is left.
                Column(Modifier.weight(1f)) { PadsTab(vm, cfg.rows, cfg.cols, cfg.slots, preview, multicolor) }
            } else Column(Modifier.weight(1f).verticalScroll(key(tab) { rememberScrollState() })) {
                // key(tab): every tab has its own scroll position and opens at the top.
                if (tab == TAB_EFFECTS) {
                    EffectsTab(vm, cfg.rows, cfg.cols, preview, running, hasLights, multicolor, cfg.customEffects, onEditCustom)
                } else if (tab == TAB_MORSE) {
                    MorseTab(vm, running)
                } else {
                    MusicTab(vm, cfg.rows, cfg.cols, preview, running, multicolor, onStartMusic)
                }
            }

            Spacer(Modifier.height(12.dp))
            Button(
                onClick = {
                    vm.stopEffect()
                    tab = TAB_EFFECTS
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .shadow(12.dp, MaterialTheme.shapes.large, ambientColor = H4.Red, spotColor = H4.Red),
                shape = MaterialTheme.shapes.large,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError,
                ),
            ) {
                Box(Modifier.size(20.dp).clip(CircleShape).background(MaterialTheme.colorScheme.onError))
                Gap(12.dp)
                Text("STOP EFFECTS (NORMAL LIGHTS)", fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            }
            Spacer(Modifier.height(14.dp))
        }
    }
}

/** Live preview: one dot per light, laid out like the real grid. Pinned above the scrolling part. */
@Composable
private fun EffectPreviewCard(
    vm: MainViewModel,
    rows: Int,
    cols: Int,
    preview: Map<Int, PreviewFrame>,
    running: Effect?,
    hasLights: Boolean,
) {
    val runningTitle by vm.runningTitle.collectAsStateWithLifecycle()
    Row(
        Modifier.fillMaxWidth().card(radius = 14.dp, fill = H4.Bg).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MiniGrid(rows, cols, preview, dot = if (rows * cols > 8) 14.dp else 20.dp, gap = 12.dp)
        Gap(16.dp)
        Column(Modifier.weight(1f)) {
            Text("PREVIEW", style = H4.Label)
            val pads by vm.padMode.collectAsStateWithLifecycle()
            val padsStrobe by vm.c.engine.padsStrobe.collectAsStateWithLifecycle()
            Text(
                when {
                    pads -> if (padsStrobe) "PADS · STROBE" else "PADS"
                    else -> runningTitle ?: "Tap an effect"
                },
                color = if (running != null || pads) H4.Accent else H4.Muted,
                fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1,
            )
            if (!hasLights) Text("No lights assigned: preview only", color = H4.Muted, fontSize = 11.sp, maxLines = 1)
        }
    }
}

@Composable
private fun EffectsTab(
    vm: MainViewModel,
    rows: Int,
    cols: Int,
    preview: Map<Int, PreviewFrame>,
    running: Effect?,
    hasLights: Boolean,
    multicolor: Boolean,
    customs: List<com.h4control.effects.CustomEffect>,
    onEditCustom: (String?) -> Unit,
) {
    val speed by vm.speed.collectAsStateWithLifecycle()
    val mode by vm.mode.collectAsStateWithLifecycle()
    val count by vm.flashCount.collectAsStateWithLifecycle()
    val invert by vm.invert.collectAsStateWithLifecycle()
    val alternate by vm.alternate.collectAsStateWithLifecycle()
    val runningTitle by vm.runningTitle.collectAsStateWithLifecycle()
    Row(verticalAlignment = Alignment.CenterVertically) {
        Segmented(
            listOf("PER LIGHT", "SYNCED"),
            if (mode == EffectMode.INDEPENDENT) 0 else 1,
            Modifier.weight(1f).height(42.dp),
        ) { vm.setMode(if (it == 0) EffectMode.INDEPENDENT else EffectMode.SYNCHRONIZED) }
        Gap(10.dp)
        CountStepper("FLASHES", count, Modifier.width(168.dp)) { vm.setFlashCount(it) }
    }
    Spacer(Modifier.height(8.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        MulticolorToggle(multicolor, Modifier.weight(1f)) { vm.setMulticolor(it) }
        ToggleChip("ALTERNATE", alternate, "⇆", Modifier.weight(1f)) { vm.setAlternate(it) }
        ToggleChip("INVERT", invert, "◑", Modifier.weight(0.8f)) { vm.invert.value = it }
    }
    val hint = listOfNotNull(
        "Multicolor: every flash swaps white / yellow.".takeIf { multicolor },
        "Alternate: every round swaps colour (yellow round, then white round).".takeIf { alternate },
        "Invert: lamps stay on and the effect flashes them OFF.".takeIf { invert },
    )
    hint.forEach {
        Text(it, color = H4.Accent, fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp))
    }
    Spacer(Modifier.height(10.dp))

    Effect.entries.filter { it.builtIn }.chunked(3).forEach { row ->
        Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            row.forEach { e ->
                // Effects that look exactly like another one on this grid are greyed out.
                val dup = vm.c.engine.duplicateOf(e, rows, cols, mode)
                EffectTile(
                    e.glyph, e.title(count),
                    if (dup != null) "= ${dup.title(count)} on ${rows}x$cols" else e.subtitle(count),
                    active = running == e, modifier = Modifier.weight(1f),
                    enabled = dup == null,
                    onStart = { vm.startEffect(e) }, onStop = { vm.stopEffect() },
                )
            }
            repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }

    // ---- user-made effects
    Text("MY EFFECTS", style = H4.Label, modifier = Modifier.padding(top = 4.dp, bottom = 6.dp))
    val tiles: List<com.h4control.effects.CustomEffect?> = customs + listOf(null) // null = "+ NEW"
    tiles.chunked(3).forEach { row ->
        Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            row.forEach { ce ->
                if (ce == null) {
                    OutlinedCard(
                        onClick = { onEditCustom(null) },
                        modifier = Modifier.weight(1f).height(88.dp),
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.outlinedCardColors(containerColor = Color.Transparent),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    ) {
                        Column(
                            Modifier.fillMaxSize(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Icon(Icons.Filled.Add, null, tint = H4.Text, modifier = Modifier.size(26.dp))
                            Text("NEW EFFECT", color = H4.Muted, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                } else {
                    Box(Modifier.weight(1f)) {
                        EffectTile(
                            "✎", ce.name.uppercase(), "${ce.steps.size} blocks",
                            active = running == Effect.CUSTOM && runningTitle == ce.name,
                            modifier = Modifier.fillMaxWidth(),
                            onStart = { vm.startCustom(ce) }, onStop = { vm.stopEffect() },
                        )
                        IconButton(
                            onClick = { onEditCustom(ce.id) },
                            modifier = Modifier.align(Alignment.TopEnd).size(36.dp),
                        ) { Icon(Icons.Filled.MoreVert, "Edit effect", tint = H4.Muted, modifier = Modifier.size(18.dp)) }
                    }
                }
            }
            repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
    Text("Tap = on / off  ·  Hold = only while pressed", color = H4.Muted, fontSize = 12.sp)

    Spacer(Modifier.height(8.dp))
    SpeedSlider(vm)
}

/** Effect speed; shared by the effects and the pad strobe. */
@Composable
private fun SpeedSlider(vm: MainViewModel, label: String = "EFFECT SPEED") {
    val speed by vm.speed.collectAsStateWithLifecycle()
    val period = vm.c.engine.periodMs(speed)
    Text(
        "$label: ${String.format(Locale.US, "%.1f", 1000.0 / period)} Hz (${period}ms)",
        color = H4.Text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
    )
    Slider(
        value = speed,
        onValueChange = { vm.speed.value = it },
    )
    Row(Modifier.fillMaxWidth()) {
        Text("Slow", color = H4.Muted, fontSize = 13.sp)
        Spacer(Modifier.weight(1f))
        Text("Rave", color = H4.Muted, fontSize = 13.sp)
    }
}

@Composable
private fun ColumnScope.PadsTab(
    vm: MainViewModel,
    rows: Int,
    cols: Int,
    slots: List<Slot>,
    preview: Map<Int, PreviewFrame>,
    multicolor: Boolean,
) {
    // While this tab is visible the pads own the lamps (all dark until a pad is held).
    DisposableEffect(Unit) {
        vm.enterPads()
        onDispose { vm.exitPads() }
    }
    val padsInvert by vm.padsInvert.collectAsStateWithLifecycle()
    val padsStrobe by vm.c.engine.padsStrobe.collectAsStateWithLifecycle()
    val padsMulti by vm.c.engine.padsMulticolor.collectAsStateWithLifecycle()
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ToggleChip("STROBE", padsStrobe, "✺", Modifier.weight(1f)) { vm.setPadsStrobe(it) }
        MulticolorToggle(padsMulti, Modifier.weight(1.1f)) { vm.c.engine.padsMulticolor.value = it; vm.c.engine.refreshPads() }
        ToggleChip("INVERT", padsInvert, "◑", Modifier.weight(0.9f)) { vm.setPadsInvert(it) }
    }
    Text(
        when {
            padsStrobe -> "Hold a pad = that light strobes (speed below)." +
                if (padsInvert) " Lights off otherwise." else " Lights on otherwise."
            padsInvert -> "Lights off. Hold a pad = that light ON."
            else -> "Lights on. Hold a pad = that light OFF."
        } + " Multi-touch works; colours from the main screen.",
        color = H4.Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp),
    )
    Spacer(Modifier.height(10.dp))
    PadGrid(rows, cols, slots, preview, Modifier.weight(1f)) { i, on -> vm.pad(i, on) }
    Spacer(Modifier.height(10.dp))
    SpeedSlider(vm, if (padsStrobe) "STROBE SPEED" else "STROBE SPEED (STROBE OFF)")
}

@Composable
private fun MorseTab(vm: MainViewModel, running: Effect?) {
    val c = vm.c
    val context = LocalContext.current
    val text by c.morseText.collectAsStateWithLifecycle()
    val wpm by c.engine.morseWpm.collectAsStateWithLifecycle()
    val repeat by c.engine.morseRepeat.collectAsStateWithLifecycle()
    val cursor by c.engine.morseCursor.collectAsStateWithLifecycle()
    val sendingText by c.engine.morseText.collectAsStateWithLifecycle()
    val sending = running == Effect.MORSE
    fun send(t: String) {
        if (!c.startMorse(t)) Toast.makeText(context, "Nothing to send: use letters, digits or . , ? ! / -", Toast.LENGTH_SHORT).show()
    }

    // SOS: one tap, keeps the typed text.
    Row(
        Modifier.fillMaxWidth().height(96.dp)
            .shadow(10.dp, RoundedCornerShape(14.dp), ambientColor = H4.Red, spotColor = H4.Red)
            .clip(RoundedCornerShape(14.dp))
            .background(if (sending && sendingText == "SOS") Color(0xFF3A1010) else H4.Red)
            .border(1.dp, H4.Red, RoundedCornerShape(14.dp))
            .clickable { send("SOS") },
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("SOS", color = Color.White, fontSize = 32.sp, fontWeight = FontWeight.Black)
        Gap(18.dp)
        Text("· · ·  − − −  · · ·", color = Color.White.copy(alpha = 0.85f), fontSize = 20.sp, fontWeight = FontWeight.Bold)
    }
    Spacer(Modifier.height(14.dp))

    Text("YOUR TEXT", style = H4.Label)
    Spacer(Modifier.height(6.dp))
    OutlinedTextField(
        value = text,
        onValueChange = { c.setMorseText(it) },
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
        placeholder = { Text("Type a message", color = H4.Muted) },
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, imeAction = ImeAction.Send),
        keyboardActions = KeyboardActions(onSend = { send(text) }),
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = H4.Text, unfocusedTextColor = H4.Text,
            focusedBorderColor = H4.Accent, unfocusedBorderColor = H4.Border, cursorColor = H4.Accent,
        ),
    )
    // Shown with real dot / dash glyphs: "-" and "." are too small to read at a glance.
    val code = Morse.code(text).map { when (it) { '.' -> '·'; '-' -> '−'; else -> it } }.joinToString("")
    Text(
        code.ifEmpty { "Letters, digits and . , ? ! / - @ & ' ( ) +" },
        color = if (code.isEmpty()) H4.Muted else H4.Text.copy(alpha = 0.8f),
        fontSize = 16.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp,
        maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp),
    )
    Spacer(Modifier.height(10.dp))

    Row(verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier.weight(1f).height(52.dp).clip(RoundedCornerShape(14.dp))
                .background(if (sending) H4.AccentDim else H4.Accent)
                .border(1.dp, H4.Accent, RoundedCornerShape(14.dp))
                .clickable { if (sending) vm.stopEffect() else send(text) },
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                if (sending) "■  STOP MORSE" else "▶  FLASH TEXT",
                color = if (sending) H4.Accent else H4.OnAccent, fontSize = 15.sp, fontWeight = FontWeight.Bold,
            )
        }
        Gap(10.dp)
        ToggleChip("REPEAT", repeat, "↻", Modifier.width(130.dp)) { c.setMorseRepeat(it) }
    }

    // What is being flashed right now: the current letter lights up.
    // Always there (fixed place on the page); shows the letter being sent while MORSE runs.
    Spacer(Modifier.height(10.dp))
    Column(Modifier.fillMaxWidth().heightIn(min = 170.dp).card(radius = 14.dp, fill = H4.Bg).padding(horizontal = 16.dp, vertical = 12.dp)) {
        if (!sending || sendingText.isEmpty()) {
            Text("READY", style = H4.Label)
            Text(
                "Tap SOS, or type a text and tap FLASH TEXT. The letter being sent lights up here.",
                color = H4.Muted, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp),
            )
        } else {
            Text("SENDING", style = H4.Label)
            Text(
                buildAnnotatedString {
                    sendingText.forEachIndexed { i, ch ->
                        if (i == cursor) {
                            withStyle(SpanStyle(color = H4.Accent, fontWeight = FontWeight.Black, textDecoration = TextDecoration.Underline)) { append(ch) }
                        } else {
                            withStyle(SpanStyle(color = if (cursor in 0 until i) H4.Muted else H4.Text)) { append(ch) }
                        }
                    }
                },
                fontSize = 34.sp, fontFamily = FontFamily.Monospace, maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            val now = sendingText.getOrNull(cursor)?.let { Morse.TABLE[it] }
            Text(
                now?.map { if (it == '-') "−" else "·" }?.joinToString("  ") ?: " ",
                color = H4.Accent, fontSize = 40.sp, fontWeight = FontWeight.Black,
            )
        }
    }

    Spacer(Modifier.height(10.dp))
    Text(
        "SPEED: $wpm WPM (dot ${Morse.unitMs(wpm)} ms)",
        color = H4.Text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
    )
    Slider(
        value = wpm.toFloat(),
        onValueChange = { c.setMorseWpm(it.roundToInt()) },
        valueRange = Morse.MIN_WPM.toFloat()..Morse.MAX_WPM.toFloat(),
    )
    Row(Modifier.fillMaxWidth()) {
        Text("Slow", color = H4.Muted, fontSize = 13.sp)
        Spacer(Modifier.weight(1f))
        Text("Fast", color = H4.Muted, fontSize = 13.sp)
    }
    Text(
        if (repeat) "Repeats until you stop it." else "Sends the text once, then back to the normal light.",
        color = H4.Muted, fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp),
    )
}

@Composable
private fun MusicTab(
    vm: MainViewModel,
    rows: Int,
    cols: Int,
    preview: Map<Int, PreviewFrame>,
    running: Effect?,
    multicolor: Boolean,
    onStart: (MusicInput.Source) -> Unit,
) {
    val c = vm.c
    val source by c.musicSource.collectAsStateWithLifecycle()
    val mode by c.engine.musicMode.collectAsStateWithLifecycle()
    val delayMs by c.musicDelayMs.collectAsStateWithLifecycle()
    val sens by c.musicSensitivity.collectAsStateWithLifecycle()
    val frame by c.music.frame.collectAsStateWithLifecycle()
    val status by c.music.status.collectAsStateWithLifecycle()
    val alternate by vm.alternate.collectAsStateWithLifecycle()
    val invert by vm.invert.collectAsStateWithLifecycle()
    val on = running == Effect.MUSIC

    // Source
    Text("SOUND FROM", style = H4.Label)
    Spacer(Modifier.height(6.dp))
    Segmented(
        listOf("PHONE AUDIO", "MIC"),
        if (source == MusicInput.Source.PHONE) 0 else 1,
        Modifier.fillMaxWidth().height(42.dp),
    ) {
        val s = if (it == 0) MusicInput.Source.PHONE else MusicInput.Source.MIC
        if (s != source) {
            c.setMusicSource(s)
            if (on) onStart(s) // switch source on the fly
        }
    }
    Text(
        if (source == MusicInput.Source.PHONE)
            "Everything this phone plays (Spotify, YouTube…), also over Bluetooth or aux."
        else "The microphone hears the room: use this when the music doesn't come from this phone.",
        color = H4.Muted, fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp),
    )
    Spacer(Modifier.height(10.dp))

    // Start / stop + live meters
    Row(
        Modifier.fillMaxWidth().card(radius = 14.dp, fill = H4.Bg).padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MiniGrid(rows, cols, preview, dot = if (rows * cols > 8) 12.dp else 18.dp, gap = 10.dp)
        Gap(14.dp)
        Column(Modifier.weight(1f)) {
            Meter("BASS", if (on) frame.bass else 0f, H4.Lamp, frame.bassHits)
            Spacer(Modifier.height(6.dp))
            Meter("HI-HAT", if (on) frame.hats else 0f, H4.CoolWhite, frame.hatHits)
        }
    }
    status?.takeIf { on }?.let {
        Text(it, color = H4.Red, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
    }
    Spacer(Modifier.height(10.dp))
    Row(
        Modifier.fillMaxWidth().height(52.dp).clip(RoundedCornerShape(14.dp))
            .background(if (on) H4.AccentDim else H4.Accent)
            .border(1.dp, H4.Accent, RoundedCornerShape(14.dp))
            .clickable { if (on) vm.stopEffect() else onStart(source) },
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            if (on) "■  STOP MUSIC MODE" else "♫  START MUSIC MODE",
            color = if (on) H4.Accent else H4.OnAccent, fontSize = 15.sp, fontWeight = FontWeight.Bold,
        )
    }
    Spacer(Modifier.height(12.dp))

    // Modes
    MusicMode.entries.chunked(3).forEach { row ->
        Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            row.forEach { m ->
                val sel = m == mode
                Column(
                    Modifier.weight(1f).height(80.dp)
                        .card(
                            selected = sel,
                            fill = if (sel) H4.AccentDim else H4.Surface2,
                            borderColor = if (sel) H4.Accent else H4.Border,
                        )
                        .clickable { c.setMusicMode(m) }
                        .padding(horizontal = 4.dp, vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(m.glyph, color = if (sel) H4.Accent else H4.Text, fontSize = 18.sp, maxLines = 1)
                    Text(m.title, color = H4.Text, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(m.subtitle, color = H4.Muted, fontSize = 10.sp,
                        textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
            repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        MulticolorToggle(multicolor, Modifier.weight(1f)) { vm.setMulticolor(it) }
        ToggleChip("ALTERNATE", alternate, "⇆", Modifier.weight(1f)) { vm.setAlternate(it) }
        ToggleChip("INVERT", invert, "◑", Modifier.weight(0.8f)) { vm.invert.value = it }
    }
    Text(
        "Multicolor: every kick swaps white / yellow. Alternate: colour swaps every kick for all lights. " +
            "Invert: lights stay on and the beat switches them off.",
        color = H4.Muted, fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp),
    )
    Spacer(Modifier.height(12.dp))

    Text("SENSITIVITY: ${(sens * 100).toInt()}%", color = H4.Text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
    Slider(
        value = sens, onValueChange = { c.setMusicSensitivity(it) },
    )
    Text("Higher = reacts to softer beats too.", color = H4.Muted, fontSize = 11.sp)
    Spacer(Modifier.height(8.dp))
    Text("SYNC DELAY: $delayMs ms", color = H4.Text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
    Slider(
        value = delayMs.toFloat(), onValueChange = { c.setMusicDelay((it / 10).toInt() * 10) },
        valueRange = 0f..500f,
    )
    Text(
        "Lights ahead of the music? Bluetooth radios play late: slide right until the flash lands on the kick (often 150–300 ms).",
        color = H4.Muted, fontSize = 11.sp,
    )
}

/** Horizontal level bar; the dot lights up briefly on every detected hit. */
@Composable
private fun Meter(label: String, value: Float, color: Color, hits: Long) {
    var lastHits by remember { mutableStateOf(hits) }
    var flashUntil by remember { mutableStateOf(0L) }
    if (hits != lastHits) {
        lastHits = hits
        flashUntil = System.currentTimeMillis() + 120
    }
    val lit = System.currentTimeMillis() < flashUntil
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = H4.Muted, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.width(52.dp))
        Box(
            Modifier.weight(1f).height(10.dp).clip(RoundedCornerShape(5.dp)).background(H4.Border),
        ) {
            Box(
                Modifier.fillMaxWidth(value.coerceIn(0f, 1f)).fillMaxHeight()
                    .clip(RoundedCornerShape(5.dp)).background(color),
            )
        }
        Gap(8.dp)
        Box(Modifier.size(12.dp).clip(CircleShape).background(if (lit) color else H4.Border))
    }
}

/** MPC-style pads laid out like the physical grid. Every finger is tracked on its own. */
@Composable
private fun PadGrid(
    rows: Int,
    cols: Int,
    slots: List<Slot>,
    frames: Map<Int, PreviewFrame>,
    modifier: Modifier = Modifier,
    onPad: (Int, Boolean) -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val currentOnPad by rememberUpdatedState(onPad)
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val gap = 10.dp
        val padW = (maxWidth - gap * (cols - 1)) / cols
        // Pads share all the height they get (big targets to hit without looking).
        val padH = if (maxHeight != Dp.Infinity) (maxHeight - gap * (rows - 1)) / rows else min(padW, 150.dp)
        val totalH = padH * rows + gap * (rows - 1)
        Box(
            Modifier
                .fillMaxWidth()
                .height(totalH)
                .pointerInput(rows, cols) {
                    val gapPx = gap.toPx()
                    val pw = padW.toPx()
                    val ph = padH.toPx()
                    fun padAt(o: Offset): Int? {
                        val c = floor(o.x / (pw + gapPx)).toInt()
                        val r = floor(o.y / (ph + gapPx)).toInt()
                        if (c !in 0 until cols || r !in 0 until rows) return null
                        if (o.x - c * (pw + gapPx) > pw || o.y - r * (ph + gapPx) > ph) return null // in a gap
                        return r * cols + c
                    }
                    awaitPointerEventScope {
                        var held = emptySet<Int>()
                        while (true) {
                            val ev = awaitPointerEvent()
                            val now = ev.changes.filter { it.pressed }.mapNotNull { padAt(it.position) }.toSet()
                            ev.changes.forEach { it.consume() }
                            (now - held).forEach {
                                currentOnPad(it, true)
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            (held - now).forEach { currentOnPad(it, false) }
                            held = now
                        }
                    }
                },
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(gap)) {
                for (r in 0 until rows) {
                    Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                        for (c in 0 until cols) {
                            val i = r * cols + c
                            val f = frames[i]
                            val lit = (f?.brightness ?: 0f) > 0f
                            val tint = lampColor(f?.color ?: 100f)
                            Box(
                                Modifier
                                    .width(padW)
                                    .height(padH)
                                    .card(
                                        selected = lit,
                                        fill = if (lit) tint.copy(alpha = 0.22f) else H4.Surface2,
                                        borderColor = if (lit) tint else H4.Border,
                                    )
                                    .background(
                                        if (lit) Brush.radialGradient(listOf(tint.copy(alpha = 0.55f), Color.Transparent))
                                        else Brush.linearGradient(listOf(Color.Transparent, Color.Transparent)),
                                    )
                                    .padding(10.dp),
                            ) {
                                Text("${i + 1}", color = H4.Muted, fontSize = 14.sp)
                                Text(
                                    slots.getOrNull(i)?.name?.uppercase() ?: "",
                                    color = if (lit) H4.Text else H4.Muted,
                                    fontSize = if (rows > 2) 16.sp else 22.sp, fontWeight = FontWeight.Bold,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.align(Alignment.BottomStart),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Segmented(labels: List<String>, selected: Int, modifier: Modifier, onSelect: (Int) -> Unit) =
    BeamSegmented(labels, selected, modifier, height = 42.dp, onSelect = onSelect)

@Composable
private fun ToggleChip(label: String, on: Boolean, glyph: String, modifier: Modifier = Modifier, onChange: (Boolean) -> Unit) =
    ToggleFilterChip(label, on, modifier, onChange) { Text(glyph, fontSize = 15.sp) }

/** Material 3 filter chip, 42 dp high, label ellipsized. */
@Composable
private fun ToggleFilterChip(
    label: String,
    on: Boolean,
    modifier: Modifier,
    onChange: (Boolean) -> Unit,
    icon: @Composable () -> Unit,
) {
    FilterChip(
        selected = on,
        onClick = { onChange(!on) },
        label = {
            Text(label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        },
        leadingIcon = icon,
        modifier = modifier.height(42.dp),
        shape = MaterialTheme.shapes.medium,
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = H4.AccentDim,
            selectedLabelColor = H4.Accent,
            selectedLeadingIconColor = H4.Accent,
            labelColor = H4.Muted,
            iconColor = H4.Muted,
        ),
        border = FilterChipDefaults.filterChipBorder(
            enabled = true, selected = on,
            borderColor = H4.Border, selectedBorderColor = H4.Accent, selectedBorderWidth = 1.dp,
        ),
    )
}

@Composable
private fun CountStepper(label: String, value: Int, modifier: Modifier, onChange: (Int) -> Unit) {
    Row(
        modifier.height(42.dp).clip(MaterialTheme.shapes.medium)
            .border(1.dp, H4.Border, MaterialTheme.shapes.medium).padding(horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = H4.Muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(start = 8.dp).weight(1f))
        IconButton(onClick = { onChange(value - 1) }, enabled = value > 1, modifier = Modifier.size(36.dp)) {
            Text("−", fontSize = 20.sp)
        }
        Text("$value", color = H4.Accent, fontSize = 17.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 4.dp))
        IconButton(onClick = { onChange(value + 1) }, enabled = value < 10, modifier = Modifier.size(36.dp)) {
            Text("+", fontSize = 20.sp)
        }
    }
}

@Composable
private fun MulticolorToggle(on: Boolean, modifier: Modifier = Modifier, onChange: (Boolean) -> Unit) =
    ToggleFilterChip("MULTICOLOR", on, modifier, onChange) {
        // half white / half yellow dot: the two lamp colours
        Box(
            Modifier.size(14.dp).clip(CircleShape)
                .background(Brush.horizontalGradient(0.5f to H4.CoolWhite, 0.5f to H4.Lamp)),
        )
    }

/**
 * Tap = toggle. Hold (≥ 300 ms) = momentary: the effect starts on touch and stops on release.
 */
@Composable
private fun EffectTile(
    glyph: String,
    title: String,
    subtitle: String,
    active: Boolean,
    modifier: Modifier,
    enabled: Boolean = true,
    onStart: () -> Unit,
    onStop: () -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val isActive by rememberUpdatedState(active)
    val start by rememberUpdatedState(onStart)
    val stop by rememberUpdatedState(onStop)
    var pressed by remember { mutableStateOf(false) }
    Column(
        modifier
            .height(88.dp)
            .card(
                selected = active || pressed,
                fill = if (active) H4.AccentDim else H4.Surface2,
                borderColor = if (active) H4.Accent else if (pressed) H4.Text else H4.Border,
            )
            .alpha(if (enabled || active) 1f else 0.35f)
            .pointerInput(enabled, active) {
                if (!enabled && !active) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown()
                    down.consume()
                    pressed = true
                    val wasActive = isActive
                    if (!wasActive) {
                        start()
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                    val up = waitForUpOrCancellation()
                    up?.consume()
                    pressed = false
                    val heldMs = (up?.uptimeMillis ?: (down.uptimeMillis + 1_000)) - down.uptimeMillis
                    when {
                        wasActive -> stop()          // tap or hold on a running effect → off
                        heldMs >= 300 -> stop()      // momentary: released after a hold → off
                        else -> Unit                 // short tap → stays on
                    }
                }
            }
            .padding(horizontal = 4.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(glyph, color = if (active) H4.Accent else H4.Text, fontSize = 20.sp, maxLines = 1)
        Text(
            title, color = H4.Text, fontSize = 13.sp, fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        Text(
            subtitle, color = H4.Muted, fontSize = 11.sp,
            textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }
}

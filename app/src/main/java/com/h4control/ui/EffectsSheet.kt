@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.h4control.ui

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.animation.core.spring
import androidx.compose.material3.HorizontalDivider
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.animateColorAsState
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.material3.OutlinedIconButton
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
import androidx.compose.ui.text.rememberTextMeasurer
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
import androidx.compose.foundation.ScrollState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.snapshotFlow
import android.os.SystemClock
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.lerp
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
    // What the lamps really show: effect frames, otherwise their solid light (or off).
    val preview by vm.c.lampView.collectAsStateWithLifecycle()
    val multicolor by vm.multicolor.collectAsStateWithLifecycle()
    // Something drives lamps (an effect on any lamp, or the pads): Stop is the bright red then.
    val allRunning by vm.c.runningAll.collectAsStateWithLifecycle()
    val padsOn by vm.padMode.collectAsStateWithLifecycle()
    // Lamps switched off on the Morse tab also count: the red Stop brings their light back.
    val darkLamps by vm.c.darkLamps.collectAsStateWithLifecycle()
    val busy = allRunning.isNotEmpty() || padsOn || darkLamps.isNotEmpty()
    // Opens on the tab of what is running, otherwise on the tab that was open last time.
    var tab by rememberSaveable {
        mutableStateOf(
            when (vm.running.value) {
                null -> vm.sheetTab.value
                Effect.MUSIC -> TAB_MUSIC
                Effect.MORSE -> TAB_MORSE
                else -> if (vm.padMode.value) TAB_PADS else TAB_EFFECTS
            }
        )
    }
    LaunchedEffect(tab) { vm.sheetTab.value = tab }
    val hasLights = cfg.slots.any { it.mac != null }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        scrimColor = Color.Black.copy(alpha = 0.25f), // keep the grid visible as live preview
        sheetMaxWidth = 1040.dp, // landscape: room for the two-pane layout
        // The handle is drawn inside the content, not as the sheet's dragHandle: M3 makes that slot
        // tappable (a tap collapses the sheet). Dragging down anywhere on the sheet still closes it.
        dragHandle = null,
    ) {
        // Full height on every tab, so switching tabs never makes the sheet jump.
        Column(Modifier.fillMaxWidth().fillMaxHeight().navigationBarsPadding()) {
            SheetHandle()
            PrimaryTabRow(
                selectedTabIndex = tab,
                containerColor = Color.Transparent,
            ) {
                listOf("Effects", "Pads", "Music", "Morse").forEachIndexed { i, label ->
                    Tab(
                        selected = tab == i,
                        onClick = { tab = i },
                        text = { Text(label, style = MaterialTheme.typography.titleSmall, maxLines = 1) },
                        unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        // Rounded press / focus state instead of a square block.
                        modifier = Modifier.padding(horizontal = Space.XS).clip(RoundedCornerShape(Corner.L)),
                    )
                }
            }
          // The same preview card, same size and place, on every tab. It never scrolls.
          val previewCard: @Composable () -> Unit = {
            if (tab == TAB_MUSIC) MusicPreviewCard(vm, cfg.rows, cfg.cols, preview, running)
            else EffectPreviewCard(vm, cfg.rows, cfg.cols, preview, running, hasLights, morseTab = tab == TAB_MORSE, padsTab = tab == TAB_PADS)
          }
          // The tab's own settings: under the preview in landscape, at the top of the list in portrait.
          val side: @Composable ColumnScope.(landscape: Boolean) -> Unit = { landscape ->
            when (tab) {
                TAB_EFFECTS -> EffectSettings(vm, multicolor)
                TAB_PADS -> PadsToggles(vm, landscape)
                TAB_MUSIC -> MusicSource(vm, running, onStartMusic)
                else -> {
                    SosButton(vm, running)
                    LightsOffButton(vm)
                    MorseSpeed(vm)
                }
            }
          }
          val main: @Composable ColumnScope.(landscape: Boolean) -> Unit = { landscape ->
            when (tab) {
                TAB_EFFECTS -> EffectsTab(vm, cfg.rows, cfg.cols, preview, running, hasLights, multicolor, cfg.customEffects, onEditCustom, first = landscape)
                TAB_PADS -> PadsTab(vm, cfg.rows, cfg.cols, cfg.slots, preview, multicolor, landscape)
                TAB_MUSIC -> MusicTab(vm, running, multicolor, first = landscape)
                else -> MorseTab(vm, running, first = landscape)
            }
          }
          val stop: @Composable () -> Unit = {
            Button(
                // Stays on the current tab. On Pads the pads stay ready after the reset.
                onClick = { if (tab == TAB_PADS) vm.c.resetPads() else vm.stopEffect() },
                modifier = Modifier.fillMaxWidth().height(56.dp),
                colors = stopColors(busy),
            ) {
                Icon(Sym.Stop, null, Modifier.size(ButtonDefaults.IconSize))
                Gap(ButtonDefaults.IconSpacing)
                Text("Stop effects · normal lights", style = MaterialTheme.typography.titleMedium, maxLines = 1)
            }
          }
          // Landscape: a tall, narrow Stop with the icon above the label, the height of the preview card.
          val stopCompact: @Composable () -> Unit = {
            Button(
                onClick = { if (tab == TAB_PADS) vm.c.resetPads() else vm.stopEffect() },
                modifier = Modifier.width(88.dp).height(88.dp),
                shape = MaterialTheme.shapes.large,
                contentPadding = PaddingValues(Space.S),
                colors = stopColors(busy),
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Sym.Stop, null, Modifier.size(24.dp))
                    VGap(Space.XS)
                    Text("Stop", style = MaterialTheme.typography.titleMedium, maxLines = 1)
                }
            }
          }
          // Scroll positions live out here, per tab, so turning the phone (portrait and landscape
          // are different layouts) keeps where you were.
          val tabScrolls = remember { mutableMapOf<Int, ScrollState>() }
          val sideScrolls = remember { mutableMapOf<Int, ScrollState>() }
          val listScroll = tabScrolls.getOrPut(tab) { ScrollState(0) }
          val sideScroll = sideScrolls.getOrPut(tab) { ScrollState(0) }
          BoxWithConstraints(Modifier.fillMaxWidth().weight(1f).padding(horizontal = Space.Screen)) {
            if (maxWidth > maxHeight && maxWidth >= 600.dp) {
                // Landscape: preview, the tab's settings and Stop on the left, the rest on the right.
                Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(Space.XL)) {
                    Column(Modifier.weight(0.4f).fillMaxHeight()) {
                        VGap(Space.M)
                        // Stop sits next to the pinned preview: always on screen, never over the
                        // settings, whatever the screen height (S9 on its side).
                        Row(horizontalArrangement = Arrangement.spacedBy(Space.S)) {
                            Box(Modifier.weight(1f)) { previewCard() }
                            stopCompact()
                        }
                        VGap(Space.M)
                        Column(Modifier.weight(1f).verticalScroll(sideScroll)) {
                            side(true)
                            VGap(Space.M)
                        }
                    }
                    Column(Modifier.weight(0.6f).fillMaxHeight()) {
                        TabBody(tab, listScroll) { main(true) }
                    }
                }
            } else Column(Modifier.fillMaxSize()) {
                VGap(Space.M)
                previewCard()
                TabBody(tab, listScroll) {
                    side(false)
                    main(false)
                }
                VGap(Space.M)
                stop()
                VGap(Space.M)
            }
          }
        }
    }
}

/**
 * The part under the pinned preview: scrolls on every tab except Pads (the pads take all the
 * room that is left). Every tab has its own scroll position (kept across rotation).
 */
@Composable
private fun ColumnScope.TabBody(tab: Int, scroll: ScrollState, content: @Composable ColumnScope.() -> Unit) {
    if (tab == TAB_PADS) {
        Column(Modifier.weight(1f)) {
            VGap(Space.M)
            content()
        }
    } else {
        // Tiles ignore a touch that only stops a moving list (see rememberScrollBusy).
        val busy = rememberScrollBusy(scroll)
        CompositionLocalProvider(LocalScrollBusy provides busy) {
            // Fixed gap under the preview: the list scrolls away below it, never flush against it.
            // Once the list is scrolled, a divider marks the edge (the M3 scroll edge: a flat line,
            // no gradient fade).
            val edge by animateFloatAsState(if (scroll.value > 0) 1f else 0f, label = "edge")
            Box(Modifier.fillMaxWidth().height(Space.M), contentAlignment = Alignment.BottomCenter) {
                HorizontalDivider(Modifier.alpha(edge), color = MaterialTheme.colorScheme.outlineVariant)
            }
            Column(Modifier.weight(1f).verticalScroll(scroll)) {
                content()
                VGap(Space.L)
            }
        }
    }
}

/**
 * Stop: filled error red while something runs, otherwise the quieter errorContainer (M3: the
 * strongest colour only for the action that matters right now).
 */
@Composable
private fun stopColors(busy: Boolean) = MaterialTheme.colorScheme.let { sc ->
    ButtonDefaults.buttonColors(
        containerColor = if (busy) sc.error else sc.errorContainer,
        contentColor = if (busy) sc.onError else sc.onErrorContainer,
    )
}

/** M3 drag handle with a compact top margin (the default one wastes ~40 dp above the tabs). */
@Composable
private fun SheetHandle() {
    Box(
        Modifier.fillMaxWidth().padding(top = Space.S, bottom = Space.XS),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.size(width = 32.dp, height = 4.dp).clip(CircleShape)
                .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)),
        )
    }
}

/** Fixed height of the preview card, the same on every tab. */
private val PreviewHeight = 88.dp

/**
 * Height of the setting buttons under the preview (toggles, per light / synced, sound source,
 * start music): the M3 small button size (40 dp; the touch target stays 48 dp), the same on
 * Effects, Pads and Music in both orientations.
 */
private val ControlHeight = 40.dp

/** Live preview: one dot per light, laid out like the real grid. Pinned above the scrolling part. */
@Composable
private fun EffectPreviewCard(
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
            Text(
                when {
                    // Only on the Pads tab: leaving it fades the pads out, the label switches at once.
                    pads && padsTab -> if (padsStrobe) "Pads · strobe" else "Pads"
                    running != null && !pads -> runningTitle?.let(::displayName) ?: displayName(running.title)
                    padsTab -> "Press a pad"
                    // What the lamps do: short, it fits next to Stop in landscape.
                    morseTab -> if (lightsOff) "Lights off" else "Lights on"
                    else -> "Tap an effect"
                },
                color = if ((running != null && !pads) || (pads && padsTab)) H4.Accent else H4.Muted,
                style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            if (!hasLights) Text("No lights assigned: preview only", style = MaterialTheme.typography.labelSmall, color = H4.Muted, maxLines = 1)
    }
}

/**
 * The light preview card at the top of every tab: same size, dots and padding everywhere
 * (effects, pads and Morse show the effect name; music shows the bass / hi-hat meters).
 */
@Composable
private fun PreviewShell(
    rows: Int,
    cols: Int,
    preview: Map<Int, PreviewFrame>,
    content: @Composable ColumnScope.() -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().height(PreviewHeight).card(fill = MaterialTheme.colorScheme.surfaceContainerHighest)
            .padding(horizontal = Space.L, vertical = Space.M),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MiniGrid(rows, cols, preview, dot = if (rows * cols > 8) 14.dp else 20.dp, gap = 12.dp)
        Gap(Space.L)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.Center, content = content)
    }
}

/**
 * Effect settings, right under the preview in both orientations (no card of their own, like the
 * pads toggles): colour toggles, flashes per burst, per light / synced and the effect speed.
 */
@Composable
private fun EffectSettings(vm: MainViewModel, multicolor: Boolean) {
    val mode by vm.mode.collectAsStateWithLifecycle()
    val count by vm.flashCount.collectAsStateWithLifecycle()
    val invert by vm.invert.collectAsStateWithLifecycle()
    val alternate by vm.alternate.collectAsStateWithLifecycle()
    // Same button height as the pads toggles (ControlHeight).
    ColorToggles(vm, multicolor)
    val hint = listOfNotNull(
        "Multicolor: every flash swaps white / yellow.".takeIf { multicolor },
        "Alternate: every round swaps colour (yellow round, then white round).".takeIf { alternate },
        "Invert: lamps stay on and the effect flashes them OFF.".takeIf { invert },
    )
    hint.forEach { SupportingText(it, Modifier.padding(top = Space.S), color = H4.Accent) }
    VGap(Space.M)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Flashes per burst", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        CountStepper(count) { vm.setFlashCount(it) }
    }
    VGap(Space.M)
    BeamSegmented(
        listOf("Per light", "Synced"),
        if (mode == EffectMode.INDEPENDENT) 0 else 1,
        Modifier.fillMaxWidth(),
        height = ControlHeight,
    ) { vm.setMode(if (it == 0) EffectMode.INDEPENDENT else EffectMode.SYNCHRONIZED) }
    SpeedSlider(vm, top = Space.M)
}

/** Multicolor / Alternate / Invert of the effects tab. */
@Composable
private fun ColorToggles(vm: MainViewModel, multicolor: Boolean, height: Dp = ControlHeight) {
    val invert by vm.invert.collectAsStateWithLifecycle()
    val alternate by vm.alternate.collectAsStateWithLifecycle()
    BeamToggleGroup(listOf(
        multicolorToggle(multicolor) { vm.setMulticolor(it) },
        iconToggle("Alternate", alternate, Sym.SyncAlt) { vm.setAlternate(it) },
        iconToggle("Invert", invert, Sym.InvertColors) { vm.invert.value = it },
    ), height = height)
}

/** Music mode's own Multicolor / Alternate / Invert (independent of the effects tab, like the pads). */
@Composable
private fun MusicColorToggles(vm: MainViewModel, height: Dp = ControlHeight) {
    val multicolor by vm.musicMulticolor.collectAsStateWithLifecycle()
    val alternate by vm.musicAlternate.collectAsStateWithLifecycle()
    val invert by vm.musicInvert.collectAsStateWithLifecycle()
    BeamToggleGroup(listOf(
        multicolorToggle(multicolor) { vm.setMusicMulticolor(it) },
        iconToggle("Alternate", alternate, Sym.SyncAlt) { vm.setMusicAlternate(it) },
        iconToggle("Invert", invert, Sym.InvertColors) { vm.musicInvert.value = it },
    ), height = height)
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
    /** True when the tiles are the first thing in their pane (landscape). */
    first: Boolean = false,
) {
    val mode by vm.mode.collectAsStateWithLifecycle()
    val count by vm.flashCount.collectAsStateWithLifecycle()
    val runningTitle by vm.runningTitle.collectAsStateWithLifecycle()
    SectionHeader("Effects", hint = "Tap = on / off · hold = while pressed", top = if (first) 0.dp else Space.XL)

    EFFECT_ORDER.chunked(3).forEach { row ->
        Row(Modifier.fillMaxWidth().padding(bottom = Space.Gutter), horizontalArrangement = Arrangement.spacedBy(Space.Gutter)) {
            row.forEach { e ->
                // Effects that look exactly like another one on this grid are greyed out.
                val dup = vm.c.engine.duplicateOf(e, rows, cols, mode)
                EffectTile(
                    e.icon, displayName(e.title(count)),
                    if (dup != null) "= ${displayName(dup.title(count))} on ${rows}x$cols" else e.subtitle(count),
                    active = running == e, modifier = Modifier.weight(1f),
                    enabled = dup == null,
                    onStart = { vm.startEffect(e) }, onStop = { vm.stopEffect() },
                )
            }
            repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }

    // ---- user-made effects
    SectionHeader("My effects", top = Space.L)
    val tiles: List<com.h4control.effects.CustomEffect?> = customs + listOf(null) // null = "+ NEW"
    tiles.chunked(3).forEach { row ->
        Row(Modifier.fillMaxWidth().padding(bottom = Space.Gutter), horizontalArrangement = Arrangement.spacedBy(Space.Gutter)) {
            row.forEach { ce ->
                if (ce == null) {
                    OutlinedCard(
                        onClick = { onEditCustom(null) },
                        modifier = Modifier.weight(1f).height(96.dp),
                        shape = RoundedCornerShape(Corner.XLI),
                        colors = CardDefaults.outlinedCardColors(containerColor = Color.Transparent),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    ) {
                        Column(
                            Modifier.fillMaxSize(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Icon(Sym.Add, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp))
                            VGap(Space.XS)
                            Text("New effect", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                } else {
                    Box(Modifier.weight(1f)) {
                        EffectTile(
                            Effect.CUSTOM.icon, ce.name, "${ce.steps.size} blocks",
                            active = running == Effect.CUSTOM && runningTitle == ce.name,
                            modifier = Modifier.fillMaxWidth(),
                            onStart = { vm.startCustom(ce) }, onStop = { vm.stopEffect() },
                        )
                        IconButton(
                            onClick = { onEditCustom(ce.id) },
                            modifier = Modifier.align(Alignment.TopEnd).size(48.dp),
                        ) { Icon(Sym.MoreVert, "Edit effect", tint = H4.Muted, modifier = Modifier.size(18.dp)) }
                    }
                }
            }
            repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

/** Effect speed; shared by the effects and the pad strobe. */
@Composable
private fun SpeedSlider(vm: MainViewModel, label: String = "Effect speed", top: Dp = Space.L, strobe: Boolean = false) {
    val speed by vm.speed.collectAsStateWithLifecycle()
    // Strobe: one flash = on + off, so the numbers show the real flash rate (as Rapid strobe).
    val period = if (strobe) vm.c.engine.strobeFlashMs(speed) * 2 else vm.c.engine.periodMs(speed)
    SectionHeader(label, supporting = "${String.format(Locale.US, "%.1f", 1000.0 / period)} Hz · $period ms", top = top)
    Slider(
        value = speed,
        onValueChange = { vm.speed.value = it },
    )
    SliderEnds("Slow", "Rave")
}

/** Strobe / Multicolor / Invert for the pads (left pane in landscape, above the pads in portrait). */
@Composable
private fun PadsToggles(vm: MainViewModel, landscape: Boolean = false) {
    val padsInvert by vm.padsInvert.collectAsStateWithLifecycle()
    val padsStrobe by vm.c.engine.padsStrobe.collectAsStateWithLifecycle()
    val padsMulti by vm.c.engine.padsMulticolor.collectAsStateWithLifecycle()
    BeamToggleGroup(listOf(
        iconToggle("Strobe", padsStrobe, Sym.Bolt) { vm.setPadsStrobe(it) },
        multicolorToggle(padsMulti) { vm.c.engine.padsMulticolor.value = it; vm.c.engine.refreshPads() },
        iconToggle("Invert", padsInvert, Sym.InvertColors) { vm.setPadsInvert(it) },
    ), height = ControlHeight)
    SupportingText(
        when {
            padsStrobe -> "Hold a pad = that light strobes (speed below)." +
                if (padsInvert) " Lights off otherwise." else " Lights on otherwise."
            padsInvert -> "Lights off. Hold a pad = that light ON."
            else -> "Lights on. Hold a pad = that light OFF."
        } + " Multi-touch works; colours from the main screen.",
        Modifier.padding(top = Space.S),
    )
    if (landscape) {
        // Landscape: the speed slider sits here, between the toggles and Stop, so the pads get
        // the whole right pane.
        val padsStrobe by vm.c.engine.padsStrobe.collectAsStateWithLifecycle()
        SpeedSlider(vm, if (padsStrobe) "Strobe speed" else "Strobe speed (strobe off)", top = Space.M, strobe = true)
    }
    VGap(Space.L)
}

@Composable
private fun ColumnScope.PadsTab(
    vm: MainViewModel,
    rows: Int,
    cols: Int,
    slots: List<Slot>,
    preview: Map<Int, PreviewFrame>,
    multicolor: Boolean,
    landscape: Boolean = false,
) {
    // Opening the tab changes nothing: the first pad press takes the lamps over (see
    // LightController.pad). Leaving the tab gives them back.
    DisposableEffect(Unit) {
        onDispose { vm.exitPads() }
    }
    val padsStrobe by vm.c.engine.padsStrobe.collectAsStateWithLifecycle()
    PadGrid(rows, cols, slots, preview, Modifier.weight(1f)) { i, on -> vm.pad(i, on) }
    if (landscape) {
        VGap(Space.M)
        return
    }
    SpeedSlider(vm, if (padsStrobe) "Strobe speed" else "Strobe speed (strobe off)", top = Space.M, strobe = true)
}

private fun sendMorse(vm: MainViewModel, context: android.content.Context, t: String) {
    if (!vm.c.startMorse(t)) Toast.makeText(context, "Nothing to send: use letters, digits or . , ? ! / -", Toast.LENGTH_SHORT).show()
}

/** SOS: one tap, keeps the typed text (left pane in landscape, top of the Morse tab in portrait). */
@Composable
private fun SosButton(vm: MainViewModel, running: Effect?) {
    val context = LocalContext.current
    val sendingText by vm.c.engine.morseText.collectAsStateWithLifecycle()
    val sending = running == Effect.MORSE
    fun send(t: String) = sendMorse(vm, context, t)
    // SOS: one tap, keeps the typed text.
    val sosOn = sending && sendingText == "SOS"
    val scheme = MaterialTheme.colorScheme
    Button(
        onClick = { send("SOS") },
        modifier = Modifier.fillMaxWidth().height(88.dp),
        shape = MaterialTheme.shapes.extraLarge,
        colors = ButtonDefaults.buttonColors(
            containerColor = if (sosOn) scheme.errorContainer else scheme.error,
            contentColor = if (sosOn) scheme.onErrorContainer else scheme.onError,
        ),
    ) {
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
private fun LightsOffButton(vm: MainViewModel) {
    val dark by vm.c.darkLamps.collectAsStateWithLifecycle()
    val off = dark.isNotEmpty()
    val content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit = {
        Icon(if (off) Sym.Check else Sym.Lightbulb, null, Modifier.size(ButtonDefaults.IconSize))
        Gap(ButtonDefaults.IconSpacing)
        Text("Lights off", style = MaterialTheme.typography.titleMedium, maxLines = 1)
    }
    val m = Modifier.fillMaxWidth().padding(top = Space.M).height(ControlHeight)
        .semantics { stateDescription = if (off) "On" else "Off" }
    if (off) FilledTonalButton(onClick = { vm.c.setLightsOff(false) }, modifier = m, content = content)
    else OutlinedButton(onClick = { vm.c.setLightsOff(true) }, modifier = m, content = content)
    SupportingText(
        if (off) "Lights stay off, also after Stop Morse. Stop effects turns them back on."
        else "Turn the lights off first, so you can count the Morse flashes.",
        Modifier.padding(top = Space.S),
    )
}

/** Morse speed, right under the SOS button (both orientations). */
@Composable
private fun MorseSpeed(vm: MainViewModel) {
    val wpm by vm.c.engine.morseWpm.collectAsStateWithLifecycle()
    SectionHeader("Speed", supporting = "$wpm WPM · dot ${Morse.unitMs(wpm)} ms", top = Space.M)
    Slider(
        value = wpm.toFloat(),
        onValueChange = { vm.c.setMorseWpm(it.roundToInt()) },
        valueRange = Morse.MIN_WPM.toFloat()..Morse.MAX_WPM.toFloat(),
    )
    SliderEnds("Slow", "Fast")
}

@Composable
private fun MorseTab(vm: MainViewModel, running: Effect?, first: Boolean = false) {
    val c = vm.c
    val context = LocalContext.current
    val text by c.morseText.collectAsStateWithLifecycle()
    val repeat by c.engine.morseRepeat.collectAsStateWithLifecycle()
    val dark by c.darkLamps.collectAsStateWithLifecycle()
    val lightsOff = dark.isNotEmpty()
    val sending = running == Effect.MORSE
    fun send(t: String) = sendMorse(vm, context, t)

    if (!first) VGap(Space.XL)
    OutlinedTextField(
        value = text,
        onValueChange = { c.setMorseText(it) },
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
        label = { Text("Your text") },
        placeholder = { Text("Type a message") },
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

/** Music preview: the light dots plus live bass / hi-hat meters, in the shared preview card. */
@Composable
private fun MusicPreviewCard(
    vm: MainViewModel,
    rows: Int,
    cols: Int,
    preview: Map<Int, PreviewFrame>,
    running: Effect?,
) {
    val frame by vm.c.music.frame.collectAsStateWithLifecycle()
    val on = running == Effect.MUSIC
    PreviewShell(rows, cols, preview) {
        Meter("Bass", if (on) frame.bass else 0f, H4.Lamp, frame.bassHits)
        VGap(Space.S)
        Meter("Hi-hat", if (on) frame.hats else 0f, H4.CoolWhite, frame.hatHits)
    }
}

/**
 * Right under the preview in both orientations: colour toggles, sound source and the start / stop
 * button, all at the pads' button height (ControlHeight).
 */
@Composable
private fun MusicSource(vm: MainViewModel, running: Effect?, onStart: (MusicInput.Source) -> Unit) {
    val c = vm.c
    val source by c.musicSource.collectAsStateWithLifecycle()
    val status by c.music.status.collectAsStateWithLifecycle()
    val on = running == Effect.MUSIC
    status?.takeIf { on }?.let {
        SupportingText(it, Modifier.padding(bottom = Space.S), color = MaterialTheme.colorScheme.error, always = true)
    }
    MusicColorToggles(vm)
    SupportingText(
        "Multicolor: every kick swaps white / yellow. Alternate: colour swaps every kick for all lights. " +
            "Invert: lights stay on and the beat switches them off.",
        Modifier.padding(top = Space.S),
    )
    VGap(Space.M)
    Segmented(
        listOf("Phone audio", "Microphone"),
        if (source == MusicInput.Source.PHONE) 0 else 1,
        Modifier.fillMaxWidth(),
    ) {
        val s = if (it == 0) MusicInput.Source.PHONE else MusicInput.Source.MIC
        if (s != source) {
            c.setMusicSource(s)
            if (on) onStart(s) // switch source on the fly
        }
    }
    SupportingText(
        if (source == MusicInput.Source.PHONE)
            "Everything this phone plays (Spotify, YouTube…), also over Bluetooth or aux."
        else "The microphone hears the room: use this when the music doesn't come from this phone.",
        Modifier.padding(top = Space.S),
    )
    VGap(Space.M)
    PlayStopButton(on, if (on) "Stop music mode" else "Start music mode", Modifier.fillMaxWidth(), height = ControlHeight) {
        if (on) vm.stopEffect() else onStart(source)
    }
}

@Composable
private fun MusicTab(
    vm: MainViewModel,
    running: Effect?,
    multicolor: Boolean,
    /** True when the mode tiles are the first thing in their pane (landscape). */
    first: Boolean = false,
) {
    val c = vm.c
    val mode by c.engine.musicMode.collectAsStateWithLifecycle()
    val delayMs by c.musicDelayMs.collectAsStateWithLifecycle()
    val sens by c.musicSensitivity.collectAsStateWithLifecycle()

    // Modes
    SectionHeader("Mode", top = if (first) 0.dp else Space.XL)
    MusicMode.entries.chunked(3).forEach { row ->
        Row(Modifier.fillMaxWidth().padding(bottom = Space.Gutter), horizontalArrangement = Arrangement.spacedBy(Space.Gutter)) {
            row.forEach { m ->
                // M3 standard button group of toggle buttons: round at rest, the chosen one turns
                // square-ish with the accent fill (shape and colour both say "selected").
                val sel = m == mode
                val corner by animateDpAsState(if (sel) Corner.L else Corner.XLI, spring(stiffness = Spring.StiffnessMediumLow), label = "corner")
                val bg by animateColorAsState(if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh, label = "bg")
                val fg by animateColorAsState(if (sel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface, label = "fg")
                Surface(
                    selected = sel,
                    onClick = { c.setMusicMode(m) },
                    modifier = Modifier.weight(1f).height(96.dp),
                    shape = RoundedCornerShape(corner),
                    color = bg,
                    contentColor = fg,
                ) {
                    Column(
                        Modifier.padding(horizontal = Space.S, vertical = Space.S),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Icon(m.icon, null, Modifier.size(24.dp))
                        VGap(Space.XS)
                        Text(displayName(m.title), style = MaterialTheme.typography.labelLarge,
                            textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (showHints()) {
                            Text(m.subtitle, color = fg.copy(alpha = 0.75f), style = MaterialTheme.typography.labelSmall,
                                textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
            repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }

    // Hit length: how long the lights stay on after a bass hit (flash modes).
    val hitMs by c.engine.musicHitMs.collectAsStateWithLifecycle()
    SectionHeader("Hit length", supporting = "${hitMs.toInt()} ms")
    Slider(
        value = hitMs, onValueChange = { c.setMusicHitMs((it / 10).roundToInt() * 10f) },
        valueRange = 60f..800f,
    )
    SupportingText("How long the lights stay on after a bass hit (Bass flash, Bounce, Bass + hats).")

    SectionHeader("Sensitivity", supporting = "${(sens * 100).toInt()}%")
    Slider(value = sens, onValueChange = { c.setMusicSensitivity(it) })
    SupportingText("Higher = reacts to softer beats too.")
    SectionHeader("Sync delay", supporting = "$delayMs ms")
    Slider(
        value = delayMs.toFloat(), onValueChange = { c.setMusicDelay((it / 10).toInt() * 10) },
        valueRange = 0f..500f,
    )
    SupportingText(
        "Lights ahead of the music? Bluetooth radios play late: slide right until the flash lands on the kick (often 150–300 ms).",
    )
    VGap(Space.L)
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
        Text(label, style = MaterialTheme.typography.labelMedium, color = H4.Muted, modifier = Modifier.width(56.dp))
        Box(
            Modifier.weight(1f).height(8.dp).clip(RoundedCornerShape(Corner.XS)).background(MaterialTheme.colorScheme.surfaceContainerLow),
        ) {
            Box(
                Modifier.fillMaxWidth(value.coerceIn(0f, 1f)).fillMaxHeight()
                    .clip(RoundedCornerShape(Corner.XS)).background(color),
            )
        }
        Gap(8.dp)
        Box(Modifier.size(10.dp).clip(CircleShape).background(if (lit) color else MaterialTheme.colorScheme.outlineVariant))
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
        val gap = Space.Gutter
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
                                        radius = Corner.XL,
                                        // Lit = a flat tonal fill in the lamp colour (M3: no glow, no outline).
                                        fill = if (lit) lerp(MaterialTheme.colorScheme.surfaceContainerHigh, tint, 0.45f)
                                        else MaterialTheme.colorScheme.surfaceContainerHigh,
                                    )
                                    .padding(Space.L),
                            ) {
                                Text("${i + 1}", style = MaterialTheme.typography.labelLarge, color = H4.Muted)
                                Text(
                                    slots.getOrNull(i)?.name ?: "",
                                    color = if (lit) H4.Text else H4.Muted,
                                    style = if (rows > 2) MaterialTheme.typography.titleMedium else MaterialTheme.typography.headlineSmall,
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
    // Tonal: "Start music mode" right under it stays the only filled button.
    BeamSegmented(labels, selected, modifier, height = ControlHeight, tonal = true, onSelect = onSelect)

/** A button-group toggle with a Material icon. */
private fun iconToggle(label: String, on: Boolean, icon: ImageVector, onChange: (Boolean) -> Unit) =
    GroupToggle(label, on, icon = { Icon(icon, null, Modifier.size(18.dp)) }, onChange = onChange)

@Composable
private fun CountStepper(value: Int, onChange: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        OutlinedIconButton(onClick = { onChange(value - 1) }, enabled = value > 1) {
            Icon(Sym.Remove, "Fewer")
        }
        Text(
            "$value", color = H4.Accent, style = MaterialTheme.typography.titleLarge,
            textAlign = TextAlign.Center, modifier = Modifier.width(40.dp),
        )
        OutlinedIconButton(onClick = { onChange(value + 1) }, enabled = value < 10) {
            Icon(Sym.Add, "More")
        }
    }
}

/** Big start / stop action: filled when it starts something, tonal while it runs. */
@Composable
private fun PlayStopButton(running: Boolean, label: String, modifier: Modifier, height: Dp = 56.dp, onClick: () -> Unit) {
    val content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit = {
        Icon(if (running) Sym.Stop else Sym.PlayArrow, null, Modifier.size(ButtonDefaults.IconSize))
        Gap(ButtonDefaults.IconSpacing)
        Text(label, style = MaterialTheme.typography.titleMedium, maxLines = 1)
    }
    if (running) {
        FilledTonalButton(onClick = onClick, modifier = modifier.height(height), content = content)
    } else {
        Button(onClick = onClick, modifier = modifier.height(height), content = content)
    }
}

/**
 * On/off toggle that sits next to a 56 dp action button: same height and full shape, outlined when
 * off and tonal-filled with a check when on (the Material 3 toggle-button pattern).
 */
@Composable
private fun RepeatToggleButton(on: Boolean, modifier: Modifier, onChange: (Boolean) -> Unit) {
    val content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit = {
        Icon(if (on) Sym.Check else Sym.Repeat, null, Modifier.size(ButtonDefaults.IconSize))
        Gap(ButtonDefaults.IconSpacing)
        Text("Repeat", style = MaterialTheme.typography.titleMedium, maxLines = 1)
    }
    val m = modifier.height(56.dp).semantics { stateDescription = if (on) "On" else "Off" }
    if (on) {
        FilledTonalButton(onClick = { onChange(false) }, modifier = m, content = content)
    } else {
        OutlinedButton(onClick = { onChange(true) }, modifier = m, content = content)
    }
}

/** "Slow … Fast" labels under a slider. */
@Composable
private fun SliderEnds(start: String, end: String) {
    Row(Modifier.fillMaxWidth()) {
        Text(start, style = MaterialTheme.typography.labelMedium, color = H4.Muted)
        Spacer(Modifier.weight(1f))
        Text(end, style = MaterialTheme.typography.labelMedium, color = H4.Muted)
    }
}

/** Multicolor toggle: a half white / half yellow dot, the two lamp colours. */
private fun multicolorToggle(on: Boolean, onChange: (Boolean) -> Unit) =
    GroupToggle("Multicolor", on, icon = {
        Box(
            Modifier.size(14.dp).clip(CircleShape)
                .background(Brush.horizontalGradient(0.5f to H4.CoolWhite, 0.5f to H4.Lamp)),
        )
    }, onChange = onChange)

/** Order of the built-in effect tiles (three per row). */
private val EFFECT_ORDER = listOf(
    Effect.WIG_WAG, Effect.TRIPLE_STROBE, Effect.STACK,
    Effect.COLOR_SHIFT, Effect.RAPID_STROBE, Effect.PULSE,
    Effect.GRID_SWEEP, Effect.CHECKERBOARD, Effect.HW_FLASH,
    Effect.DEMO,
)

/**
 * True while the list scrolls or flings, and for a moment after: a touch then only stops the
 * list and must not start an effect.
 */
private val LocalScrollBusy = compositionLocalOf<() -> Boolean> { { false } }

@Composable
private fun rememberScrollBusy(scroll: ScrollState): () -> Boolean {
    val lastScroll = remember(scroll) { longArrayOf(0L) }
    LaunchedEffect(scroll) {
        snapshotFlow { scroll.isScrollInProgress }.collect { lastScroll[0] = SystemClock.uptimeMillis() }
    }
    return remember(scroll) {
        { scroll.isScrollInProgress || SystemClock.uptimeMillis() - lastScroll[0] < SCROLL_SETTLE_MS }
    }
}

private const val SCROLL_SETTLE_MS = 150L

/** Finger down and still this long: the effect starts and runs while held (momentary). */
private const val HOLD_START_MS = 180L

/**
 * Tap = toggle. Hold (≥ 300 ms) = momentary: the effect starts on touch and stops on release.
 */
@Composable
private fun EffectTile(
    icon: ImageVector,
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
    val scrollBusy by rememberUpdatedState(LocalScrollBusy.current)
    var pressed by remember { mutableStateOf(false) }
    // M3 standard button group of toggle buttons: round at rest, squeezes while pressed, and the
    // running effect turns square-ish with the accent fill.
    val corner by animateDpAsState(
        when { pressed -> Corner.M; active -> Corner.L; else -> Corner.XLI },
        spring(stiffness = Spring.StiffnessMediumLow), label = "corner",
    )
    val scheme = MaterialTheme.colorScheme
    val bg by animateColorAsState(if (active) scheme.primary else scheme.surfaceContainerHigh, label = "bg")
    val fg by animateColorAsState(if (active) scheme.onPrimary else scheme.onSurface, label = "fg")
    Column(
        modifier
            .height(96.dp)
            .clip(RoundedCornerShape(corner))
            .background(bg)
            // Thomas' feature: an effect that looks exactly like another one on this grid (Sweep /
            // Checker on 1x2) is greyed out as a hint, but stays tappable. Keep this.
            .alpha(if (enabled || active) 1f else 0.35f)
            // TalkBack: a toggle button with its state; double-tap = start / stop.
            .semantics(mergeDescendants = true) {
                role = Role.Button
                stateDescription = if (active) "On" else "Off"
                onClick { if (isActive) stop() else start(); true }
            }
            // Greyed out (looks like another effect on this grid) is only a visual hint: still tappable.
            // Keyed on Unit, not on `active`: a key change restarts the handler, and starting the
            // effect while held used to kill the gesture mid-press (tile stuck square, the
            // release never stopped the effect).
            .pointerInput(Unit) {
                awaitEachGesture {
                  try {
                    // The down is not consumed and nothing starts right away: if the finger moves
                    // past the touch slop first, the list scrolls and the tile stays untouched.
                    val down = awaitFirstDown(requireUnconsumed = false)
                    // A touch that stops a scrolling / flinging list is not a tap.
                    if (scrollBusy()) return@awaitEachGesture
                    pressed = true
                    val wasActive = isActive
                    var scrolled = false
                    val quickUp = withTimeoutOrNull(HOLD_START_MS) {
                        var upChange: androidx.compose.ui.input.pointer.PointerInputChange? = null
                        while (true) {
                            val ch = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                            if (ch.changedToUp()) { upChange = ch; break }
                            if (ch.isConsumed || (ch.position - down.position).getDistance() > viewConfiguration.touchSlop) {
                                scrolled = true
                                break
                            }
                        }
                        upChange
                    }
                    if (scrolled) {
                        pressed = false
                        return@awaitEachGesture
                    }
                    if (quickUp != null) { // a plain tap: toggle
                        quickUp.consume()
                        pressed = false
                        if (wasActive) stop() else {
                            start()
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        return@awaitEachGesture
                    }
                    // Held still: momentary mode, on while the finger stays down.
                    if (!wasActive) {
                        start()
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                    val up = waitForUpOrCancellation()
                    up?.consume()
                    pressed = false
                    val heldMs = (up?.uptimeMillis ?: (down.uptimeMillis + 1_000)) - down.uptimeMillis
                    when {
                        up == null -> if (!wasActive) stop() // the list took over: undo the hold
                        wasActive -> stop()          // tap or hold on a running effect → off
                        heldMs >= 300 -> stop()      // momentary: released after a hold → off
                        else -> Unit                 // short tap → stays on
                    }
                  } finally {
                    pressed = false
                  }
                }
            }
            .padding(horizontal = Space.S, vertical = Space.S),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(icon, null, Modifier.size(24.dp), tint = fg)
        VGap(Space.XS)
        Text(
            title, color = fg, style = MaterialTheme.typography.labelLarge,
            textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        if (showHints()) {
            Text(
                subtitle, color = fg.copy(alpha = 0.75f), style = MaterialTheme.typography.labelSmall,
                textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

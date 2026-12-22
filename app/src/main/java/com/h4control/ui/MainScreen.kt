package com.h4control.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledIconToggleButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.h4control.audio.MusicInput
import com.h4control.ble.LinkState
import com.h4control.ble.kelvinOf
import com.h4control.data.Slot
import com.h4control.data.SlotState
import com.h4control.effects.PreviewFrame
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToInt

@Composable
fun MainScreen(
    vm: MainViewModel,
    banner: @Composable () -> Unit,
    onOpenSetup: (focusSlot: Int?) -> Unit,
    onOpenEffects: () -> Unit,
    onOpenDebug: () -> Unit,
    onEditTile: (Slot) -> Unit,
    onPanic: () -> Unit,
    onStartMusic: (MusicInput.Source) -> Unit = {},
) {
    val cfg by vm.config.collectAsStateWithLifecycle()
    // These change on every step of a slider drag, fade or effect. They are read only inside the parts
    // that show them (lamp tiles, "now" card, controls), so the rest of the screen is not redrawn.
    val live = vm.live.collectAsStateWithLifecycle()
    val links by vm.links.collectAsStateWithLifecycle()
    val running by vm.running.collectAsStateWithLifecycle()
    val runningTitle by vm.runningTitle.collectAsStateWithLifecycle()
    val preview = vm.preview.collectAsStateWithLifecycle()
    // Lamps gliding to a colour / brightness set here (0.2 s): the grid glides along.
    val fading = vm.c.fading.collectAsStateWithLifecycle()
    val allRunning by vm.c.runningAll.collectAsStateWithLifecycle()
    // Effect on the selection, or else one that other lamps kept (they still run it).
    val shown by vm.c.shown.collectAsStateWithLifecycle()
    val panic by rememberUpdatedState(onPanic)
    val selection by vm.selection.collectAsStateWithLifecycle()
    val locked by vm.locked.collectAsStateWithLifecycle()

    val selected = selection?.filter { it < cfg.slots.size }?.toSet() ?: cfg.slots.indices.toSet()
    // getOrNull: a tile can ask once more for a lamp that a smaller grid just removed.
    val stateOf: (Int) -> SlotState = { i -> live.value[i] ?: cfg.slots.getOrNull(i)?.state ?: SlotState() }
    // First-selected lamp, or the last selected one while nothing is selected.
    val focus = vm.focusIndex(cfg)
    val focusState: () -> SlotState = { stateOf(focus) }
    // The power button works on the selection (nothing selected = every lamp).
    val powerOn = vm.powerOn(cfg)
    val controlsEnabled = !locked
    val haptics = LocalHapticFeedback.current
    val snackbar = LocalSnackbar.current
    val padMode by vm.padMode.collectAsStateWithLifecycle()
    // Every lamp that runs an effect animates, also lamps outside the selection.
    val previewOf: (Int) -> PreviewFrame? = { i ->
        (if (allRunning.isNotEmpty() || padMode) preview.value[i] else null) ?: fading.value[i]
    }
    // Which lamps run together and which preset is on also depend on controller fields that are not
    // observable: reading this in a derivedStateOf checks them again on every light or effect change.
    val lightsChanged: () -> Unit = {
        preview.value
        fading.value
        live.value
        shown
        allRunning
        running
        runningTitle
        cfg
    }
    var lockProgress by remember { mutableFloatStateOf(0f) }
    // Lock and unlock both need a 3-second hold, so a pocket touch can't change it.
    val lockGesture = Modifier.holdFor(
        durationMs = 3_000,
        onProgress = { lockProgress = it },
        onComplete = {
            vm.locked.value = !vm.locked.value
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        },
        onShortTap = {
            snackbar.show("Hold 3 seconds to lock / unlock")
        },
    )

    val assigned = cfg.slots.count { it.mac != null }
    val ready = cfg.slots.count { s -> s.mac != null && links[s.mac]?.state == LinkState.READY }
    val scheme = MaterialTheme.colorScheme
    val type = MaterialTheme.typography

    Column(
        Modifier
            .fillMaxSize()
            .background(scheme.surface)
            // Panic reset: triple-tap any empty space.
            .pointerInput(Unit) {
                var taps = 0
                var lastUp = 0L
                awaitEachGesture {
                    val down = awaitFirstDown()
                    if (down.uptimeMillis - lastUp > PANIC_TAP_GAP_MS) taps = 0 // 500 ms: easy to hit three times
                    val up = waitForUpOrCancellation()
                    if (up == null) { taps = 0; return@awaitEachGesture }
                    taps++
                    lastUp = up.uptimeMillis
                    if (taps >= 3) {
                        taps = 0
                        panic()
                    }
                }
            },
    ) {
        // ---------------------------------------------------------- top app bar
        val ok = assigned > 0 && ready == assigned
        // Chip in the user's accent colour; only the dot shows the link state.
        val statusColor = if (assigned == 0) scheme.onSurfaceVariant else scheme.primary
        val dotColor = when {
            assigned == 0 -> scheme.onSurfaceVariant
            ok -> H4.Green
            else -> H4.Warn
        }
        BeamTopBar(com.h4control.BuildConfig.APP_NAME) {
            AssistChip(
                onClick = { onOpenSetup(null) },
                label = { Text(if (assigned == 0) "Set up · Scan" else "$ready/$assigned · Scan", style = type.labelLarge) },
                leadingIcon = { Dot(dotColor, 8.dp) },
                shape = CircleShape,
                colors = AssistChipDefaults.assistChipColors(labelColor = statusColor),
                border = BorderStroke(1.dp, statusColor.copy(alpha = 0.5f)),
            )
            Gap(Space.S)
            PowerButton(powerOn, enabled = selected.isNotEmpty()) { vm.togglePower() }
            Gap(Space.S)
        }
        banner()
        if (cfg.debug) {
            Surface(onClick = onOpenDebug, color = scheme.errorContainer, contentColor = scheme.onErrorContainer) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = Space.Screen, vertical = Space.S),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Dot(scheme.error, 8.dp)
                    Gap(Space.S)
                    Text("Debug mode · logging Bluetooth", style = type.labelLarge, modifier = Modifier.weight(1f))
                    Text("Open log", style = type.labelLarge)
                }
            }
        }

        // Portrait: one column. Landscape (wide and low, M3 medium/expanded width): two panes,
        // the lamps on the left and the controls on the right, so nothing has to shrink away.
        // ---------------------------------------------------------- current state
        // Above the lamps in portrait; at the top of the right pane (above the presets) in landscape,
        // so the lamp grid keeps its height.
        val nowCard: @Composable ColumnScope.() -> Unit = {
            VGap(Space.S)
            val now = focusState()
            CurrentCard(
                title = when {
                    running != null -> "${displayName(runningTitle ?: running!!.title)} · ${kelvinOf(now.color)}K"
                    !powerOn -> "Lights off"
                    else -> "${colorLabel(now.color)} · ${now.brightness.roundToInt()}%"
                },
                label = when {
                    !showHints() -> if (running != null) "Effect running" else "Now"
                    running != null -> "Effect running · triple-tap background = stop"
                    else -> "Now · triple-tap background = panic reset"
                },
                // The dot glides with the lamp (0.2 s); the text shows the new value at once.
                tint = { lampColor(fading.value[focus]?.color ?: now.color) },
                level = { fading.value[focus]?.let { it.brightness / 100f } ?: if (powerOn) now.brightness / 100f else 0f },
            )
        }
        val lamps: @Composable ColumnScope.(landscape: Boolean) -> Unit = { landscape ->
            if (!landscape) nowCard()
            // Gestures are only explained in debug mode, so new users get them once here.
            // A dialog, so it never pushes the lamp grid out of the way.
            if (!cfg.tipsSeen && !showHints()) {
                GestureTips { vm.c.setTipsSeen() }
            }

            // ------------------------------------------------------ spatial grid
            Box(Modifier.fillMaxWidth().weight(1f).heightIn(min = 120.dp).padding(top = if (landscape) Space.S else Space.L, bottom = Space.S)) {
                LightGrid(
                    cfg.rows, cfg.cols, cfg.slots,
                    stateOf = stateOf,
                    previewOf = previewOf,
                    isOn = cfg::isOn,
                    linkOf = { mac -> mac?.let { links[it]?.state } },
                    selected = selected,
                    enabled = controlsEnabled,
                    onTap = { vm.toggleTile(it) },
                    onLongPress = onEditTile,
                )
                if (cfg.slots.size > 1) {
                    Box(
                        Modifier
                            .align(Alignment.Center)
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(if (locked) scheme.primaryContainer else scheme.surfaceContainerHighest)
                            .drawBehind {
                                if (lockProgress > 0f) drawArc(
                                    H4.Accent, -90f, 360f * lockProgress, false,
                                    style = Stroke(4.dp.toPx(), cap = StrokeCap.Round),
                                )
                            }
                            .then(lockGesture),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Sym.Lock, "Lock controls",
                            tint = if (locked) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }

            // ------------------------------------------------------ selection + lock status
            Row(Modifier.fillMaxWidth().height(48.dp), verticalAlignment = Alignment.CenterVertically) {
                val all = selected.size == cfg.slots.size
                FilterChip(
                    selected = all,
                    onClick = { vm.selectAll() },
                    enabled = controlsEnabled,
                    label = { Text("Select all", style = type.labelLarge) },
                    leadingIcon = if (all) {
                        { Icon(Sym.Check, null, modifier = Modifier.size(FilterChipDefaults.IconSize)) }
                    } else null,
                    shape = CircleShape,
                )
                Gap(Space.M)
                Text("${selected.size} of ${cfg.slots.size}", style = type.labelLarge, color = scheme.onSurfaceVariant)
                // Selected lamps show different light or run different effects: one tap brings the
                // lamps selected later in line with the one that was selected first.
                val outOfSync by remember(selected) {
                    derivedStateOf {
                        lightsChanged()
                        val inSel = selected.filter { it in cfg.slots.indices }
                        val states = inSel.map(stateOf)
                        inSel.size > 1 && !padMode && (
                            states.any { abs(it.color - states[0].color) > 0.5f || abs(it.brightness - states[0].brightness) > 0.5f } ||
                                inSel.map { vm.c.effectGroupOf(it) }.distinct().size > 1
                            )
                    }
                }
                if (outOfSync) {
                    Gap(Space.S)
                    AssistChip(
                        onClick = { vm.syncSelection() },
                        enabled = controlsEnabled,
                        label = { Text("Sync", style = type.labelLarge) },
                        leadingIcon = { Icon(Sym.Refresh, null, modifier = Modifier.size(AssistChipDefaults.IconSize)) },
                        shape = CircleShape,
                    )
                }
                Spacer(Modifier.weight(1f))
                Row(
                    Modifier.clip(CircleShape).then(lockGesture).padding(horizontal = Space.S, vertical = Space.S),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (lockProgress > 0f) {
                        val left = ceil(3f - lockProgress * 3f).toInt().coerceAtLeast(0)
                        Text(
                            if (lockProgress >= 1f) "Release" else "${if (locked) "Unlocking" else "Locking"}… ${left}s",
                            style = type.labelLarge, color = scheme.primary,
                        )
                    } else if (locked) {
                        Icon(Sym.Lock, null, tint = scheme.primary, modifier = Modifier.size(16.dp))
                        Gap(Space.XS)
                        Text(if (showHints()) "Locked · hold 3 s" else "Locked", style = type.labelLarge, color = scheme.primary)
                    } else {
                        // Nothing selected: the state of all lamps, dimmed like the disabled power button.
                        val dim = if (selected.isEmpty()) 0.5f else 1f
                        Dot((if (powerOn) H4.Green else scheme.error).copy(alpha = dim), 8.dp)
                        Gap(Space.S)
                        Text(
                            (if (powerOn) "On" else "Off") + (if (showHints()) " · hold 3 s to lock" else ""),
                            style = type.labelMedium, color = scheme.onSurfaceVariant.copy(alpha = dim), maxLines = 1,
                        )
                    }
                }
            }

        }
        // Landscape: under the lamps on the left pane, so the right pane fits without scrolling.
        val colorTemp: @Composable ColumnScope.() -> Unit = {
            SectionHeader("Colour temperature", hint = "Hold to slide", top = Space.L)
            ColorTempControl(
                value = focusState().color,
                enabled = controlsEnabled,
                onChange = { v, final -> vm.setColor(v, final) },
            )
        }
        val controls: @Composable ColumnScope.(landscape: Boolean) -> Unit = { landscape ->
            if (landscape) nowCard()
            // ------------------------------------------------------ user presets
            SectionHeader("Presets", hint = "Hold to save", top = if (landscape) Space.S else Space.M)
            PresetRow(
                presets = cfg.presets,
                lampCount = cfg.slots.size,
                enabled = controlsEnabled,
                effectLabel = { p -> vm.c.presets.presetLabel(p, cfg) },
                isActive = { p -> lightsChanged(); vm.c.presets.presetActive(p) },
                liveFrame = { if (running != null && !padMode) preview.value.entries.minByOrNull { it.key }?.value else null },
                onApply = { n ->
                    if (cfg.presets.getOrNull(n) == null) {
                        snackbar.show("Empty. Hold to save the current state as P${n + 1}")
                    } else {
                        val r = vm.c.presets.applyPreset(n)
                        r.startMusic?.let(onStartMusic)
                        r.message?.let(snackbar::show)
                    }
                },
                onSave = { n -> vm.c.presets.savePreset(n) },
            )

            // ------------------------------------------------------ colour temperature
            if (!landscape) colorTemp()

            // ------------------------------------------------------ brightness
            SectionHeader("Brightness", hint = "Hold to slide", top = if (landscape) Space.M else Space.L)
            BrightnessControl(
                value = focusState().brightness,
                tint = lampColor(focusState().color),
                enabled = controlsEnabled,
                onChange = { v, final -> vm.setBrightness(v, final) },
            )

            // ------------------------------------------------------ effects
            VGap(if (landscape) Space.M else Space.L)
            val eff = shown?.first
            Row(horizontalArrangement = Arrangement.spacedBy(Space.S)) {
                FilledTonalButton(
                    onClick = onOpenEffects,
                    enabled = controlsEnabled || eff != null,
                    modifier = Modifier.weight(1f).height(56.dp),
                ) {
                    Text(
                        if (eff != null) "${displayName(shown?.second ?: eff.title)} running · Open" else "Effects & strobe",
                        style = type.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
                // While an effect runs: Stop right here (same as Stop in the Effects sheet), no
                // need for the panic triple-tap.
                AnimatedVisibility(eff != null) {
                    Button(
                        onClick = { vm.stopEffect() },
                        modifier = Modifier.height(56.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = scheme.error, contentColor = scheme.onError),
                    ) {
                        Icon(Sym.Stop, null, Modifier.size(ButtonDefaults.IconSize))
                        Gap(ButtonDefaults.IconSpacing)
                        Text("Stop", style = type.titleMedium, maxLines = 1)
                    }
                }
            }
            VGap(Space.L)
        }
        BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = Space.Screen)) {
            if (twoPane) {
                Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(Space.XL)) {
                    Column(Modifier.weight(1f).fillMaxHeight()) {
                        lamps(true)
                        colorTemp()
                        VGap(Space.M)
                    }
                    Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState())) { controls(true) }
                }
            } else {
                Column(Modifier.fillMaxSize()) {
                    lamps(false)
                    controls(false)
                }
            }
        }
    }
}

@Composable
private fun PowerButton(on: Boolean, enabled: Boolean, onClick: () -> Unit) {
    // Switches the selected lamps; disabled (M3 38 % content) while nothing is selected.
    FilledIconToggleButton(
        checked = on,
        onCheckedChange = { onClick() },
        enabled = enabled,
        modifier = Modifier.semantics { contentDescription = if (on) "Lights on" else "Lights off" },
        colors = IconButtonDefaults.filledIconToggleButtonColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            checkedContainerColor = H4.Green.copy(alpha = 0.2f),
        ),
    ) {
        PowerIcon(
            (if (on) H4.Green else MaterialTheme.colorScheme.onSurfaceVariant).copy(alpha = if (enabled) 1f else 0.38f),
            Modifier.size(20.dp),
        )
    }
}

@Composable
private fun CurrentCard(title: String, label: String, tint: () -> Color, level: () -> Float) {
    val scheme = MaterialTheme.colorScheme
    Box(
        Modifier
            .fillMaxWidth()
            .height(72.dp)
            .card(fill = scheme.surfaceContainer),
    ) {
        // Flat swatch of the current lamp colour (no gradient), dimmed with the brightness.
        Box(
            Modifier
                .align(Alignment.CenterEnd)
                .padding(end = Space.L)
                .size(32.dp)
                .clip(CircleShape)
                .drawBehind { drawRect(lerp(scheme.surfaceContainerHighest, tint(), 0.25f + 0.75f * level())) },
        )
        Column(Modifier.align(Alignment.CenterStart).padding(horizontal = Space.L)) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant, maxLines = 1,
                overflow = TextOverflow.Ellipsis)
            VGap(Space.XS)
            Text(title, style = MaterialTheme.typography.titleMedium, color = scheme.onSurface, maxLines = 1,
                overflow = TextOverflow.Ellipsis)
        }
    }
}

/** Longest pause between the taps of the triple-tap panic reset. */
private const val PANIC_TAP_GAP_MS = 500L

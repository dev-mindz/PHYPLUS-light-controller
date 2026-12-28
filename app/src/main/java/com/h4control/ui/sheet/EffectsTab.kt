@file:OptIn(ExperimentalMaterial3Api::class)

package com.h4control.ui.sheet

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.h4control.effects.CustomEffect
import com.h4control.effects.Effect
import com.h4control.effects.EffectMode
import com.h4control.effects.effectTiles
import com.h4control.ui.BeamSegmented
import com.h4control.ui.BeamStepper
import com.h4control.ui.Corner
import com.h4control.ui.H4
import com.h4control.ui.MainViewModel
import com.h4control.ui.SectionHeader
import com.h4control.ui.Space
import com.h4control.ui.SupportingText
import com.h4control.ui.Sym
import com.h4control.ui.VGap
import com.h4control.ui.card
import com.h4control.ui.displayName
import com.h4control.ui.icon
import com.h4control.ui.showHints

/**
 * Effect settings in landscape, right under the preview (no card of their own, like the pads
 * toggles; portrait: the toggles stay pinned and the rest is in [EffectPanel]): colour toggles, flashes per burst,
 * per light / synced, and the effect speed and background on one line each.
 */
@Composable
internal fun EffectSettings(vm: MainViewModel, multicolor: Boolean, running: Effect?) {
    val mode by vm.mode.collectAsStateWithLifecycle()
    val count by vm.flashCount.collectAsStateWithLifecycle()
    val invert by vm.invert.collectAsStateWithLifecycle()
    val alternate by vm.alternate.collectAsStateWithLifecycle()
    val background by vm.c.engine.background.collectAsStateWithLifecycle()
    // Everything must fit without scrolling, so a lower pane gets smaller gaps, and on a very low
    // screen the background slider only shows (and the pane scrolls) while Background is on.
    val room = LocalSettingsRoom.current
    val gap = when {
        room >= 248.dp -> Space.M
        room >= 232.dp -> Space.XS
        else -> 2.dp
    }
    EffectToggles(vm)
    ToggleHints(multicolor, alternate, invert, background)
    VGap(gap)
    FlashCount(vm, count, running)
    VGap(gap)
    EffectModeChoice(vm, mode)
    SpeedRow(vm)
    if (background || room >= 228.dp) EffectBackground(vm, row = true)
}

@Composable
private fun EffectBackground(vm: MainViewModel, row: Boolean) =
    BackgroundSlider(vm.c.engine.backgroundLevel, row, top = Space.XS) { vm.setBackgroundLevel(it) }

/** Same button height as the pads toggles (ControlHeight). */
@Composable
private fun EffectToggles(vm: MainViewModel) =
    ColorToggles(vm.c.engine.effectToggles) { t, on -> vm.setEffectToggle(t, on) }

/** What the toggles that are on do (debug mode only). */
@Composable
private fun ToggleHints(multicolor: Boolean, alternate: Boolean, invert: Boolean, background: Boolean) {
    val hint = listOfNotNull(
        "Multicolor: every flash swaps white / yellow.".takeIf { multicolor },
        "Alternate: every round swaps color (yellow round, then white round).".takeIf { alternate },
        "Invert: lamps stay on and the effect flashes them OFF.".takeIf { invert },
        "Background: between flashes lamps glow in the opposite color.".takeIf { background },
    )
    hint.forEach { SupportingText(it, Modifier.padding(top = Space.S), color = H4.Accent) }
}

/** Flashes per burst: greyed out while an effect runs that has no bursts. */
@Composable
private fun FlashCount(vm: MainViewModel, count: Int, running: Effect?) {
    val counts = usesFlashCount(running)
    val scheme = MaterialTheme.colorScheme
    val faded = scheme.onSurface.copy(alpha = 0.38f)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            "Flashes per burst", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f),
            color = if (counts) scheme.onSurface else faded,
        )
        BeamStepper(
            "$count", counts && count > 1, counts && count < 10,
            { vm.setFlashCount(count - 1) }, { vm.setFlashCount(count + 1) },
            valueColor = if (counts) scheme.primary else faded,
        )
    }
}

@Composable
private fun EffectModeChoice(vm: MainViewModel, mode: EffectMode) {
    BeamSegmented(
        listOf("Per light", "Synced"),
        if (mode == EffectMode.INDEPENDENT) 0 else 1,
        Modifier.fillMaxWidth(),
        height = ControlHeight,
    ) { vm.setMode(if (it == 0) EffectMode.INDEPENDENT else EffectMode.SYNCHRONIZED) }
}

/** Portrait: flashes per burst, per light / synced, the speed and the background fold away under the toggles. */
private object EffectPanel : SheetPanel {
    @Composable
    override fun summary(s: SheetContext): String {
        val mode by s.vm.mode.collectAsStateWithLifecycle()
        val count by s.vm.flashCount.collectAsStateWithLifecycle()
        val speed by s.vm.speed.collectAsStateWithLifecycle()
        return listOfNotNull(
            (if (count == 1) "1 flash" else "$count flashes").takeIf { usesFlashCount(s.running) },
            if (mode == EffectMode.INDEPENDENT) "Per light" else "Synced",
            hertz(s.vm.c.engine.periodMs(speed)),
        ).joinToString(" · ")
    }

    @Composable
    override fun ColumnScope.Content(s: SheetContext) {
        val mode by s.vm.mode.collectAsStateWithLifecycle()
        val count by s.vm.flashCount.collectAsStateWithLifecycle()
        // Close together, so all of it is in view on the owner's phones with a row of tiles under it.
        FlashCount(s.vm, count, s.running)
        VGap(2.dp)
        EffectModeChoice(s.vm, mode)
        SpeedSlider(s.vm, top = Space.S, ends = false)
        EffectBackground(s.vm, row = false)
    }
}

/**
 * Whether "Flashes per burst" does something for [running]. Yes when no effect runs (it is for the
 * next one) and for the DEMO, which plays the burst effects too.
 */
internal fun usesFlashCount(running: Effect?): Boolean = when (running) {
    null, Effect.MUSIC, Effect.MORSE, Effect.DEMO -> true
    else -> running.spec.usesFlashCount
}

@Composable
internal fun EffectsTab(
    vm: MainViewModel,
    rows: Int,
    cols: Int,
    running: Effect?,
    customs: List<CustomEffect>,
    onEditCustom: (String?) -> Unit,
) {
    val mode by vm.mode.collectAsStateWithLifecycle()
    val count by vm.flashCount.collectAsStateWithLifecycle()
    val runningCustomId by vm.runningCustomId.collectAsStateWithLifecycle()
    SectionHeader("Effects", hint = "Tap = on / off · hold = while pressed", top = 0.dp)

    // Every built-in effect, DEMO last; the ones that look exactly like another one on this grid
    // come last and are greyed out (still tappable).
    val effectTileList = remember(rows, cols, mode) { effectTiles(rows, cols, mode) }
    effectTileList.chunked(3).forEach { row ->
        Row(Modifier.fillMaxWidth().padding(bottom = Space.Gutter), horizontalArrangement = Arrangement.spacedBy(Space.Gutter)) {
            row.forEach { (e, dup) ->
                // Keyed on the effect: tiles move when the grid or mode changes, and a tile must
                // not take over the animated state of the effect that stood there before.
                key(e) {
                    EffectTile(
                        e.icon, displayName(e.title(count)),
                        if (dup != null) "= ${displayName(dup.title(count))} on ${rows}x$cols" else e.subtitle(count),
                        active = running == e, modifier = Modifier.weight(1f),
                        enabled = dup == null,
                        onStart = { vm.startEffect(e) }, onStop = { vm.stopEffect() },
                    )
                }
            }
            repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }

    // ---- user-made effects
    SectionHeader("My effects", top = Space.L)
    val tiles: List<CustomEffect?> = customs + listOf(null) // null = "+ NEW"
    tiles.chunked(3).forEach { row ->
        Row(Modifier.fillMaxWidth().padding(bottom = Space.Gutter), horizontalArrangement = Arrangement.spacedBy(Space.Gutter)) {
            row.forEach { ce ->
                if (ce == null) {
                    OutlinedCard(
                        onClick = { onEditCustom(null) },
                        modifier = Modifier.weight(1f).height(96.dp),
                        shape = RoundedCornerShape(Corner.XLI),
                        colors = CardDefaults.outlinedCardColors(containerColor = Color.Transparent),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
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
                    val active = running == Effect.CUSTOM && runningCustomId == ce.id
                    Box(Modifier.weight(1f)) {
                        EffectTile(
                            Effect.CUSTOM.icon, ce.name, "${ce.steps.size} blocks",
                            active = active,
                            modifier = Modifier.fillMaxWidth(),
                            onStart = { vm.startCustom(ce) }, onStop = { vm.stopEffect() },
                        )
                        IconButton(
                            onClick = { onEditCustom(ce.id) },
                            modifier = Modifier.align(Alignment.TopEnd).size(48.dp),
                        ) {
                            // On the accent fill of a running effect: the same colour as its name.
                            val tint = if (active) H4.OnAccentFill else H4.Muted
                            Icon(Sym.MoreVert, "Edit effect", tint = tint, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
            repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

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
    val bg by animateColorAsState(if (active) H4.AccentFill else scheme.surfaceContainerHigh, label = "bg")
    val fg by animateColorAsState(if (active) H4.OnAccentFill else scheme.onSurface, label = "fg")
    Column(
        modifier
            .height(96.dp)
            .clip(RoundedCornerShape(corner))
            .background(bg)
            // Owner's feature: an effect that looks exactly like another one on this grid (Sweep /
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
                            var upChange: PointerInputChange? = null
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

/** The Effects tab: colour toggles, flashes, mode and speed; then the effect and custom tiles. */
internal object EffectsSheetTab : SheetTab {
    override val label = "Effects"
    override fun owns(running: Effect, padMode: Boolean) = !padMode && running != Effect.MUSIC && running != Effect.MORSE

    override val panel: SheetPanel = EffectPanel

    @Composable
    override fun ColumnScope.Pinned(s: SheetContext) = EffectToggles(s.vm)

    @Composable
    override fun ColumnScope.Settings(s: SheetContext, landscape: Boolean) {
        if (landscape) {
            EffectSettings(s.vm, s.multicolor, s.running)
        } else if (showHints()) {
            val alternate by s.vm.alternate.collectAsStateWithLifecycle()
            val invert by s.vm.invert.collectAsStateWithLifecycle()
            val background by s.vm.c.engine.background.collectAsStateWithLifecycle()
            ToggleHints(s.multicolor, alternate, invert, background)
            VGap(Space.S)
        }
    }

    @Composable
    override fun ColumnScope.Body(s: SheetContext, landscape: Boolean) = EffectsTab(
        s.vm, s.cfg.rows, s.cfg.cols, s.running, s.cfg.customEffects,
        s.onEditCustom,
    )
}

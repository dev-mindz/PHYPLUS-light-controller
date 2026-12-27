package com.h4control.ui

import com.h4control.data.ThemeMode
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.h4control.ble.LampKind
import com.h4control.ble.LinkState
import com.h4control.data.MAX_DIM
import com.h4control.data.Slot
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

@Composable
fun SetupScreen(
    vm: MainViewModel,
    focusSlot: Int?,
    onDone: () -> Unit,
    onEdit: (Slot) -> Unit,
    onOpenDebug: (DebugTab) -> Unit = {},
    bluetoothOn: Boolean = true,
    /** The Updates part; null in a build without the updater. */
    updates: (@Composable () -> Unit)? = null,
    /** Opened from the update notification: starts at the Updates part. */
    showUpdates: Boolean = false,
) {
    val cfg by vm.config.collectAsStateWithLifecycle()
    val links by vm.links.collectAsStateWithLifecycle()
    val results by vm.scanResults.collectAsStateWithLifecycle()
    val scanning by vm.scanning.collectAsStateWithLifecycle()
    val identifying by vm.c.identifying.collectAsStateWithLifecycle()
    val haptics = LocalHapticFeedback.current

    var target by rememberSaveable { mutableStateOf(focusSlot) }
    var showAll by rememberSaveable { mutableStateOf(false) }
    var pinFor by rememberSaveable { mutableStateOf<String?>(null) } // MAC whose PIN dialog is open
    var custom by rememberSaveable {
        mutableStateOf((cfg.rows to cfg.cols) !in listOf(1 to 2, 2 to 2, 1 to 4))
    }
    var hint by remember { mutableStateOf<String?>(null) }
    // The scroll that holds the Debug switch (whole page in portrait, right pane in landscape).
    val appScroll = rememberScrollState()
    val lampsScroll = rememberScrollState() // left pane in landscape
    // Open custom accent dialog: kept here, above the portrait / landscape layouts, so it survives rotation.
    val accentEditing = rememberSaveable { mutableStateOf<List<Float>?>(null) }
    var debugSwitchY by remember { mutableStateOf(0f) }
    var updatesY by remember { mutableStateOf<Float?>(null) }
    var updatesShown by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(showUpdates) {
        if (!showUpdates || updatesShown) return@LaunchedEffect
        // Lamps found by the scan push the page down: stay with it until the user scrolls.
        val follow = launch { snapshotFlow { updatesY }.filterNotNull().collectLatest { appScroll.animateScrollTo(it.toInt()) } }
        appScroll.interactionSource.interactions.first { it is DragInteraction.Start }
        follow.cancel()
        updatesShown = true
    }
    var debugAnchor by remember { mutableStateOf<Float?>(null) }

    // Also when Bluetooth comes back on; while it is off nothing can be found.
    LaunchedEffect(showAll, bluetoothOn) { if (bluetoothOn) vm.startScan(showAll) else vm.stopScan() }
    DisposableEffect(Unit) { onDispose { vm.stopScan() } }
    BackHandler(onBack = onDone)

    val edit by rememberUpdatedState(onEdit) // the hold gesture below outlives a recomposition

    fun assign(mac: String, name: String?) {
        val idx = target?.takeIf { it < cfg.slots.size } ?: cfg.slots.firstOrNull { it.mac == null }?.index
        if (idx == null) {
            hint = "All slots are taken. Tap a slot first to replace its light."
            return
        }
        hint = null
        vm.c.assign(idx, mac, name)
        target = cfg.slots.firstOrNull { it.mac == null && it.index != idx }?.index
    }

    // Outside the portrait / landscape layouts, so the typed digits survive rotation.
    pinFor?.let { mac ->
        KingtoPinDialog(
            current = cfg.kingtoPins[mac],
            rejected = links[mac]?.pinRejected == true,
            onSave = { vm.c.setKingtoPin(mac, it); pinFor = null },
            onDismiss = { pinFor = null },
        )
    }

    val scheme = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val snackbar = LocalSnackbar.current
    Column(Modifier.fillMaxSize().background(scheme.surface)) {
        BeamTopBar("Settings", onBack = onDone) {
            // M3 top app bar actions are icon or text buttons, not filled ones.
            // White until it scans, then the accent, like every start button. The bar's own 4 dp and the
            // button's 12 dp put the text on the 16 dp margin.
            TextButton(
                onClick = {
                    when {
                        !bluetoothOn -> snackbar.show("Bluetooth is off")
                        scanning -> vm.stopScan()
                        else -> vm.startScan(showAll)
                    }
                },
                colors = ButtonDefaults.textButtonColors(contentColor = if (scanning) scheme.primary else scheme.onSurface),
            ) {
                Icon(
                    if (scanning) Sym.Stop else Sym.Bluetooth, null,
                    Modifier.size(ButtonDefaults.IconSize),
                )
                Gap(ButtonDefaults.IconSpacing)
                Text(if (scanning) "Stop scan" else "Scan")
            }
        }
        val lampsPane: @Composable ColumnScope.() -> Unit = {
            PaneTitle("Lamps")
            // ---------------------------------------------------------------- layout
            SectionHeader("Grid layout", top = Space.S)
            val grids = listOf(1 to 2, 2 to 2, 1 to 4)
            BeamSegmented(
                options = grids.map { (r, c) -> "${r}x$c" } + "Custom",
                selected = if (custom) grids.size else grids.indexOf(cfg.rows to cfg.cols),
            ) { i ->
                if (i == grids.size) {
                    custom = true
                } else {
                    custom = false
                    vm.c.setGrid(grids[i].first, grids[i].second)
                }
            }
            if (custom) {
                // One row per number (side by side did not fit a phone: the buttons were squeezed away).
                VGap(Space.S)
                Stepper("Rows", cfg.rows) { vm.c.setGrid(it, cfg.cols) }
                Stepper("Columns", cfg.cols) { vm.c.setGrid(cfg.rows, it) }
            }

            // ---------------------------------------------------------------- mapping
            SectionHeader("Grid mapping")
            SupportingText(
                "Tap a slot to pick it, then tap a device below to assign it. " +
                    "Lights the wrong way round? Hold a slot and drag it onto another to swap. " +
                    "Hold it without dragging to rename it.",
                Modifier.padding(bottom = Space.M),
            )
            val bounds = remember { mutableStateMapOf<Int, Rect>() }
            var dragFrom by remember { mutableStateOf<Int?>(null) }
            var dragOffset by remember { mutableStateOf(Offset.Zero) }
            fun dropTarget(): Int? {
                val from = dragFrom ?: return null
                val center = bounds[from]?.center?.plus(dragOffset) ?: return null
                return bounds.entries.firstOrNull { (i, b) -> i != from && b.contains(center) }?.key
            }
            val hover = dropTarget()
            for (r in 0 until cfg.rows) {
                Row(Modifier.fillMaxWidth().padding(bottom = Space.Gutter), horizontalArrangement = Arrangement.spacedBy(Space.Gutter)) {
                    for (c in 0 until cfg.cols) {
                        val slot = cfg.slots.getOrNull(r * cfg.cols + c) ?: continue
                        val dragging = dragFrom == slot.index
                        MappingTile(
                            slot = slot,
                            deviceName = slot.mac?.let { cfg.deviceNames[it] },
                            link = slot.mac?.let { links[it]?.state },
                            targeted = target == slot.index || hover == slot.index,
                            compact = cfg.cols > 2,
                            blinkState = slot.mac?.let { identifying[it] },
                            modifier = Modifier
                                .weight(1f)
                                .onGloballyPositioned { bounds[slot.index] = it.boundsInRoot() }
                                .zIndex(if (dragging) 1f else 0f)
                                .graphicsLayer {
                                    if (dragging) {
                                        translationX = dragOffset.x
                                        translationY = dragOffset.y
                                        scaleX = 1.05f
                                        scaleY = 1.05f
                                        alpha = 0.9f
                                    }
                                }
                                .pointerInput(slot.index, slot.mac) {
                                    if (slot.mac == null) return@pointerInput
                                    detectDragGesturesAfterLongPress(
                                        onDragStart = {
                                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                            dragFrom = slot.index
                                            dragOffset = Offset.Zero
                                        },
                                        onDrag = { ch, amount -> ch.consume(); dragOffset += amount },
                                        onDragEnd = {
                                            val to = dropTarget()
                                            if (to != null) {
                                                vm.c.swap(slot.index, to)
                                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                            } else if (dragOffset.getDistance() < viewConfiguration.touchSlop) {
                                                // The finger only trembled: that is a hold too (see onClick), so rename.
                                                edit(slot)
                                            }
                                            dragFrom = null
                                            dragOffset = Offset.Zero
                                        },
                                        onDragCancel = { dragFrom = null; dragOffset = Offset.Zero },
                                    )
                                },
                            onClick = {
                                // Letting go after a hold without any movement also arrives here: rename,
                                // as on the main screen.
                                if (dragging) onEdit(slot)
                                else target = if (target == slot.index) null else slot.index
                            },
                            onEdit = { onEdit(slot) },
                        )
                    }
                }
            }
            hint?.let { Text(it, style = type.bodyMedium, color = scheme.primary) }

            // ---------------------------------------------------------------- devices
            SectionHeader("Nearby Bluetooth devices") {
                Text("Show all", style = type.labelLarge, color = scheme.onSurfaceVariant)
                Gap(Space.S)
                Switch(colors = accentSwitchColors(), checked = showAll, onCheckedChange = { showAll = it })
            }
            if (results.size > 1) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) { SupportingText("New devices are added at the bottom.") }
                    TextButton(onClick = { vm.sortBySignal() }, modifier = Modifier.textOnEndEdge()) { Text("Sort by signal") }
                }
                VGap(Space.S)
            }
            if (!bluetoothOn || results.isEmpty()) {
                Text(
                    if (!bluetoothOn) "Bluetooth is off. Turn it on to find your lights."
                    else if (scanning) "Searching… make sure the lights are powered."
                    else if (!showHints()) "No devices found."
                    else "No devices found. Tap Scan, or turn on \"Show all\" if your lights don't advertise a known lamp service (FF01 / FFD5).",
                    Modifier.padding(bottom = if (results.isEmpty()) 0.dp else Space.M),
                    style = type.bodyMedium, color = scheme.onSurfaceVariant,
                )
            }
            // The status or Assign button takes the same width on every card, so Blink is in the same place too.
            val targetName = target?.let { cfg.slots.getOrNull(it)?.name }
            val assignLabel = if (targetName != null) "Assign to $targetName" else "Assign"
            val anyFree = results.any { d -> cfg.slots.none { it.mac == d.mac } }
            val measurer = rememberTextMeasurer()
            val lastWidth = with(LocalDensity.current) {
                fun width(text: String) = measurer.measure(text, type.labelLarge, maxLines = 1).size.width.toDp()
                maxOf(
                    width("Connecting…") + STATUS_DOT + Space.S,
                    if (anyFree) width(assignLabel) + ASSIGN_PADDING * 2 else 0.dp,
                ).coerceAtMost(168.dp) // a long lamp name: that button alone gets wider
            }
            results.forEach { d -> key(d.mac) {
                val slot = cfg.slots.firstOrNull { it.mac == d.mac }
                val state = d.mac.let { links[it]?.state }
                val isMax = links[d.mac]?.isMax == true || d.mac in cfg.maxMacs
                val isKingto = d.kingto || links[d.mac]?.kind == LampKind.KINGTO
                GroupCard(Modifier.padding(bottom = Space.Gutter)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Sym.Bluetooth, null, tint = scheme.onSurfaceVariant)
                        Gap(Space.M)
                        Column(Modifier.weight(1f)) {
                            // Full name, wraps instead of being cut: lamps often differ only at the end.
                            Text(d.name ?: "Unknown device", style = type.titleMedium, color = scheme.onSurface)
                            Text(
                                buildString {
                                    append(d.mac); append(" · ${d.rssi} dBm")
                                    if (isMax) append(" · MAX")
                                    if (isKingto) append(" · KINGTO (experimental)")
                                    if (links[d.mac]?.pinAccepted == true) append(" · PIN OK")
                                    if (slot != null) append(" · ${slot.name}")
                                },
                                style = type.bodySmall, color = scheme.onSurfaceVariant,
                            )
                        }
                    }
                    VGap(Space.M)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (d.advertisesService) {
                            Box(
                                Modifier.clip(MaterialTheme.shapes.extraSmall).background(scheme.primaryContainer)
                                    .padding(horizontal = Space.S, vertical = Space.XS),
                            ) { Text("Lamp", style = type.labelMedium, color = scheme.onPrimaryContainer) }
                        }
                        if (isKingto && slot != null) {
                            Gap(8.dp)
                            val rejected = links[d.mac]?.pinRejected == true
                            OutlinedButton(
                                onClick = { pinFor = d.mac },
                                border = BorderStroke(1.dp, if (rejected) H4.Red else MaterialTheme.colorScheme.outline),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = if (rejected) H4.Red else H4.Text),
                                contentPadding = PaddingValues(horizontal = 12.dp),
                            ) { Text(if (rejected) "PIN wrong" else "PIN", maxLines = 1) }
                        }
                        Spacer(Modifier.weight(1f))
                        BlinkButton(identifying[d.mac]) { vm.c.identify(d.mac) }
                        Gap(8.dp)
                        Box(Modifier.widthIn(min = lastWidth), contentAlignment = Alignment.CenterEnd) {
                            when {
                                slot != null && state == LinkState.READY -> LinkStatus("Connected", H4.Green)
                                slot != null -> LinkStatus("Connecting…", H4.Warn, H4.WarnText)
                                else -> RunButton(
                                    running = false,
                                    onClick = { assign(d.mac, d.name) },
                                    contentPadding = PaddingValues(horizontal = ASSIGN_PADDING),
                                ) { Text(assignLabel, maxLines = 1) }
                            }
                        }
                    }
                }
            } }
        }
        val appPane: @Composable ColumnScope.() -> Unit = {
            PaneTitle("Appearance")
            // ---------------------------------------------------------------- look
            SectionHeader("Theme", top = Space.S)
            SupportingText("System follows the dark mode of this phone.", Modifier.padding(bottom = Space.M))
            BeamSegmented(
                ThemeMode.entries.map { displayName(it.name) },
                selected = cfg.theme.ordinal,
            ) { vm.c.setTheme(ThemeMode.entries[it]) }
            AccentColorSetting(current = cfg.accent, onPick = { vm.c.setAccent(it) }, editing = accentEditing)

            // ---------------------------------------------------------------- advanced
            PaneTitle("Advanced", top = Space.XXL)
            SectionHeader("Strobe \"off\" level", top = Space.S)
            SupportingText(
                "The original app never sends brightness 0. If your lights don't go dark during strobes, try 0x01.",
                Modifier.padding(bottom = Space.M),
            )
            BeamSegmented(listOf("0x00 (off)", "0x01 (min)"), selected = cfg.offByte.coerceIn(0, 1)) { vm.c.setOffByte(it) }

            VGap(Space.XL)
            // Switching debug mode on shows the help texts above this row again; the scroll moves
            // with them so the switch stays under the finger instead of jumping away.
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Debug mode", style = type.titleSmall, color = scheme.onSurface)
                    SupportingText(
                        "Logs every Bluetooth frame. Adds a debug bar on the main screen with the log, " +
                            "a command console and a speed test.",
                        Modifier.padding(top = Space.XS),
                    )
                }
                Gap(Space.L)
                Switch(
                    colors = accentSwitchColors(), checked = cfg.debug, onCheckedChange = { debugAnchor = debugSwitchY; vm.c.setDebug(it) },
                    modifier = Modifier.onGloballyPositioned { c ->
                        // Not boundsInRoot: that is 0 once the texts push the switch below the screen.
                        val y = c.positionInRoot().y
                        debugAnchor?.let { before -> appScroll.dispatchRawDelta(y - before) }
                        debugAnchor = null
                        debugSwitchY = y
                    },
                )
            }
            if (cfg.debug) {
                // Straight to the Debug screen or its test sequence (report); only with debug mode on.
                VGap(Space.M)
                // Side by side where both labels fit, else below each other. No weight: equal halves cut the labels.
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.S)) {
                    BeamOutlinedButton(onClick = { onOpenDebug(DebugTab.LOG) }, contentPadding = ButtonDefaults.ButtonWithIconContentPadding) {
                        Icon(Sym.BugReport, null, Modifier.size(ButtonDefaults.IconSize))
                        Gap(ButtonDefaults.IconSpacing)
                        Text("Debug screen", maxLines = 1)
                    }
                    BeamOutlinedButton(onClick = { onOpenDebug(DebugTab.TEST) }, contentPadding = ButtonDefaults.ButtonWithIconContentPadding) {
                        Icon(Sym.PlayArrow, null, Modifier.size(ButtonDefaults.IconSize))
                        Gap(ButtonDefaults.IconSpacing)
                        Text("Test sequence", maxLines = 1)
                    }
                }
            }

            if (updates != null) {
                // positionInParent: the place in the page, whatever is scrolled.
                Column(Modifier.onGloballyPositioned { updatesY = it.positionInParent().y }) {
                    PaneTitle("Updates", top = Space.XXL)
                    updates()
                }
            }

            // No Done button: the top bar back arrow and system back leave Settings (M3).
            VGap(Space.XXL)
            // Version and a Source line in the same style; tapping either opens the repository.
            val uri = LocalUriHandler.current
            Column(
                Modifier.align(Alignment.CenterHorizontally).padding(top = Space.M)
                    .clip(MaterialTheme.shapes.small)
                    .clickable(onClickLabel = "Open the source code") { uri.openUri(SOURCE_URL) }
                    .padding(horizontal = Space.M, vertical = Space.S),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    "${com.h4control.BuildConfig.APP_NAME} v${com.h4control.BuildConfig.VERSION_NAME} (build ${com.h4control.BuildConfig.VERSION_CODE})",
                    style = type.labelMedium, color = scheme.onSurfaceVariant,
                )
                Text("Source", style = type.labelMedium, color = scheme.onSurfaceVariant)
            }
            VGap(Space.XL)
        }
        BoxWithConstraints(Modifier.fillMaxSize()) {
            if (twoPane) {
                // Landscape: M3 two-pane layout. Lamps (grid, mapping, devices) on the left, app settings
                // on the right; each pane scrolls on its own.
                Row(Modifier.fillMaxSize().padding(horizontal = Space.Screen), horizontalArrangement = Arrangement.spacedBy(Space.XL)) {
                    Column(Modifier.weight(1.2f).fillMaxHeight().verticalScroll(lampsScroll), content = lampsPane)
                    // Both panes look the same: plain surface, each scrolls on its own.
                    Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(appScroll)) {
                        appPane()
                    }
                }
                ScrollEdge(lampsScroll, appScroll)
            } else {
                Column(
                    Modifier.fillMaxSize().verticalScroll(appScroll).padding(horizontal = Space.Screen),
                ) {
                    lampsPane()
                    VGap(Space.XL)
                    appPane()
                }
                ScrollEdge(appScroll)
            }
        }
    }
}

/** Title of a settings pane / category (M3 title-large), above its title-small sections. */
@Composable
private fun PaneTitle(text: String, top: Dp = Space.S) {
    Text(
        text,
        style = MaterialTheme.typography.titleLarge,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.padding(top = top, bottom = Space.S),
    )
}

@Composable
private fun Stepper(label: String, value: Int, onChange: (Int) -> Unit) {
    // Label left, [-] value [+] right: the same stepper as "Flashes per burst" on the Effects tab.
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            label, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        BeamStepper(
            "$value", value > 1, value < MAX_DIM, { onChange(value - 1) }, { onChange(value + 1) },
            decDescription = "Fewer ${label.lowercase()}", incDescription = "More ${label.lowercase()}",
        )
    }
}

@Composable
internal fun BlinkButton(state: String?, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        enabled = state == null,
        border = BorderStroke(1.dp, if (state != null) H4.AccentFill else MaterialTheme.colorScheme.outline),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = H4.Text, disabledContentColor = H4.Accent),
        contentPadding = PaddingValues(horizontal = 14.dp),
    ) {
        Text(
            when (state) {
                "connecting" -> "Connecting…"
                "blinking" -> "Blinking…"
                "failed" -> "No answer"
                else -> "Blink"
            },
            maxLines = 1,
        )
    }
}

/** Link state of an assigned lamp: a dot and plain text, so it does not look like the button next to it. */
@Composable
private fun LinkStatus(text: String, color: Color, textColor: Color = color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Dot(color, STATUS_DOT)
        Gap(Space.S)
        Text(text, color = textColor, style = MaterialTheme.typography.labelLarge, maxLines = 1)
    }
}

private val STATUS_DOT = 9.dp
private val ASSIGN_PADDING = 24.dp

/** The public repository (main branch), opened from the version line at the bottom of Settings. */
private const val SOURCE_URL = "https://github.com/dev-mindz/PHYPLUS-light-controller"

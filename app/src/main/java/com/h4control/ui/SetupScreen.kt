package com.h4control.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.h4control.ble.DEFAULT_KINGTO_PIN
import com.h4control.ble.LampKind
import com.h4control.ble.LinkState
import com.h4control.data.MAX_DIM
import com.h4control.data.Slot

@Composable
fun SetupScreen(vm: MainViewModel, focusSlot: Int?, onDone: () -> Unit, onEdit: (Slot) -> Unit) {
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

    LaunchedEffect(showAll) { vm.startScan(showAll) }
    DisposableEffect(Unit) { onDispose { vm.stopScan() } }
    BackHandler(onBack = onDone)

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

    val scheme = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    Column(Modifier.fillMaxSize().background(scheme.surface)) {
        BeamTopBar("Settings", onBack = onDone) {
            // M3 top app bar actions are icon or text buttons, not filled ones.
            TextButton(onClick = { if (scanning) vm.stopScan() else vm.startScan(showAll) }) {
                Icon(
                    if (scanning) Sym.BluetoothSearching else Sym.Bluetooth, null,
                    Modifier.size(ButtonDefaults.IconSize),
                )
                Gap(ButtonDefaults.IconSpacing)
                Text(if (scanning) "Scanning…" else "Scan")
            }
            Gap(Space.S)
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
                    "Lights the wrong way round? Hold a slot and drag it onto another to swap.",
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
                                            dropTarget()?.let { to ->
                                                vm.c.swap(slot.index, to)
                                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                            }
                                            dragFrom = null
                                            dragOffset = Offset.Zero
                                        },
                                        onDragCancel = { dragFrom = null; dragOffset = Offset.Zero },
                                    )
                                },
                            onClick = { target = if (target == slot.index) null else slot.index },
                            onEdit = { onEdit(slot) },
                            onBlink = { slot.mac?.let { vm.c.identify(it) } },
                        )
                    }
                }
            }
            hint?.let { Text(it, style = type.bodyMedium, color = scheme.primary) }

            // ---------------------------------------------------------------- devices
            SectionHeader("Nearby Bluetooth devices") {
                Text("Show all", style = type.labelLarge, color = scheme.onSurfaceVariant)
                Gap(Space.S)
                Switch(checked = showAll, onCheckedChange = { showAll = it })
            }
            if (results.size > 1) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) { SupportingText("New devices are added at the bottom.") }
                    TextButton(onClick = { vm.sortBySignal() }) { Text("Sort by signal") }
                }
                VGap(Space.S)
            }
            if (results.isEmpty()) {
                Text(
                    if (scanning) "Searching… make sure the lights are powered."
                    else if (!showHints()) "No devices found."
                    else "No devices found. Tap Scan, or turn on \"Show all\" if your lights don't advertise a known lamp service (FF01 / FFD5).",
                    style = type.bodyMedium, color = scheme.onSurfaceVariant,
                )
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
                        if (slot != null) {
                            Dot(if (state == LinkState.READY) H4.Green else H4.Warn)
                            Gap(Space.S)
                        }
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
                        when {
                            slot != null && state == LinkState.READY -> Badge("Connected", H4.Green)
                            slot != null -> Badge("Connecting…", H4.Warn)
                            else -> FilledTonalButton(onClick = { assign(d.mac, d.name) }) {
                                val tName = target?.let { cfg.slots.getOrNull(it)?.name }
                                Text(if (tName != null) "Assign to $tName" else "Assign", maxLines = 1)
                            }
                        }
                    }
                }
            } }
            pinFor?.let { mac ->
                KingtoPinDialog(
                    current = cfg.kingtoPins[mac],
                    rejected = links[mac]?.pinRejected == true,
                    onSave = { vm.c.setKingtoPin(mac, it); pinFor = null },
                    onDismiss = { pinFor = null },
                )
            }

        }
        val appPane: @Composable ColumnScope.() -> Unit = {
            PaneTitle("Appearance")
            // ---------------------------------------------------------------- look
            AccentColorSetting(current = cfg.accent, onPick = { vm.c.setAccent(it) }, top = Space.S)

            // ---------------------------------------------------------------- advanced
            PaneTitle("Advanced", top = Space.XXL)
            SectionHeader("Strobe \"off\" level", top = Space.S)
            SupportingText(
                "The original app never sends brightness 0. If your lights don't go dark during strobes, try 0x01.",
                Modifier.padding(bottom = Space.M),
            )
            BeamSegmented(listOf("0x00 (off)", "0x01 (min)"), selected = cfg.offByte.coerceIn(0, 1)) { vm.c.setOffByte(it) }

            VGap(Space.XL)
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
                    checked = cfg.debug, onCheckedChange = { vm.c.setDebug(it) },
                )
            }

            // No Done button: the top bar back arrow and system back leave Settings (M3).
            VGap(Space.XXL)
            Text(
                "${com.h4control.BuildConfig.APP_NAME} v${com.h4control.BuildConfig.VERSION_NAME} (build ${com.h4control.BuildConfig.VERSION_CODE})",
                style = type.labelMedium, color = scheme.onSurfaceVariant,
                modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = Space.M),
            )
            VGap(Space.XL)
        }
        BoxWithConstraints(Modifier.fillMaxSize()) {
            if (maxWidth > maxHeight && maxWidth >= 600.dp) {
                // Landscape: M3 two-pane layout. Lamps (grid, mapping, devices) on the left, app settings
                // on the right; each pane scrolls on its own.
                Row(Modifier.fillMaxSize().padding(horizontal = Space.XL), horizontalArrangement = Arrangement.spacedBy(Space.XL)) {
                    Column(Modifier.weight(1.2f).fillMaxHeight().verticalScroll(rememberScrollState()), content = lampsPane)
                    // Both panes look the same: plain surface, each scrolls on its own.
                    Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState())) {
                        appPane()
                    }
                }
            } else {
                Column(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = Space.Screen),
                ) {
                    lampsPane()
                    VGap(Space.XL)
                    appPane()
                }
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
    // Colours are explicit: this screen has no Surface around it, so the default content colour
    // was black on black (the - / + were invisible).
    val scheme = MaterialTheme.colorScheme
    val colors = IconButtonDefaults.outlinedIconButtonColors(contentColor = scheme.onSurface)
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyLarge, color = scheme.onSurface, modifier = Modifier.weight(1f))
        OutlinedIconButton(
            onClick = { onChange(value - 1) }, enabled = value > 1, colors = colors,
            border = BorderStroke(1.dp, if (value > 1) scheme.outline else scheme.outline.copy(alpha = 0.38f)),
        ) {
            Icon(Sym.Remove, "Fewer ${label.lowercase()}")
        }
        Text(
            "$value", style = MaterialTheme.typography.titleLarge, color = H4.Accent,
            textAlign = TextAlign.Center, modifier = Modifier.width(40.dp),
        )
        OutlinedIconButton(
            onClick = { onChange(value + 1) }, enabled = value < MAX_DIM, colors = colors,
            border = BorderStroke(1.dp, if (value < MAX_DIM) scheme.outline else scheme.outline.copy(alpha = 0.38f)),
        ) {
            Icon(Sym.Add, "More ${label.lowercase()}")
        }
    }
}

@Composable
private fun BlinkButton(state: String?, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        enabled = state == null,
        border = BorderStroke(1.dp, if (state != null) H4.Accent else MaterialTheme.colorScheme.outline),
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

@Composable
private fun Badge(text: String, color: Color) {
    Box(
        Modifier.clip(CircleShape).background(color.copy(alpha = 0.15f))
            .padding(horizontal = Space.L, vertical = Space.S + 2.dp),
    ) { Text(text, color = color, style = MaterialTheme.typography.labelLarge) }
}

@Composable
private fun MappingTile(
    slot: Slot,
    deviceName: String?,
    link: LinkState?,
    targeted: Boolean,
    compact: Boolean,
    blinkState: String?,
    modifier: Modifier,
    onClick: () -> Unit,
    onEdit: () -> Unit,
    onBlink: () -> Unit,
) {
    val h = if (compact) 64.dp else 80.dp
    if (slot.mac == null) {
        Row(
            modifier
                .height(h)
                .clip(RoundedCornerShape(Corner.L))
                .background(if (targeted) H4.Accent.copy(alpha = 0.08f) else Color.Transparent)
                .drawBehind {
                    drawRoundRect(
                        color = if (targeted) H4.Accent else H4.Muted.copy(alpha = 0.6f),
                        cornerRadius = CornerRadius(Corner.L.toPx()),
                        style = Stroke(width = 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f))),
                    )
                }
                .clickable(onClick = onClick)
                .padding(start = Space.L),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                // One line, cut in the middle: device names like "KLightPlus117A2B" are one long word
                // and lamps often differ only at the end. The full name is in the rename dialog.
                Text(slot.name, style = if (compact) MaterialTheme.typography.titleSmall else MaterialTheme.typography.titleMedium,
                    color = H4.Text, maxLines = 1, overflow = TextOverflow.MiddleEllipsis)
                Text(if (targeted) "Pick a device below" else "Tap to assign", color = if (targeted) H4.Accent else H4.Muted,
                    style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            IconButton(onClick = onEdit) { Icon(Sym.Edit, "Rename", tint = H4.Muted) }
        }
    } else {
        Row(
            modifier
                .height(h)
                .card(fill = if (targeted) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh)
                .clickable(onClick = onClick)
                .padding(start = Space.L, end = Space.XS),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Dot(when (link) {
                LinkState.READY -> H4.Green
                LinkState.CONNECTING -> H4.Warn
                else -> H4.Red
            })
            Gap(Space.M)
            Column(Modifier.weight(1f)) {
                // One line, cut in the middle: device names like "KLightPlus117A2B" are one long word
                // and lamps often differ only at the end. The full name is in the rename dialog.
                Text(slot.name, style = if (compact) MaterialTheme.typography.titleSmall else MaterialTheme.typography.titleMedium,
                    color = H4.Text, maxLines = 1, overflow = TextOverflow.MiddleEllipsis)
                Text(
                    when (blinkState) {
                        "connecting" -> "connecting…"
                        "blinking" -> "blinking…"
                        "failed" -> "blink failed"
                        else -> deviceName ?: ("…" + slot.mac!!.takeLast(5))
                    },
                    color = if (blinkState != null) H4.Accent else H4.Muted, style = MaterialTheme.typography.labelSmall,
                    maxLines = 1, overflow = TextOverflow.MiddleEllipsis,
                )
            }
            // No lamp / blink icon here (Thomas): the list is obviously lamps and the name needs the room.
            // Blink stays in the lamp's edit dialog.
            IconButton(onClick = onEdit) {
                Icon(Sym.Edit, "Edit", tint = H4.Muted, modifier = Modifier.size(20.dp))
            }
        }
    }
}

/** Rename / reassign / unassign one light. Used from the main grid (long-press) and setup. */
@Composable
fun TileEditDialog(
    slot: Slot,
    deviceName: String?,
    blinkState: String?,
    onBlink: () -> Unit,
    onRename: (String?) -> Unit,
    onReassign: () -> Unit,
    onUnassign: () -> Unit,
    onDismiss: () -> Unit,
) {
    // Starts with the current name, so it can be edited instead of retyped.
    var name by remember(slot.index) { mutableStateOf(slot.name) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Light: ${slot.name}") },
        text = {
            Column {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(24) },
                    label = { Text("Name") },
                    singleLine = true,
                )
                Spacer(Modifier.height(10.dp))
                if (slot.mac == null) {
                    Text("No device assigned", style = MaterialTheme.typography.bodyMedium, color = H4.Muted)
                } else {
                    Text("Device: ${deviceName ?: "(name unknown)"}", style = MaterialTheme.typography.bodyLarge)
                    Text(slot.mac, style = MaterialTheme.typography.bodySmall, color = H4.Muted)
                    Spacer(Modifier.height(8.dp))
                    BlinkButton(blinkState, onBlink)
                }
                Row(Modifier.padding(top = 8.dp)) {
                    TextButton(onClick = onReassign) { Text(if (slot.mac == null) "Assign device" else "Reassign") }
                    if (slot.mac != null) TextButton(onClick = onUnassign) { Text("Unassign", color = H4.Red) }
                }
            }
        },
        confirmButton = {
            // Unchanged default name stays a default (it follows the grid position); blank = default.
            TextButton(onClick = {
                onRename(name.trim().takeUnless { it.isBlank() || (!slot.customName && it == slot.name) })
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** Enter the 4-digit code of a Kingto lamp that was locked (e.g. with the LightsUp or DRIVELIGHT app). */
@Composable
private fun KingtoPinDialog(
    current: String?,
    rejected: Boolean,
    onSave: (String?) -> Unit,
    onDismiss: () -> Unit,
) {
    var pin by remember { mutableStateOf(current ?: "") }
    val valid = pin.isEmpty() || (pin.length == 4 && pin.all { it.isDigit() })
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Lamp PIN") },
        text = {
            Column {
                Text(
                    "Kingto lamps can be locked with a 4-digit code. If yours is locked, enter its code here. " +
                        "Leave empty for the default code $DEFAULT_KINGTO_PIN.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                if (rejected) {
                    Spacer(Modifier.height(6.dp))
                    Text("The lamp rejected the current code.", color = H4.Red, style = MaterialTheme.typography.bodyMedium)
                }
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = pin,
                    onValueChange = { v -> pin = v.filter { it.isDigit() }.take(4) },
                    placeholder = { Text(DEFAULT_KINGTO_PIN) },
                    label = { Text("PIN (4 digits)") },
                    singleLine = true,
                    isError = !valid,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(pin.ifEmpty { null }) }, enabled = valid) {
                Text("Save & send")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

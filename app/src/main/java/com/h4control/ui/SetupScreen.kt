package com.h4control.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.zIndex
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Edit
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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

    Column(
        Modifier
            .fillMaxSize()
            .background(H4.Bg)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onDone) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = H4.Text)
            }
            Text("BLE & GRID SETUP", color = H4.Text, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.weight(1f))
            FilledTonalButton(onClick = { if (scanning) vm.stopScan() else vm.startScan(showAll) }) {
                Text(if (scanning) "ᛒ SCANNING" else "ᛒ SCAN", fontWeight = FontWeight.SemiBold)
            }
        }

        // ---------------------------------------------------------------- layout
        Spacer(Modifier.height(18.dp))
        SectionLabel("GRID LAYOUT")
        Spacer(Modifier.height(10.dp))
        val grids = listOf(1 to 2, 2 to 2, 1 to 4)
        Segmented(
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
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Stepper("Rows", cfg.rows) { vm.c.setGrid(it, cfg.cols) }
                Gap(20.dp)
                Stepper("Cols", cfg.cols) { vm.c.setGrid(cfg.rows, it) }
            }
        }

        // ---------------------------------------------------------------- mapping
        Spacer(Modifier.height(22.dp))
        SectionLabel("GRID MAPPING")
        Text(
            "Tap a slot to pick it, then tap a device below to assign it. " +
                "Lights the wrong way round? Hold a slot and drag it onto another to swap.",
            color = H4.Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp, bottom = 10.dp),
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
            Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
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
        hint?.let { Text(it, color = H4.Accent, fontSize = 13.sp) }

        // ---------------------------------------------------------------- devices
        Spacer(Modifier.height(18.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            SectionLabel("NEARBY BLE DEVICES")
            Spacer(Modifier.weight(1f))
            Text("Show all", color = H4.Muted, fontSize = 14.sp)
            Gap(10.dp)
            Switch(
                checked = showAll, onCheckedChange = { showAll = it },
            )
        }
        if (results.size > 1) {
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("New devices are added at the bottom.", color = H4.Muted, fontSize = 12.sp,
                    modifier = Modifier.weight(1f))
                TextButton(onClick = { vm.sortBySignal() }) { Text("SORT BY SIGNAL") }
            }
        }
        Spacer(Modifier.height(10.dp))
        if (results.isEmpty()) {
            Text(
                if (scanning) "Searching… make sure the lights are powered."
                else "No devices found. Tap SCAN, or enable \"Show all\" if your lights don't advertise a known lamp service (FF01 / FFD5).",
                color = H4.Muted, fontSize = 13.sp,
            )
        }
        results.forEach { d -> key(d.mac) {
            val slot = cfg.slots.firstOrNull { it.mac == d.mac }
            val state = d.mac.let { links[it]?.state }
            val isMax = links[d.mac]?.isMax == true || d.mac in cfg.maxMacs
            val isKingto = d.kingto || links[d.mac]?.kind == LampKind.KINGTO
            OutlinedCard(
                Modifier.fillMaxWidth().padding(bottom = 10.dp),
                colors = CardDefaults.outlinedCardColors(containerColor = H4.Surface),
                border = BorderStroke(1.dp, H4.Border),
            ) { Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("ᛒ", color = H4.Muted, fontSize = 22.sp)
                    Gap(12.dp)
                    if (slot != null) {
                        Dot(if (state == LinkState.READY) H4.Green else H4.Warn)
                        Gap(10.dp)
                    }
                    Column(Modifier.weight(1f)) {
                        // Full name, wraps instead of being cut: lamps often differ only at the end.
                        Text(d.name ?: "Unknown device", color = H4.Text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                        Text(
                            buildString {
                                append(d.mac); append(" · ${d.rssi} dBm")
                                if (isMax) append(" · MAX")
                                if (isKingto) append(" · KINGTO (experimental)")
                                if (links[d.mac]?.pinAccepted == true) append(" · PIN OK")
                                if (slot != null) append(" · ${slot.name}")
                            },
                            color = H4.Muted, fontSize = 11.sp,
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (d.advertisesService) {
                        Box(
                            Modifier.clip(RoundedCornerShape(4.dp)).background(H4.Accent)
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                        ) { Text("LAMP", color = H4.OnAccent, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                    }
                    if (isKingto && slot != null) {
                        Gap(8.dp)
                        val rejected = links[d.mac]?.pinRejected == true
                        OutlinedButton(
                            onClick = { pinFor = d.mac },
                            border = BorderStroke(1.dp, if (rejected) H4.Red else MaterialTheme.colorScheme.outline),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = if (rejected) H4.Red else H4.Text),
                            contentPadding = PaddingValues(horizontal = 12.dp),
                        ) { Text(if (rejected) "PIN WRONG" else "PIN", fontWeight = FontWeight.Bold, maxLines = 1) }
                    }
                    Spacer(Modifier.weight(1f))
                    BlinkButton(identifying[d.mac]) { vm.c.identify(d.mac) }
                    Gap(8.dp)
                    when {
                        slot != null && state == LinkState.READY -> Badge("Connected", H4.Green)
                        slot != null -> Badge("Connecting…", H4.Warn)
                        else -> FilledTonalButton(onClick = { assign(d.mac, d.name) }) {
                            val tName = target?.let { cfg.slots.getOrNull(it)?.name }
                            Text(if (tName != null) "Assign → $tName" else "Assign", maxLines = 1)
                        }
                    }
                }
            } }
        } }
        pinFor?.let { mac ->
            KingtoPinDialog(
                current = cfg.kingtoPins[mac],
                rejected = links[mac]?.pinRejected == true,
                onSave = { vm.c.setKingtoPin(mac, it); pinFor = null },
                onDismiss = { pinFor = null },
            )
        }

        // ---------------------------------------------------------------- look
        Spacer(Modifier.height(16.dp))
        AccentColorSetting(current = cfg.accent, onPick = { vm.c.setAccent(it) })

        // ---------------------------------------------------------------- advanced
        Spacer(Modifier.height(16.dp))
        SectionLabel("STROBE \"OFF\" LEVEL")
        Text(
            "The original app never sends brightness 0. If your lights don't go dark during strobes, try 0x01.",
            color = H4.Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp, bottom = 8.dp),
        )
        Segmented(listOf("0x00 (off)", "0x01 (min)"), selected = cfg.offByte.coerceIn(0, 1)) { vm.c.setOffByte(it) }

        Spacer(Modifier.height(16.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                SectionLabel("DEBUG MODE")
                Text(
                    "Logs every Bluetooth frame. Adds a DEBUG button on the main screen with the log, " +
                        "a command console and a speed test.",
                    color = H4.Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp),
                )
            }
            Gap(10.dp)
            Switch(
                checked = cfg.debug, onCheckedChange = { vm.c.setDebug(it) },
            )
        }

        Spacer(Modifier.height(24.dp))
        Button(
            onClick = onDone,
            modifier = Modifier.fillMaxWidth().height(60.dp),
        ) {
            Text("DONE", fontSize = 18.sp, fontWeight = FontWeight.Bold)
        }
        Text(
            "${com.h4control.BuildConfig.APP_NAME} v${com.h4control.BuildConfig.VERSION_NAME} (build ${com.h4control.BuildConfig.VERSION_CODE})",
            color = H4.Muted, fontSize = 12.sp,
            modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 12.dp),
        )
        Spacer(Modifier.height(24.dp))
    }
}

/** Material 3 single-choice segmented button row, full width. [selected] -1 = none. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Segmented(options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        options.forEachIndexed { i, label ->
            SegmentedButton(
                selected = i == selected,
                onClick = { onSelect(i) },
                shape = SegmentedButtonDefaults.itemShape(index = i, count = options.size),
                modifier = Modifier.height(48.dp),
                icon = {},
            ) { Text(label, fontSize = 15.sp, maxLines = 1) }
        }
    }
}

@Composable
private fun Stepper(label: String, value: Int, onChange: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = H4.Muted, fontSize = 14.sp)
        Gap(8.dp)
        listOf(-1, +1).forEachIndexed { i, delta ->
            if (i == 1) Text("$value", color = H4.Text, fontSize = 18.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 10.dp))
            val next = value + delta
            OutlinedIconButton(onClick = { onChange(next) }, enabled = next in 1..MAX_DIM) {
                Text(if (delta < 0) "−" else "+", fontSize = 20.sp)
            }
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
        Modifier.clip(RoundedCornerShape(50)).background(color.copy(alpha = 0.15f))
            .padding(horizontal = 14.dp, vertical = 8.dp),
    ) { Text(text, color = color, fontSize = 14.sp, fontWeight = FontWeight.SemiBold) }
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
                .clip(RoundedCornerShape(16.dp))
                .background(if (targeted) H4.Accent.copy(alpha = 0.08f) else Color.Transparent)
                .drawBehind {
                    drawRoundRect(
                        color = if (targeted) H4.Accent else H4.Muted.copy(alpha = 0.6f),
                        cornerRadius = CornerRadius(16.dp.toPx()),
                        style = Stroke(width = 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f))),
                    )
                }
                .clickable(onClick = onClick)
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(slot.name, color = H4.Text, fontSize = if (compact) 13.sp else 16.sp, fontWeight = FontWeight.SemiBold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(if (targeted) "Pick a device ↓" else "Tap to assign", color = if (targeted) H4.Accent else H4.Muted,
                    fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            IconButton(onClick = onEdit) { Icon(Icons.Filled.Edit, "Rename", tint = H4.Muted) }
        }
    } else {
        Row(
            modifier
                .height(h)
                .card(selected = targeted, borderColor = if (targeted) H4.Accent else H4.Border)
                .clickable(onClick = onClick)
                .padding(start = 12.dp, end = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Dot(when (link) {
                LinkState.READY -> H4.Green
                LinkState.CONNECTING -> H4.Warn
                else -> H4.Red
            })
            Gap(8.dp)
            Column(Modifier.weight(1f)) {
                Text(slot.name, color = H4.Text, fontSize = if (compact) 14.sp else 17.sp, fontWeight = FontWeight.SemiBold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    when (blinkState) {
                        "connecting" -> "connecting…"
                        "blinking" -> "blinking…"
                        "failed" -> "blink failed"
                        else -> deviceName ?: ("…" + slot.mac!!.takeLast(8))
                    },
                    color = if (blinkState != null) H4.Accent else H4.Muted, fontSize = 10.sp, lineHeight = 12.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            Box(
                Modifier.size(36.dp).clip(CircleShape).clickable(onClick = onBlink),
                contentAlignment = Alignment.Center,
            ) {
                HeadlightIcon(
                    tint = if (blinkState != null) H4.Accent else H4.Muted,
                    modifier = Modifier.width(22.dp).height(14.dp),
                )
            }
            Box(
                Modifier.size(36.dp).clip(CircleShape).clickable(onClick = onEdit),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Filled.Edit, "Edit", tint = H4.Muted, modifier = Modifier.size(20.dp)) }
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
    var name by remember(slot.index) { mutableStateOf(if (slot.customName) slot.name else "") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Light: ${slot.name}", color = H4.Text) },
        text = {
            Column {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(24) },
                    placeholder = { Text(slot.name) },
                    label = { Text("Name") },
                    singleLine = true,
                )
                Spacer(Modifier.height(10.dp))
                if (slot.mac == null) {
                    Text("No device assigned", color = H4.Muted, fontSize = 13.sp)
                } else {
                    Text("Device: ${deviceName ?: "(name unknown)"}", color = H4.Text, fontSize = 14.sp)
                    Text(slot.mac, color = H4.Muted, fontSize = 12.sp)
                    Spacer(Modifier.height(8.dp))
                    BlinkButton(blinkState, onBlink)
                }
                Row(Modifier.padding(top = 8.dp)) {
                    TextButton(onClick = onReassign) { Text(if (slot.mac == null) "ASSIGN DEVICE" else "REASSIGN") }
                    if (slot.mac != null) TextButton(onClick = onUnassign) { Text("UNASSIGN", color = H4.Red) }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onRename(name.ifBlank { null }) }) { Text("SAVE") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("CANCEL") } },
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
        title = { Text("Lamp PIN", color = H4.Text) },
        text = {
            Column {
                Text(
                    "Kingto lamps can be locked with a 4-digit code. If yours is locked, enter its code here. " +
                        "Leave empty for the default code $DEFAULT_KINGTO_PIN.",
                    color = H4.Muted, fontSize = 13.sp,
                )
                if (rejected) {
                    Spacer(Modifier.height(6.dp))
                    Text("The lamp rejected the current code.", color = H4.Red, fontSize = 13.sp)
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
                Text("SAVE & SEND")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("CANCEL") } },
    )
}

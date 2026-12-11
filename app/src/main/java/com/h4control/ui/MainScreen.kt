package com.h4control.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedIconToggleButton
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import android.widget.Toast
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.h4control.ble.LinkState
import com.h4control.data.Slot
import com.h4control.effects.PreviewFrame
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
    onStartMusic: (com.h4control.audio.MusicInput.Source) -> Unit = {},
) {
    val cfg by vm.config.collectAsStateWithLifecycle()
    val live by vm.live.collectAsStateWithLifecycle()
    val links by vm.links.collectAsStateWithLifecycle()
    val running by vm.running.collectAsStateWithLifecycle()
    val runningTitle by vm.runningTitle.collectAsStateWithLifecycle()
    val preview by vm.preview.collectAsStateWithLifecycle()
    val selection by vm.selection.collectAsStateWithLifecycle()
    val locked by vm.locked.collectAsStateWithLifecycle()

    val selected = selection?.filter { it < cfg.slots.size }?.toSet() ?: cfg.slots.indices.toSet()
    fun stateOf(i: Int) = live[i] ?: cfg.slots[i].state
    val focus = selected.minOrNull() ?: 0
    val focusState = if (cfg.slots.isNotEmpty()) stateOf(focus) else com.h4control.data.SlotState()
    val controlsEnabled = !locked
    val haptics = LocalHapticFeedback.current
    val context = LocalContext.current
    val padMode by vm.padMode.collectAsStateWithLifecycle()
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
            Toast.makeText(context, "Hold 3 seconds to lock / unlock", Toast.LENGTH_SHORT).show()
        },
    )

    val assigned = cfg.slots.count { it.mac != null }
    val ready = cfg.slots.count { s -> s.mac != null && links[s.mac]?.state == LinkState.READY }

    Box(
        Modifier
            .fillMaxSize()
            .background(H4.Bg)
            // Panic reset: double-tap any empty space.
            .pointerInput(Unit) { detectTapGestures(onDoubleTap = { onPanic() }) },
    ) {
        Column(Modifier.fillMaxSize()) {
            // ---------------------------------------------------------- top bar
            Row(
                Modifier.fillMaxWidth().padding(start = 20.dp, end = 16.dp, top = 12.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(com.h4control.BuildConfig.APP_NAME.uppercase(), color = H4.Text, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                Gap(10.dp)
                PowerButton(cfg.powerOn) { vm.togglePower() }
                Spacer(Modifier.weight(1f))

                val ok = assigned > 0 && ready == assigned
                val pillColor = when {
                    assigned == 0 -> H4.Muted
                    ok -> H4.Green
                    else -> H4.Warn
                }
                AssistChip(
                    onClick = { onOpenSetup(null) },
                    label = {
                        Text(
                            if (assigned == 0) "SET UP · SCAN" else "🔗 $ready/$assigned · SCAN",
                            fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                        )
                    },
                    leadingIcon = { Dot(pillColor, 8.dp) },
                    shape = CircleShape,
                    colors = AssistChipDefaults.assistChipColors(labelColor = pillColor),
                    border = BorderStroke(1.dp, pillColor.copy(alpha = 0.5f)),
                )
            }
            HorizontalDivider(color = H4.Border)
            banner()
            if (cfg.debug) {
                Row(
                    Modifier.fillMaxWidth().background(H4.Red.copy(alpha = 0.12f)).clickable(onClick = onOpenDebug)
                        .padding(horizontal = 20.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Dot(H4.Red, 8.dp)
                    Gap(8.dp)
                    Text("DEBUG MODE · logging Bluetooth", color = H4.Red, fontSize = 13.sp, modifier = Modifier.weight(1f))
                    Text("OPEN LOG ›", color = H4.Red, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
            }

            Column(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
                // ------------------------------------------------------ current state
                Spacer(Modifier.height(12.dp))
                CurrentCard(
                    title = when {
                        running != null -> "${runningTitle ?: running!!.title} · ${kelvinOf(focusState.color)}K"
                        !cfg.powerOn -> "LIGHTS OFF"
                        else -> "${colorLabel(focusState.color)} · ${focusState.brightness.roundToInt()}%"
                    },
                    label = if (running != null) "EFFECT RUNNING:" else "CURRENT:",
                    tint = lampColor(focusState.color),
                    level = if (cfg.powerOn) focusState.brightness / 100f else 0f,
                )

                // ------------------------------------------------------ spatial grid
                Box(Modifier.fillMaxWidth().weight(1f).heightIn(min = 120.dp).padding(vertical = 10.dp)) {
                    LightGrid(
                        cfg.rows, cfg.cols, cfg.slots,
                        stateOf = ::stateOf,
                        preview = if (running != null || padMode) preview else emptyMap(),
                        powerOn = cfg.powerOn,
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
                                .size(52.dp)
                                .clip(CircleShape)
                                .background(H4.Surface2)
                                .border(1.dp, if (locked) H4.Accent else H4.Border, CircleShape)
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
                                Icons.Filled.Lock, "Lock controls",
                                tint = if (locked) H4.Accent else H4.Muted, modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                }

                // ------------------------------------------------------ selection + lock status
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val all = selected.size == cfg.slots.size
                    FilterChip(
                        selected = all,
                        onClick = { vm.selectAll() },
                        enabled = controlsEnabled,
                        label = { Text("SELECT ALL", fontSize = 13.sp) },
                        leadingIcon = if (all) {
                            { Icon(Icons.Filled.Check, null, modifier = Modifier.size(FilterChipDefaults.IconSize)) }
                        } else null,
                        shape = CircleShape,
                    )
                    Gap(10.dp)
                    Text("${selected.size}/${cfg.slots.size}", color = H4.Muted, fontSize = 13.sp)
                    Spacer(Modifier.weight(1f))
                    Row(
                        Modifier.clip(RoundedCornerShape(8.dp)).then(lockGesture).padding(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (lockProgress > 0f) {
                            val left = kotlin.math.ceil(3f - lockProgress * 3f).toInt().coerceAtLeast(0)
                            Text(
                                if (lockProgress >= 1f) "✓ RELEASE" else "${if (locked) "UNLOCKING" else "LOCKING"}… ${left}s",
                                color = H4.Accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                            )
                        } else if (locked) {
                            Icon(Icons.Filled.Lock, null, tint = H4.Accent, modifier = Modifier.size(14.dp))
                            Gap(6.dp)
                            Text("LOCKED · HOLD 3S", color = H4.Accent, fontSize = 13.sp)
                        } else {
                            Dot(if (cfg.powerOn) H4.Green else H4.Red)
                            Gap(8.dp)
                            Text(
                                "${if (cfg.powerOn) "ON" else "OFF"} · HOLD 3S TO LOCK",
                                color = H4.Muted, fontSize = 12.sp, maxLines = 1,
                            )
                        }
                    }
                }

                // ------------------------------------------------------ colour temperature
                Spacer(Modifier.height(12.dp))
                SectionLabel("COLOR TEMPERATURE (HOLD TO SLIDE)")
                Spacer(Modifier.height(8.dp))
                ColorTempControl(
                    value = focusState.color,
                    enabled = controlsEnabled,
                    onChange = { v, final -> vm.setColor(v, final) },
                )

                // ------------------------------------------------------ user presets
                Spacer(Modifier.height(12.dp))
                SectionLabel("PRESETS (HOLD TO SAVE)")
                Spacer(Modifier.height(8.dp))
                PresetRow(
                    presets = cfg.presets,
                    current = cfg.slots.associate { it.index to stateOf(it.index) },
                    enabled = controlsEnabled,
                    effectLabel = { p -> vm.c.presetLabel(p, cfg) },
                    // Reads running / live / config, so it updates when any of them changes.
                    isActive = { p -> running.let { vm.c.presetActive(p) } },
                    onApply = { n ->
                        if (cfg.presets.getOrNull(n) == null) {
                            Toast.makeText(context, "Empty. Hold to save the current state as P${n + 1}", Toast.LENGTH_SHORT).show()
                        } else {
                            val r = vm.c.applyPreset(n)
                            r.startMusic?.let(onStartMusic)
                            r.message?.let { Toast.makeText(context, it, Toast.LENGTH_LONG).show() }
                        }
                    },
                    onSave = { n -> vm.c.savePreset(n) },
                )

                // ------------------------------------------------------ brightness
                Spacer(Modifier.height(12.dp))
                SectionLabel("BRIGHTNESS (HOLD TO SLIDE)")
                Spacer(Modifier.height(8.dp))
                BrightnessControl(
                    value = focusState.brightness,
                    tint = lampColor(focusState.color),
                    enabled = controlsEnabled,
                    onChange = { v, final -> vm.setBrightness(v, final) },
                )
                Text(
                    "Tap preset · Hold to slide · Double-tap = panic reset",
                    color = H4.Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp),
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )

                // ------------------------------------------------------ effects anchor
                Spacer(Modifier.height(10.dp))
                val eff = running
                val scheme = MaterialTheme.colorScheme
                FilledTonalButton(
                    onClick = onOpenEffects,
                    enabled = controlsEnabled || eff != null,
                    modifier = Modifier.fillMaxWidth().padding(bottom = 14.dp).height(60.dp),
                    shape = MaterialTheme.shapes.large,
                    colors = if (eff != null) {
                        ButtonDefaults.filledTonalButtonColors(
                            containerColor = scheme.errorContainer, contentColor = scheme.onErrorContainer,
                        )
                    } else {
                        ButtonDefaults.filledTonalButtonColors(
                            containerColor = scheme.surfaceContainerHigh, contentColor = scheme.onSurface,
                        )
                    },
                    border = BorderStroke(1.dp, if (eff != null) H4.Red else H4.Border),
                ) {
                    Text("⚡", color = H4.Accent, fontSize = 22.sp)
                    Gap(10.dp)
                    Text(
                        if (eff != null) "${runningTitle ?: eff.title} RUNNING · OPEN" else "EFFECTS & STROBE  ▲",
                        fontSize = 17.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun PowerButton(on: Boolean, onClick: () -> Unit) {
    OutlinedIconToggleButton(
        checked = on,
        onCheckedChange = { onClick() },
        modifier = Modifier.size(40.dp).semantics { contentDescription = if (on) "Lights on" else "Lights off" },
        colors = IconButtonDefaults.outlinedIconToggleButtonColors(checkedContainerColor = H4.Green.copy(alpha = 0.15f)),
        border = BorderStroke(1.dp, if (on) H4.Green else H4.Border),
    ) {
        PowerIcon(if (on) H4.Green else H4.Muted, Modifier.size(18.dp))
    }
}

@Composable
fun LightGrid(
    rows: Int,
    cols: Int,
    slots: List<Slot>,
    stateOf: (Int) -> com.h4control.data.SlotState,
    preview: Map<Int, PreviewFrame>,
    powerOn: Boolean,
    linkOf: (String?) -> LinkState?,
    selected: Set<Int>,
    enabled: Boolean,
    onTap: (Int) -> Unit,
    onLongPress: (Slot) -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val gap = 10.dp
        val tileW = (maxWidth - gap * (cols - 1)) / cols
        // Fill the free height, but never taller than 1.4x the tile width.
        val tileH = ((maxHeight - gap * (rows - 1)) / rows).coerceAtMost(tileW * 1.4f)
        Column(
            Modifier.fillMaxWidth().align(Alignment.Center),
            verticalArrangement = Arrangement.spacedBy(gap),
        ) {
            for (r in 0 until rows) {
                Row(Modifier.fillMaxWidth().height(tileH), horizontalArrangement = Arrangement.spacedBy(gap)) {
                    for (c in 0 until cols) {
                        val slot = slots.getOrNull(r * cols + c) ?: continue
                        val st = stateOf(slot.index)
                        val pv = preview[slot.index]
                        LightTile(
                            slot = slot,
                            color = pv?.color ?: st.color,
                            brightness = pv?.brightness ?: if (powerOn) st.brightness else 0f,
                            link = linkOf(slot.mac),
                            previewing = pv != null,
                            selected = slot.index in selected,
                            beamsRight = cols == 1 || c >= cols / 2.0,
                            enabled = enabled,
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                            onTap = { onTap(slot.index) },
                            onLongPress = { onLongPress(slot) },
                        )
                    }
                }
            }
        }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun LightTile(
    slot: Slot,
    color: Float,
    brightness: Float,
    link: LinkState?,
    previewing: Boolean,
    selected: Boolean,
    beamsRight: Boolean,
    enabled: Boolean,
    modifier: Modifier,
    onTap: () -> Unit,
    onLongPress: () -> Unit,
) {
    val assigned = slot.mac != null
    val tint = lampColor(color)
    val level = (brightness / 100f).coerceIn(0f, 1f)
    val on = level > 0f && (assigned || previewing)
    Box(
        modifier
            .card(selected = selected)
            .background(
                if (on) Brush.radialGradient(listOf(tint.copy(alpha = 0.18f * level), Color.Transparent))
                else Brush.linearGradient(listOf(Color.Transparent, Color.Transparent)),
            )
            .combinedClickable(enabled = enabled, onClick = onTap, onLongClick = onLongPress)
            .padding(10.dp),
    ) {
        val dot = when {
            !assigned -> H4.Border
            link == LinkState.READY -> H4.Green
            link == LinkState.CONNECTING -> H4.Warn
            else -> H4.Red
        }
        // Fixed height: the dot must not jump when the % label appears / disappears.
        Row(Modifier.height(18.dp), verticalAlignment = Alignment.CenterVertically) {
            Dot(dot, 8.dp)
            Gap(6.dp)
            Text(
                if (on) "${brightness.roundToInt()}%" else "",
                color = H4.Muted, fontSize = 12.sp, lineHeight = 12.sp, maxLines = 1,
            )
        }
        Box(
            Modifier
                .align(Alignment.TopEnd)
                .offset(x = 6.dp, y = (-6).dp)
                .size(36.dp)
                .clip(CircleShape)
                .clickable(enabled = enabled, onClick = onLongPress),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Filled.Edit, "Rename", tint = H4.Muted, modifier = Modifier.size(18.dp))
        }
        Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
            HeadlightIcon(
                tint = if (on) tint else H4.Muted.copy(alpha = if (assigned) 0.7f else 0.3f),
                beamsRight = !beamsRight, // mirror like the design: left lamp has dome on the left
                glow = if (on) level else 0f,
                modifier = Modifier.width(56.dp).height(36.dp),
            )
            Spacer(Modifier.height(6.dp))
            Text(
                slot.name.uppercase(),
                color = if (assigned) H4.Text else H4.Muted,
                fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            if (!assigned) Text("not assigned", color = H4.Muted, fontSize = 11.sp)
        }
    }
}

@Composable
private fun CurrentCard(title: String, label: String, tint: Color, level: Float) {
    Box(
        Modifier
            .fillMaxWidth()
            .height(64.dp)
            .card(radius = 14.dp),
    ) {
        Box(
            Modifier
                .align(Alignment.CenterEnd)
                .fillMaxHeight()
                .fillMaxWidth(0.45f)
                .background(
                    Brush.horizontalGradient(
                        listOf(Color.Transparent, tint.copy(alpha = 0.10f + 0.35f * level), tint.copy(alpha = 0.05f))
                    )
                ),
        )
        Column(Modifier.align(Alignment.CenterStart).padding(horizontal = 16.dp)) {
            Text(label, color = H4.Muted, fontSize = 12.sp)
            Text(title, color = H4.Text, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        }
    }
}

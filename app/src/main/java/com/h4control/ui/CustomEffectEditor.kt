package com.h4control.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedIconButton
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.h4control.data.Slot
import com.h4control.effects.COLOR_CHOICES
import com.h4control.effects.CustomEffect
import com.h4control.effects.Effect
import com.h4control.effects.Step
import com.h4control.effects.StepType
import com.h4control.effects.Target
import com.h4control.effects.WAIT_CHOICES
import java.util.UUID

/** Block editor for a user-made effect ("macro"): blocks run top to bottom, then loop. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CustomEffectEditor(vm: MainViewModel, effectId: String?, onClose: () -> Unit) {
    val cfg by vm.config.collectAsStateWithLifecycle()
    val running by vm.running.collectAsStateWithLifecycle()
    val original = remember(effectId) { cfg.customEffects.firstOrNull { it.id == effectId } }
    val id = remember(effectId) { original?.id ?: UUID.randomUUID().toString() }
    var name by remember(effectId) { mutableStateOf(original?.name ?: "MY EFFECT ${cfg.customEffects.size + 1}") }
    val steps = remember(effectId) {
        mutableStateListOf<Step>().apply {
            addAll(
                original?.steps ?: listOf(
                    Step(StepType.FLASH, Target.Left, 3),
                    Step(StepType.FLASH, Target.Right, 3),
                    Step(StepType.WAIT, Target.All, 500),
                ),
            )
        }
    }
    var confirmDelete by remember { mutableStateOf(false) }
    var dirty by remember { mutableStateOf(false) }
    fun current() = CustomEffect(id, name.trim().ifEmpty { "MY EFFECT" }, steps.toList())
    fun edit(i: Int, s: Step) { steps[i] = s; dirty = true }

    fun close() {
        if (running == Effect.CUSTOM) vm.stopEffect()
        onClose()
    }
    BackHandler { close() }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
        BeamTopBar(if (original == null) "New effect" else "Edit effect", onBack = { close() }) {
            Button(onClick = { vm.c.saveCustom(current()); close() }) { Text("Save") }
            Gap(Space.S)
        }

        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = Space.Screen)) {
            VGap(Space.S)
            OutlinedTextField(
                value = name,
                onValueChange = { name = it.take(20); dirty = true },
                label = { Text("Name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            SupportingText(
                "Blocks play from top to bottom, then start again. Flash speed follows the effect speed slider. " +
                    "Left / right are the two halves of your grid.",
                Modifier.padding(top = Space.S, start = Space.L, end = Space.L),
            )
            SectionHeader("Blocks")

            steps.forEachIndexed { i, st ->
                BlockCard(
                    index = i,
                    step = st,
                    slots = cfg.slots,
                    canUp = i > 0,
                    canDown = i < steps.lastIndex,
                    onChange = { edit(i, it) },
                    onUp = { steps.add(i - 1, steps.removeAt(i)); dirty = true },
                    onDown = { steps.add(i + 1, steps.removeAt(i)); dirty = true },
                    onDelete = { steps.removeAt(i); dirty = true },
                )
                if (i < steps.lastIndex) {
                    Icon(Icons.Rounded.ArrowDownward, null, tint = H4.Muted,
                        modifier = Modifier.align(Alignment.CenterHorizontally).padding(vertical = Space.XS).size(18.dp))
                }
            }
            if (steps.isNotEmpty()) {
                Row(
                    Modifier.align(Alignment.CenterHorizontally).padding(top = Space.S),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.Repeat, null, tint = H4.Muted, modifier = Modifier.size(16.dp))
                    Gap(Space.XS)
                    Text("Back to block 1", style = MaterialTheme.typography.labelMedium, color = H4.Muted)
                }
            }

            SectionHeader("Add block")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.S), verticalArrangement = Arrangement.spacedBy(Space.S)) {
                StepType.entries.forEach { t ->
                    AssistChip(
                        onClick = { steps.add(Step(t)); dirty = true },
                        label = { Text(t.label, style = MaterialTheme.typography.labelLarge) },
                        leadingIcon = { Icon(Icons.Filled.Add, null, modifier = Modifier.size(AssistChipDefaults.IconSize)) },
                        colors = AssistChipDefaults.assistChipColors(labelColor = typeColor(t), leadingIconContentColor = typeColor(t)),
                        border = BorderStroke(1.dp, typeColor(t)),
                    )
                }
            }

            VGap(Space.XL)
            Row(verticalAlignment = Alignment.CenterVertically) {
                val trying = running == Effect.CUSTOM
                val scheme = MaterialTheme.colorScheme
                FilledTonalButton(
                    onClick = { if (trying) vm.stopEffect() else vm.startCustom(current()) },
                    modifier = Modifier.weight(1f).height(56.dp),
                    colors = if (trying) {
                        ButtonDefaults.filledTonalButtonColors(containerColor = scheme.error, contentColor = scheme.onError)
                    } else {
                        ButtonDefaults.filledTonalButtonColors()
                    },
                ) {
                    Icon(if (trying) Icons.Rounded.Stop else Icons.Rounded.PlayArrow, null, Modifier.size(ButtonDefaults.IconSize))
                    Gap(ButtonDefaults.IconSpacing)
                    Text(if (trying) "Stop" else "Try it", style = MaterialTheme.typography.titleMedium)
                }
                if (original != null) {
                    Gap(Space.M)
                    OutlinedButton(
                        onClick = { confirmDelete = true },
                        modifier = Modifier.height(56.dp),
                        border = BorderStroke(1.dp, H4.Red),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = H4.Red),
                    ) { Text("Delete", style = MaterialTheme.typography.titleMedium) }
                }
            }
            if (dirty && running == Effect.CUSTOM) {
                SupportingText("Changed while playing: tap Stop, then Try it to see the new version.",
                    Modifier.padding(top = Space.S), always = true)
            }
            VGap(Space.XXL)
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete \"${original?.name}\"?") },
            confirmButton = {
                TextButton(onClick = { vm.c.deleteCustom(id); confirmDelete = false; close() }) {
                    Text("Delete", color = H4.Red)
                }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("CANCEL") } },
        )
    }
}

private fun typeColor(t: StepType): Color = when (t) {
    StepType.FLASH -> H4.Lamp
    StepType.ON -> H4.Green
    StepType.OFF -> H4.Red
    StepType.WAIT -> Color(0xFF7DB7FF)
    StepType.COLOR -> H4.CoolWhite
}

private fun targetLabel(t: Target, slots: List<Slot>): String = when (t) {
    Target.All -> "ALL"
    Target.Left -> "LEFT"
    Target.Right -> "RIGHT"
    is Target.Slot -> slots.getOrNull(t.index)?.name?.uppercase() ?: "LAMP ${t.index + 1}"
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BlockCard(
    index: Int,
    step: Step,
    slots: List<Slot>,
    canUp: Boolean,
    canDown: Boolean,
    onChange: (Step) -> Unit,
    onUp: () -> Unit,
    onDown: () -> Unit,
    onDelete: () -> Unit,
) {
    val tc = typeColor(step.type)
    OutlinedCard(
        Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.outlinedCardColors(containerColor = H4.Surface),
        border = BorderStroke(1.dp, tc.copy(alpha = 0.5f)),
    ) { Column(Modifier.padding(start = Space.L, end = Space.S, top = Space.S, bottom = Space.M)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("${index + 1}", style = MaterialTheme.typography.labelMedium, color = H4.Muted)
            Gap(Space.M)
            Text(step.type.label, style = MaterialTheme.typography.titleMedium, color = tc)
            Gap(Space.S)
            Text(summary(step, slots), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f), maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            SmallIcon(Icons.Filled.KeyboardArrowUp, canUp, onUp)
            SmallIcon(Icons.Filled.KeyboardArrowDown, canDown, onDown)
            SmallIcon(Icons.Filled.Delete, true, onDelete, H4.Red)
        }
        if (step.type != StepType.WAIT) {
            VGap(Space.S)
            val targets = listOf(Target.All, Target.Left, Target.Right) + slots.map { Target.Slot(it.index) }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.S)) {
                targets.forEach { t -> Choice(targetLabel(t, slots), step.target == t) { onChange(step.copy(target = t)) } }
            }
        }
        when (step.type) {
            StepType.FLASH -> {
                VGap(Space.S)
                Stepper("TIMES", "${step.value}×", step.value > 1, step.value < 20,
                    { onChange(step.copy(value = step.value - 1)) }, { onChange(step.copy(value = step.value + 1)) })
            }
            StepType.WAIT -> {
                VGap(Space.S)
                val i = WAIT_CHOICES.indexOfFirst { it >= step.value }.let { if (it < 0) WAIT_CHOICES.lastIndex else it }
                Stepper("DURATION", formatMs(step.value), i > 0, i < WAIT_CHOICES.lastIndex,
                    { onChange(step.copy(value = WAIT_CHOICES[i - 1])) }, { onChange(step.copy(value = WAIT_CHOICES[i + 1])) })
            }
            StepType.COLOR -> {
                VGap(Space.S)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.S)) {
                    COLOR_CHOICES.forEach { (v, label) -> Choice(label, step.value == v) { onChange(step.copy(value = v)) } }
                }
            }
            else -> Unit
        }
    } }
}

private fun formatMs(ms: Int) = if (ms >= 1000) "${ms / 1000.0}".removeSuffix(".0") + " s" else "$ms ms"

private fun summary(s: Step, slots: List<Slot>): String {
    val t = targetLabel(s.target, slots)
    return when (s.type) {
        StepType.FLASH -> "$t ${s.value}×"
        StepType.ON -> "$t on"
        StepType.OFF -> "$t off"
        StepType.WAIT -> formatMs(s.value)
        StepType.COLOR -> "$t: ${COLOR_CHOICES.firstOrNull { it.first == s.value }?.second ?: s.value}"
    }
}

@Composable
private fun Choice(label: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label, style = MaterialTheme.typography.labelLarge) },
        shape = CircleShape,
    )
}

@Composable
private fun Stepper(label: String, value: String, canDec: Boolean, canInc: Boolean, onDec: () -> Unit, onInc: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = H4.Muted, modifier = Modifier.weight(1f))
        OutlinedIconButton(onClick = onDec, enabled = canDec) { Icon(Icons.Rounded.Remove, "Less") }
        Text(value, color = H4.Accent, style = MaterialTheme.typography.titleMedium,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.width(72.dp))
        OutlinedIconButton(onClick = onInc, enabled = canInc) { Icon(Icons.Filled.Add, "More") }
    }
}

@Composable
private fun SmallIcon(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    enabled: Boolean,
    onClick: () -> Unit,
    tint: Color = H4.Muted,
) {
    IconButton(onClick = onClick, enabled = enabled, modifier = Modifier.size(48.dp)) {
        Icon(icon, null, tint = if (enabled) tint else H4.Border, modifier = Modifier.size(20.dp))
    }
}

package com.h4control.ui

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

    Column(Modifier.fillMaxSize().background(H4.Bg)) {
        Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { close() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = H4.Text) }
            Text(
                if (original == null) "NEW EFFECT" else "EDIT EFFECT",
                color = H4.Text, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f),
            )
            Box(
                Modifier.clip(RoundedCornerShape(50)).background(H4.Accent)
                    .clickable { vm.c.saveCustom(current()); close() }
                    .padding(horizontal = 18.dp, vertical = 10.dp),
            ) { Text("SAVE", color = H4.OnAccent, fontWeight = FontWeight.Bold) }
            Gap(8.dp)
        }

        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it.take(20); dirty = true },
                label = { Text("Name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = H4.Accent, focusedLabelColor = H4.Accent, cursorColor = H4.Accent,
                    focusedTextColor = H4.Text, unfocusedTextColor = H4.Text,
                ),
            )
            Text(
                "Blocks play from top to bottom, then start again. Flash speed follows the EFFECT SPEED slider. " +
                    "LEFT / RIGHT are the two halves of your grid.",
                color = H4.Muted, fontSize = 12.sp, lineHeight = 16.sp, modifier = Modifier.padding(vertical = 10.dp),
            )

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
                    Text("↓", color = H4.Border, fontSize = 14.sp, modifier = Modifier.align(Alignment.CenterHorizontally))
                }
            }
            if (steps.isNotEmpty()) {
                Text("↻ back to block 1", color = H4.Muted, fontSize = 12.sp,
                    modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 4.dp))
            }

            Spacer(Modifier.height(14.dp))
            Text("ADD BLOCK", style = H4.Label)
            Spacer(Modifier.height(6.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                StepType.entries.forEach { t ->
                    Box(
                        Modifier.clip(RoundedCornerShape(50)).border(1.dp, typeColor(t), RoundedCornerShape(50))
                            .clickable { steps.add(Step(t)); dirty = true }
                            .padding(horizontal = 14.dp, vertical = 9.dp),
                    ) { Text("+ ${t.label}", color = typeColor(t), fontSize = 13.sp, fontWeight = FontWeight.Bold) }
                }
            }

            Spacer(Modifier.height(18.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                val trying = running == Effect.CUSTOM
                Box(
                    Modifier.weight(1f).height(50.dp).clip(RoundedCornerShape(50))
                        .background(if (trying) H4.Red else H4.Surface2)
                        .border(1.dp, if (trying) H4.Red else H4.Text, RoundedCornerShape(50))
                        .clickable { if (trying) vm.stopEffect() else vm.startCustom(current()) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(if (trying) "■ STOP" else "▶ TRY IT", color = H4.Text, fontWeight = FontWeight.Bold)
                }
                if (original != null) {
                    Gap(10.dp)
                    Box(
                        Modifier.height(50.dp).clip(RoundedCornerShape(50)).border(1.dp, H4.Red, RoundedCornerShape(50))
                            .clickable { confirmDelete = true }.padding(horizontal = 18.dp),
                        contentAlignment = Alignment.Center,
                    ) { Text("DELETE", color = H4.Red, fontWeight = FontWeight.Bold) }
                }
            }
            if (dirty && running == Effect.CUSTOM) {
                Text("Changed while playing: tap STOP, then TRY IT to see the new version.",
                    color = H4.Muted, fontSize = 11.sp, modifier = Modifier.padding(top = 6.dp))
            }
            Spacer(Modifier.height(40.dp))
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            containerColor = H4.Surface,
            title = { Text("Delete \"${original?.name}\"?", color = H4.Text) },
            confirmButton = {
                TextButton(onClick = { vm.c.deleteCustom(id); confirmDelete = false; close() }) {
                    Text("DELETE", color = H4.Red)
                }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("CANCEL", color = H4.Muted) } },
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
    Column(Modifier.fillMaxWidth().card(borderColor = tc.copy(alpha = 0.6f)).padding(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("${index + 1}", color = H4.Muted, fontSize = 12.sp)
            Gap(10.dp)
            Text(step.type.label, color = tc, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            Gap(8.dp)
            Text(summary(step, slots), color = H4.Text, fontSize = 13.sp, modifier = Modifier.weight(1f), maxLines = 1)
            SmallIcon(Icons.Filled.KeyboardArrowUp, canUp, onUp)
            SmallIcon(Icons.Filled.KeyboardArrowDown, canDown, onDown)
            SmallIcon(Icons.Filled.Delete, true, onDelete, H4.Red)
        }
        if (step.type != StepType.WAIT) {
            Spacer(Modifier.height(8.dp))
            val targets = listOf(Target.All, Target.Left, Target.Right) + slots.map { Target.Slot(it.index) }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                targets.forEach { t -> Choice(targetLabel(t, slots), step.target == t) { onChange(step.copy(target = t)) } }
            }
        }
        when (step.type) {
            StepType.FLASH -> {
                Spacer(Modifier.height(8.dp))
                Stepper("TIMES", "${step.value}×", step.value > 1, step.value < 20,
                    { onChange(step.copy(value = step.value - 1)) }, { onChange(step.copy(value = step.value + 1)) })
            }
            StepType.WAIT -> {
                Spacer(Modifier.height(8.dp))
                val i = WAIT_CHOICES.indexOfFirst { it >= step.value }.let { if (it < 0) WAIT_CHOICES.lastIndex else it }
                Stepper("DURATION", formatMs(step.value), i > 0, i < WAIT_CHOICES.lastIndex,
                    { onChange(step.copy(value = WAIT_CHOICES[i - 1])) }, { onChange(step.copy(value = WAIT_CHOICES[i + 1])) })
            }
            StepType.COLOR -> {
                Spacer(Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    COLOR_CHOICES.forEach { (v, label) -> Choice(label, step.value == v) { onChange(step.copy(value = v)) } }
                }
            }
            else -> Unit
        }
    }
}

private fun formatMs(ms: Int) = if (ms >= 1000) "${ms / 1000.0}".removeSuffix(".0") + " s" else "$ms ms"

private fun summary(s: Step, slots: List<Slot>): String {
    val t = targetLabel(s.target, slots)
    return when (s.type) {
        StepType.FLASH -> "$t ${s.value}×"
        StepType.ON -> "$t on"
        StepType.OFF -> "$t off"
        StepType.WAIT -> formatMs(s.value)
        StepType.COLOR -> "$t → ${COLOR_CHOICES.firstOrNull { it.first == s.value }?.second ?: s.value}"
    }
}

@Composable
private fun Choice(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.clip(RoundedCornerShape(50))
            .background(if (selected) H4.Text else H4.Surface2)
            .border(1.dp, if (selected) H4.Text else H4.Border, RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
    ) { Text(label, color = if (selected) Color.Black else H4.Text, fontSize = 12.sp, fontWeight = FontWeight.SemiBold) }
}

@Composable
private fun Stepper(label: String, value: String, canDec: Boolean, canInc: Boolean, onDec: () -> Unit, onInc: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = H4.Muted, fontSize = 12.sp, modifier = Modifier.weight(1f))
        Box(
            Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)).border(1.dp, H4.Border, RoundedCornerShape(10.dp))
                .clickable(enabled = canDec, onClick = onDec),
            contentAlignment = Alignment.Center,
        ) { Text("−", color = if (canDec) H4.Text else H4.Border, fontSize = 20.sp) }
        Text(value, color = H4.Accent, fontSize = 16.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 14.dp))
        Box(
            Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)).border(1.dp, H4.Border, RoundedCornerShape(10.dp))
                .clickable(enabled = canInc, onClick = onInc),
            contentAlignment = Alignment.Center,
        ) { Text("+", color = if (canInc) H4.Text else H4.Border, fontSize = 20.sp) }
    }
}

@Composable
private fun SmallIcon(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    enabled: Boolean,
    onClick: () -> Unit,
    tint: Color = H4.Muted,
) {
    Box(
        Modifier.size(34.dp).clip(CircleShape).clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, tint = if (enabled) tint else H4.Border, modifier = Modifier.size(20.dp)) }
}

package com.h4control.ui

import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedIconButton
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
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.HourglassEmpty
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.automirrored.filled.ArrowBack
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
    var name by remember(effectId) { mutableStateOf(original?.name ?: "My effect ${cfg.customEffects.size + 1}") }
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
    fun current() = CustomEffect(id, name.trim().ifEmpty { "My effect" }, steps.toList())
    fun edit(i: Int, s: Step) { steps[i] = s; dirty = true }

    fun close() {
        if (running == Effect.CUSTOM) vm.stopEffect()
        onClose()
    }
    // Back (and the predictive back gesture) is handled by the SlideOverScreen around the editor.

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
        BeamTopBar(if (original == null) "New effect" else "Edit effect", onBack = { close() }) {
            // M3 full-screen dialog: the confirming action is a text button in the top bar.
            TextButton(onClick = { vm.c.saveCustom(current()); close() }) { Text("Save") }
            Gap(Space.S)
        }

        val nameBox: @Composable ColumnScope.() -> Unit = {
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
        }
        val blockList: @Composable ColumnScope.() -> Unit = {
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
                    Icon(
                        Icons.Rounded.ArrowDownward, null, tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.align(Alignment.CenterHorizontally).padding(vertical = Space.XS).size(18.dp),
                    )
                }
            }
            if (steps.isNotEmpty()) {
                // Plain supporting text (not centred, no container) so it never reads as a button.
                Row(Modifier.padding(top = Space.S, start = Space.XS), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Repeat, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
                    Gap(Space.S)
                    Text("Then repeats from block 1", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

        }
        val addBlock: @Composable ColumnScope.() -> Unit = {
            SectionHeader("Add block")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.S), verticalArrangement = Arrangement.spacedBy(Space.S)) {
                StepType.entries.forEach { t ->
                    AssistChip(
                        onClick = { steps.add(Step(t)); dirty = true },
                        label = { Text(t.title) },
                        leadingIcon = { Icon(t.icon, null, Modifier.size(AssistChipDefaults.IconSize)) },
                    )
                }
            }

        }
        val actions: @Composable ColumnScope.() -> Unit = {
            VGap(Space.XL)
            Row(verticalAlignment = Alignment.CenterVertically) {
                val trying = running == Effect.CUSTOM
                val content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit = {
                    Icon(if (trying) Icons.Rounded.Stop else Icons.Rounded.PlayArrow, null, Modifier.size(ButtonDefaults.IconSize))
                    Gap(ButtonDefaults.IconSpacing)
                    Text(if (trying) "Stop" else "Try it", style = MaterialTheme.typography.titleMedium)
                }
                // Filled when it starts something, tonal while it runs (same as Flash text / music).
                if (trying) {
                    FilledTonalButton(onClick = { vm.stopEffect() }, modifier = Modifier.weight(1f).height(56.dp), content = content)
                } else {
                    Button(onClick = { vm.startCustom(current()) }, modifier = Modifier.weight(1f).height(56.dp), content = content)
                }
                if (original != null) {
                    Gap(Space.M)
                    OutlinedButton(
                        onClick = { confirmDelete = true },
                        modifier = Modifier.height(56.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    ) {
                        Icon(Icons.Rounded.Delete, null, Modifier.size(ButtonDefaults.IconSize))
                        Gap(ButtonDefaults.IconSpacing)
                        Text("Delete", style = MaterialTheme.typography.titleMedium)
                    }
                }
            }
            if (dirty && running == Effect.CUSTOM) {
                SupportingText("Changed while playing: tap Stop, then Try it to see the new version.",
                    Modifier.padding(top = Space.S), always = true)
            }
        }
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            if (maxWidth > maxHeight && maxWidth >= 600.dp) {
                // Landscape: name, add block and the buttons on the left, the block list on the right.
                Row(Modifier.fillMaxSize().padding(horizontal = Space.XL), horizontalArrangement = Arrangement.spacedBy(Space.XL)) {
                    Column(Modifier.weight(0.42f).fillMaxHeight().verticalScroll(rememberScrollState())) {
                        nameBox(); addBlock(); actions(); VGap(Space.XL)
                    }
                    Column(Modifier.weight(0.58f).fillMaxHeight().verticalScroll(rememberScrollState())) {
                        blockList(); VGap(Space.XL)
                    }
                }
            } else {
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = Space.Screen)) {
                    nameBox(); blockList(); addBlock(); actions(); VGap(Space.XXL)
                }
            }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            icon = { Icon(Icons.Rounded.Delete, null) },
            title = { Text("Delete \"${original?.name}\"?") },
            text = { Text("This effect and the presets that use it will no longer play it.") },
            confirmButton = {
                TextButton(onClick = { vm.c.deleteCustom(id); confirmDelete = false; close() }) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
}

/** Sentence-case name of a block type ("On", not "ON"). */
private val StepType.title: String get() = label.lowercase().replaceFirstChar { it.uppercase() }

/** Material icon for each block type. */
private val StepType.icon: ImageVector
    get() = when (this) {
        StepType.FLASH -> Icons.Rounded.Bolt
        StepType.ON -> Icons.Rounded.Lightbulb
        StepType.OFF -> Icons.Rounded.PowerSettingsNew
        StepType.WAIT -> Icons.Rounded.HourglassEmpty
        StepType.COLOR -> Icons.Rounded.Palette
    }

private fun targetLabel(t: Target, slots: List<Slot>): String = when (t) {
    Target.All -> "All"
    // With two lamps each half is one lamp: show its name (the custom one if set in Settings).
    Target.Left -> slots.takeIf { it.size == 2 }?.get(0)?.name ?: "Left"
    Target.Right -> slots.takeIf { it.size == 2 }?.get(1)?.name ?: "Right"
    is Target.Slot -> slots.getOrNull(t.index)?.name ?: "Lamp ${t.index + 1}"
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
    val scheme = MaterialTheme.colorScheme
    // M3 filled card: tonal surface, no coloured outline. The type shows as icon + title.
    GroupCard(padding = 0.dp) {
        Column(Modifier.padding(start = Space.L, end = Space.XS, top = Space.S, bottom = Space.L)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(40.dp).clip(CircleShape).background(scheme.secondaryContainer),
                    contentAlignment = Alignment.Center,
                ) { Icon(step.type.icon, null, tint = scheme.onSecondaryContainer, modifier = Modifier.size(20.dp)) }
                Gap(Space.M)
                Column(Modifier.weight(1f)) {
                    Text("${index + 1}. ${step.type.title}", style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
                    Text(
                        summary(step, slots), style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant,
                        maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    )
                }
                BlockAction(Icons.Rounded.KeyboardArrowUp, "Move up", canUp, onUp)
                BlockAction(Icons.Rounded.KeyboardArrowDown, "Move down", canDown, onDown)
                BlockAction(Icons.Rounded.Delete, "Delete block", true, onDelete)
            }
            Column(Modifier.padding(end = Space.M)) {
                if (step.type != StepType.WAIT) {
                    VGap(Space.M)
                    // Single lamps only when the grid has more than the two halves (or the block uses one).
                    val lamps = if (slots.size > 2 || step.target is Target.Slot) slots.map { Target.Slot(it.index) } else emptyList()
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.S)) {
                        (listOf(Target.All, Target.Left, Target.Right) + lamps).forEach { t ->
                            Choice(targetLabel(t, slots), step.target == t) { onChange(step.copy(target = t)) }
                        }
                    }
                }
                when (step.type) {
                    StepType.FLASH -> {
                        VGap(Space.S)
                        Stepper("Times", "${step.value}x", step.value > 1, step.value < 20,
                            { onChange(step.copy(value = step.value - 1)) }, { onChange(step.copy(value = step.value + 1)) })
                    }
                    StepType.WAIT -> {
                        VGap(Space.S)
                        val i = WAIT_CHOICES.indexOfFirst { it >= step.value }.let { if (it < 0) WAIT_CHOICES.lastIndex else it }
                        Stepper("Duration", formatMs(step.value), i > 0, i < WAIT_CHOICES.lastIndex,
                            { onChange(step.copy(value = WAIT_CHOICES[i - 1])) }, { onChange(step.copy(value = WAIT_CHOICES[i + 1])) })
                    }
                    StepType.COLOR -> {
                        VGap(Space.S)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.S)) {
                            COLOR_CHOICES.forEach { (v, label) -> Choice(displayName(label), step.value == v) { onChange(step.copy(value = v)) } }
                        }
                    }
                    else -> Unit
                }
            }
        }
    }
}

private fun formatMs(ms: Int) = if (ms >= 1000) "${ms / 1000.0}".removeSuffix(".0") + " s" else "$ms ms"

private fun summary(s: Step, slots: List<Slot>): String {
    val t = targetLabel(s.target, slots)
    return when (s.type) {
        StepType.FLASH -> "$t, ${s.value}x"
        StepType.ON -> "$t on"
        StepType.OFF -> "$t off"
        StepType.WAIT -> formatMs(s.value)
        StepType.COLOR -> "$t: ${displayName(COLOR_CHOICES.firstOrNull { it.first == s.value }?.second ?: s.value.toString())}"
    }
}

/** M3 filter chip: 8 dp corners, a check icon when selected. */
@Composable
private fun Choice(label: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label) },
        leadingIcon = if (selected) {
            { Icon(Icons.Rounded.Check, null, Modifier.size(FilterChipDefaults.IconSize)) }
        } else null,
    )
}

@Composable
private fun Stepper(label: String, value: String, canDec: Boolean, canInc: Boolean, onDec: () -> Unit, onInc: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
        OutlinedIconButton(onClick = onDec, enabled = canDec) { Icon(Icons.Rounded.Remove, "Less") }
        Text(value, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleMedium,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.width(72.dp))
        OutlinedIconButton(onClick = onInc, enabled = canInc) { Icon(Icons.Filled.Add, "More") }
    }
}

/** Standard M3 icon button (48 dp target) in on-surface-variant. */
@Composable
private fun BlockAction(icon: ImageVector, description: String, enabled: Boolean, onClick: () -> Unit) {
    IconButton(onClick = onClick, enabled = enabled) {
        Icon(icon, description, modifier = Modifier.size(20.dp))
    }
}

package com.h4control.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.h4control.data.Slot
import com.h4control.effects.COLOR_CHOICES
import com.h4control.effects.CustomEffect
import com.h4control.effects.Effect
import com.h4control.effects.Step
import com.h4control.effects.StepType
import com.h4control.effects.Target
import com.h4control.effects.WAIT_CHOICES
import com.h4control.ui.sheet.PlayStopButton
import java.util.UUID

/** Block editor for a user-made effect ("macro"): blocks run top to bottom, then loop. */
@Composable
fun CustomEffectEditor(vm: MainViewModel, effectId: String?, onClose: () -> Unit) {
    val cfg by vm.config.collectAsStateWithLifecycle()
    val running by vm.running.collectAsStateWithLifecycle()
    val original = remember(effectId) { cfg.customEffects.firstOrNull { it.id == effectId } }
    val id = remember(effectId) { original?.id ?: UUID.randomUUID().toString() }
    var name by remember(effectId) { mutableStateOf(original?.name ?: "My effect ${cfg.customEffects.size + 1}") }
    val startName = remember(effectId) { name }
    val startSteps = remember(effectId) {
        original?.steps ?: listOf(
            Step(StepType.FLASH, Target.Left, 3),
            Step(StepType.FLASH, Target.Right, 3),
            Step(StepType.WAIT, Target.All, 500),
        )
    }
    val steps = remember(effectId) { mutableStateListOf<Step>().apply { addAll(startSteps) } }
    var confirmDelete by remember { mutableStateOf(false) }
    var confirmDiscard by remember { mutableStateOf(false) }
    var dirty by remember { mutableStateOf(false) }
    fun current() = CustomEffect(id, name.trim().ifEmpty { "My effect" }, steps.toList())
    fun edit(i: Int, s: Step) { steps[i] = s; dirty = true }

    fun close(saved: CustomEffect? = null) {
        vm.leaveEditor(saved)
        onClose()
    }
    // Unsaved work: Back first asks. Without it, Back (and the predictive back gesture) is handled by
    // the SlideOverScreen around the editor.
    val unsaved = name != startName || steps.toList() != startSteps
    BackHandler(enabled = unsaved) { confirmDiscard = true }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
        BeamTopBar(if (original == null) "New effect" else "Edit effect", onBack = { if (unsaved) confirmDiscard = true else close() }) {
            // M3 full-screen dialog: the confirming action is a text button in the top bar. The bar's own
            // 4 dp and the button's 12 dp put the text on the 16 dp margin, like Scan in Settings.
            TextButton(onClick = { current().let { vm.c.saveCustom(it); close(it) } }, enabled = steps.isNotEmpty()) { Text("Save") }
        }

        val nameBox: @Composable ColumnScope.() -> Unit = {
            VGap(Space.S)
            OutlinedTextField(
                value = name,
                onValueChange = { name = it.take(20); dirty = true },
                label = { Text("Name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                colors = beamTextFieldColors(),
            )
            SupportingText(
                "Blocks play from top to bottom, then start again. Flash speed follows the effect speed slider. " +
                    "Left / right are the two halves of your grid.",
                Modifier.padding(top = Space.S, start = Space.L, end = Space.L),
            )
        }
        val blockList: @Composable ColumnScope.(top: Dp) -> Unit = { top ->
            SectionHeader("Blocks", top = top)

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
                        Sym.ArrowDownward, null, tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.align(Alignment.CenterHorizontally).padding(vertical = Space.XS).size(18.dp),
                    )
                }
            }
            if (steps.isNotEmpty()) {
                // Plain supporting text (not centred, no container) so it never reads as a button.
                Row(Modifier.padding(top = Space.S, start = Space.XS), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Sym.Repeat, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
                    Gap(Space.S)
                    Text("Then repeats from block 1", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

        }
        val addBlock: @Composable ColumnScope.() -> Unit = {
            SectionHeader("Add block")
            ChipRows {
                StepType.entries.forEach { t ->
                    AssistChip(
                        onClick = { steps.add(Step(t)); dirty = true },
                        label = { Text(t.title) },
                        leadingIcon = { Icon(t.icon, null, Modifier.size(AssistChipDefaults.IconSize)) },
                        shape = CircleShape,
                        border = AssistChipDefaults.assistChipBorder(enabled = true, borderColor = MaterialTheme.colorScheme.outline),
                    )
                }
            }

        }
        val actions: @Composable ColumnScope.() -> Unit = {
            VGap(Space.XL)
            Row(verticalAlignment = Alignment.CenterVertically) {
                val trying = running == Effect.CUSTOM
                // Accent colour while it runs, same as Flash text and music mode.
                // Greyed out without blocks, like Save; an effect that is still playing can always be stopped.
                PlayStopButton(trying, if (trying) "Stop" else "Try it", Modifier.weight(1f), enabled = trying || steps.isNotEmpty()) {
                    if (trying) vm.stopEffect() else { dirty = false; vm.startCustom(current()) }
                }
                if (original != null) {
                    Gap(Space.M)
                    OutlinedButton(
                        onClick = { confirmDelete = true },
                        modifier = Modifier.height(56.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    ) {
                        Icon(Sym.Delete, null, Modifier.size(ButtonDefaults.IconSize))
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
            // Portrait and each landscape pane keep their own position: a list scrolled in portrait must
            // not push the name field half out of view after turning the phone.
            val listScroll = rememberScrollState()
            val scroll = rememberScrollState()
            val blockScroll = rememberScrollState()
            if (twoPane) {
                // Landscape: name, add block and the buttons on the left, the block list on the right.
                Row(Modifier.fillMaxSize().padding(horizontal = Space.Screen), horizontalArrangement = Arrangement.spacedBy(Space.XL)) {
                    Column(Modifier.weight(0.42f).fillMaxHeight().verticalScroll(scroll)) {
                        nameBox(); addBlock(); actions(); VGap(Space.XL)
                    }
                    Column(Modifier.weight(0.58f).fillMaxHeight().verticalScroll(blockScroll)) {
                        blockList(NameBoxTop); VGap(Space.XL)
                    }
                }
                ScrollEdge(scroll, blockScroll)
            } else {
                Column(Modifier.fillMaxSize().verticalScroll(listScroll).padding(horizontal = Space.Screen)) {
                    nameBox(); blockList(Space.XL); addBlock(); actions(); VGap(Space.XXL)
                }
                ScrollEdge(listScroll)
            }
        }
    }

    if (confirmDiscard) {
        AlertDialog(
            onDismissRequest = { confirmDiscard = false },
            title = { Text("Discard changes?") },
            text = { Text(if (original == null) "Your new effect is not saved." else "Your changes to this effect are not saved.") },
            confirmButton = { 
                TextButton(onClick = { confirmDiscard = false; close() }) {
                    Text("Discard", color = MaterialTheme.colorScheme.error)
                }
             },
            dismissButton = { TextButton(onClick = { confirmDiscard = false }) { Text("Keep editing") } },
        )
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            icon = { Icon(Sym.Delete, null) },
            title = { Text("Delete \"${original?.name}\"?") },
            text = { Text("Presets that use this effect will stop working.") },
            confirmButton = {
                TextButton(onClick = { vm.c.deleteCustom(id); confirmDelete = false; close() }) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
}

/** Where the outline of the name field starts: "Blocks" next to it (landscape) starts there too. */
private val NameBoxTop = Space.L

/**
 * Chips that wrap onto the next line with the same 8 dp between them across and down. A chip normally
 * takes 48 dp of height for its touch target, which put the lines too far apart; it still reacts to a
 * touch just outside it.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChipRows(content: @Composable () -> Unit) =
    CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.S), verticalArrangement = Arrangement.spacedBy(Space.S)) {
            content()
        }
    }

/** Sentence-case name of a block type ("On", not "ON"). */
private val StepType.title: String get() = label.lowercase().replaceFirstChar { it.uppercase() }

/** Material icon for each block type. */
private val StepType.icon: ImageVector
    get() = when (this) {
        StepType.FLASH -> Sym.Bolt
        StepType.ON -> Sym.Lightbulb
        StepType.OFF -> Sym.LightOff
        StepType.WAIT -> Sym.HourglassEmpty
        StepType.COLOR -> Sym.Palette
    }

private fun targetLabel(t: Target, slots: List<Slot>): String = when (t) {
    Target.All -> "All"
    // With two lamps each half is one lamp: show its name (the custom one if set in Settings).
    Target.Left -> slots.takeIf { it.size == 2 }?.get(0)?.name ?: "Left"
    Target.Right -> slots.takeIf { it.size == 2 }?.get(1)?.name ?: "Right"
    Target.Inner -> "Inner"
    Target.Outer -> "Outer"
    Target.Top -> "Top"
    Target.Bottom -> "Bottom"
    is Target.Slot -> slots.getOrNull(t.index)?.name ?: "Lamp ${t.index + 1}"
}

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
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
                BlockAction(Sym.KeyboardArrowUp, "Move up", canUp, onUp)
                BlockAction(Sym.KeyboardArrowDown, "Move down", canDown, onDown)
                BlockAction(Sym.Delete, "Delete block", true, onDelete)
            }
            Column(Modifier.padding(end = Space.M)) {
                if (step.type != StepType.WAIT) {
                    VGap(Space.M)
                    val groupTargets = buildList {
                        add(Target.All)
                        add(Target.Left)
                        add(Target.Right)
                        if (slots.size >= 3 || step.target == Target.Inner || step.target == Target.Outer) {
                            add(Target.Inner)
                            add(Target.Outer)
                        }
                        if (slots.size >= 4 || step.target == Target.Top || step.target == Target.Bottom) {
                            add(Target.Top)
                            add(Target.Bottom)
                        }
                    }
                    // Single lamps only when the grid has more than the two halves (or the block uses one).
                    val lamps = if (slots.size > 2 || step.target is Target.Slot) slots.map { Target.Slot(it.index) } else emptyList()
                    ChipRows {
                        (groupTargets + lamps).forEach { t ->
                            ChoiceChip(targetLabel(t, slots), step.target == t) { onChange(step.copy(target = t)) }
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
                        ChipRows {
                            COLOR_CHOICES.forEach { (v, label) -> ChoiceChip(displayName(label), step.value == v) { onChange(step.copy(value = v)) } }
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

@Composable
private fun Stepper(label: String, value: String, canDec: Boolean, canInc: Boolean, onDec: () -> Unit, onInc: () -> Unit) =
    BeamStepper(
        value, canDec, canInc, onDec, onInc, label = label, decDescription = "Less",
        valueStyle = MaterialTheme.typography.titleMedium, valueColor = MaterialTheme.colorScheme.primary, valueWidth = 72.dp,
    )

/** Standard M3 icon button (48 dp target) in on-surface-variant. */
@Composable
private fun BlockAction(icon: ImageVector, description: String, enabled: Boolean, onClick: () -> Unit) {
    IconButton(onClick = onClick, enabled = enabled) {
        Icon(icon, description, modifier = Modifier.size(20.dp))
    }
}

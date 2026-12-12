package com.h4control.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import com.h4control.H4App
import com.h4control.data.AppConfig
import com.h4control.effects.Effect
import com.h4control.effects.EffectMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

class MainViewModel(app: Application) : AndroidViewModel(app) {
    val c = (app as H4App).controller

    val config = c.config
    val live = c.live
    val links = c.bus.links
    val running = c.engine.running
    val preview = c.preview
    val speed = c.engine.speed
    val mode = c.engine.mode
    val multicolor = c.engine.multicolor
    val padMode = c.engine.padMode
    val scanResults = c.bus.scanResults
    val scanning = c.bus.scanning

    /** null = everything selected (the default). Lives in the controller: effects only drive these lamps. */
    val selection: StateFlow<Set<Int>?> = c.selection

    val locked = MutableStateFlow(false)

    fun selectedIndices(cfg: AppConfig = config.value): List<Int> {
        val all = cfg.slots.indices
        return selection.value?.filter { it in all } ?: all.toList()
    }

    /** Selected lamps in the order they were selected (Sync lines the later ones up with the first). */
    private val selectOrder = mutableListOf<Int>()

    fun toggleTile(index: Int) {
        val cfg = config.value
        val cur = selectedIndices(cfg).toMutableSet()
        // Lamps that were selected before any tap (e.g. by Select all) count as selected first.
        selectOrder.retainAll(cur)
        selectOrder.addAll(0, cur.filter { it !in selectOrder }.sorted())
        if (!cur.remove(index)) cur += index
        selectOrder.remove(index)
        if (index in cur) selectOrder += index
        // Empty is allowed (nothing selected); all selected is stored as null.
        c.selectionChanged(if (cur.size == cfg.slots.size) null else cur)
    }

    /** All selected -> none; otherwise -> all. */
    fun selectAll() {
        c.selectionChanged(if (selectedIndices().size == config.value.slots.size) emptySet() else null)
    }

    /**
     * Sync chip: the lamps selected later take over the light and the effect of the lamp that
     * was selected first.
     */
    fun syncSelection() {
        val sel = selectedIndices()
        if (sel.size < 2) return
        val ref = selectOrder.firstOrNull { it in sel } ?: sel.min()
        c.syncTo(ref, (sel - ref).toSet())
    }

    /** Last tab of the Effects sheet, so reopening it comes back there. */
    val sheetTab = MutableStateFlow(0)

    fun setColor(color: Float, final: Boolean = true) = c.setColor(selectedIndices(), color, final)

    fun setBrightness(b: Float, final: Boolean) = c.setBrightness(selectedIndices(), b, final)

    /** Lamps the power button switches: the selection, or every lamp when nothing is selected. */
    fun powerTargets(cfg: AppConfig = config.value): List<Int> = selectedIndices(cfg).ifEmpty { cfg.slots.indices.toList() }

    /** On when at least one of the power button's lamps is on. */
    fun powerOn(cfg: AppConfig = config.value): Boolean = powerTargets(cfg).any { cfg.isOn(it) }

    /** Power button: switches only the selected lamps (nothing selected = every lamp). */
    fun togglePower() {
        val cfg = config.value
        c.setPower(!powerOn(cfg), powerTargets(cfg))
    }

    fun startEffect(e: Effect) = c.startEffect(e)

    fun stopEffect() = c.stopEffect()

    fun setMode(m: EffectMode) {
        mode.value = m
        running.value?.let { c.startEffect(it) } // restart with the new grouping
    }

    fun setMulticolor(on: Boolean) {
        multicolor.value = on
        if (on) alternate.value = false // one colour mode at a time
        c.restartCurrent()
    }

    val alternate = c.engine.alternate

    fun setAlternate(on: Boolean) {
        alternate.value = on
        if (on) multicolor.value = false
        c.restartCurrent()
    }

    val runningTitle = c.engine.runningTitle
    val flashCount = c.engine.flashCount
    val invert = c.engine.invert
    val padsInvert = c.engine.padsInvert

    fun setFlashCount(n: Int) {
        flashCount.value = n.coerceIn(1, 10)
        if (running.value == Effect.TRIPLE_STROBE || running.value == Effect.STACK) c.restartCurrent()
    }

    fun setPadsStrobe(on: Boolean) {
        c.engine.padsStrobe.value = on
        c.engine.refreshPads()
    }

    fun setPadsInvert(on: Boolean) {
        padsInvert.value = on
        c.engine.refreshPads()
    }

    fun startCustom(e: com.h4control.effects.CustomEffect) = c.startCustom(e)

    fun enterPads() = c.enterPads()
    fun exitPads() = c.exitPads()
    fun pad(index: Int, on: Boolean) = c.pad(index, on)

    fun startScan(showAll: Boolean) = c.bus.startScan(!showAll)
    fun stopScan() = c.bus.stopScan()
    fun sortBySignal() = c.bus.sortBySignal()
}

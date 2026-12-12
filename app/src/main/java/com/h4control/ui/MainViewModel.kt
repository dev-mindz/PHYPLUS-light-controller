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
    val preview = c.engine.preview
    val speed = c.engine.speed
    val mode = c.engine.mode
    val multicolor = c.engine.multicolor
    val padMode = c.engine.padMode
    val scanResults = c.bus.scanResults
    val scanning = c.bus.scanning

    /** null = everything selected (the default). */
    private val _selection = MutableStateFlow<Set<Int>?>(null)
    val selection: StateFlow<Set<Int>?> = _selection

    val locked = MutableStateFlow(false)

    fun selectedIndices(cfg: AppConfig = config.value): List<Int> {
        val all = cfg.slots.indices
        return _selection.value?.filter { it in all } ?: all.toList()
    }

    fun toggleTile(index: Int) {
        val cfg = config.value
        val cur = selectedIndices(cfg).toMutableSet()
        if (!cur.remove(index)) cur += index
        // Empty is allowed (nothing selected); all selected is stored as null.
        _selection.value = if (cur.size == cfg.slots.size) null else cur
    }

    /** All selected -> none; otherwise -> all. */
    fun selectAll() {
        _selection.value = if (selectedIndices().size == config.value.slots.size) emptySet() else null
    }

    /** Copies one lamp's light to every lamp. */
    fun syncAll(state: com.h4control.data.SlotState) {
        val all = config.value.slots.indices.toList()
        c.setColor(all, state.color, true)
        c.setBrightness(all, state.brightness, true)
    }

    /** Last tab of the Effects sheet, so reopening it comes back there. */
    val sheetTab = MutableStateFlow(0)

    fun setColor(color: Float, final: Boolean = true) = c.setColor(selectedIndices(), color, final)

    fun setBrightness(b: Float, final: Boolean) = c.setBrightness(selectedIndices(), b, final)

    fun togglePower() = c.setPower(!config.value.powerOn)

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

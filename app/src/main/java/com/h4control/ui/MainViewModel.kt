package com.h4control.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import com.h4control.H4App
import com.h4control.data.AppConfig
import com.h4control.effects.ColorToggle
import com.h4control.effects.CustomEffect
import com.h4control.effects.Effect
import com.h4control.effects.EffectMode
import com.h4control.effects.MusicMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

class MainViewModel(app: Application) : AndroidViewModel(app) {
    val c = (app as H4App).controller

    val config = c.config
    val live = c.live
    val links = c.bus.links
    /** What runs, also on a lamp that kept it on its own: the same state for every part of the app. */
    val running = c.fx.running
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
        // Remembered for the sliders while nothing is selected.
        lastSelected = if (index in cur) index else selectOrder.lastOrNull() ?: index
        // Empty is allowed (nothing selected); all selected is stored as null.
        c.selectionChanged(if (cur.size == cfg.slots.size) null else cur)
    }

    /** All selected -> none; otherwise -> all. */
    fun selectAll() {
        c.selectionChanged(if (selectedIndices().size == config.value.slots.size) emptySet() else null)
    }

    /** Selected positions that hold a lamp: an empty position has nothing to sync. */
    fun syncable(cfg: AppConfig = config.value): List<Int> = selectedIndices(cfg).filter { cfg.slots[it].mac != null }

    /**
     * Sync chip: the lamps selected later take over the light and the effect of the lamp that
     * was selected first.
     */
    fun syncSelection() {
        val sel = syncable()
        if (sel.size < 2) return
        val ref = selectOrder.firstOrNull { it in sel } ?: sel.min()
        c.syncTo(ref, (sel - ref).toSet())
    }

    /** Last tab of the Effects sheet, so reopening it comes back there. */
    val sheetTab = MutableStateFlow(0)

    /** Labels of the sheet tabs whose settings drop-down is open (portrait); kept while the app is open. */
    val openPanels = MutableStateFlow(emptySet<String>())

    /** The lamp selected last (or the last one deselected): the sliders show it when nothing is selected. */
    private var lastSelected = 0

    /**
     * Lamp whose values the main screen shows: the first-selected lamp (the others take its
     * values), or the last selected lamp while nothing is selected.
     */
    fun focusIndex(cfg: AppConfig = config.value): Int {
        val sel = selectedIndices(cfg)
        return firstSelected(sel) ?: lastSelected.coerceIn(0, (cfg.slots.size - 1).coerceAtLeast(0))
    }

    /** The lamp that was selected first: the other selected lamps take over its values. */
    private fun firstSelected(sel: List<Int>): Int? = selectOrder.firstOrNull { it in sel } ?: sel.minOrNull()

    /** Colour for every selected lamp; they all take the first-selected lamp's brightness too. */
    fun setColor(color: Float, final: Boolean = true) =
        selectedIndices().let { sel -> c.setColor(sel, color, final, base = firstSelected(sel)) }

    /** Brightness for every selected lamp; they all take the first-selected lamp's colour too. */
    fun setBrightness(b: Float, final: Boolean) =
        selectedIndices().let { sel -> c.setBrightness(sel, b, final, base = firstSelected(sel)) }

    /** Lamps the power button switches: the selected ones, or every lamp when none is selected. */
    fun powerTargets(cfg: AppConfig = config.value): List<Int> =
        selectedIndices(cfg).ifEmpty { cfg.slots.indices.toList() }

    /** On when at least one of the lamps the power button switches is on. */
    fun powerOn(cfg: AppConfig = config.value): Boolean = powerTargets(cfg).any { cfg.isOn(it) }

    /** Power button: always works, also with no lamp selected (then it switches every lamp). */
    fun togglePower() {
        val cfg = config.value
        c.setPower(!powerOn(cfg), powerTargets(cfg))
    }

    /** A tile was tapped: the unlocked colour toggles follow the effect, then it starts. */
    fun startEffect(e: Effect) {
        c.engine.effectToggles.follow(e.spec.flags)
        c.startEffect(e)
    }

    /** A music mode was picked: the unlocked music colour toggles follow it (music reads them live). */
    fun pickMusicMode(m: MusicMode) {
        c.engine.musicToggles.follow(m.flags)
        c.setMusicMode(m)
    }

    /** Colour toggle switched by hand on the Effects tab (Music: [setMusicToggle]). */
    /** @return false when the toggle is locked (nothing changed). */
    fun setEffectToggle(t: ColorToggle, on: Boolean): Boolean {
        if (!c.engine.effectToggles.set(t, on)) return false
        when (t) {
            ColorToggle.INVERT -> Unit // read live
            ColorToggle.BACKGROUND -> c.engine.refreshBackground()
            ColorToggle.MULTICOLOR, ColorToggle.ALTERNATE -> restartEffect()
        }
        return true
    }

    fun setMusicToggle(t: ColorToggle, on: Boolean): Boolean = c.engine.musicToggles.set(t, on)

    /** Background slider of the Effects tab, in %. Music reads its own level live. */
    fun setBackgroundLevel(percent: Int) {
        if (c.engine.backgroundLevel.value == percent) return
        c.engine.backgroundLevel.value = percent
        c.engine.refreshBackground()
    }

    fun stopEffect() = c.stopEffect()

    fun setMode(m: EffectMode) {
        mode.value = m
        c.restartCurrent() // with the new grouping
    }

    val alternate = c.engine.alternate

    /** The effects' colour toggles do not touch music mode (it has its own, see below). */
    private fun restartEffect() {
        if (running.value != Effect.MUSIC) c.restartCurrent()
    }

    // Music mode's own Multicolor / Alternate / Invert / Background. Music reads them live: no restart needed.
    val musicMulticolor = c.engine.musicMulticolor
    val musicAlternate = c.engine.musicAlternate
    val musicInvert = c.engine.musicInvert

    val runningTitle = c.fx.runningTitle
    val runningCustomId = c.fx.runningCustomId
    val flashCount = c.engine.flashCount
    val invert = c.engine.invert
    val padsInvert = c.engine.padsInvert

    fun setFlashCount(n: Int) {
        flashCount.value = n.coerceIn(1, 10)
        if (running.value?.spec?.usesFlashCount == true) c.restartCurrent()
    }

    fun setPadsStrobe(on: Boolean) {
        c.engine.padsStrobe.value = on
        c.engine.refreshPads()
    }

    fun setPadsInvert(on: Boolean) {
        padsInvert.value = on
        c.engine.refreshPads()
    }

    fun startCustom(e: CustomEffect) = c.startCustom(e)

    /** The custom effect that ran when the editor opened. */
    private var ranBeforeEditor: CustomEffect? = null

    /** Call before the custom effect editor opens. */
    fun enterEditor() {
        ranBeforeEditor = c.engine.plan?.custom
    }

    /**
     * The editor closes: what it tried out stops. The effect that already ran goes on, unless it was
     * [saved] in another form (then the old version stops).
     */
    fun leaveEditor(saved: CustomEffect? = null) {
        val now = c.engine.plan?.custom ?: return
        val outdated = saved != null && saved.id == now.id && saved != now
        if (now != ranBeforeEditor || outdated) stopEffect()
    }

    fun exitPads() = c.exitPads()
    fun pad(index: Int, on: Boolean) = c.pad(index, on)

    fun startScan(showAll: Boolean) = c.bus.startScan(!showAll)
    fun stopScan() = c.bus.stopScan()
    fun sortBySignal() = c.bus.sortBySignal()
}

package com.h4control.ui.sheet

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.runtime.Composable
import com.h4control.audio.MusicInput
import com.h4control.data.AppConfig
import com.h4control.effects.Effect
import com.h4control.effects.PreviewFrame
import com.h4control.ui.MainViewModel

/** What every tab of the effects sheet gets to draw with. */
internal class SheetContext(
    val vm: MainViewModel,
    val cfg: AppConfig,
    /** What the lamps really show: effect frames, otherwise their solid light (or off). */
    val preview: Map<Int, PreviewFrame>,
    val running: Effect?,
    val hasLights: Boolean,
    val multicolor: Boolean,
    val onEditCustom: (id: String?) -> Unit,
    val onStartMusic: (MusicInput.Source) -> Unit,
)

/**
 * One tab of the effects sheet. The sheet only lays the tabs out (tab row, pinned preview, the
 * tab's settings, its body, Stop, portrait and landscape); each tab is its own object in its own
 * file (EffectsTab.kt, PadsTab.kt, MusicTab.kt, MorseTab.kt) and says what goes where.
 */
internal interface SheetTab {
    val label: String

    /** The sheet opens on this tab while [running] runs (only asked when something runs). */
    fun owns(running: Effect, padMode: Boolean): Boolean

    /** The body scrolls (Pads: the pads take all the room that is left). */
    val scrolls: Boolean get() = true

    /** Stop on this tab resets the pads (they stay ready) instead of stopping the effects. */
    val stopResetsPads: Boolean get() = false

    /** The pinned preview card, same size and place on every tab. */
    @Composable
    fun Preview(s: SheetContext) =
        EffectPreviewCard(s.vm, s.cfg.rows, s.cfg.cols, s.preview, s.running, s.hasLights)

    /** The tab's own settings: under the preview in landscape, at the top of the list in portrait. */
    @Composable
    fun ColumnScope.Settings(s: SheetContext, landscape: Boolean)

    /** The rest of the tab (tiles, pads …): the right pane in landscape, under the settings in portrait. */
    @Composable
    fun ColumnScope.Body(s: SheetContext, landscape: Boolean)
}

/** The sheet's tabs, in order. A new tab = a new [SheetTab] object + one entry here. */
internal val SHEET_TABS: List<SheetTab> = listOf(EffectsSheetTab, PadsSheetTab, MusicSheetTab, MorseSheetTab)

@file:OptIn(ExperimentalMaterial3Api::class)

package com.h4control.ui.sheet

import androidx.compose.foundation.layout.ColumnScope
import com.h4control.ui.BeamSlider
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.h4control.audio.MusicInput
import com.h4control.effects.Effect
import com.h4control.effects.MusicMode
import com.h4control.effects.PreviewFrame
import com.h4control.ui.BeamSegmented
import com.h4control.ui.Corner
import com.h4control.ui.Gap
import com.h4control.ui.H4
import com.h4control.ui.MainViewModel
import com.h4control.ui.SectionHeader
import com.h4control.ui.Space
import com.h4control.ui.SupportingText
import com.h4control.ui.VGap
import com.h4control.ui.card
import com.h4control.ui.displayName
import com.h4control.ui.icon
import com.h4control.ui.showHints
import kotlin.math.roundToInt

/** Music preview: the light dots plus live bass / hi-hat meters, in the shared preview card. */
@Composable
internal fun MusicPreviewCard(
    vm: MainViewModel,
    rows: Int,
    cols: Int,
    preview: Map<Int, PreviewFrame>,
    running: Effect?,
) {
    val frame by vm.c.music.frame.collectAsStateWithLifecycle()
    val on = running == Effect.MUSIC
    PreviewShell(rows, cols, preview) {
        Meter("Bass", if (on) frame.bass else 0f, H4.Lamp, frame.bassHits)
        VGap(Space.S)
        Meter("Hi-hat", if (on) frame.hats else 0f, H4.WhiteFill, frame.hatHits)
    }
}

/** Music mode's own Multicolor / Alternate / Invert / Background (independent of the effects tab, like the pads). */
@Composable
private fun MusicToggles(vm: MainViewModel) =
    ColorToggles(vm.c.engine.musicToggles) { t, on -> vm.setMusicToggle(t, on) }

/**
 * Under the preview: colour toggles (portrait: these stay pinned above the list, [toggles] = false)
 * and sound source at the pads' button height (ControlHeight), then the start / stop button.
 */
@Composable
internal fun MusicSource(vm: MainViewModel, running: Effect?, toggles: Boolean, onStart: (MusicInput.Source) -> Unit) {
    val c = vm.c
    val source by c.musicSource.collectAsStateWithLifecycle()
    val status by c.music.status.collectAsStateWithLifecycle()
    val on = running == Effect.MUSIC
    status?.takeIf { on }?.let {
        SupportingText(it, Modifier.padding(bottom = Space.S), color = MaterialTheme.colorScheme.error, always = true)
    }
    if (toggles) MusicToggles(vm)
    SupportingText(
        "Multicolor: every kick swaps white / yellow. Alternate: color swaps every kick for all lights. " +
            "Invert: lights stay on and the beat switches them off. " +
            "Background: between beats lights glow in the opposite color.",
        Modifier.padding(top = if (toggles) Space.S else 0.dp),
    )
    if (toggles || showHints()) VGap(Space.M)
    BeamSegmented(
        listOf("Phone audio", "Microphone"),
        if (source == MusicInput.Source.PHONE) 0 else 1,
        Modifier.fillMaxWidth(),
        height = ControlHeight,
    ) {
        val s = if (it == 0) MusicInput.Source.PHONE else MusicInput.Source.MIC
        if (s != source) {
            c.setMusicSource(s)
            if (on) onStart(s) // switch source on the fly
        }
    }
    SupportingText(
        if (source == MusicInput.Source.PHONE)
            "Everything this phone plays (Spotify, YouTube…), also over Bluetooth or aux."
        else "The microphone hears the room: use this when the music doesn't come from this phone.",
        Modifier.padding(top = Space.S),
    )
    VGap(Space.M)
    PlayStopButton(on, if (on) "Music mode on · tap to stop" else "Start music mode", Modifier.fillMaxWidth()) {
        if (on) vm.stopEffect() else onStart(source)
    }
    // Landscape; a pane too low for it has it with the other sliders ([MusicTab]).
    if (toggles && LocalSettingsRoom.current >= BackgroundRoom) {
        VGap(Space.S)
        MusicBackground(vm, row = true)
    }
}

/** Height the landscape settings pane needs to hold the background slider too. */
private val BackgroundRoom = 216.dp

@Composable
private fun MusicBackground(vm: MainViewModel, row: Boolean, top: Dp = Space.S) =
    BackgroundSlider(vm.c.engine.musicBackgroundLevel, row, top) { vm.c.engine.musicBackgroundLevel.value = it }

@Composable
internal fun MusicTab(
    vm: MainViewModel,
    running: Effect?,
    /** The mode tiles are the first thing in their pane and the sliders follow them (portrait: [MusicPanel]). */
    landscape: Boolean,
) {
    val c = vm.c
    val mode by c.engine.musicMode.collectAsStateWithLifecycle()
    val mixPlays by c.engine.musicPlaying.collectAsStateWithLifecycle()

    // Modes
    SectionHeader("Mode", top = if (landscape) 0.dp else Space.XL)
    MusicMode.entries.chunked(3).forEach { row ->
        Row(Modifier.fillMaxWidth().padding(bottom = Space.Gutter), horizontalArrangement = Arrangement.spacedBy(Space.Gutter)) {
            row.forEach { m ->
                // M3 standard button group of toggle buttons: round at rest, the chosen one turns
                // square-ish with the accent fill (shape and colour both say "selected").
                val sel = m == mode
                val corner by animateDpAsState(if (sel) Corner.L else Corner.XLI, spring(stiffness = Spring.StiffnessMediumLow), label = "corner")
                val bg by animateColorAsState(if (sel) H4.AccentFill else MaterialTheme.colorScheme.surfaceContainerHigh, label = "bg")
                val fg by animateColorAsState(if (sel) H4.OnAccentFill else MaterialTheme.colorScheme.onSurface, label = "fg")
                Surface(
                    selected = sel,
                    onClick = { vm.pickMusicMode(m) },
                    modifier = Modifier.weight(1f).height(96.dp),
                    shape = RoundedCornerShape(corner),
                    color = bg,
                    contentColor = fg,
                    // Auto mix: the tile of the effect it plays now gets an accent outline.
                    border = if (m == mixPlays) BorderStroke(2.dp, H4.AccentFill) else null,
                ) {
                    Column(
                        Modifier.padding(horizontal = Space.S, vertical = Space.S),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Icon(m.icon, null, Modifier.size(24.dp))
                        VGap(Space.XS)
                        Text(displayName(m.title), style = MaterialTheme.typography.labelLarge,
                            textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        val plays = mixPlays.takeIf { m == MusicMode.AUTO_MIX }
                        if (plays != null || showHints()) {
                            Text(plays?.let { displayName(it.title) } ?: m.subtitle, color = fg.copy(alpha = 0.75f), style = MaterialTheme.typography.labelSmall,
                                textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
            repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }

    if (landscape) {
        val low = LocalSettingsRoom.current < BackgroundRoom
        if (low) MusicBackground(vm, row = false, top = Space.XL)
        MusicSliders(vm, gap = Space.XL)
        VGap(Space.L)
    }
}

/** Sensitivity, hit length and sync delay; [gap] = the room above each title, [top] above the first one. */
@Composable
private fun MusicSliders(vm: MainViewModel, gap: Dp, top: Dp = gap) {
    val c = vm.c
    val delayMs by c.musicDelayMs.collectAsStateWithLifecycle()
    val sens by c.musicSensitivity.collectAsStateWithLifecycle()
    SectionHeader("Sensitivity", supporting = "${(sens * 100).toInt()}%", top = top)
    BeamSlider(value = sens, onValueChange = { c.setMusicSensitivity(it) })
    SupportingText("Higher = reacts to softer beats too.")

    // Hit length: how long the lights stay on after a bass hit (flash modes).
    val hitMs by c.engine.musicHitMs.collectAsStateWithLifecycle()
    SectionHeader("Hit length", supporting = "${hitMs.toInt()} ms", top = gap)
    BeamSlider(
        value = hitMs, onValueChange = { c.setMusicHitMs((it / 10).roundToInt() * 10f) },
        valueRange = 60f..800f,
    )
    SupportingText("How long the lights stay on after a bass hit (not for Bass pulse, Level meter, Split and Color fade).")

    SectionHeader("Sync delay", supporting = "$delayMs ms", top = gap)
    BeamSlider(
        value = delayMs.toFloat(), onValueChange = { c.setMusicDelay((it / 10).toInt() * 10) },
        valueRange = 0f..500f,
    )
    SupportingText(
        "Lights ahead of the music? Bluetooth radios play late: slide right until the flash lands on the kick (often 150–300 ms).",
    )
}

/** Portrait: the sliders fold away under the toggles. */
private object MusicPanel : SheetPanel {
    @Composable
    override fun summary(s: SheetContext): String {
        val c = s.vm.c
        val sens by c.musicSensitivity.collectAsStateWithLifecycle()
        val hitMs by c.engine.musicHitMs.collectAsStateWithLifecycle()
        val delayMs by c.musicDelayMs.collectAsStateWithLifecycle()
        return "Sens ${(sens * 100).toInt()}% · Hit ${hitMs.toInt()} ms · Sync $delayMs ms"
    }

    @Composable
    override fun ColumnScope.Content(s: SheetContext) = s.vm.let { vm ->
        MusicBackground(vm, row = false, top = 0.dp)
        MusicSliders(vm, gap = 2.dp)
    }
}

/** Horizontal level bar; the dot lights up briefly on every detected hit. */
@Composable
private fun Meter(label: String, value: Float, color: Color, hits: Long) {
    var lastHits by remember { mutableStateOf(hits) }
    var flashUntil by remember { mutableStateOf(0L) }
    if (hits != lastHits) {
        lastHits = hits
        flashUntil = System.currentTimeMillis() + 120
    }
    val lit = System.currentTimeMillis() < flashUntil
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = H4.Muted, modifier = Modifier.width(56.dp))
        Box(
            Modifier.weight(1f).height(8.dp).clip(RoundedCornerShape(Corner.XS)).background(H4.lampTrack(MaterialTheme.colorScheme.surfaceContainerLow)),
        ) {
            Box(
                Modifier.fillMaxWidth(value.coerceIn(0f, 1f)).fillMaxHeight()
                    .clip(RoundedCornerShape(Corner.XS)).background(color),
            )
        }
        Gap(8.dp)
        Box(Modifier.size(10.dp).clip(CircleShape).background(if (lit) color else H4.lampTrack(MaterialTheme.colorScheme.outlineVariant)))
    }
}

/** The Music tab: its own preview with meters, the sound source and toggles; then the modes. */
internal object MusicSheetTab : SheetTab {
    override val label = "Music"
    override fun owns(running: Effect, padMode: Boolean) = running == Effect.MUSIC

    @Composable
    override fun Preview(s: SheetContext) = MusicPreviewCard(s.vm, s.cfg.rows, s.cfg.cols, s.preview, s.running)

    override val panel: SheetPanel = MusicPanel

    @Composable
    override fun ColumnScope.Pinned(s: SheetContext) = MusicToggles(s.vm)

    @Composable
    override fun ColumnScope.Settings(s: SheetContext, landscape: Boolean) =
        MusicSource(s.vm, s.running, toggles = landscape, s.onStartMusic)

    @Composable
    override fun ColumnScope.Body(s: SheetContext, landscape: Boolean) = MusicTab(s.vm, s.running, landscape)
}

package com.h4control.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.h4control.ble.BleLog
import kotlinx.coroutines.delay

private const val SHOWN_LINES = 2_000

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun LogTab() {
    var paused by rememberSaveable { mutableStateOf(false) }
    var filter by rememberSaveable { mutableStateOf<String?>(null) }
    var entries by remember { mutableStateOf(BleLog.snapshot()) }
    val list = rememberLazyListState()
    val scheme = MaterialTheme.colorScheme

    // Refresh a few times per second instead of on every frame (strobes log ~100 lines/s), and only
    // while the app is on screen: in the background the list would be copied for nobody.
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(paused, lifecycle) {
        if (paused) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            var last = -1L
            while (true) {
                val v = BleLog.version.value
                if (v != last) {
                    last = v
                    entries = BleLog.snapshot()
                }
                delay(300)
            }
        }
    }
    val shown = remember(entries, filter) {
        entries.filter { e -> filter == null || e.kind.name == filter || (filter == "CONN" && e.kind == BleLog.Kind.INFO) }
            .takeLast(SHOWN_LINES)
    }
    LaunchedEffect(shown.size, shown.lastOrNull()?.seq, paused) {
        if (!paused && shown.isNotEmpty()) list.scrollToItem(shown.lastIndex)
    }

    // Filter keys are the log kinds; labels in sentence case (TX / RX stay capitals).
    val filters = listOf(null to "All", "TX" to "TX", "RX" to "RX", "CONN" to "Conn", "ERR" to "Error", "SCAN" to "Scan")
    val status: @Composable () -> Unit = {
        Text(
            "${shown.size} lines · " + if (paused) "paused" else "live",
            style = MaterialTheme.typography.labelLarge,
            color = if (paused) scheme.primary else scheme.onSurfaceVariant,
        )
    }
    val pause: @Composable (Modifier) -> Unit = { m ->
        TextButton(onClick = { paused = !paused }, modifier = m) {
            Icon(if (paused) Sym.PlayArrow else Sym.Pause, null, Modifier.size(ButtonDefaults.IconSize))
            Gap(ButtonDefaults.IconSpacing)
            Text(if (paused) "Resume" else "Pause")
        }
    }
    val console: @Composable (Modifier) -> Unit = { m ->
        LazyColumn(state = list, modifier = m.console().padding(Space.S)) {
            items(shown, key = { it.seq }) { e ->
                Text(
                    BleLog.format(e),
                    color = when (e.kind) {
                        BleLog.Kind.TX -> scheme.onSurface
                        BleLog.Kind.RX -> H4.Green
                        BleLog.Kind.CONN, BleLog.Kind.INFO -> scheme.tertiary
                        BleLog.Kind.ERR -> scheme.error
                        BleLog.Kind.SCAN -> scheme.onSurfaceVariant
                    },
                    fontFamily = FontFamily.Monospace, fontSize = 10.sp, lineHeight = 13.sp,
                )
            }
        }
    }
    // Landscape: the filter column can scroll under the tabs. The log itself is a card of its own.
    val filterScroll = rememberScrollState()
    ScrollEdge(filterScroll)
    BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = Space.Screen)) {
        if (twoPane) {
            // Landscape: the filters stacked in a narrow side column, so the log gets the full height.
            Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(Space.L)) {
                // M3 filter chips: as wide as their label, wrapping onto the next line.
                Column(
                    Modifier.width(232.dp).fillMaxHeight().verticalScroll(filterScroll),
                ) {
                    ChipFlow(Modifier.padding(top = Space.S)) {
                        filters.forEach { (key, label) -> ChoiceChip(label, filter == key) { filter = key } }
                    }
                    VGap(Space.S)
                    status()
                    pause(Modifier.textOnStartEdge())
                }
                console(Modifier.weight(1f).fillMaxHeight().padding(bottom = Space.L))
            }
        } else Column(Modifier.fillMaxSize()) {
            // The same M3 filter chips as in landscape: as wide as their label, wrapping onto the next line.
            ChipFlow(Modifier.fillMaxWidth().padding(vertical = Space.S)) {
                filters.forEach { (key, label) -> ChoiceChip(label, filter == key) { filter = key } }
            }
            Row(Modifier.padding(vertical = Space.XS), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { status() }
                pause(Modifier.textOnEndEdge())
            }
            console(Modifier.fillMaxSize().padding(bottom = Space.L))
        }
    }
}

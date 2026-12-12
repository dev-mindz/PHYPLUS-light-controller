package com.h4control.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.filled.Check
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.BoxWithConstraints
import android.content.Context
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.h4control.H4App
import com.h4control.TestRunner
import com.h4control.ble.BleLog
import com.h4control.ble.KingtoProtocol
import com.h4control.ble.LinkState
import com.h4control.ble.Protocol
import kotlinx.coroutines.delay
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val SHOWN_LINES = 2_000

/** Blue for connection lines in the log console (a fixed data colour, like RX green). */
private val LogBlue = Color(0xFF7DB7FF)

@Composable
fun DebugScreen(vm: MainViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    var tab by rememberSaveable { mutableStateOf(0) }
    val diag by vm.c.diagnoser.state.collectAsStateWithLifecycle()
    // A diagnosis report is a detail page: one back arrow (top bar or system back) returns to the
    // device list, and the tabs hide until then.
    val report = diag.report.takeIf { tab == 3 }
    BackHandler { if (report != null) vm.c.diagnoser.closeReport() else onBack() }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
        if (report != null) {
            BeamTopBar(report.advert?.name ?: "No name", onBack = { vm.c.diagnoser.closeReport() })
        } else {
            BeamTopBar("Debug", onBack = onBack) {
                IconButton(onClick = { BleLog.clear() }) { Icon(Icons.Rounded.DeleteSweep, "Clear log") }
                IconButton(onClick = { shareText(context, "h4-log", BleLog.export(vm.c.exportHeader())) }) {
                    Icon(Icons.Rounded.Share, "Share log")
                }
            }
            BeamSegmented(
                listOf("Log", "Tools", "Test", "Diagnose"), tab,
                Modifier.fillMaxWidth().padding(horizontal = Space.Screen), height = 40.dp,
            ) { tab = it }
            VGap(Space.S)
        }
        when (tab) {
            0 -> LogTab()
            1 -> ToolsTab(vm)
            2 -> TestTab(vm)
            else -> DiagnoseTab(vm)
        }
    }
}

// ---------------------------------------------------------------------- log

@Composable
private fun LogTab() {
    var paused by rememberSaveable { mutableStateOf(false) }
    var filter by rememberSaveable { mutableStateOf<String?>(null) }
    var entries by remember { mutableStateOf(BleLog.snapshot()) }
    val list = rememberLazyListState()
    val scheme = MaterialTheme.colorScheme

    // Refresh a few times per second instead of on every frame (strobes log ~100 lines/s).
    LaunchedEffect(paused) {
        var last = -1L
        while (!paused) {
            val v = BleLog.version.value
            if (v != last) {
                last = v
                entries = BleLog.snapshot()
            }
            delay(300)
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
    val pause: @Composable () -> Unit = {
        TextButton(onClick = { paused = !paused }) {
            Icon(if (paused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause, null, Modifier.size(ButtonDefaults.IconSize))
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
                        BleLog.Kind.CONN, BleLog.Kind.INFO -> LogBlue
                        BleLog.Kind.ERR -> scheme.error
                        BleLog.Kind.SCAN -> scheme.onSurfaceVariant
                    },
                    fontFamily = FontFamily.Monospace, fontSize = 10.sp, lineHeight = 13.sp,
                )
            }
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = Space.Screen)) {
        if (maxWidth > maxHeight && maxWidth >= 600.dp) {
            // Landscape: the filters stacked in a narrow side column, so the log gets the full height.
            Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(Space.L)) {
                // Two chips per row: all six filters and the pause button fit on a phone held sideways.
                Column(
                    Modifier.width(232.dp).fillMaxHeight().verticalScroll(rememberScrollState()),
                ) {
                    filters.chunked(2).forEach { pair ->
                        Row(horizontalArrangement = Arrangement.spacedBy(Space.S)) {
                            pair.forEach { (key, label) ->
                                val on = filter == key
                                FilterChip(
                                    selected = on, onClick = { filter = key },
                                    label = { Text(label) },
                                    leadingIcon = if (on) {
                                        { Icon(Icons.Filled.Check, null, Modifier.size(FilterChipDefaults.IconSize)) }
                                    } else null,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                    VGap(Space.S)
                    status()
                    pause()
                }
                console(Modifier.weight(1f).fillMaxHeight().padding(bottom = Space.L))
            }
        } else Column(Modifier.fillMaxSize()) {
            BeamSegmented(
                filters.map { it.second }, filters.indexOfFirst { it.first == filter },
                Modifier.fillMaxWidth(), height = 40.dp,
            ) { filter = filters[it].first }
            Row(Modifier.padding(vertical = Space.XS), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { status() }
                pause()
            }
            console(Modifier.fillMaxSize().padding(bottom = Space.L))
        }
    }
}

// ---------------------------------------------------------------------- tools

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ToolsTab(vm: MainViewModel) {
    val context = LocalContext.current
    val cfg by vm.config.collectAsStateWithLifecycle()
    val links by vm.links.collectAsStateWithLifecycle()
    val rate by vm.c.rateTest.collectAsStateWithLifecycle()
    val scheme = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    // Re-read the counters a couple of times per second.
    var tick by remember { mutableStateOf(0) }
    LaunchedEffect(Unit) { while (true) { delay(500); tick++ } }

    val assigned = cfg.slots.filter { it.mac != null }
    var target by rememberSaveable { mutableStateOf<String?>(null) } // null = all
    var hexText by rememberSaveable { mutableStateOf("31 02 01 FE") }
    var addCrc by rememberSaveable { mutableStateOf(true) }
    var crash by remember { mutableStateOf(H4App.crashFile(context.applicationContext as H4App).takeIf { it.exists() }) }

    fun targets() = target?.let { listOf(it) } ?: assigned.mapNotNull { it.mac }
    fun quick(build: (max: Boolean) -> ByteArray) =
        targets().forEach { mac -> vm.c.sendRaw(mac, build(links[mac]?.isMax == true)) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = Space.Screen)) {
        // ------------------------------------------------ lamps
        SectionHeader("Lamps", top = Space.S)
        if (assigned.isEmpty()) Text("No lamps assigned yet.", style = type.bodyMedium, color = scheme.onSurfaceVariant)
        assigned.forEach { slot ->
            val mac = slot.mac!!
            val l = links[mac]
            val s = BleLog.stats(mac)
            tick // read so this block refreshes
            GroupCard(Modifier.padding(bottom = Space.Gutter)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Dot(when (l?.state) { LinkState.READY -> H4.Green; LinkState.CONNECTING -> H4.Warn; else -> scheme.error })
                    Gap(Space.M)
                    Column(Modifier.weight(1f)) {
                        Text(slot.name, style = type.titleMedium, color = scheme.onSurface)
                        Text(mac, style = type.bodySmall, color = scheme.onSurfaceVariant, fontFamily = FontFamily.Monospace)
                    }
                }
                Mono(
                    "state=${l?.state ?: "-"}  kind=${l?.kind ?: "-"}  max=${l?.isMax == true}  highlight=${l?.supportsHighLight == true}\n" +
                        "tx=${s.tx.get()}  fail=${s.txFail.get()}  noAck=${s.noCallback.get()}  " +
                        "ack≈${"%.1f".format(s.avgLatencyMs)}ms  rx=${s.rx.get()}\n" +
                        "last disconnect=${s.lastDisconnectStatus?.let(BleLog::gattStatus) ?: "-"}\n" +
                        "services=${s.services ?: "-"}\n" +
                        "last rx=${s.lastRx ?: "-"}",
                    Modifier.padding(top = Space.M),
                )
            }
        }

        // ------------------------------------------------ target
        SectionHeader("Send to")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.S), verticalArrangement = Arrangement.spacedBy(Space.S)) {
            ChoiceChip("All lamps", target == null) { target = null }
            assigned.forEach { s -> ChoiceChip(s.name, target == s.mac) { target = s.mac } }
        }

        // ------------------------------------------------ quick commands
        SectionHeader("Quick commands")
        CommandRow(
            "Query model" to { quick { Protocol.QUERY_MODEL } },
            "Query highlight" to { quick { Protocol.QUERY_HIGHLIGHT } },
            "White 100%" to { quick { Protocol.setColor(it, 100f, 100f) } },
            "Yellow 100%" to { quick { Protocol.setColor(it, 0f, 100f) } },
            "Off byte 0x00" to { quick { Protocol.setColor(it, 100f, 0f, 0x00) } },
            "Off byte 0x01" to { quick { Protocol.setColor(it, 100f, 0f, 0x01) } },
            "HW flash on" to { quick { Protocol.firmwareFlash(it, true) } },
            "HW flash off" to { quick { Protocol.firmwareFlash(it, false) } },
            "Highlight on" to { quick { Protocol.highLight(true) } },
            "Highlight off" to { quick { Protocol.highLight(false) } },
        )
        SectionHeader("Kingto lamps", supporting = "Experimental")
        CommandRow(
            "Power on" to { quick { KingtoProtocol.POWER_ON } },
            "Power off" to { quick { KingtoProtocol.POWER_OFF } },
            "White 100%" to { quick { KingtoProtocol.dim(100f, 100f) } },
            "Yellow 100%" to { quick { KingtoProtocol.dim(0f, 100f) } },
            "Mix 50%" to { quick { KingtoProtocol.dim(50f, 50f) } },
            "Flash" to { quick { KingtoProtocol.dim(50f, 100f, KingtoProtocol.MODE_FLASH_MIX) } },
            "Query state" to { quick { KingtoProtocol.QUERY_STATE } },
            "Query settings" to { quick { KingtoProtocol.QUERY_SETTINGS } },
            "Challenge" to { quick { KingtoProtocol.challenge() } },
            "PIN 1234" to { quick { KingtoProtocol.pin("1234")!! } },
        )
        SupportingText("Replies from the lamp show up in the Log tab as green RX lines.", Modifier.padding(top = Space.S))

        // ------------------------------------------------ raw console
        SectionHeader("Raw frame")
        GroupCard {
            OutlinedTextField(
                value = hexText,
                onValueChange = { hexText = it },
                singleLine = true,
                label = { Text("Hex bytes") },
                textStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 15.sp),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("31 02 01 FE", fontFamily = FontFamily.Monospace) },
            )
            val parsed = Protocol.parseHex(hexText)?.let { if (addCrc) Protocol.withCrc(it) else it }
            Mono(
                if (parsed == null) "Not valid hex (pairs like 31 02 01 FE)"
                else "Frame: ${Protocol.hex(parsed)}   ${Protocol.describe(parsed)}",
                Modifier.padding(top = Space.S),
                color = if (parsed == null) scheme.error else scheme.onSurfaceVariant,
            )
            VGap(Space.M)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Switch(checked = addCrc, onCheckedChange = { addCrc = it })
                Gap(Space.M)
                Text("Add CRC-8", style = type.bodyLarge, color = scheme.onSurface, modifier = Modifier.weight(1f))
                Button(
                    onClick = { parsed?.let { b -> targets().forEach { vm.c.sendRaw(it, b) } } },
                    enabled = parsed != null,
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Send, null, Modifier.size(ButtonDefaults.IconSize))
                    Gap(ButtonDefaults.IconSpacing)
                    Text("Send")
                }
            }
        }

        // ------------------------------------------------ rate test
        SectionHeader("Write speed test")
        GroupCard {
            Text(
                "Flashes all assigned lamps as fast as possible for 5s and measures how many frames per second get through.",
                style = type.bodyMedium, color = scheme.onSurfaceVariant,
            )
            VGap(Space.M)
            Row(verticalAlignment = Alignment.CenterVertically) {
                FilledTonalButton(onClick = { vm.c.runRateTest(5) }) {
                    Icon(Icons.Rounded.Speed, null, Modifier.size(ButtonDefaults.IconSize))
                    Gap(ButtonDefaults.IconSpacing)
                    Text("Run 5s test")
                }
                Gap(Space.M)
                Text(rate ?: "", style = type.bodySmall, color = scheme.onSurface, fontFamily = FontFamily.Monospace)
            }
        }

        // ------------------------------------------------ settings / crash
        SectionHeader("Other")
        Text(
            "Debug mode also writes everything to logcat (tag H4BLE) and logs scan adverts with raw data. " +
                "With a laptop: adb logcat -s H4BLE",
            style = type.bodyMedium, color = scheme.onSurfaceVariant,
        )
        crash?.let { f ->
            VGap(Space.M)
            Card(
                Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = scheme.errorContainer, contentColor = scheme.onErrorContainer),
            ) {
                Column(Modifier.padding(Space.L)) {
                    Text("Last crash", style = type.titleMedium)
                    Mono(f.readLines().take(3).joinToString("\n"), Modifier.padding(top = Space.S), color = scheme.onErrorContainer)
                    VGap(Space.M)
                    Row(horizontalArrangement = Arrangement.spacedBy(Space.S)) {
                        Button(
                            onClick = { shareText(context, "h4-crash", f.readText()) },
                            colors = ButtonDefaults.buttonColors(containerColor = scheme.error, contentColor = scheme.onError),
                        ) {
                            Icon(Icons.Rounded.Share, null, Modifier.size(ButtonDefaults.IconSize))
                            Gap(ButtonDefaults.IconSpacing)
                            Text("Share crash")
                        }
                        TextButton(
                            onClick = { f.delete(); crash = null },
                            colors = ButtonDefaults.textButtonColors(contentColor = scheme.onErrorContainer),
                        ) {
                            Icon(Icons.Rounded.Delete, null, Modifier.size(ButtonDefaults.IconSize))
                            Gap(ButtonDefaults.IconSpacing)
                            Text("Delete")
                        }
                    }
                }
            }
        }
        VGap(Space.L)
        OutlinedButton(onClick = { vm.c.setDebug(false) }, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Rounded.BugReport, null, Modifier.size(ButtonDefaults.IconSize))
            Gap(ButtonDefaults.IconSpacing)
            Text("Turn debug mode off")
        }
        VGap(Space.XXL)
    }
}

// ---------------------------------------------------------------------- test sequence

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TestTab(vm: MainViewModel) {
    val context = LocalContext.current
    val runner = vm.c.tests
    val st by runner.state.collectAsStateWithLifecycle()
    val saved = remember(st.report) { runner.lastReportFile().takeIf { it.exists() } }
    val scheme = MaterialTheme.colorScheme
    val type = MaterialTheme.typography

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = Space.Screen)) {
        // While the test runs the step card moves to the top, so question and answers fit on screen.
        if (!st.running) {
            SectionHeader("Test sequence", top = Space.S)
            Text(
                "Always the same steps, so results can be compared between days, lamps and app versions:",
                style = type.bodyMedium, color = scheme.onSurfaceVariant,
            )
            VGap(Space.S)
            listOf(
                "Model query", "Brightness ramp per colour", "Low end", "Off byte 0x00 / 0x01", "Colour check",
                "Write speed", "Strobe 5 / 10 / 20 Hz", "Firmware flash", "Summary",
            ).forEachIndexed { i, step ->
                Row(Modifier.padding(vertical = 2.dp)) {
                    Text("${i + 1}", style = type.bodyMedium, color = scheme.primary, modifier = Modifier.size(width = 24.dp, height = 20.dp))
                    Text(step, style = type.bodyMedium, color = scheme.onSurface)
                }
            }
            VGap(Space.S)
            Text(
                "Stand where you can see the lamps. The test stops at a few points and asks what you see. Takes about 2 minutes.",
                style = type.bodyMedium, color = scheme.onSurfaceVariant,
            )
            VGap(Space.L)
        } else {
            VGap(Space.S)
        }
        if (!st.running) {
            Button(onClick = { runner.start() }, modifier = Modifier.fillMaxWidth().height(56.dp)) {
                Icon(Icons.Rounded.PlayArrow, null)
                Gap(ButtonDefaults.IconSpacing)
                Text("Start test sequence", style = type.titleMedium)
            }
        } else {
            GroupCard {
                // Runner step text is "3/9  Low end": show the counter as a label above the name.
                val m = Regex("""^(\d+)/(\d+)\s+(.*)$""").find(st.step)
                if (m != null) {
                    Text("Step ${m.groupValues[1]} of ${m.groupValues[2]}", style = type.labelLarge, color = scheme.onSurfaceVariant)
                    VGap(Space.XS)
                }
                Text(m?.groupValues?.get(3) ?: st.step, style = type.titleMedium, color = scheme.primary)
                VGap(Space.M)
                LinearProgressIndicator(progress = { st.progress }, modifier = Modifier.fillMaxWidth())
                st.question?.let { q ->
                    VGap(Space.XL)
                    Text(q.text, style = type.titleLarge, color = scheme.onSurface)
                    VGap(Space.L)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.S), verticalArrangement = Arrangement.spacedBy(Space.S)) {
                        q.options.filter { it != TestRunner.REPEAT }.forEach { o ->
                            FilledTonalButton(onClick = { runner.answer(o) }, modifier = Modifier.height(48.dp)) {
                                Text(answerLabel(o), style = type.labelLarge)
                            }
                        }
                    }
                    if (TestRunner.REPEAT in q.options) {
                        VGap(Space.S)
                        OutlinedButton(onClick = { runner.answer(TestRunner.REPEAT) }) {
                            IconLabel(Icons.Rounded.Replay, "Repeat step")
                        }
                    }
                }
                VGap(Space.L)
                HorizontalDivider(color = scheme.outlineVariant)
                VGap(Space.S)
                TextButton(onClick = { runner.cancel() }) { IconLabel(Icons.Rounded.Close, "Cancel test") }
            }
        }
        if (saved != null && !st.running) {
            SectionHeader("Last report")
            GroupCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        SimpleDateFormat("d MMM HH:mm", Locale.getDefault()).format(Date(saved.lastModified())),
                        style = type.titleMedium, color = scheme.onSurface, modifier = Modifier.weight(1f),
                    )
                    Button(
                        onClick = { shareText(context, "h4-test-report", saved.readText() + "\n\n" + BleLog.export("---- full log ----")) },
                    ) {
                        Icon(Icons.Rounded.Share, null, Modifier.size(ButtonDefaults.IconSize))
                        Gap(ButtonDefaults.IconSpacing)
                        Text("Share report")
                    }
                }
                Mono(
                    saved.readLines().let { l -> l.dropWhile { !it.startsWith("== SUMMARY") }.take(14).joinToString("\n") },
                    Modifier.padding(top = Space.M),
                )
            }
        }
        VGap(Space.XXL)
    }
}

// ---------------------------------------------------------------------- bits

/** Answers are stored in capitals in the report ("NOT SURE"); buttons show them in sentence case. */
private fun answerLabel(a: String) = a.lowercase().replaceFirstChar { it.uppercase() }

/** Monospace data text (body-small size) in on-surface-variant. */
@Composable
internal fun Mono(text: String, modifier: Modifier = Modifier, color: Color = MaterialTheme.colorScheme.onSurfaceVariant) = Text(
    text, color = color, fontSize = 11.sp, fontFamily = FontFamily.Monospace, lineHeight = 15.sp, modifier = modifier,
)

/** Dark well for raw log / report text: surface-container-lowest, medium corners. */
@Composable
internal fun Modifier.console(): Modifier =
    clip(RoundedCornerShape(Corner.M)).background(MaterialTheme.colorScheme.surfaceContainerLowest)

/** M3 filter chip used as a single choice: a check icon when selected. */
@Composable
private fun ChoiceChip(label: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label) },
        leadingIcon = if (selected) {
            { Icon(Icons.Rounded.Check, null, Modifier.size(FilterChipDefaults.IconSize)) }
        } else null,
    )
}

/** Wrapping row of outlined command buttons (sentence-case labels). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CommandRow(vararg commands: Pair<String, () -> Unit>) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.S), verticalArrangement = Arrangement.spacedBy(Space.S)) {
        commands.forEach { (label, run) -> OutlinedButton(onClick = run) { Text(label) } }
    }
}

/** Button content: a leading 18 dp icon and a label, as M3 buttons with an icon use. */
@Composable
internal fun IconLabel(icon: ImageVector, label: String) {
    Icon(icon, null, Modifier.size(ButtonDefaults.IconSize))
    Spacer(Modifier.size(ButtonDefaults.IconSpacing))
    Text(label)
}

/** Save text in the cache and open Android's share sheet (WhatsApp, mail, Drive, Claude app, …). */
internal fun shareText(context: Context, prefix: String, text: String, ext: String = "txt") {
    val dir = File(context.cacheDir, "logs").apply { mkdirs() }
    dir.listFiles()?.sortedBy { it.lastModified() }?.dropLast(5)?.forEach { it.delete() }
    val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
    val file = File(dir, "$prefix-$stamp.$ext").apply { writeText(text) }
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.logs", file)
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_SUBJECT, file.name)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(send, "Share log").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

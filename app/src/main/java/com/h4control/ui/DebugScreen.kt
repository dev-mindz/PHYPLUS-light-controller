package com.h4control.ui

import android.content.Context
import android.content.Intent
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.h4control.H4App
import com.h4control.ble.BleLog
import com.h4control.ble.LinkState
import com.h4control.ble.KingtoProtocol
import com.h4control.ble.Protocol
import kotlinx.coroutines.delay
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val SHOWN_LINES = 2_000

@Composable
fun DebugScreen(vm: MainViewModel, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    var tab by rememberSaveable { mutableStateOf(0) }

    Column(Modifier.fillMaxSize().background(H4.Bg)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = H4.Text)
            }
            Text("DEBUG", color = H4.Text, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.weight(1f))
            SmallButton("CLEAR") { BleLog.clear() }
            Gap(8.dp)
            Row(
                Modifier.clip(RoundedCornerShape(50)).background(H4.Amber)
                    .clickable { shareText(context, "h4-log", BleLog.export(vm.c.exportHeader())) }
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Filled.Share, null, tint = Color.Black, modifier = Modifier.height(16.dp))
                Gap(6.dp)
                Text("SHARE LOG", color = Color.Black, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
            Gap(8.dp)
        }
        Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("LOG", "TOOLS", "TEST", "DIAGNOSE").forEachIndexed { i, label ->
                Toggle(label, tab == i, Modifier.weight(if (i == 3) 1.45f else 0.85f)) { tab = i }
            }
        }
        Spacer(Modifier.height(8.dp))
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

    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(null, "TX", "RX", "CONN", "ERR", "SCAN").forEach { k ->
                Toggle(k ?: "ALL", filter == k, Modifier.weight(1f), small = true) { filter = k }
            }
        }
        Row(Modifier.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "${shown.size} lines" + if (paused) " · PAUSED" else " · live",
                color = if (paused) H4.Amber else H4.Muted, fontSize = 12.sp, modifier = Modifier.weight(1f),
            )
            SmallButton(if (paused) "RESUME" else "PAUSE") { paused = !paused }
        }
        LazyColumn(
            state = list,
            modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(10.dp)).background(Color(0xFF050506))
                .padding(6.dp),
        ) {
            items(shown, key = { it.seq }) { e ->
                Text(
                    BleLog.format(e),
                    color = when (e.kind) {
                        BleLog.Kind.TX -> H4.Text
                        BleLog.Kind.RX -> H4.Green
                        BleLog.Kind.CONN, BleLog.Kind.INFO -> Color(0xFF7DB7FF)
                        BleLog.Kind.ERR -> H4.Red
                        BleLog.Kind.SCAN -> H4.Muted
                    },
                    fontFamily = FontFamily.Monospace, fontSize = 10.sp, lineHeight = 13.sp,
                )
            }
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

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
    ) {
        // ------------------------------------------------ lamps
        SectionLabel("LAMPS")
        Spacer(Modifier.height(6.dp))
        if (assigned.isEmpty()) Text("No lamps assigned yet.", color = H4.Muted, fontSize = 13.sp)
        assigned.forEach { slot ->
            val mac = slot.mac!!
            val l = links[mac]
            val s = BleLog.stats(mac)
            tick // read so this block refreshes
            Column(Modifier.fillMaxWidth().padding(bottom = 8.dp).card().padding(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Dot(when (l?.state) { LinkState.READY -> H4.Green; LinkState.CONNECTING -> H4.Amber; else -> H4.Red })
                    Gap(8.dp)
                    Text(slot.name, color = H4.Text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    Gap(8.dp)
                    Text(mac, color = H4.Muted, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                }
                Mono(
                    "state=${l?.state ?: "-"}  kind=${l?.kind ?: "-"}  max=${l?.isMax == true}  highlight=${l?.supportsHighLight == true}\n" +
                        "tx=${s.tx.get()}  fail=${s.txFail.get()}  noAck=${s.noCallback.get()}  " +
                        "ack≈${"%.1f".format(s.avgLatencyMs)}ms  rx=${s.rx.get()}\n" +
                        "last disconnect=${s.lastDisconnectStatus?.let(BleLog::gattStatus) ?: "-"}\n" +
                        "services=${s.services ?: "-"}\n" +
                        "last rx=${s.lastRx ?: "-"}",
                )
            }
        }

        // ------------------------------------------------ target
        Spacer(Modifier.height(10.dp))
        SectionLabel("SEND TO")
        Spacer(Modifier.height(6.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Toggle("ALL", target == null, small = true) { target = null }
            assigned.forEach { s -> Toggle(s.name.uppercase(), target == s.mac, small = true) { target = s.mac } }
        }

        // ------------------------------------------------ quick commands
        Spacer(Modifier.height(14.dp))
        SectionLabel("QUICK COMMANDS")
        Spacer(Modifier.height(6.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SmallButton("QUERY MODEL") { quick { Protocol.QUERY_MODEL } }
            SmallButton("QUERY HIGHLIGHT") { quick { Protocol.QUERY_HIGHLIGHT } }
            SmallButton("WHITE 100%") { quick { Protocol.setColor(it, 100f, 100f) } }
            SmallButton("YELLOW 100%") { quick { Protocol.setColor(it, 0f, 100f) } }
            SmallButton("BRIGHT 0x00") { quick { Protocol.setColor(it, 100f, 0f, 0x00) } }
            SmallButton("BRIGHT 0x01") { quick { Protocol.setColor(it, 100f, 0f, 0x01) } }
            SmallButton("HW FLASH ON") { quick { Protocol.firmwareFlash(it, true) } }
            SmallButton("HW FLASH OFF") { quick { Protocol.firmwareFlash(it, false) } }
            SmallButton("HIGHLIGHT ON") { quick { Protocol.highLight(true) } }
            SmallButton("HIGHLIGHT OFF") { quick { Protocol.highLight(false) } }
        }
        Spacer(Modifier.height(10.dp))
        SectionLabel("KINGTO LAMPS (EXPERIMENTAL)")
        Spacer(Modifier.height(6.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SmallButton("K POWER ON") { quick { KingtoProtocol.POWER_ON } }
            SmallButton("K POWER OFF") { quick { KingtoProtocol.POWER_OFF } }
            SmallButton("K WHITE 100%") { quick { KingtoProtocol.dim(100f, 100f) } }
            SmallButton("K YELLOW 100%") { quick { KingtoProtocol.dim(0f, 100f) } }
            SmallButton("K MIX 50%") { quick { KingtoProtocol.dim(50f, 50f) } }
            SmallButton("K FLASH") { quick { KingtoProtocol.dim(50f, 100f, KingtoProtocol.MODE_FLASH_MIX) } }
            SmallButton("K QUERY STATE") { quick { KingtoProtocol.QUERY_STATE } }
            SmallButton("K QUERY SETTINGS") { quick { KingtoProtocol.QUERY_SETTINGS } }
            SmallButton("K CHALLENGE") { quick { KingtoProtocol.challenge() } }
            SmallButton("K PIN 1234") { quick { KingtoProtocol.pin("1234")!! } }
        }
        Text(
            "Replies from the lamp show up in the LOG tab as green RX lines.",
            color = H4.Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp),
        )

        // ------------------------------------------------ raw console
        Spacer(Modifier.height(14.dp))
        SectionLabel("RAW FRAME")
        Spacer(Modifier.height(6.dp))
        OutlinedTextField(
            value = hexText,
            onValueChange = { hexText = it },
            singleLine = true,
            textStyle = androidx.compose.ui.text.TextStyle(color = H4.Text, fontFamily = FontFamily.Monospace, fontSize = 15.sp),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = H4.Amber, unfocusedBorderColor = H4.Border),
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("31 02 01 FE", color = H4.Muted, fontFamily = FontFamily.Monospace) },
        )
        val parsed = Protocol.parseHex(hexText)?.let { if (addCrc) Protocol.withCrc(it) else it }
        Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Switch(
                checked = addCrc, onCheckedChange = { addCrc = it },
                colors = SwitchDefaults.colors(checkedTrackColor = H4.Amber, checkedThumbColor = Color.Black),
            )
            Gap(8.dp)
            Text("Add CRC-8", color = H4.Text, fontSize = 14.sp, modifier = Modifier.weight(1f))
            Box(
                Modifier.clip(RoundedCornerShape(50)).background(if (parsed != null) H4.Amber else H4.Surface2)
                    .clickable(enabled = parsed != null) { parsed?.let { b -> targets().forEach { vm.c.sendRaw(it, b) } } }
                    .padding(horizontal = 20.dp, vertical = 10.dp),
            ) { Text("SEND", color = if (parsed != null) Color.Black else H4.Muted, fontWeight = FontWeight.Bold) }
        }
        Mono(
            if (parsed == null) "Not valid hex (pairs like 31 02 01 FE)"
            else "→ ${Protocol.hex(parsed)}   ${Protocol.describe(parsed)}",
        )

        // ------------------------------------------------ rate test
        Spacer(Modifier.height(14.dp))
        SectionLabel("WRITE SPEED TEST")
        Text(
            "Flashes all assigned lamps as fast as possible for 5 s and measures how many frames per second get through.",
            color = H4.Muted, fontSize = 12.sp, modifier = Modifier.padding(vertical = 6.dp),
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            SmallButton("RUN 5 s TEST") { vm.c.runRateTest(5) }
            Gap(12.dp)
            Text(rate ?: "", color = H4.Text, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
        }

        // ------------------------------------------------ settings / crash
        Spacer(Modifier.height(14.dp))
        SectionLabel("OTHER")
        Spacer(Modifier.height(6.dp))
        Text(
            "Debug mode also writes everything to logcat (tag H4BLE) and logs scan adverts with raw data. " +
                "With a laptop: adb logcat -s H4BLE",
            color = H4.Muted, fontSize = 12.sp,
        )
        crash?.let { f ->
            Spacer(Modifier.height(10.dp))
            Column(Modifier.fillMaxWidth().card(borderColor = H4.Red).padding(12.dp)) {
                Text("LAST CRASH", color = H4.Red, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Mono(f.readLines().take(3).joinToString("\n"))
                Row(Modifier.padding(top = 8.dp)) {
                    SmallButton("SHARE CRASH") { shareText(context, "h4-crash", f.readText()) }
                    Gap(8.dp)
                    SmallButton("DELETE") { f.delete(); crash = null }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        SmallButton("TURN DEBUG MODE OFF") { vm.c.setDebug(false) }
        Spacer(Modifier.height(30.dp))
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

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
    ) {
        Text(
            "Always the same steps, so results can be compared between days, lamps and app versions:\n" +
                "1 model query · 2 brightness ramp per colour · 3 low end · 4 off byte 0x00 / 0x01 · " +
                "5 colour check · 6 write speed · 7 strobe 5/10/20 Hz · 8 firmware flash · 9 summary.\n" +
                "Stand where you can see the lamps. The test stops at a few points and asks what you see. Takes about 2 minutes.",
            color = H4.Muted, fontSize = 13.sp, lineHeight = 18.sp,
        )
        Spacer(Modifier.height(14.dp))
        if (!st.running) {
            Box(
                Modifier.fillMaxWidth().height(56.dp).clip(RoundedCornerShape(50)).background(H4.Amber)
                    .clickable { runner.start() },
                contentAlignment = Alignment.Center,
            ) { Text("START TEST SEQUENCE", color = Color.Black, fontSize = 16.sp, fontWeight = FontWeight.Bold) }
        } else {
            Column(Modifier.fillMaxWidth().card(borderColor = H4.Amber).padding(16.dp)) {
                Text(st.step, color = H4.Amber, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(50)).background(H4.Surface2)) {
                    Box(Modifier.fillMaxWidth(st.progress).height(6.dp).background(H4.Amber))
                }
                st.question?.let { q ->
                    Spacer(Modifier.height(16.dp))
                    Text(q.text, color = H4.Text, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, lineHeight = 24.sp)
                    Spacer(Modifier.height(12.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        q.options.forEach { o ->
                            Box(
                                Modifier.clip(RoundedCornerShape(50)).background(H4.Text)
                                    .clickable { runner.answer(o) }.padding(horizontal = 18.dp, vertical = 12.dp),
                            ) { Text(o, color = Color.Black, fontSize = 15.sp, fontWeight = FontWeight.Bold) }
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
                SmallButton("CANCEL TEST") { runner.cancel() }
            }
        }
        if (saved != null && !st.running) {
            Spacer(Modifier.height(16.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Last report: " + SimpleDateFormat("d MMM HH:mm", Locale.getDefault()).format(Date(saved.lastModified())),
                    color = H4.Text, fontSize = 14.sp, modifier = Modifier.weight(1f),
                )
                Box(
                    Modifier.clip(RoundedCornerShape(50)).background(H4.Amber)
                        .clickable { shareText(context, "h4-test-report", saved.readText() + "\n\n" + BleLog.export("---- full log ----")) }
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                ) { Text("SHARE REPORT", color = Color.Black, fontSize = 13.sp, fontWeight = FontWeight.Bold) }
            }
            Spacer(Modifier.height(8.dp))
            Mono(saved.readLines().let { l -> l.dropWhile { !it.startsWith("== SUMMARY") }.take(14).joinToString("\n") })
        }
        Spacer(Modifier.height(30.dp))
    }
}

// ---------------------------------------------------------------------- bits

@Composable
internal fun Mono(text: String) = Text(
    text, color = H4.Muted, fontSize = 11.sp, fontFamily = FontFamily.Monospace, lineHeight = 15.sp,
    modifier = Modifier.padding(top = 6.dp),
)

@Composable
internal fun SmallButton(label: String, onClick: () -> Unit) {
    Box(
        Modifier.clip(RoundedCornerShape(50)).border(1.dp, H4.Border, RoundedCornerShape(50))
            .background(H4.Surface2).clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 8.dp),
    ) { Text(label, color = H4.Text, fontSize = 12.sp, fontWeight = FontWeight.SemiBold) }
}

@Composable
internal fun Toggle(label: String, on: Boolean, modifier: Modifier = Modifier, small: Boolean = false, onClick: () -> Unit) {
    Box(
        modifier.clip(RoundedCornerShape(50))
            .background(if (on) H4.Text else H4.Surface2)
            .border(1.dp, if (on) H4.Text else H4.Border, RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(horizontal = if (small) 8.dp else 12.dp, vertical = if (small) 6.dp else 9.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label, color = if (on) Color.Black else H4.Text, fontSize = if (small) 11.sp else 13.sp,
            fontWeight = FontWeight.SemiBold, maxLines = 1,
        )
    }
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

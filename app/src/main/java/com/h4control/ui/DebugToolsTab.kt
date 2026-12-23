package com.h4control.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.h4control.H4App
import com.h4control.ble.BleLog
import com.h4control.ble.DEFAULT_KINGTO_PIN
import com.h4control.ble.KingtoProtocol
import com.h4control.ble.LinkState
import com.h4control.ble.Protocol
import kotlinx.coroutines.delay

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ToolsTab(vm: MainViewModel) {
    val context = LocalContext.current
    val cfg by vm.config.collectAsStateWithLifecycle()
    val links by vm.links.collectAsStateWithLifecycle()
    val rate by vm.c.debugTools.rateTest.collectAsStateWithLifecycle()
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
        targets().forEach { mac -> vm.c.debugTools.sendRaw(mac, build(links[mac]?.isMax == true)) }

    val scroll = rememberScrollState()
    ScrollEdge(scroll)
    Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(horizontal = Space.Screen)) {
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
            "PIN $DEFAULT_KINGTO_PIN" to { quick { KingtoProtocol.pin(DEFAULT_KINGTO_PIN)!! } },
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
                    onClick = { parsed?.let { b -> targets().forEach { vm.c.debugTools.sendRaw(it, b) } } },
                    enabled = parsed != null,
                ) {
                    Icon(Sym.Send, null, Modifier.size(ButtonDefaults.IconSize))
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
                FilledTonalButton(onClick = { vm.c.debugTools.runRateTest(5) }) {
                    Icon(Sym.Speed, null, Modifier.size(ButtonDefaults.IconSize))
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
                            Icon(Sym.Share, null, Modifier.size(ButtonDefaults.IconSize))
                            Gap(ButtonDefaults.IconSpacing)
                            Text("Share crash")
                        }
                        TextButton(
                            onClick = { f.delete(); crash = null },
                            colors = ButtonDefaults.textButtonColors(contentColor = scheme.onErrorContainer),
                        ) {
                            Icon(Sym.Delete, null, Modifier.size(ButtonDefaults.IconSize))
                            Gap(ButtonDefaults.IconSpacing)
                            Text("Delete")
                        }
                    }
                }
            }
        }
        VGap(Space.L)
        OutlinedButton(onClick = { vm.c.setDebug(false) }, modifier = Modifier.fillMaxWidth()) {
            Icon(Sym.BugReport, null, Modifier.size(ButtonDefaults.IconSize))
            Gap(ButtonDefaults.IconSpacing)
            Text("Turn debug mode off")
        }
        VGap(Space.XXL)
    }
}

/** Wrapping row of outlined command buttons (sentence-case labels). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CommandRow(vararg commands: Pair<String, () -> Unit>) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.S), verticalArrangement = Arrangement.spacedBy(Space.S)) {
        commands.forEach { (label, run) -> OutlinedButton(onClick = run) { Text(label) } }
    }
}

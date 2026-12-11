package com.h4control.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.h4control.ble.BulbFingerprint
import com.h4control.ble.BulbReport
import com.h4control.ble.BulbReportFormat
import com.h4control.ble.Confidence
import com.h4control.ble.DiagDevice
import com.h4control.ble.FamilyMatch

/**
 * Debug → DIAGNOSE: scan every BLE device, tap one to read its advertisement and full GATT table
 * (read-only, nothing is written), see which lamp family it matches and share the report.
 */
@Composable
internal fun DiagnoseTab(vm: MainViewModel) {
    val d = vm.c.diagnoser
    val st by d.state.collectAsStateWithLifecycle()
    DisposableEffect(Unit) { onDispose { d.stopScan() } }

    val report = st.report
    when {
        report != null -> ReportView(report, onBack = { d.closeReport() })
        st.busy != null -> Column(Modifier.fillMaxSize().padding(16.dp)) {
            Column(Modifier.fillMaxWidth().card(borderColor = H4.Amber).padding(16.dp)) {
                Text("Diagnosing ${st.busy}", color = H4.Amber, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                Text(st.step, color = H4.Text, fontSize = 14.sp)
                Spacer(Modifier.height(4.dp))
                Text("Read-only: nothing is sent to the device.", color = H4.Muted, fontSize = 12.sp)
                Spacer(Modifier.height(12.dp))
                SmallButton("CANCEL") { d.cancel() }
            }
        }
        else -> DeviceList(st.scanning, st.devices, onScan = { if (st.scanning) d.stopScan() else d.startScan() },
            onSort = { d.sortBySignal() }, onPick = { d.diagnose(it) })
    }
}

@Composable
private fun DeviceList(
    scanning: Boolean, devices: List<DiagDevice>, onScan: () -> Unit, onSort: () -> Unit, onPick: (String) -> Unit,
) {
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Text(
            "Shows every Bluetooth device nearby, not only known lamps. Tap one to connect and read its " +
                "advertisement and all services and characteristics. Nothing is written to the device. " +
                "Close the vendor app first: most bulbs accept one connection at a time.",
            color = H4.Muted, fontSize = 12.sp, lineHeight = 16.sp,
        )
        Row(Modifier.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.clip(RoundedCornerShape(50)).background(if (scanning) H4.Surface2 else H4.Amber)
                    .clickable(onClick = onScan).padding(horizontal = 16.dp, vertical = 8.dp),
            ) {
                Text(
                    if (scanning) "STOP SCAN" else "SCAN ALL DEVICES",
                    color = if (scanning) H4.Text else Color.Black, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                )
            }
            Gap(8.dp)
            SmallButton("SORT BY SIGNAL", onSort)
            Spacer(Modifier.weight(1f))
            Text("${devices.size}", color = H4.Muted, fontSize = 12.sp)
        }
        if (devices.isEmpty()) {
            Text(
                if (scanning) "Searching…" else "Tap SCAN ALL DEVICES.",
                color = H4.Muted, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp),
            )
        }
        LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(devices, key = { it.mac }) { dev ->
                val a = dev.advert
                val hint = dev.hint
                val known = hint.family != "Unknown" && hint.confidence != Confidence.WEAK
                Column(
                    Modifier.fillMaxWidth().card(borderColor = if (known) H4.Amber else H4.Border)
                        .clickable { onPick(dev.mac) }.padding(horizontal = 12.dp, vertical = 10.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            a.name ?: "(no name)", color = if (a.name != null) H4.Text else H4.Muted,
                            fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f), maxLines = 1,
                        )
                        Text("${a.rssi} dBm", color = H4.Muted, fontSize = 12.sp)
                    }
                    Text(dev.mac, color = H4.Muted, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                    val uuids = a.serviceUuids.joinToString(" ") { BulbFingerprint.shortName(it).take(8) }
                    val mfr = a.manufacturerData.keys.joinToString(" ") { "0x%04X".format(it) }
                    if (uuids.isNotEmpty() || mfr.isNotEmpty()) {
                        Text(
                            listOfNotNull(uuids.ifEmpty { null }?.let { "uuids $it" }, mfr.ifEmpty { null }?.let { "mfr $it" })
                                .joinToString("  "),
                            color = H4.Muted, fontSize = 11.sp, fontFamily = FontFamily.Monospace, maxLines = 1,
                        )
                    }
                    if (hint.family != "Unknown") Text(hint.family, color = if (known) H4.Amber else H4.Muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun ReportView(r: BulbReport, onBack: () -> Unit) {
    val context = LocalContext.current
    val text = remember(r) { BulbReportFormat.text(r) }
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            SmallButton("← LIST", onBack)
            Spacer(Modifier.weight(1f))
            Box(
                Modifier.clip(RoundedCornerShape(50)).background(H4.Amber)
                    .clickable { shareText(context, "beamctl-diagnosis", text) }
                    .padding(horizontal = 14.dp, vertical = 8.dp),
            ) { Text("SHARE TEXT", color = Color.Black, fontSize = 12.sp, fontWeight = FontWeight.Bold) }
            SmallButton("SHARE JSON") { shareText(context, "beamctl-diagnosis", BulbReportFormat.json(r), ext = "json") }
        }
        Spacer(Modifier.height(10.dp))
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            Text(r.advert?.name ?: "(no name)", color = H4.Text, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Text(r.mac, color = H4.Muted, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
            Spacer(Modifier.height(8.dp))
            r.families.forEach { FamilyCard(it) }
            r.error?.let {
                Column(Modifier.fillMaxWidth().padding(bottom = 6.dp).card(borderColor = H4.Red).padding(12.dp)) {
                    Text("COULD NOT READ GATT", color = H4.Red, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    Text(it, color = H4.Text, fontSize = 13.sp)
                }
            }
            Spacer(Modifier.height(4.dp))
            Box(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Color(0xFF050506))
                    .horizontalScroll(rememberScrollState()).padding(8.dp),
            ) {
                Text(text, color = H4.Text, fontFamily = FontFamily.Monospace, fontSize = 10.sp, lineHeight = 13.sp, softWrap = false)
            }
            Spacer(Modifier.height(30.dp))
        }
    }
}

@Composable
private fun FamilyCard(f: FamilyMatch) {
    val color = when {
        f.family == "Unknown" -> H4.Muted
        f.confidence == Confidence.WEAK -> H4.Muted
        else -> H4.Amber
    }
    Column(Modifier.fillMaxWidth().padding(bottom = 6.dp).card(borderColor = color).padding(12.dp)) {
        Text(f.family, color = color, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        Text(
            "${f.confidence.name.lowercase()} match · BeamCtl: ${f.beamCtl}",
            color = H4.Text, fontSize = 12.sp,
        )
        Text(f.evidence, color = H4.Muted, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
    }
}

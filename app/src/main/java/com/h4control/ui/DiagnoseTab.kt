package com.h4control.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.BluetoothSearching
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DataObject
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.style.TextOverflow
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
 * Debug → Diagnose: scan every BLE device, tap one to read its advertisement and full GATT table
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
        st.busy != null -> Busy(st.busy!!, st.step, onCancel = { d.cancel() })
        else -> DeviceList(
            st.scanning, st.devices, onScan = { if (st.scanning) d.stopScan() else d.startScan() },
            onSort = { d.sortBySignal() }, onPick = { d.diagnose(it) },
        )
    }
}

/** A family match that is worth highlighting (known family, not a weak guess). */
private val FamilyMatch.known get() = family != "Unknown" && confidence != Confidence.WEAK

@Composable
private fun Busy(mac: String, step: String, onCancel: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    Column(Modifier.fillMaxSize().padding(horizontal = Space.Screen)) {
        VGap(Space.S)
        GroupCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 3.dp)
                Gap(Space.L)
                Column(Modifier.weight(1f)) {
                    Text("Diagnosing", style = type.titleMedium, color = scheme.onSurface)
                    Text(mac, style = type.bodySmall, color = scheme.onSurfaceVariant, fontFamily = FontFamily.Monospace)
                }
            }
            VGap(Space.L)
            Text(step, style = type.bodyLarge, color = scheme.onSurface)
            VGap(Space.XS)
            SupportingText("Read-only: nothing is sent to the device.", always = true)
            VGap(Space.M)
            OutlinedButton(onClick = onCancel) { IconLabel(Icons.Rounded.Close, "Cancel") }
        }
    }
}

@Composable
private fun DeviceList(
    scanning: Boolean, devices: List<DiagDevice>, onScan: () -> Unit, onSort: () -> Unit, onPick: (String) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = Space.Screen, end = Space.Screen, bottom = Space.XXL),
        verticalArrangement = Arrangement.spacedBy(Space.Gutter),
    ) {
        item {
            Column {
                SupportingText(
                    "Shows every Bluetooth device nearby, not only known lamps. Tap one to connect and read its " +
                        "advertisement and all services and characteristics. Nothing is written to the device. " +
                        "Close the vendor app first: most bulbs accept one connection at a time.",
                    Modifier.padding(top = Space.S),
                )
                Row(Modifier.padding(top = Space.M), verticalAlignment = Alignment.CenterVertically) {
                    FilledTonalButton(onClick = onScan) {
                        IconLabel(
                            if (scanning) Icons.Rounded.BluetoothSearching else Icons.Rounded.Bluetooth,
                            if (scanning) "Stop scan" else "Scan all devices",
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = onSort, enabled = devices.size > 1) {
                        IconLabel(Icons.AutoMirrored.Rounded.Sort, "Sort by signal")
                    }
                }
                SectionHeader(
                    "Nearby devices", top = Space.L,
                    supporting = if (devices.isEmpty()) null else "${devices.size} found",
                )
                if (devices.isEmpty()) {
                    Text(
                        if (scanning) "Searching…" else "No devices yet. Tap Scan all devices.",
                        style = type.bodyMedium, color = scheme.onSurfaceVariant,
                    )
                }
            }
        }
        items(devices, key = { it.mac }) { dev -> DeviceCard(dev) { onPick(dev.mac) } }
    }
}

@Composable
private fun DeviceCard(dev: DiagDevice, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val a = dev.advert
    val hint = dev.hint
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = scheme.surfaceContainer, contentColor = scheme.onSurface),
    ) {
        Row(Modifier.padding(start = Space.L, top = Space.M, bottom = Space.M, end = Space.S), verticalAlignment = Alignment.CenterVertically) {
            Icon(
                if (hint.known) Icons.Rounded.Lightbulb else Icons.Rounded.Bluetooth, null,
                tint = if (hint.known) scheme.primary else scheme.onSurfaceVariant,
            )
            Gap(Space.L)
            Column(Modifier.weight(1f)) {
                Text(
                    a.name ?: "No name", style = type.titleMedium,
                    color = if (a.name != null) scheme.onSurface else scheme.onSurfaceVariant,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                Text(
                    "${dev.mac} · ${a.rssi} dBm", style = type.bodySmall, color = scheme.onSurfaceVariant,
                )
                val uuids = a.serviceUuids.joinToString(" ") { BulbFingerprint.shortName(it).take(8) }
                val mfr = a.manufacturerData.keys.joinToString(" ") { "0x%04X".format(it) }
                if (uuids.isNotEmpty() || mfr.isNotEmpty()) {
                    Text(
                        listOfNotNull(uuids.ifEmpty { null }?.let { "uuids $it" }, mfr.ifEmpty { null }?.let { "mfr $it" })
                            .joinToString("  "),
                        style = type.bodySmall, color = scheme.onSurfaceVariant, fontFamily = FontFamily.Monospace,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
                if (hint.family != "Unknown") {
                    VGap(Space.S)
                    FamilyTag(hint.family, hint.known)
                }
            }
            Icon(Icons.Rounded.ChevronRight, "Diagnose", tint = scheme.onSurfaceVariant, modifier = Modifier.padding(start = Space.S))
        }
    }
}

/** Small label tag (M3 badge-like): primary container for a real match, neutral for a weak guess. */
@Composable
private fun FamilyTag(text: String, strong: Boolean) {
    val scheme = MaterialTheme.colorScheme
    Box(
        Modifier.clip(MaterialTheme.shapes.extraSmall)
            .background(if (strong) scheme.primaryContainer else scheme.surfaceContainerHighest)
            .padding(horizontal = Space.S, vertical = Space.XS),
    ) {
        Text(
            text, style = MaterialTheme.typography.labelMedium,
            color = if (strong) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun ReportView(r: BulbReport, onBack: () -> Unit) {
    val context = LocalContext.current
    val text = remember(r) { BulbReportFormat.text(r) }
    val scheme = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = Space.Screen)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back to the device list", tint = scheme.onSurface) }
            Gap(Space.XS)
            Column(Modifier.weight(1f)) {
                Text(
                    r.advert?.name ?: "No name", style = type.titleLarge, color = scheme.onSurface,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                Text(r.mac, style = type.bodySmall, color = scheme.onSurfaceVariant, fontFamily = FontFamily.Monospace)
            }
        }
        VGap(Space.M)
        Row(horizontalArrangement = Arrangement.spacedBy(Space.S)) {
            Button(onClick = { shareText(context, "beamctl-diagnosis", text) }, Modifier.weight(1f)) {
                IconLabel(Icons.Rounded.Share, "Share text")
            }
            OutlinedButton(
                onClick = { shareText(context, "beamctl-diagnosis", BulbReportFormat.json(r), ext = "json") },
                Modifier.weight(1f),
            ) { IconLabel(Icons.Rounded.DataObject, "Share JSON") }
        }

        SectionHeader("Lamp family", top = Space.XL)
        Column(verticalArrangement = Arrangement.spacedBy(Space.Gutter)) {
            r.families.forEach { FamilyCard(it) }
            r.error?.let {
                Card(
                    Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = scheme.errorContainer, contentColor = scheme.onErrorContainer),
                ) {
                    Row(Modifier.padding(Space.L)) {
                        Icon(Icons.Rounded.ErrorOutline, null)
                        Gap(Space.M)
                        Column {
                            Text("Could not read GATT", style = type.titleSmall)
                            Text(it, style = type.bodyMedium)
                        }
                    }
                }
            }
        }

        SectionHeader("Full report", top = Space.XL)
        Box(
            Modifier.fillMaxWidth().console().horizontalScroll(rememberScrollState()).padding(Space.M),
        ) {
            Text(
                text, color = scheme.onSurface, fontFamily = FontFamily.Monospace, fontSize = 10.sp, lineHeight = 13.sp,
                softWrap = false,
            )
        }
        VGap(Space.XXL)
    }
}

@Composable
private fun FamilyCard(f: FamilyMatch) {
    val scheme = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val known = f.known
    val content = if (known) scheme.onSecondaryContainer else scheme.onSurface
    val sub: Color = if (known) scheme.onSecondaryContainer else scheme.onSurfaceVariant
    Card(
        Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = if (known) scheme.secondaryContainer else scheme.surfaceContainer,
            contentColor = content,
        ),
    ) {
        Column(Modifier.padding(Space.L)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(f.family, style = type.titleMedium, color = content, modifier = Modifier.weight(1f))
                FamilyTag(f.confidence.name.lowercase().replaceFirstChar { it.uppercase() } + " match", known)
            }
            VGap(Space.XS)
            Text("BeamCtl: ${f.beamCtl}", style = type.bodyMedium, color = content)
            VGap(Space.S)
            Text(f.evidence, style = type.bodySmall, color = sub, fontFamily = FontFamily.Monospace)
        }
    }
}

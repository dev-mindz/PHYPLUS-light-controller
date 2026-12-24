package com.h4control.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.h4control.ble.BleLog

@Composable
fun DebugScreen(vm: MainViewModel, startTab: DebugTab = DebugTab.LOG, onBack: () -> Unit) {
    val context = LocalContext.current
    var tab by rememberSaveable { mutableStateOf(startTab.ordinal) }
    var confirmClear by rememberSaveable { mutableStateOf(false) }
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
                IconButton(onClick = { confirmClear = true }) { Icon(Sym.DeleteSweep, "Clear log") }
                IconButton(onClick = { shareText(context, "h4-log", BleLog.export(vm.c.debugTools.exportHeader())) }) {
                    Icon(Sym.Share, "Share log")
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
            1 -> ToolsTab(vm, onDebugOff = { vm.c.setDebug(false); onBack() })
            2 -> TestTab(vm)
            else -> DiagnoseTab(vm)
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            icon = { Icon(Sym.DeleteSweep, null) },
            title = { Text("Clear log?") },
            text = { Text("This removes every line logged so far and resets the counters per lamp. You cannot get them back.") },
            confirmButton = {
                TextButton(onClick = { BleLog.clear(); confirmClear = false }) {
                    Text("Clear", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Cancel") } },
        )
    }
}

/** The tabs of the Debug screen, in order (Settings can open it on one of them). */
enum class DebugTab { LOG, TOOLS, TEST, DIAGNOSE }

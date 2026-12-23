package com.h4control.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.h4control.TestRunner
import com.h4control.ble.BleLog
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TestTab(vm: MainViewModel) {
    val context = LocalContext.current
    val runner = vm.c.tests
    val st by runner.state.collectAsStateWithLifecycle()
    val saved = remember(st.report) { runner.lastReportFile().takeIf { it.exists() } }
    val scheme = MaterialTheme.colorScheme
    val type = MaterialTheme.typography

    val scroll = rememberScrollState()
    ScrollEdge(scroll)
    Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(horizontal = Space.Screen)) {
        // While the test runs the step card moves to the top, so question and answers fit on screen.
        if (!st.running) {
            SectionHeader("Test sequence", top = Space.S)
            Text(
                "Always the same steps, so results can be compared between days, lamps and app versions:",
                style = type.bodyMedium, color = scheme.onSurfaceVariant,
            )
            VGap(Space.S)
            listOf(
                "Model query", "Brightness ramp per color", "Low end", "Off byte 0x00 / 0x01", "Color check",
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
                Icon(Sym.PlayArrow, null)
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
                            IconLabel(Sym.Replay, "Repeat step")
                        }
                    }
                }
                VGap(Space.L)
                HorizontalDivider(color = scheme.outlineVariant)
                VGap(Space.S)
                TextButton(onClick = { runner.cancel() }) { IconLabel(Sym.Close, "Cancel test") }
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
                        Icon(Sym.Share, null, Modifier.size(ButtonDefaults.IconSize))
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

/** Answers are stored in capitals in the report ("NOT SURE"); buttons show them in sentence case. */
private fun answerLabel(a: String) = a.lowercase().replaceFirstChar { it.uppercase() }

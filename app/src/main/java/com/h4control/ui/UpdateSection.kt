package com.h4control.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.h4control.BuildConfig
import com.h4control.update.AppRelease
import com.h4control.update.NoteLine
import com.h4control.update.UpdateNotification
import com.h4control.update.UpdateState
import com.h4control.update.Updater
import com.h4control.update.noteLines
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Updates part of Settings: status, what is new, download and install, and the two switches. */
@Composable
fun UpdateSection(updater: Updater, onInstall: () -> Unit) {
    val st by updater.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    LaunchedEffect(Unit) { UpdateNotification.cancel(context) } // seen here
    var warnTest by rememberSaveable { mutableStateOf(false) }

    GroupCard {
        Status(st)
        st.problem?.let {
            Text(
                it, Modifier.padding(top = Space.M),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error,
            )
        }
        st.release?.let { WhatsNew(it) }
        VGap(Space.L)
        Actions(st, updater, onInstall)
    }
    VGap(Space.S)
    SwitchRow(
        "Check once a day", "When you open the app. It never checks in the background.",
        st.autoCheck, updater::setAutoCheck,
    )
    SwitchRow(
        "Test versions", "Also offers builds that are still being tested.",
        st.testVersions,
    ) { on -> if (on) warnTest = true else updater.setTestVersions(false) }

    if (warnTest) {
        AlertDialog(
            onDismissRequest = { warnTest = false },
            icon = { Icon(Sym.ErrorOutline, null) },
            title = { Text("Turn on test versions?") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Text(
                        "Test versions are not finished. Things can break, and you can lose your app data: " +
                            "lamps, presets and custom effects.",
                    )
                    VGap(Space.M)
                    Text(
                        "There is no way back to an older version, except uninstalling the app. That deletes all " +
                            "your app data. Turning this switch off keeps the test version until a newer release is out.",
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { warnTest = false; updater.setTestVersions(true) }) { Text("Turn on") }
            },
            dismissButton = { TextButton(onClick = { warnTest = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun Status(st: UpdateState) {
    val scheme = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val release = st.release
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(Sym.SystemUpdate, null, tint = if (release != null) scheme.primary else scheme.onSurfaceVariant)
        Gap(Space.M)
        Column(Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite }) {
            Text(
                when {
                    st.checking -> "Checking for updates…"
                    release != null -> "${BuildConfig.APP_NAME} ${release.versionName} is available"
                    st.checkedAt != null -> "${BuildConfig.APP_NAME} is up to date"
                    else -> "Not checked yet"
                },
                style = type.titleMedium, color = scheme.onSurface,
            )
            val detail = when {
                release != null -> listOfNotNull(
                    "Test version".takeIf { release.test }, release.date.takeIf { it.isNotEmpty() }?.let(::shortDate),
                    "%.1f MB".format(Locale.US, release.size / 1_000_000f),
                ).joinToString(" · ")
                st.checkedAt != null -> "Last checked ${checkedText(st.checkedAt)}"
                else -> null
            }
            if (detail != null) Text(detail, style = type.bodySmall, color = scheme.onSurfaceVariant)
        }
    }
}

/** The release notes: the first few lines, or all of them after a tap. */
@Composable
private fun WhatsNew(release: AppRelease) {
    val lines = remember(release) { noteLines(release.notes) }
    if (lines.isEmpty()) return
    var all by rememberSaveable(release.versionCode) { mutableStateOf(false) }
    val scheme = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    Text("What's new", Modifier.padding(top = Space.L), style = type.titleSmall, color = scheme.onSurface)
    (if (all) lines else lines.take(SHORT_NOTES)).forEach { line ->
        Row(Modifier.padding(top = Space.S)) {
            if (line.kind == NoteLine.Kind.BULLET) Text("•  ", style = type.bodyMedium, color = scheme.onSurfaceVariant)
            Text(
                line.text,
                style = if (line.kind == NoteLine.Kind.HEADING) type.titleSmall else type.bodyMedium,
                color = scheme.onSurfaceVariant,
            )
        }
    }
    if (lines.size > SHORT_NOTES) {
        TextButton(onClick = { all = !all }, modifier = Modifier.textOnStartEdge()) { Text(if (all) "Show less" else "Read more") }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun Actions(st: UpdateState, updater: Updater, onInstall: () -> Unit) {
    val progress = st.progress
    if (progress != null) {
        LinearWavyProgressIndicator(color = H4.AccentFill, progress = { progress }, modifier = Modifier.fillMaxWidth())
        Row(Modifier.padding(top = Space.S), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Downloading… ${(progress * 100).toInt()}%", Modifier.weight(1f),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            TextButton(onClick = updater::cancelDownload, modifier = Modifier.textOnEndEdge()) { Text("Cancel") }
        }
        return
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.S)) {
        if (st.release != null) {
            Button(
                onClick = { if (st.ready) onInstall() else updater.download() },
                enabled = !st.checking,
                colors = accentButtonColors(),
                contentPadding = ButtonDefaults.ButtonWithIconContentPadding,
            ) {
                Icon(Sym.SystemUpdate, null, Modifier.size(ButtonDefaults.IconSize))
                Gap(ButtonDefaults.IconSpacing)
                Text(if (st.ready) "Install" else "Update", maxLines = 1)
            }
            if (!st.postponed) BeamOutlinedButton(onClick = updater::postpone) { Text("Later", maxLines = 1) }
            TextButton(onClick = updater::checkNow, enabled = !st.checking) { Text("Check again", maxLines = 1) }
        } else {
            BeamOutlinedButton(onClick = updater::checkNow) { Text("Check for updates", maxLines = 1) }
        }
    }
}

/** A setting with a switch; the whole row can be tapped. */
@Composable
private fun SwitchRow(title: String, supporting: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().toggleable(checked, role = Role.Switch, onValueChange = onChange).heightIn(min = 56.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
            SupportingText(supporting, Modifier.padding(top = Space.XS))
        }
        Gap(Space.L)
        Switch(colors = accentSwitchColors(), checked = checked, onCheckedChange = null)
    }
}

private const val SHORT_NOTES = 4
private val DAY = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)

private fun shortDate(iso: String): String = runCatching { LocalDate.parse(iso).format(DAY) }.getOrDefault(iso)

private fun checkedText(ms: Long): String {
    val at = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault())
    val time = at.format(DateTimeFormatter.ofPattern("HH:mm", Locale.ENGLISH))
    return if (at.toLocalDate() == LocalDate.now()) "today at $time" else "${at.format(DAY)} at $time"
}

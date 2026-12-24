package com.h4control.ui

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Monospace data text (body-small size) in on-surface-variant. */
@Composable
internal fun Mono(text: String, modifier: Modifier = Modifier, color: Color = MaterialTheme.colorScheme.onSurfaceVariant) = Text(
    text, color = color, fontSize = 11.sp, fontFamily = FontFamily.Monospace, lineHeight = 15.sp, modifier = modifier,
)

/** Dark well for raw log / report text: surface-container-lowest, medium corners. */
@Composable
internal fun Modifier.console(): Modifier =
    clip(RoundedCornerShape(Corner.M)).background(MaterialTheme.colorScheme.surfaceContainerLowest)

/** Button content: a leading 18 dp icon and a label, as M3 buttons with an icon use. */
@Composable
internal fun IconLabel(icon: ImageVector, label: String) {
    Icon(icon, null, Modifier.size(ButtonDefaults.IconSize))
    Spacer(Modifier.size(ButtonDefaults.IconSpacing))
    Text(label)
}

/** Button that starts or answers something: quiet grey with white text, the accent colour only while it runs. */
@Composable
internal fun RunButton(
    running: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier,
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding, content: @Composable RowScope.() -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Button(
        onClick = onClick,
        modifier = modifier,
        contentPadding = contentPadding,
        colors = ButtonDefaults.buttonColors(
            containerColor = if (running) scheme.primary else scheme.surfaceContainerHighest,
            contentColor = if (running) scheme.onPrimary else scheme.onSurface,
        ),
        content = content,
    )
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

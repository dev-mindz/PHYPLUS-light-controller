package com.h4control.ui

import android.view.ViewTreeObserver
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.TextFieldColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat

/**
 * Colours of an outlined text field that has the accent only while the keyboard is open. Closing the
 * keyboard also takes the focus away, so the field goes back to rest.
 */
@Composable
fun beamTextFieldColors(): TextFieldColors {
    val typing = rememberKeyboardOpen()
    val focus = LocalFocusManager.current
    var wasTyping by remember { mutableStateOf(false) }
    LaunchedEffect(typing) {
        if (wasTyping && !typing) focus.clearFocus()
        wasTyping = typing
    }
    val scheme = MaterialTheme.colorScheme
    return OutlinedTextFieldDefaults.colors(
        focusedBorderColor = if (typing) scheme.primary else scheme.outline,
        focusedLabelColor = if (typing) scheme.primary else scheme.onSurfaceVariant,
    )
}

/**
 * True while the on-screen keyboard is open. Before Android 11 a window hears about the keyboard only
 * through its layout, so that is watched too.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun rememberKeyboardOpen(): Boolean {
    val view = LocalView.current
    var byLayout by remember(view) { mutableStateOf(false) }
    DisposableEffect(view) {
        val listener = ViewTreeObserver.OnGlobalLayoutListener {
            byLayout = ViewCompat.getRootWindowInsets(view)?.isVisible(WindowInsetsCompat.Type.ime()) == true
        }
        view.viewTreeObserver.addOnGlobalLayoutListener(listener)
        onDispose { view.viewTreeObserver.removeOnGlobalLayoutListener(listener) }
    }
    return WindowInsets.isImeVisible || byLayout
}

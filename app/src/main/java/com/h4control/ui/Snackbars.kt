package com.h4control.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** The windows a snackbar can show in, bottom to top: each one covers the ones before it. */
enum class SnackbarLayer { SCREEN, SHEET, SLIDE_OVER }

/**
 * The app's short messages (Material 3 snackbar). One message at a time: a new one replaces the one
 * on screen, so repeated taps never build a queue. The effects sheet and the effect editor are
 * windows of their own, so each has a [BeamSnackbarHost]; the top one that is open shows the message.
 * Call [show] on the main thread.
 */
@Stable
class BeamSnackbar(private val scope: CoroutineScope) {
    internal val state = SnackbarHostState()
    internal val layers = mutableStateListOf<SnackbarLayer>()
    private var job: Job? = null

    fun show(message: String) {
        job?.cancel()
        job = scope.launch { state.showSnackbar(message) }
    }
}

/** Provided by the activity. */
val LocalSnackbar = staticCompositionLocalOf<BeamSnackbar> { error("No BeamSnackbar provided") }

/**
 * Shows the messages of [LocalSnackbar] here, unless a higher [layer] is open. Dark like the rest of the
 * app (owner's choice) instead of M3's light inverse surface; surface-bright keeps it apart from the
 * buttons underneath.
 */
@Composable
fun BeamSnackbarHost(layer: SnackbarLayer, modifier: Modifier = Modifier) {
    val snackbar = LocalSnackbar.current
    DisposableEffect(snackbar, layer) {
        snackbar.layers += layer
        onDispose { snackbar.layers -= layer }
    }
    if (snackbar.layers.maxOrNull() == layer) {
        SnackbarHost(snackbar.state, modifier) { data ->
            val scheme = MaterialTheme.colorScheme
            Snackbar(data, containerColor = scheme.surfaceBright, contentColor = scheme.onSurface, actionColor = scheme.primary)
        }
    }
}

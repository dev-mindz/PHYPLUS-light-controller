package com.h4control.ui

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import kotlinx.coroutines.CancellationException

/**
 * A full screen that slides in over whatever is showing, including a modal bottom sheet (it lives in
 * its own window), so the sheet underneath keeps its tab and scroll position. Material 3 shared-axis
 * (X) motion in and out, and predictive back: the back gesture moves and shrinks the screen while
 * the finger moves, and lets go of it when the gesture completes.
 *
 * [content] gets a `close` function that plays the exit motion; [onClosed] runs once it is gone.
 */
@Composable
fun SlideOverScreen(onClosed: () -> Unit, content: @Composable (close: () -> Unit) -> Unit) {
    val state = remember { MutableTransitionState(false).apply { targetState = true } }
    val close: () -> Unit = { state.targetState = false }
    var backProgress by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(state.currentState, state.targetState, state.isIdle) {
        if (state.isIdle && !state.currentState && !state.targetState) onClosed()
    }

    Dialog(
        onDismissRequest = close,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            dismissOnBackPress = false,
            dismissOnClickOutside = false,
        ),
    ) {
        // A full screen, not a dialog: no dim behind it.
        (LocalView.current.parent as? DialogWindowProvider)?.window?.setDimAmount(0f)

        PredictiveBackHandler(enabled = state.targetState) { progress ->
            try {
                progress.collect { backProgress = it.progress }
                close()
            } catch (e: CancellationException) {
                backProgress = 0f
                throw e
            }
        }

        val wide = LocalConfiguration.current.let { it.screenWidthDp > it.screenHeightDp }
        AnimatedVisibility(
            visibleState = state,
            enter = slideInHorizontally(tween(400)) { it / 5 } + fadeIn(tween(250, delayMillis = 100)),
            exit = slideOutHorizontally(tween(300)) { it / 5 } + fadeOut(tween(200)),
        ) {
            Box(
                Modifier.fillMaxSize()
                    // Predictive back: shrink to 90 % and move toward the gesture edge.
                    .graphicsLayer {
                        val p = backProgress
                        val s = 1f - 0.1f * p
                        scaleX = s
                        scaleY = s
                        translationX = size.width * 0.08f * p
                        transformOrigin = TransformOrigin(1f, 0.5f)
                    }
                    .background(MaterialTheme.colorScheme.surface)
                    .windowInsetsPadding(WindowInsets.safeDrawing),
                contentAlignment = Alignment.TopCenter,
            ) {
                Box(Modifier.widthIn(max = if (wide) 1040.dp else 640.dp).fillMaxSize()) { content(close) }
            }
        }
    }
}

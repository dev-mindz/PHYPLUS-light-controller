package com.h4control.ui

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.PointerInputModifierNode
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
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

/** Margin that M3 puts around a snackbar itself. */
val SnackbarMargin = 12.dp

/** Provided by the activity. */
val LocalSnackbar = staticCompositionLocalOf<BeamSnackbar> { error("No BeamSnackbar provided") }

/**
 * Shows the messages of [LocalSnackbar] here, unless a higher [layer] is open. Dark like the rest of the
 * app (owner's choice) instead of M3's light inverse surface; surface-bright keeps it apart from the
 * buttons underneath. On the 16 dp margin with the round corners of the cards, and as high as the 56 dp
 * button it lies over on the main screen. A tap removes it; with [tapThrough] (together with [shareTouches]
 * on the layer it is in) that same tap also presses the button underneath.
 */
@Composable
fun BeamSnackbarHost(layer: SnackbarLayer, modifier: Modifier = Modifier, tapThrough: Boolean = false) {
    val snackbar = LocalSnackbar.current
    DisposableEffect(snackbar, layer) {
        snackbar.layers += layer
        onDispose { snackbar.layers -= layer }
    }
    if (snackbar.layers.maxOrNull() == layer) {
        SnackbarHost(snackbar.state, modifier) { data ->
            val scheme = MaterialTheme.colorScheme
            Snackbar(
                data,
                // The effects sheet already has the 16 dp screen margin around everything.
                Modifier.sideMargin(if (layer == SnackbarLayer.SHEET) 0.dp else Space.Screen)
                    .heightIn(min = 56.dp + SnackbarMargin * 2)
                    .pointerInput(data, tapThrough) {
                        if (!tapThrough) detectTapGestures { data.dismiss() }
                        else awaitEachGesture {
                            // Only watches: the button underneath gets the tap.
                            awaitFirstDown(requireUnconsumed = false)
                            do { val e = awaitPointerEvent() } while (e.changes.any { it.pressed })
                            data.dismiss()
                        }
                    },
                shape = MaterialTheme.shapes.large,
                containerColor = scheme.surfaceBright, contentColor = scheme.onSurface, actionColor = scheme.primary,
            )
        }
    }
}

/** Puts the visible snackbar [margin] from the sides; M3 adds [SnackbarMargin] itself, so this can stick out. */
private fun Modifier.sideMargin(margin: Dp) = layout { measurable, constraints ->
    val side = (margin - SnackbarMargin).roundToPx()
    val placeable = measurable.measure(constraints.offset(horizontal = -2 * side))
    layout(constraints.constrainWidth(placeable.width + 2 * side), placeable.height) { placeable.placeRelative(side, 0) }
}

/** What lies under this layer gets its touches too (normally the top one keeps them). */
fun Modifier.shareTouches(): Modifier = this then ShareTouches

private object ShareTouches : ModifierNodeElement<ShareTouchesNode>() {
    override fun create() = ShareTouchesNode()
    override fun update(node: ShareTouchesNode) = Unit
    override fun InspectorInfo.inspectableProperties() { name = "shareTouches" }
    override fun hashCode() = 1
    override fun equals(other: Any?) = other === this
}

private class ShareTouchesNode : Modifier.Node(), PointerInputModifierNode {
    override fun onPointerEvent(pointerEvent: PointerEvent, pass: PointerEventPass, bounds: IntSize) = Unit
    override fun onCancelPointerInput() = Unit
    override fun sharePointerInputWithSiblings() = true
}

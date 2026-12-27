package com.h4control.ui

import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.view.View
import android.view.Window
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowInsetsControllerCompat
import com.h4control.R
import com.h4control.data.ThemeMode

/**
 * A dark app on a phone in light mode: the phone keeps its dark status bar icons, and [StatusBarShade]
 * puts light behind them (owner's choice, instead of a hard light bar).
 */
private val shaded: Boolean get() = BeamColors.dark && !BeamColors.phoneDark

/**
 * Edge to edge, with bar icons that can be read on the theme that shows now. Call again after every
 * change of theme. The two blocks read the live theme: Android also runs them after a configuration change.
 */
fun ComponentActivity.applySystemBars() {
    enableEdgeToEdge(
        statusBarStyle = SystemBarStyle.auto(Color.Transparent.toArgb(), Color.Transparent.toArgb()) {
            BeamColors.dark && !shaded
        },
        navigationBarStyle = SystemBarStyle.auto(NavigationScrimLight.toArgb(), NavigationScrimDark.toArgb()) {
            BeamColors.dark
        },
    )
    window.setBackgroundDrawable(ColorDrawable(H4.Bg.toArgb()))
    // The next start opens in the right colour at once. Before Android 12 the start screen follows the phone.
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        splashScreen.setSplashScreenTheme(
            when (BeamColors.theme) {
                ThemeMode.SYSTEM -> 0 // android.content.res.Resources.ID_NULL: the theme of the manifest
                ThemeMode.LIGHT -> R.style.Theme_H4_Light
                ThemeMode.DARK -> R.style.Theme_H4_Dark
            },
        )
    }
}

/** Bar icons of a full-screen dialog window: always the ones that suit the app's own surface. */
fun Window.applyDialogBars(view: View) {
    WindowInsetsControllerCompat(this, view).run {
        isAppearanceLightStatusBars = !BeamColors.dark
        isAppearanceLightNavigationBars = !BeamColors.dark
    }
}

/**
 * Smoky white behind the status bar that melts into the app just below the bar, only for a dark app on a phone in
 * light mode (see [shaded]). The one gradient on a surface that the owner asked for. Drawn over the
 * screens, so content that scrolls or slides never gets behind the icons without it. Takes no touches.
 */
@Composable
fun BoxScope.StatusBarShade() {
    if (!shaded) return
    val bar = WindowInsets.statusBars.getTop(LocalDensity.current)
    if (bar == 0) return // hidden status bar
    val height = with(LocalDensity.current) { bar.toDp() } + ShadeTail
    Spacer(
        Modifier.align(Alignment.TopCenter).fillMaxWidth().height(height)
            .drawBehind { drawRect(Brush.verticalGradient(colorStops = shadeStops(bar / size.height))) },
    )
}

/** How far the shade runs on below the status bar: it ends in the empty strip above the title row (12 dp). */
internal val ShadeTail = 6.dp

/** Where the shade starts to fade, as a part of the status bar's height: the middle of the icons. */
private const val SHADE_FROM = 0.5f
private const val SHADE_STEPS = 16

/**
 * Full strength over the upper half of the bar, then an S-curve down to nothing just below it (owner 2026-12-27:
 * soft, but never over the title row): no visible edge at either end. [bar] = the part of the height that is status bar.
 */
internal fun shadeStops(bar: Float): Array<Pair<Float, Color>> {
    val from = bar * SHADE_FROM
    return Array(SHADE_STEPS + 1) { i ->
        val t = i / SHADE_STEPS.toFloat()
        from + (1f - from) * t to StatusBarSmoke.copy(alpha = 1f - t * t * (3f - 2f * t))
    }
}

package com.h4control.screens

import android.Manifest
import org.robolectric.RuntimeEnvironment
import org.junit.Assert.assertSame
import org.junit.Assert.assertFalse
import com.h4control.data.ThemeMode
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.WindowInsetsCompat
import android.view.View
import android.view.ViewGroup
import androidx.core.graphics.Insets
import android.content.res.Configuration
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureScreenRoboImage
import com.h4control.H4App
import com.h4control.LightController
import com.h4control.MainActivity
import com.h4control.TestRunner
import com.h4control.audio.MusicFrame
import com.h4control.ble.AdvertData
import com.h4control.ble.BleLog
import com.h4control.ble.BulbFingerprint
import com.h4control.ble.BulbReport
import com.h4control.ble.CharacteristicDump
import com.h4control.ble.DiagDevice
import com.h4control.ble.LinkState
import com.h4control.ble.ScannedDevice
import com.h4control.ble.ServiceDump
import com.h4control.data.Slot
import com.h4control.data.SlotState
import com.h4control.effects.ColorToggle
import com.h4control.effects.CustomEffect
import com.h4control.effects.Effect
import com.h4control.effects.EffectTarget
import com.h4control.effects.LightEffect
import com.h4control.effects.ColorFlags
import com.h4control.effects.DEFAULT_HIT_MS
import com.h4control.effects.MusicMode
import com.h4control.effects.PreviewFrame
import com.h4control.effects.Step
import com.h4control.effects.StepType
import com.h4control.effects.Target
import com.h4control.ui.BeamColors
import com.h4control.ui.BeamSnackbar
import com.h4control.ui.DefaultAccent
import androidx.compose.ui.graphics.toArgb
import com.h4control.ui.AccentPresets
import com.h4control.ui.H4Theme
import com.h4control.ui.LightGrid
import com.h4control.ui.LocalSnackbar
import com.h4control.ui.MainScreen
import android.app.Notification
import android.app.NotificationManager
import com.h4control.update.AppRelease
import com.h4control.update.UpdateNotification
import com.h4control.update.UpdateState
import com.h4control.service.LightService
import org.robolectric.Robolectric
import com.h4control.ui.MainViewModel
import com.h4control.ui.SetupScreen
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog
import org.robolectric.shadows.ShadowLooper

/**
 * Renders the real app (demo mode: two fake lamps, no Bluetooth) and saves the README screenshots
 * to docs/screenshots. Runs only with: ./gradlew testDebugUnitTest -Pscreenshots --tests '*ScreenshotTest*'
 *
 * Note: the screen's view model may hold a controller from an earlier test's Application
 * (the view-model factory is a process-wide singleton), so all demo state goes through [c],
 * the controller the screen really uses.
 */
@OptIn(ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w400dp-h860dp-xhdpi")
class ScreenshotTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private lateinit var c: LightController
    private var scenario: ActivityScenario<MainActivity>? = null
    private val dir = System.getProperty("screenshots.dir") ?: "build/screenshots"

    private val left = "C0:FF:EE:1A:2B:3C"
    private val right = "C0:FF:EE:4D:5E:6F"

    @Before
    fun setUp() {
        RuntimeEnvironment.setQualifiers("+night") // the phone is in dark mode, whatever screen size a test asks for
        val app = ApplicationProvider.getApplicationContext<H4App>()
        shadowOf(app).grantPermissions(
            Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT,
            Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.POST_NOTIFICATIONS,
            Manifest.permission.RECORD_AUDIO,
        )
        app.controller.bus.demo = true
    }

    @After
    fun tearDown() {
        // The settings store and the theme state live for the whole test process: reset the accent
        // so a custom one cannot leak into the next test's screenshots.
        if (::c.isInitialized) { val _ = runCatching { runBlocking { c.setAccent(null).join() } } }
        scenario?.close()
        BeamColors.accent = DefaultAccent
        BeamColors.theme = ThemeMode.SYSTEM
        // Stop this test's background work so it cannot fail the next test.
        val _ = runCatching { runBlocking { c.engine.stop(fade = false) } }
        // The screen keeps the controller of the first test, so its music settings go back by hand.
        if (::c.isInitialized) c.engine.run {
            musicMode.value = MusicMode.BASS_FLASH
            musicHitMs.value = DEFAULT_HIT_MS
            musicToggles.follow(ColorFlags())
        }
        // This test's own Application controller is unused by the screen: stop it.
        val own = ApplicationProvider.getApplicationContext<H4App>().controller
        // Music/Morse/speed settings live in a DataStore that outlives the test: start the next
        // test from the defaults, as it did with SharedPreferences.
        runBlocking { own.prefs.clear() }
        if (own !== c) own.scope.cancel()
    }

    /** Flows updated from other threads reach the UI only when the (paused) main looper runs. */
    private fun settle() {
        repeat(3) {
            Thread.sleep(150)
            ShadowLooper.idleMainLooper()
            compose.waitForIdle()
        }
    }

    private fun main(block: () -> Unit) = scenario!!.onActivity { block() }

    /** Opens the app with two connected demo lamps, 3000K yellow at 75 %. */
    private fun launch(tips: Boolean = false) {
        scenario = ActivityScenario.launch(MainActivity::class.java)
        scenario!!.onActivity { a ->
            c = ViewModelProvider(a)[MainViewModel::class.java].c
            c.bus.demo = true
        }
        runBlocking {
            withTimeout(10_000) { c.config.first { it.loaded } }
            if (!tips) c.setTipsSeen().join() // the one-time gestures dialog is not part of the README shots
            c.assign(0, left).join()
            c.assign(1, right).join()
            withTimeout(10_000) { c.config.first { it.assignedMacs.size == 2 } }
        }
        main { c.bus.sync(setOf(left, right), emptySet()) }
        // Presets P2 (white 100 %), P3 (mix 50 %), P4 (white + WIG-WAG), then the main look
        // 3000K 75 % saved as P1.
        look(100f, 100f); savePreset(1)
        look(50f, 50f); savePreset(2)
        look(100f, 100f)
        main { c.startEffect(Effect.WIG_WAG) }
        runBlocking { withTimeout(10_000) { c.engine.running.first { it == Effect.WIG_WAG } } }
        savePreset(3)
        main { c.stopEffect() }
        runBlocking { withTimeout(10_000) { c.engine.running.first { it == null } } }
        look(0f, 75f); savePreset(0)
        settle()
    }

    private fun look(color: Float, brightness: Float) {
        // One write at a time: colour and brightness both rewrite the slot list, and two writes in
        // flight could race (the second one then reads the old slots).
        main { c.setColor(listOf(0, 1), color) }
        runBlocking { withTimeout(10_000) { c.config.first { cfg -> cfg.slots.all { it.state.color == color } } } }
        ShadowLooper.idleMainLooper()
        main { c.setBrightness(listOf(0, 1), brightness, final = true) }
        runBlocking {
            withTimeout(10_000) {
                c.config.first { cfg -> cfg.slots.all { it.state.color == color && it.state.brightness == brightness } }
            }
        }
    }

    private fun savePreset(n: Int) {
        runBlocking {
            c.presets.savePreset(n).join()
            withTimeout(10_000) { c.config.first { it.presets[n] != null } }
        }
    }

    /** Every shot is taken in both themes, so a new screen is covered without extra work: light ones in light/. */
    private fun shot(name: String) {
        settle()
        captureScreenRoboImage("$dir/$name.png")
        val before = BeamColors.theme
        main { BeamColors.theme = ThemeMode.LIGHT }
        settle()
        settle() // a lit preset fades to its colour in the other theme
        captureScreenRoboImage("$dir/light/$name.png")
        main { BeamColors.theme = before }
        settle()
    }

    private fun pickTheme(label: String, mode: ThemeMode) {
        compose.onNodeWithText(label).performScrollTo().performClick()
        runBlocking { withTimeout(5_000) { c.config.first { it.theme == mode } } }
        settle()
    }

    // The Theme setting works at once, while an effect runs, in the same activity.
    @Test fun themeSetting() {
        launch()
        main { c.startEffect(Effect.WIG_WAG) }
        compose.onNodeWithText("Scan", substring = true, ignoreCase = true).performClick()
        settle()
        lateinit var first: MainActivity
        scenario!!.onActivity { first = it }
        fun bars() = WindowInsetsControllerCompat(first.window, first.window.decorView)
        try {
            assertTrue(BeamColors.dark)
            assertFalse(bars().isAppearanceLightStatusBars)
            pickTheme("Light", ThemeMode.LIGHT)
            assertFalse(BeamColors.dark)
            assertTrue(bars().isAppearanceLightStatusBars)
            assertTrue(bars().isAppearanceLightNavigationBars)
            assertEquals(Effect.WIG_WAG, c.engine.running.value)
            // Dark app on a light phone: dark status bar icons (on the shade), light ones in the navigation bar.
            pickTheme("Dark", ThemeMode.DARK)
            main { first.onConfigurationChanged(Configuration(first.resources.configuration).apply { uiMode = Configuration.UI_MODE_NIGHT_NO }) }
            settle()
            assertTrue(BeamColors.dark)
            assertTrue(bars().isAppearanceLightStatusBars)
            assertFalse(bars().isAppearanceLightNavigationBars)
            // System follows the phone.
            pickTheme("System", ThemeMode.SYSTEM)
            assertFalse(BeamColors.dark)
            scenario!!.onActivity { assertSame(first, it) }
        } finally {
            runBlocking { c.setTheme(ThemeMode.SYSTEM).join() }
        }
    }

    /** A dark app on a phone in light mode, with a 24 dp status bar. */
    private fun shadeShot(name: String, open: () -> Unit = {}) {
        launch()
        open()
        main {
            BeamColors.theme = ThemeMode.DARK
            BeamColors.phoneDark = false
        }
        settle() // the change of theme asks for the real bars once more
        scenario!!.onActivity { a ->
            val bar = Insets.of(0, (24 * a.resources.displayMetrics.density).toInt(), 0, 0)
            val insets = WindowInsetsCompat.Builder().setInsets(WindowInsetsCompat.Type.statusBars(), bar).build()
            fun send(v: View) { // to every view: Robolectric's own bars are 0 and win on the way down
                v.dispatchApplyWindowInsets(insets.toWindowInsets())
                if (v is ViewGroup) for (i in 0 until v.childCount) send(v.getChildAt(i))
            }
            send(a.window.decorView)
        }
        compose.waitForIdle()
        captureScreenRoboImage("$dir/$name.png")
    }

    @Test fun statusBarShade() = shadeShot("check-status-bar-shade")

    @Config(qualifiers = "w860dp-h400dp-land-xhdpi")
    @Test fun statusBarShadeLandscape() = shadeShot("check-landscape-status-bar-shade")

    private fun openSheet(tab: String? = null) {
        compose.onNodeWithText("Effects & strobe", substring = true, ignoreCase = true).performClick()
        settle()
        tab?.let {
            compose.onNodeWithText(it).performClick()
            settle()
        }
        // On a phone the Effects tab opens at the top. Robolectric can open it scrolled a bit, so
        // bring the first tile row into view (a scroll, never a drag that could close the sheet).
        if (tab == null) {
            val _ = runCatching { compose.onNodeWithText("Wig-wag", ignoreCase = true).performScrollTo() }
            settle()
            // The settings (top of the list in portrait, left pane in landscape) start at the top too.
            val _ = runCatching { compose.onAllNodesWithContentDescription("Multicolor").onFirst().performScrollTo() }
            settle()
        }
    }

    @Test fun main() {
        launch()
        // P1 holds the look on screen: tapped, it takes the colour of its light.
        compose.onNodeWithContentDescription("Preset 1", substring = true).performClick()
        shot("main")
    }

    // Checks: the light of the lamps on both themes. White, mixed and dimmed, on the tiles, "Now", a lit
    // preset and the preview; one lamp off and one not selected.
    @Test fun lampLight() {
        launch()
        for ((name, light) in listOf("white-100" to (100f to 100f), "white-25" to (100f to 25f), "5300K-75" to (79f to 75f), "4700K-75" to (62f to 75f), "mix-50" to (50f to 50f), "yellow-100" to (0f to 100f), "yellow-25" to (0f to 25f))) {
            look(light.first, light.second)
            savePreset(0)
            compose.onNodeWithContentDescription("Preset 1", substring = true).performClick()
            shot("check-light-$name")
        }
        main { vm().toggleTile(1) }
        shot("check-light-one-selected")
        main { vm().toggleTile(1) }
        look(100f, 100f)
        openSheet()
        compose.onAllNodesWithText("Wig-wag").onLast().performClick()
        runBlocking { withTimeout(5_000) { c.engine.running.first { it == Effect.WIG_WAG } } }
        shot("check-light-preview-white")
    }

    // Checks: the second colour (tonal buttons, tiles, chips) with other accents.
    @Test fun tonalAccents() {
        launch()
        for (name in listOf("Pink", "Purple", "White")) {
            val color = AccentPresets.first { it.first == name }.second.toArgb()
            runBlocking {
                c.setAccent(color).join()
                withTimeout(10_000) { c.config.first { it.accent == color } }
            }
            shot("check-accent-${name.lowercase()}")
        }
    }

    // Checks: a tapped effect preset (P4 = wig-wag) follows the live effect.
    @Test fun presetEffect() {
        launch()
        compose.onNodeWithContentDescription("Preset 4", substring = true).performClick()
        runBlocking { withTimeout(5_000) { c.engine.running.first { it == Effect.WIG_WAG } } }
        shot("check-preset-effect")
    }

    @Test fun effects() {
        launch()
        openSheet()
        // Started in code: tapping the tile would scroll the sheet, and tile subtitles are hidden.
        main { c.startEffect(Effect.WIG_WAG) }
        runBlocking { withTimeout(5_000) { c.engine.running.first { it == Effect.WIG_WAG } } }
        shot("effects")
        // Checks: the tiles further down, every one with its own icon.
        compose.onNodeWithText("Demo").performScrollTo()
        compose.onNodeWithContentDescription("Multicolor").assertIsDisplayed()
        compose.onNodeWithContentDescription(" settings:", substring = true).assertIsDisplayed()
        shot("check-effects-scrolled")
    }

    // Checks: Background on and locked: the preview glows in the other colour, its button is lit with a lock.
    @Test fun effectsBackground() {
        launch()
        openSheet()
        main { c.startEffect(Effect.WIG_WAG) }
        runBlocking { withTimeout(5_000) { c.engine.running.first { it == Effect.WIG_WAG } } }
        compose.onNodeWithContentDescription("Background").performClick()
        compose.onNodeWithContentDescription("Background").performTouchInput { longClick() }
        await("on and locked") { c.engine.background.value && ColorToggle.BACKGROUND in c.engine.effectToggles.locked.value }
        togglePanel()
        shot("check-effects-background")
        main { c.engine.effectToggles.run { toggleLock(ColorToggle.BACKGROUND); set(ColorToggle.BACKGROUND, false) } }
    }

    /** Opens or closes the settings drop-down of a sheet tab (portrait). */
    private fun togglePanel() {
        compose.onNodeWithContentDescription(" settings:", substring = true).performClick()
        settle()
    }

    /**
     * Portrait: with the drop-down open its settings are all in view without scrolling (except with a large
     * font), and a row of tiles still fits under it. It stays open per tab while the app is open.
     */
    private fun assertPanelFits(name: String, scrolls: Boolean = false) {
        launch()
        openSheet()
        compose.onNodeWithText("Effect speed").assertDoesNotExist()
        togglePanel()
        fun bounds(text: String) = compose.onNodeWithText(text).fetchSemanticsNode().boundsInRoot
        val stop = compose.onNodeWithText("Stop effects", substring = true)
        fun assertRoom(tileText: String) {
            compose.onNodeWithText(tileText).performScrollTo()
            settle()
            val t = compose.onNodeWithText(tileText).fetchSemanticsNode()
            assertEquals("$tileText is cut off", t.size.height.toFloat(), t.boundsInRoot.height, 1f)
            assertTrue(t.boundsInRoot.bottom <= stop.fetchSemanticsNode().boundsInRoot.top)
        }
        if (!scrolls) for (t in listOf("Per light", "Effect speed", "Background opacity")) compose.onNodeWithText(t).assertIsDisplayed()
        shot("check-effects-open-$name")
        assertRoom("Wig-wag")
        compose.onNodeWithText("Music").performClick()
        settle()
        compose.onNodeWithText("Sync delay").assertDoesNotExist() // every tab has its own
        togglePanel()
        if (!scrolls) for (t in listOf("Background opacity", "Sensitivity", "Hit length")) compose.onNodeWithText(t).assertIsDisplayed()
        // The last one of the four sliders: on the shortest phones a swipe inside the drop-down away.
        if (!scrolls && name != "s9") compose.onNodeWithText("Sync delay").assertIsDisplayed()
        shot("check-music-open-$name")
        assertRoom("Split")
        compose.onNodeWithText("Effects").performClick()
        settle()
        assertTrue(bounds("Effect speed").height > 0f || scrolls)
        togglePanel()
        compose.onNodeWithText("Effect speed").assertDoesNotExist()
    }

    // The owner's phones, a small one, and a small one with a large font.
    @Config(qualifiers = "w360dp-h800dp-xhdpi")
    @Test fun panelFitsS21() = assertPanelFits("s21")

    @Config(qualifiers = "w360dp-h740dp-xhdpi")
    @Test fun panelFitsS9() = assertPanelFits("s9")

    @Config(qualifiers = "w320dp-h600dp-xhdpi", fontScale = 1.5f)
    @Test fun panelSmallPhoneLargeFont() = assertPanelFits("small", scrolls = true)

    // Split screen: too low to pin the toggles, so everything under the preview scrolls.
    @Config(qualifiers = "w360dp-h420dp-xhdpi")
    @Test fun panelSplitScreen() {
        launch()
        // The button is below the edge of this low window, so no touch.
        compose.onNodeWithText("Effects & strobe", substring = true).performSemanticsAction(SemanticsActions.OnClick)
        settle()
        shot("check-effects-split-screen")
        compose.onNodeWithText("Wig-wag").performScrollTo().assertIsDisplayed()
    }

    // Hold = lock, also in the pinned bar.
    @Test fun holdLocksPinnedToggle() {
        launch()
        openSheet()
        compose.onNodeWithText("Demo").performScrollTo()
        compose.onNodeWithContentDescription("Alternate").performTouchInput { longClick() }
        await("locked") { ColorToggle.ALTERNATE in c.engine.effectToggles.locked.value }
        main { c.engine.effectToggles.toggleLock(ColorToggle.ALTERNATE) }
    }

    // Landscape (phone on its side): checks the 640 dp max width and how the sheet fits.
    @Config(qualifiers = "w860dp-h400dp-land-xhdpi")
    @Test fun landscapeMain() {
        launch()
        shot("landscape-main")
    }

    @Config(qualifiers = "w860dp-h400dp-land-xhdpi")
    @Test fun landscapeEffects() {
        launch()
        openSheet()
        main { c.startEffect(Effect.WIG_WAG) }
        runBlocking { withTimeout(5_000) { c.engine.running.first { it == Effect.WIG_WAG } } }
        shot("landscape-effects")
    }

    /** Everything on the main screen and the Effects settings fit in landscape without scrolling. */
    private fun assertLandscapeFits(name: String) {
        launch()
        fun bottom(text: String) = compose.onNodeWithText(text, substring = true).fetchSemanticsNode().boundsInRoot
        val screen = compose.onAllNodes(isRoot()).onFirst().fetchSemanticsNode().size.height
        fun scrollRanges() = compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange))
            .fetchSemanticsNodes().map { it.config[SemanticsProperties.VerticalScrollAxisRange].maxValue() }
        assertEquals("main screen scrolls", 0f, scrollRanges().maxOrNull() ?: 0f, 0f)
        assertEquals("Effects button is 56 dp high", 112f, bottom("Effects & strobe").height, 1f)
        assertTrue(bottom("Effects & strobe").bottom <= screen)
        shot("check-landscape-main-$name")
        openSheet()
        // The first scrolling part is the settings pane, the second one the effect tiles.
        assertEquals("effect settings scroll", 0f, scrollRanges().minOrNull() ?: 0f, 0f)
        shot("check-landscape-effects-$name")
    }

    // The owner's phones on their side: Galaxy S9, and a 360 dp wide phone such as the S21.
    @Config(qualifiers = "w846dp-h387dp-land-xhdpi")
    @Test fun landscapeFitsS9() {
        assertLandscapeFits("s9")
        compose.onNodeWithText("Morse").performClick()
        settle()
        val ranges = compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange))
            .fetchSemanticsNodes().map { it.config[SemanticsProperties.VerticalScrollAxisRange].maxValue() }
        assertEquals("Morse scrolls", 0f, ranges.max(), 0f)
        shot("check-landscape-morse-s9")
    }

    @Config(qualifiers = "w800dp-h336dp-land-xhdpi")
    @Test fun landscapeFitsLow() = assertLandscapeFits("low")

    /** Holds the slider with [item] at [x] (0 = left, 1 = right) and shoots the open track. */
    private fun holdSlider(item: String, x: Float, name: String) {
        val screen = compose.onAllNodes(isRoot()).onFirst()
        val b = compose.onNodeWithContentDescription(item, substring = true).fetchSemanticsNode().boundsInRoot
        val w = screen.fetchSemanticsNode().size.width
        val at = Offset(32f + (w - 64f) * x, b.center.y)
        screen.performTouchInput { down(at) }
        compose.mainClock.advanceTimeBy(600)
        shot(name)
        screen.performTouchInput { up() }
        settle()
    }

    // Checks: the number on an open slider stays readable where the bar or the edge runs through it.
    @Test fun sliderText() {
        launch()
        holdSlider("6000K White", 0.47f, "check-slider-color")
        holdSlider("Brightness 100%", 0.11f, "check-slider-brightness-89")
        holdSlider("Brightness 100%", 0.5f, "check-slider-brightness-50")
        holdSlider("Brightness 100%", 0.8f, "check-slider-brightness-20")
        look(79f, 75f)
        holdSlider("Brightness 100%", 0.26f, "check-slider-brightness-5300K")
        look(100f, 75f)
        holdSlider("Brightness 100%", 0.26f, "check-slider-brightness-white")
    }

    // Checks: with no lamp selected colour, brightness and power are greyed out; a small phone's title fits.
    @Config(qualifiers = "w360dp-h740dp-xhdpi")
    @Test fun nothingSelected() {
        launch()
        lateinit var vm: MainViewModel
        scenario!!.onActivity { vm = ViewModelProvider(it)[MainViewModel::class.java] }
        main { vm.selectAll() }
        shot("check-none-selected")
        main { vm.selectAll() }
    }

    // Checks: first start on a small phone. The longest chip text fits next to the title; the dots of
    // empty lamps and the rings of empty presets are visible.
    @Config(qualifiers = "w360dp-h740dp-xhdpi")
    @Test fun firstStart() {
        scenario = ActivityScenario.launch(MainActivity::class.java)
        scenario!!.onActivity { c = ViewModelProvider(it)[MainViewModel::class.java].c }
        runBlocking {
            withTimeout(10_000) { c.config.first { it.loaded } }
            c.setTipsSeen().join()
        }
        shot("check-first-start")
    }

    // Checks: locked, the power button still switches the lights; everything off = dark grey "now" dot;
    // empty lamps and presets are visible.
    @Test fun lockedPower() {
        launch()
        lateinit var vm: MainViewModel
        scenario!!.onActivity { vm = ViewModelProvider(it)[MainViewModel::class.java] }
        runBlocking { c.assign(1, null).join() }
        main { vm.locked.value = true }
        settle()
        compose.onNodeWithContentDescription("Lights on").performClick()
        runBlocking { withTimeout(5_000) { c.config.first { it.offLamps.isNotEmpty() } } }
        shot("check-locked-off")
        compose.onNodeWithContentDescription("Lights off").performClick()
        runBlocking { withTimeout(5_000) { c.config.first { it.offLamps.isEmpty() } } }
        main { vm.locked.value = false }
    }

    // Checks: with a single lamp the lock icon is still there (it is the only way to lock and unlock).
    @Test fun oneLamp() {
        launch()
        runBlocking { c.setGrid(1, 1).join() }
        settle()
        try {
            compose.onNodeWithContentDescription("Lock controls").assertIsDisplayed()
            shot("check-one-lamp")
        } finally {
            runBlocking { c.setGrid(1, 2).join() }
        }
    }

    // Landscape checks: each tab's own settings sit in the left pane under the pinned preview.
    @Config(qualifiers = "w860dp-h400dp-land-xhdpi")
    @Test fun landscapePads() {
        launch()
        openSheet("Pads")
        // Opening the tab changes nothing; the first pad press takes the lamps over.
        main {
            c.engine.padsStrobe.value = true
            c.pad(0, true)
        }
        runBlocking { withTimeout(5_000) { c.engine.padMode.first { it } } }
        shot("landscape-pads")
    }

    @Config(qualifiers = "w860dp-h400dp-land-xhdpi")
    @Test fun landscapeMusic() {
        launch()
        openSheet("Music")
        shot("landscape-music")
        compose.onNodeWithText("Sync delay").performScrollTo()
        shot("check-landscape-music-scrolled")
        main {
            val cfg = c.config.value
            c.engine.startMusic({ MusicFrame(0) }, cfg.slots.map { EffectTarget(it.index, it.row, it.col) }, cfg.rows, cfg.cols)
        }
        runBlocking { withTimeout(5_000) { c.engine.running.first { it == Effect.MUSIC } } }
        shot("check-landscape-music-on")
    }

    @Config(qualifiers = "w860dp-h400dp-land-xhdpi")
    @Test fun landscapeMorse() {
        launch()
        openSheet("Morse")
        main { c.setMorseText("Hello") }
        shot("landscape-morse")
    }

    // Settings in landscape: the two-pane layout (lamps left, app settings right).
    @Config(qualifiers = "w860dp-h400dp-land-xhdpi")
    @Test fun landscapeSettings() {
        launch()
        compose.onNodeWithText("Scan", substring = true, ignoreCase = true).performClick()
        settle()
        main {
            c.bus.demoScan(
                listOf(
                    ScannedDevice(left, "KLightPlus1A2B3C", -52, true),
                    ScannedDevice(right, "KLightPlus4D5E6F", -58, true),
                ),
            )
        }
        shot("landscape-settings")
    }

    // Solid light, also while it glides, only lights the bulb of a connected lamp. An effect or the pads
    // play on every tile, whatever is connected.
    @Test fun onlyConnectedLampsLight() {
        launch()
        val links = listOf(LinkState.READY, LinkState.CONNECTING, null, null) // the last one is not assigned
        val slots = links.indices.map { Slot(it, 0, it, "Lamp $it", false, if (it < 3) "mac$it" else null, SlotState(0f, 75f)) }
        val frame = mutableStateOf<PreviewFrame?>(null)
        val fade = mutableStateOf<PreviewFrame?>(null)
        scenario!!.onActivity { a ->
            a.setContent {
                H4Theme {
                    LightGrid(
                        1, 4, slots,
                        stateOf = { SlotState(0f, 75f) },
                        previewOf = { frame.value },
                        fadeOf = { fade.value },
                        isOn = { true },
                        linkOf = { mac -> slots.firstOrNull { it.mac == mac && mac != null }?.let { links[it.index] } },
                        selected = setOf(0, 1, 2, 3), enabled = true, onTap = {}, onLongPress = {},
                    )
                }
            }
        }
        fun bulbs(what: String) = compose.onAllNodesWithContentDescription(what, useUnmergedTree = true).fetchSemanticsNodes().size
        for (f in listOf(null, PreviewFrame(50f, 40f), PreviewFrame(100f, 100f))) {
            main { fade.value = f }
            settle()
            assertEquals("lit bulbs with glide $f", 1, bulbs("Light on"))
            assertEquals("struck-through bulbs with glide $f", 3, bulbs("Light off"))
        }
        shot("check-disconnected")
        main { frame.value = PreviewFrame(50f, 40f) }
        settle()
        assertEquals("lit bulbs while an effect plays", 4, bulbs("Light on"))
        main { frame.value = PreviewFrame(50f, 0f) }
        settle()
        assertEquals("dark moment of an effect", 4, bulbs("Light off"))
    }

    // Turning Debug mode on adds help texts above the switch: the page scrolls along, so the switch
    // stays where it was instead of the page jumping to the top.
    @Config(qualifiers = "w360dp-h740dp-xhdpi")
    @Test fun debugSwitchStaysInPlace() {
        launch()
        compose.onNodeWithText("Scan", substring = true, ignoreCase = true).performClick()
        settle()
        // The switches from top to bottom: Show all, Debug mode, Check once a day, Test versions.
        val switch = compose.onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Switch))[1]
        switch.performScrollTo()
        settle()
        val before = switch.fetchSemanticsNode().positionInRoot.y
        try {
            switch.performClick()
            runBlocking { withTimeout(5_000) { c.config.first { it.debug } } }
            settle()
            assertEquals(before, switch.fetchSemanticsNode().positionInRoot.y, 2f)
            compose.onNodeWithText("Test sequence").performScrollTo()
            shot("check-settings-debug")
            assertDebugButtonsFit()
        } finally {
            runBlocking { c.setDebug(false).join() }
        }
    }

    private fun assertDebugButtonsFit() {
        for (label in listOf("Debug screen", "Test sequence")) {
            val layouts = mutableListOf<TextLayoutResult>()
            compose.onNodeWithText(label, useUnmergedTree = true)
                .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
            val shown = layouts.single()
            assertTrue("\"$label\" is cut off", shown.multiParagraph.maxIntrinsicWidth <= shown.layoutInput.constraints.maxWidth)
        }
    }

    // Landscape on a small phone: the labels of the Debug buttons fit.
    @Config(qualifiers = "w740dp-h360dp-land-xhdpi")
    @Test fun landscapeSettingsDebug() {
        launch()
        runBlocking { c.setDebug(true).join() }
        settle()
        try {
            compose.onNodeWithText("Scan", substring = true, ignoreCase = true).performClick()
            settle()
            compose.onNodeWithText("Test sequence").performScrollTo()
            shot("check-landscape-settings-debug")
            assertDebugButtonsFit()
        } finally {
            runBlocking { c.setDebug(false).join() }
        }
    }

    // The custom effect editor opens over the sheet (New effect tile at the bottom of the Effects
    // tab). It lives in its own window, which Robolectric does not draw, so this only checks it opens.
    @Test fun editor() {
        launch()
        openSheet()
        compose.onNodeWithText("New effect").performScrollTo().performClick()
        settle()
        compose.onNodeWithText("Add block").assertExists()
    }

    // Leaving the editor with unsaved work asks first; Save needs at least one block.
    @Test fun editorAsksBeforeDiscarding() {
        launch()
        openSheet()
        fun open() {
            compose.onNodeWithText("New effect").performScrollTo().performClick()
            settle()
        }
        fun back() {
            compose.onNodeWithContentDescription("Back").performClick()
            settle()
        }
        open()
        back() // nothing changed: closes right away
        compose.onNodeWithText("Discard changes?").assertDoesNotExist()
        compose.onNodeWithText("Add block").assertDoesNotExist()
        open()
        repeat(3) {
            compose.onAllNodesWithContentDescription("Delete block").onFirst().performScrollTo().performClick()
            settle()
        }
        compose.onNodeWithText("Save").assertIsNotEnabled()
        compose.onNodeWithText("Try it").assertIsNotEnabled()
        back()
        compose.onNodeWithText("Discard changes?").assertExists()
        shot("check-editor-discard")
        compose.onNodeWithText("Keep editing").performClick()
        settle()
        compose.onNodeWithText("Add block").assertExists()
        // The system back button asks too.
        ShadowDialog.getShownDialogs().last { it.isShowing }.let { d -> main { d.onBackPressed() } }
        settle()
        compose.onNodeWithText("Discard").performClick()
        settle()
        compose.onNodeWithText("Add block").assertDoesNotExist()
    }

    // What starts something also stops it: a second tap on SOS.
    @Test fun sosTapAgainStops() {
        launch()
        openSheet("Morse")
        main { c.setMorseWpm(5); c.setMorseRepeat(true) }
        fun sos() = // Only the button has an on / off state: not the preview, the text field or "SOS · Open" behind the sheet.
            compose.onNode(hasText("SOS") and hasClickAction() and SemanticsMatcher.keyIsDefined(SemanticsProperties.StateDescription))
        sos().performClick()
        runBlocking { withTimeout(5_000) { c.engine.running.first { it == Effect.MORSE } } }
        settle()
        shot("check-sos-on")
        compose.onNodeWithText("Flash text").assertExists() // only about the text field
        compose.onNodeWithText("Stop SOS").performClick()
        runBlocking { withTimeout(5_000) { c.engine.running.first { it == null } } }
        settle()
        compose.onNodeWithText("Stop SOS").assertDoesNotExist()
    }

    // Flash text while SOS runs: SOS stops and the text is sent, also when the text is "SOS" itself.
    // A character Morse does not know is red.
    @Test fun flashTextReplacesSos() {
        launch()
        openSheet("Morse")
        main { c.setMorseWpm(5); c.setMorseRepeat(true); c.setMorseText("sos") }
        settle()
        compose.onAllNodes(hasText("SOS") and hasClickAction()).onFirst().performClick()
        runBlocking { withTimeout(5_000) { c.engine.running.first { it == Effect.MORSE } } }
        settle()
        compose.onNodeWithText("Flash text").performClick()
        settle()
        compose.onNodeWithText("Stop SOS").assertDoesNotExist()
        compose.onNodeWithText("Stop Morse").assertExists()
        assertEquals(Effect.MORSE, c.engine.running.value)
        main { c.stopMorse(); c.setMorseText("Hi #1 € there") }
        runBlocking { withTimeout(5_000) { c.engine.running.first { it == null } } }
        shot("check-morse-unknown")
    }

    /** Runs [block] on another grid; the grid outlives the test, so it goes back to 1x2. */
    private fun onGrid(rows: Int, cols: Int, block: () -> Unit) {
        runBlocking {
            c.setGrid(rows, cols).join()
            withTimeout(5_000) { c.config.first { it.rows == rows && it.cols == cols } }
        }
        settle()
        try {
            block()
        } finally {
            runBlocking { c.setGrid(1, 2).join() }
        }
    }

    /**
     * Owner's rule: everything can always be used and previewed, whatever is connected. Every way to start
     * something must flash all [n] positions, in the preview dots and on the main screen tiles.
     */
    private fun assertAllPlay(n: Int) {
        val vm = vm()
        val mine = CustomEffect("t2", "Mine", listOf(Step(StepType.FLASH, Target.All, 3)))
        fun bulbs(what: String) = compose.onAllNodesWithContentDescription(what, useUnmergedTree = true).fetchSemanticsNodes().size
        fun assertPlays(what: String) {
            val lit = mutableSetOf<Int>()
            val dark = mutableSetOf<Int>()
            var tiles = 0
            await("$what: every dot and tile goes on and off") {
                c.lampView.value.forEach { (i, f) -> if (f.brightness > 0f) lit += i else dark += i }
                compose.waitForIdle()
                tiles = maxOf(tiles, bulbs("Light on"))
                lit.size == n && dark.size == n && tiles > 0
            }
        }
        val starts = listOf<Pair<String, () -> Unit>>(
            "effect" to { vm.startEffect(Effect.WIG_WAG) },
            "own effect" to { vm.startCustom(mine) },
            "Morse" to { c.setMorseWpm(12); c.setMorseRepeat(true); c.startMorse("SOS") },
            "music" to {
                var beat = 0L
                val cfg = c.config.value
                // Another test can leave Auto mix behind, and some of its effects are never dark.
                c.setMusicMode(MusicMode.BASS_FLASH)
                // Short flashes: at 180 ms a lamp is still 5 % on at the next beat, so on a slow CI
                // machine the only dark moment (before the first beat) could be missed.
                c.engine.musicHitMs.value = 60f
                c.engine.startMusic(
                    { beat++; MusicFrame(beat, bass = 0.9f, level = 0.8f, bassHits = beat / 20) },
                    cfg.slots.map { EffectTarget(it.index, it.row, it.col) }, cfg.rows, cfg.cols,
                )
            },
        )
        for ((what, start) in starts) {
            main { start() }
            assertPlays(what)
            main { vm.stopEffect() }
            await("$what stopped") { c.fx.engines().isEmpty() }
        }
        // Pads: all lights on, a held pad switches its own light off.
        for (pad in 0 until n) {
            main { c.pad(pad, true) }
            await("pad $pad pressed") {
                compose.waitForIdle()
                (0 until n).all { (c.lampView.value.getValue(it).brightness > 0f) == (it != pad) } && bulbs("Light on") == n - 1
            }
            main { c.pad(pad, false) }
            await("pad $pad released") { c.lampView.value.values.all { it.brightness > 0f } }
        }
        main { c.resetPads() }
        await("pads stopped") { !c.engine.padMode.value }
    }

    @Test fun everythingPlaysWithoutLamps() {
        launch()
        runBlocking { c.assign(0, null).join(); c.assign(1, null).join() }
        await("no lamps") { c.config.value.assignedMacs.isEmpty() }
        assertAllPlay(2)
        // Every drop-in effect lights the preview and a tile too.
        for (e in Effect.entries.filter { it.spec is LightEffect }) {
            main { vm().startEffect(e) }
            await("${e.name} plays") { c.engine.running.value == e && c.lampView.value.values.any { it.brightness > 0f } }
            main { vm().stopEffect() }
            await("${e.name} stopped") { c.fx.engines().isEmpty() }
        }
        // By hand: tap an effect and look at the preview and the tiles.
        openSheet()
        compose.onNodeWithText("Wig-wag").performClick()
        await("wig-wag") { c.engine.running.value == Effect.WIG_WAG }
        await("a dot is lit") { c.lampView.value.values.any { it.brightness > 0f } }
        shot("check-no-lamps-effect")
    }

    // Lamps that are set up but not connected, and one lamp next to an empty position.
    @Test fun everythingPlaysWithSomeLamps() {
        launch()
        main { c.bus.sync(emptySet(), emptySet()) }
        assertAllPlay(2)
        runBlocking { c.assign(1, null).join() }
        await("one lamp") { c.config.value.assignedMacs.size == 1 }
        main { c.bus.sync(setOf(left), emptySet()) }
        assertAllPlay(2)
    }

    // 4x4: every row is in the preview, also positions without a lamp.
    @Test fun emptyPositionsPlay() {
        launch()
        onGrid(4, 4) {
            openSheet("Pads")
            shot("check-pads-4x4")
            main { c.startEffect(Effect.RAPID_STROBE) }
            val lit = mutableSetOf<Int>()
            await("all 16 flash") {
                c.lampView.value.forEach { (i, f) -> if (f.brightness > 0f) lit += i }
                lit.size == 16
            }
        }
    }

    // The preview's words get shorter instead of "Pres…" next to four dots in landscape.
    @Config(qualifiers = "w846dp-h387dp-land-xhdpi")
    @Test fun landscapeWideGrid() {
        launch()
        onGrid(1, 4) {
            openSheet("Pads")
            compose.onNodeWithText("Press").assertExists()
            shot("check-landscape-pads-1x4")
            compose.onNodeWithText("Effects").performClick()
            settle()
            compose.onNodeWithText("Tap").assertExists()
        }
    }

    // Opening the editor on an effect that runs and going back leaves it running; trying another
    // version stops when the editor closes.
    @Test fun editorKeepsRunning() {
        launch()
        val mine = CustomEffect("t1", "Mine", listOf(Step(StepType.FLASH, Target.Left, 3), Step(StepType.OFF), Step(StepType.COLOR)))
        runBlocking { c.saveCustom(mine).join() }
        openSheet()
        try {
            main { c.startCustom(mine) }
            runBlocking { withTimeout(5_000) { c.engine.running.first { it == Effect.CUSTOM } } }
            fun open() {
                compose.onNodeWithContentDescription("Edit effect").performScrollTo().performClick()
                settle()
            }
            fun back() {
                compose.onNodeWithContentDescription("Back").performClick()
                settle()
            }
            open()
            shot("check-editor")
            back()
            assertEquals(Effect.CUSTOM, c.engine.running.value)
            assertEquals("t1", c.engine.runningCustomId.value)
            shot("check-custom-running")
            // Another version tried out: gone with the editor.
            open()
            compose.onAllNodesWithContentDescription("Delete block").onFirst().performScrollTo().performClick()
            settle()
            compose.onAllNodesWithText("Stop").onLast().performScrollTo().performClick()
            runBlocking { withTimeout(5_000) { c.engine.running.first { it == null } } }
            settle()
            compose.onNodeWithText("Try it").performScrollTo().performClick()
            runBlocking { withTimeout(5_000) { c.engine.running.first { it == Effect.CUSTOM } } }
            back()
            compose.onNodeWithText("Discard").performClick()
            settle()
            runBlocking { withTimeout(5_000) { c.engine.running.first { it == null } } }
        } finally {
            runBlocking { c.deleteCustom("t1").join() } // the settings outlive the test
        }
    }

    @Config(qualifiers = "w846dp-h387dp-land-xhdpi")
    @Test fun landscapeEditor() {
        launch()
        openSheet()
        compose.onNodeWithText("New effect").performScrollTo().performClick()
        settle()
        shot("check-landscape-editor")
    }

    // "Flashes per burst" only for effects that have bursts.
    @Test fun flashesPerBurst() {
        launch()
        openSheet()
        togglePanel()
        val more = compose.onNodeWithContentDescription("More")
        more.assertIsEnabled()
        for ((e, on) in listOf(Effect.WIG_WAG to false, Effect.STACK to true)) {
            main { c.startEffect(e) }
            runBlocking { withTimeout(5_000) { c.engine.running.first { it == e } } }
            settle()
            if (on) more.assertIsEnabled() else more.assertIsNotEnabled()
        }
    }

    // Checks: first start shows the gestures dialog on top, the lamp grid keeps its size.
    @Test fun tips() {
        launch(tips = true)
        shot("check-tips")
    }

    // Checks: lamps with different light show the Sync chip.
    @Test fun outOfSync() {
        launch()
        main { c.setBrightness(listOf(1), 30f, true) }
        shot("check-sync")
    }

    @Test fun pads() {
        launch()
        openSheet("Pads")
        main {
            c.engine.padsStrobe.value = true
            c.pad(0, true) // left pad held: takes the lamps over, strobing
        }
        runBlocking { withTimeout(5_000) { c.engine.padMode.first { it } } }
        shot("pads")
    }

    @Test fun music() {
        launch()
        openSheet("Music")
        val frame = MusicFrame(0, bass = 0.82f, hats = 0.45f, level = 0.7f, bassHits = 1, hatHits = 1)
        main {
            c.setMusicMode(MusicMode.BASS_HATS)
            val cfg = c.config.value
            c.engine.startMusic({ frame }, cfg.slots.map { EffectTarget(it.index, it.row, it.col) }, cfg.rows, cfg.cols)
            c.music.demoFrame(frame)
        }
        runBlocking { withTimeout(5_000) { c.engine.running.first { it == Effect.MUSIC } } }
        shot("music")
        // Scrolled: the preview, the toggles and the drop-down stay, the divider runs from edge to edge.
        compose.onNodeWithText("Split").performScrollTo()
        compose.onNodeWithContentDescription("Multicolor").assertIsDisplayed()
        shot("check-music-scrolled")
        // Auto mix: the last tile names the effect that plays, and that effect's tile has an outline.
        c.engine.randomSeed = { 1 } // the same pick on every render
        scenario!!.onActivity { ViewModelProvider(it)[MainViewModel::class.java].pickMusicMode(MusicMode.AUTO_MIX) }
        runBlocking { withTimeout(5_000) { c.engine.musicPlaying.first { it != null } } }
        compose.onNodeWithText("Auto mix").performScrollTo()
        shot("check-music-auto-mix")
    }

    @Test fun morse() {
        launch()
        openSheet("Morse")
        main {
            c.setMorseText("Hello")
            c.setMorseWpm(8) // slow, so the screenshot catches a letter
            c.startMorse("SOS")
        }
        runBlocking { withTimeout(5_000) { c.engine.morseCursor.first { it >= 1 } } }
        shot("morse")
    }

    // Long Morse text in the narrow landscape preview: the text slides so the letter being sent
    // stays the third one shown.
    @Config(qualifiers = "w860dp-h400dp-land-xhdpi")
    @Test fun landscapeMorseLong() {
        launch()
        openSheet("Morse")
        main {
            c.setMorseWpm(20)
            c.startMorse("Transformator")
        }
        runBlocking { withTimeout(15_000) { c.engine.morseCursor.first { it >= 5 } } }
        shot("landscape-morse-long")
    }

    // Settings > Grid layout > Custom: rows and columns, each with its own - / + stepper.
    @Test fun customGrid() {
        launch()
        compose.onNodeWithText("Scan", substring = true, ignoreCase = true).performClick()
        settle()
        compose.onNodeWithText("Custom").performClick()
        settle()
        shot("custom-grid")
    }

    @Test fun connect() {
        launch()
        compose.onNodeWithText("Scan", substring = true, ignoreCase = true).performClick()
        settle()
        main {
            c.bus.demoScan(
                listOf(
                    ScannedDevice(left, "KLightPlus1A2B3C", -52, true),
                    ScannedDevice(right, "KLightPlus4D5E6F", -58, true),
                    ScannedDevice("C0:FF:EE:77:88:99", "KLightPlus778899", -71, true),
                ),
            )
        }
        shot("connect")
    }

    /** Debug screen: the Log, Tools and Test tabs (only reachable in debug mode). */
    @Test fun debugTabs() {
        launch()
        runBlocking { c.setDebug(true).join() }
        settle()
        compose.onNodeWithText("Open log").performClick()
        settle()
        shot("debug-log")
        compose.onNodeWithText("Tools").performClick()
        shot("debug-tools")
        compose.onNodeWithText("Test").performClick()
        settle() // let the Tools chip finish going back to unselected (Compose 1.13 caught it halfway)
        shot("debug-test")
        // Settings survive between tests in this JVM: leave debug mode off for the others.
        runBlocking { c.setDebug(false).join() }
    }

    // Checks: in landscape the log filters stack on the left and the log gets the full height.
    @Config(qualifiers = "w860dp-h400dp-land-xhdpi")
    @Test fun landscapeDebugLog() {
        launch()
        runBlocking { c.setDebug(true).join() }
        settle()
        compose.onNodeWithText("Open log").performClick()
        shot("landscape-debug-log")
        runBlocking { c.setDebug(false).join() }
    }

    /**
     * Walks the whole test sequence on the demo lamps (real delays, about 2 minutes), answering every
     * question with the first option, and shoots the running card, a few questions and the report.
     */
    @Test fun debugTestSequence() {
        launch()
        runBlocking { c.setDebug(true).join() }
        settle()
        compose.onNodeWithText("Open log").performClick()
        settle()
        compose.onNodeWithText("Test").performClick()
        settle()
        val runner = c.tests
        runner.lastReportFile().delete()
        compose.onNodeWithText("Start test sequence").performClick()
        runBlocking { withTimeout(10_000) { runner.state.first { it.running } } }
        shot("debug-test-running")
        val wanted = linkedMapOf(
            "rise smoothly" to "debug-test-question",
            "completely off" to "debug-test-question-off",
            "flashes per second" to "debug-test-question-strobe",
        )
        var last: TestRunner.Question? = null
        runBlocking {
            withTimeout(300_000) {
                while (true) {
                    val st = runner.state.first { (it.question != null && it.question !== last) || (!it.running && it.report != null) }
                    val q = st.question ?: break
                    wanted.entries.firstOrNull { q.text.contains(it.key) }?.let { e ->
                        wanted.remove(e.key)
                        shot(e.value)
                    }
                    last = q
                    runner.answer(q.options.first())
                }
            }
        }
        settle()
        compose.onNodeWithText("Last report").performScrollTo()
        shot("debug-test-report")
        // Leave no report and debug mode off for the other tests in this JVM.
        runner.lastReportFile().delete()
        runBlocking { c.setDebug(false).join() }
    }

    @Test fun diagnose() {
        launch()
        runBlocking { c.setDebug(true).join() }
        settle()
        compose.onNodeWithText("Open log").performClick()
        settle()
        compose.onNodeWithText("Diagnose").performClick()
        val u = BulbFingerprint::short
        fun adv(name: String?, rssi: Int, uuids: List<Int>, mfr: Map<Int, ByteArray> = emptyMap()) =
            AdvertData(name, rssi, true, null, uuids.map(u), mfr, emptyMap(), null)
        val lamp = DiagDevice(left, adv("KLightPlus1A2B3C", -52, listOf(0xFF01)))
        val devices = listOf(
            lamp,
            DiagDevice("D7:07:00:11:22:33", adv("D36_1122", -63, listOf(0xFFD5), mapOf(0xD707 to byteArrayOf(1, 2)))),
            DiagDevice("5A:00:12:34:56:78", adv(null, -77, emptyList(), mapOf(0x004C to byteArrayOf(0x10, 0x05)))),
            DiagDevice("E4:11:22:33:44:55", adv("ELK-BLEDOM", -81, listOf(0xFFF0))),
        )
        main { c.diagnoser.demo(devices, null) }
        shot("diagnose")
        fun ch(id: Int, props: Int, v: ByteArray?) = CharacteristicDump(u(id), props, v, if (v == null) "not readable" else null, emptyList())
        val report = BulbReport(
            c.debugTools.exportHeader(), left, lamp.advert,
            listOf(
                ServiceDump(u(0x1800), true, listOf(ch(0x2A00, 0x02, "KLightPlus1A2B3C".toByteArray()))),
                ServiceDump(u(0x180A), true, listOf(ch(0x2A26, 0x02, "V2.3".toByteArray()))),
                ServiceDump(u(0xFF01), true, listOf(ch(0xFF02, 0x0C, null), ch(0xFF03, 0x10, null), ch(0xFF10, 0x0A, byteArrayOf(1)))),
            ),
            null, 2140,
        )
        main { c.diagnoser.demo(devices, report) }
        shot("diagnose-report")
        // Settings survive between tests in this JVM: leave debug mode off for the others.
        main { c.diagnoser.demo(emptyList(), null) }
        runBlocking { c.setDebug(false).join() }
    }

    /** Picks a blue accent (Material 3 primary) so the README shows that the colour is configurable. */
    private fun blueAccent() {
        runBlocking {
            c.setAccent(0xFF4DA3FF.toInt()).join()
            withTimeout(10_000) { c.config.first { it.accent == 0xFF4DA3FF.toInt() } }
        }
        settle()
    }

    @Test fun accent() {
        launch()
        blueAccent()
        compose.onNodeWithText("Scan", substring = true, ignoreCase = true).performClick()
        settle()
        compose.onNodeWithText("Accent color").performScrollTo()
        shot("accent")
    }

    // Checks: the custom accent dialog has Material 3 Expressive sliders painted with the colour range.
    @Test fun accentDialog() {
        launch()
        compose.onNodeWithText("Scan", substring = true, ignoreCase = true).performClick()
        settle()
        // White stays white: the dialog opens with the real colour, not one that was made more colourful.
        compose.onNodeWithContentDescription("White").performScrollTo().performClick()
        runBlocking { withTimeout(5_000) { c.config.first { it.accent == 0xFFE5E7EB.toInt() } } }
        settle()
        compose.onNodeWithContentDescription("Custom color").performScrollTo().performClick()
        settle()
        compose.onNodeWithText("#E5E7EB").assertExists()
        shot("check-accent-dialog")
        // The colour code can be typed: a wrong or too dark one blocks Use, a good one is used exactly.
        val field = compose.onNodeWithText("Color code")
        for (wrong in listOf("#12", "#000000")) {
            field.performTextReplacement(wrong)
            settle()
            compose.onNodeWithText("Use").assertIsNotEnabled()
        }
        shot("check-accent-dialog-wrong")
        field.performTextReplacement("ff5fa3")
        settle()
        compose.onNodeWithText("Use").assertIsEnabled().performClick()
        runBlocking { withTimeout(5_000) { c.config.first { it.accent == 0xFFFF5FA3.toInt() } } }
    }

    private fun openSettings() {
        compose.onNodeWithText("Scan", substring = true, ignoreCase = true).performClick()
        settle()
    }

    // Narrow lamp tiles (1x4): no pencil, whole names, and a hold renames, on assigned and empty tiles.
    // A tap still only picks the tile.
    @Config(qualifiers = "w360dp-h740dp-xhdpi")
    @Test fun narrowMappingTiles() {
        launch()
        runBlocking { c.setGrid(1, 4).join() }
        try {
            narrowTiles()
        } finally {
            runBlocking { c.setGrid(1, 2).join() } // the grid outlives the test
        }
    }

    private fun narrowTiles() {
        // The screen on its own: Robolectric never settles with the rename dialog (a text field) open.
        val renamed = mutableListOf<Int>()
        scenario!!.onActivity { a ->
            val vm = ViewModelProvider(a)[MainViewModel::class.java]
            a.setContent {
                H4Theme {
                    CompositionLocalProvider(LocalSnackbar provides remember { BeamSnackbar(c.scope) }) {
                        SetupScreen(vm, focusSlot = null, onDone = {}, onEdit = { renamed += it.index })
                    }
                }
            }
        }
        settle()
        compose.onNodeWithContentDescription("Edit").assertDoesNotExist()
        compose.onNodeWithContentDescription("Rename").assertDoesNotExist()
        shot("check-settings-1x4")
        fun tile(n: Int) = compose.onNode(hasText("Light $n") and hasClickAction())
        fun hold(n: Int, dx: Float) {
            tile(n).performTouchInput {
                down(center)
                advanceEventTime(viewConfiguration.longPressTimeoutMillis + 100)
                if (dx > 0f) repeat(4) { moveBy(Offset(dx / 4, 0f)) }
                up()
            }
            settle()
        }
        hold(1, 0f)
        hold(1, 4f) // a trembling finger
        hold(4, 0f) // an empty tile
        assertEquals(listOf(0, 0, 3), renamed)
        // The holds did not also pick a tile; a tap does.
        compose.onNodeWithText("Pick device").assertDoesNotExist()
        tile(4).performClick()
        settle()
        compose.onNodeWithText("Pick device").assertExists()
        // A real drag still swaps the lamps: one tile further is 76 dp + 8 dp gap, at 2 px per dp.
        hold(1, 168f)
        assertEquals(3, renamed.size)
        runBlocking { withTimeout(5_000) { c.config.first { it.slots[0].mac == right && it.slots[1].mac == left } } }
    }

    // The line under the title bar shows once the page is scrolled.
    @Config(qualifiers = "w360dp-h740dp-xhdpi")
    @Test fun settingsScrolled() {
        launch()
        openSettings()
        compose.onNodeWithText("Source").performScrollTo()
        shot("check-settings-scrolled")
    }

    private val newVersion = AppRelease(
        "0.30", 3000, test = false,
        notes = "- Music: eight new effects, from Glow to Auto mix, which plays all the others.\n" +
            "- Effects: Roulette stays on a random lamp.\n- Settings: updates from the app itself.\n" +
            "- Smaller on the phone.\n- Landscape: both parts start at the same height.",
        date = "2026-12-31", apkUrl = "", size = 3_400_000, sha256 = null,
    )

    private fun updates(name: String, state: UpdateState) {
        main { ApplicationProvider.getApplicationContext<H4App>().updater.show(state) }
        settle()
        compose.onNodeWithText("Source").performScrollTo()
        shot(name)
    }

    // The Updates part of Settings, in every state.
    @Test fun updates() {
        launch()
        val app = ApplicationProvider.getApplicationContext<H4App>()
        openSettings()
        updates("check-updates-none", UpdateState())
        compose.onNodeWithText("Check for updates").assertIsDisplayed()
        updates("updates", UpdateState(release = newVersion, checkedAt = 1))
        compose.onNodeWithText("Later").assertIsDisplayed()
        compose.onNodeWithText("Read more").performScrollTo().performClick()
        settle()
        compose.onNodeWithText("Landscape: both parts", substring = true).assertExists()
        // The wavy bar never stands still: stop the clock, or the test waits forever.
        compose.mainClock.autoAdvance = false
        main { app.updater.show(UpdateState(release = newVersion, progress = 0.45f)) }
        compose.mainClock.advanceTimeBy(500)
        captureScreenRoboImage("$dir/check-updates-downloading.png")
        compose.onNodeWithText("Downloading… 45%").assertIsDisplayed()
        main { app.updater.show(UpdateState()) }
        compose.mainClock.advanceTimeBy(500)
        compose.mainClock.autoAdvance = true
        updates("check-updates-ready", UpdateState(release = newVersion, postponed = true, ready = true))
        compose.onNodeWithText("Install").assertIsDisplayed()
        compose.onNodeWithText("Later").assertDoesNotExist()
        updates("check-updates-problem", UpdateState(problem = "No connection to GitHub. Check your internet. A VPN or ad blocker can also block this."))
        // Test versions only after the warning.
        compose.onNodeWithText("Test versions").performClick()
        settle()
        shot("check-updates-warning")
        compose.onNodeWithText("Cancel").performClick()
        settle()
        assertEquals(false, app.updater.state.value.testVersions)
    }

    @Config(qualifiers = "w860dp-h400dp-land-xhdpi")
    @Test fun landscapeUpdates() {
        launch()
        openSettings()
        updates("check-landscape-updates", UpdateState(release = newVersion, checkedAt = 1))
    }

    // A tap on the notification: Settings opens at the Updates part, also from the main screen with its dot.
    @Test fun updateNotificationOpensUpdates() {
        launch()
        val app = ApplicationProvider.getApplicationContext<H4App>()
        main { app.updater.show(UpdateState(release = newVersion, checkedAt = 1)) }
        settle()
        compose.onNodeWithContentDescription("Settings, update available", useUnmergedTree = true).assertExists()
        shot("check-main-update")
        UpdateNotification.show(app, newVersion)
        val shown = shadowOf(app.getSystemService(NotificationManager::class.java)).allNotifications.single()
        assertEquals("Update available", shown.extras.getString(Notification.EXTRA_TITLE))
        val tap = shadowOf(shown.contentIntent).savedIntent
        scenario!!.onActivity { InstrumentationRegistry.getInstrumentation().callActivityOnNewIntent(it, tap) }
        settle()
        compose.onNodeWithText("is available", substring = true).assertIsDisplayed()
        shot("check-updates-from-notification")
    }

    // Locked: presets, color temperature and brightness all fade as a whole.
    @Test fun lockedControls() {
        launch()
        scenario!!.onActivity { ViewModelProvider(it)[MainViewModel::class.java].locked.value = true }
        shot("check-locked")
        scenario!!.onActivity { ViewModelProvider(it)[MainViewModel::class.java].locked.value = false }
    }

    // Turning Debug off inside the Debug screen closes that screen for real: turning it on again in
    // Settings must not bring it back.
    @Test fun debugOffClosesScreen() {
        launch()
        runBlocking { c.setDebug(true).join() }
        settle()
        try {
            compose.onNodeWithText("Open log").performClick()
            settle()
            compose.onNodeWithText("Tools").performClick()
            settle()
            compose.onNodeWithText("Turn debug mode off").performScrollTo().performClick()
            runBlocking { withTimeout(5_000) { c.config.first { !it.debug } } }
            settle()
            openSettings()
            compose.onNodeWithText("Debug mode").performScrollTo()
            runBlocking { c.setDebug(true).join() }
            settle()
            compose.onNodeWithText("Debug mode").assertExists()
            compose.onNodeWithText("Turn debug mode off").assertDoesNotExist()
        } finally {
            runBlocking { c.setDebug(false).join() }
        }
    }

    // The status or Assign button of every nearby lamp ends on the card's margin, Blink in one column.
    @Test fun nearbyLampsLineUp() {
        launch()
        openSettings()
        main {
            c.bus.demoScan(
                listOf(
                    ScannedDevice(left, "KLightPlus1A2B3C", -52, true),
                    ScannedDevice("C0:FF:EE:77:88:99", "KLightPlus778899", -71, true),
                ),
            )
        }
        settle()
        fun rights(text: String) = compose.onAllNodesWithText(text).fetchSemanticsNodes().map { it.boundsInRoot.right }
        val blinks = rights("Blink")
        assertEquals(2, blinks.size)
        assertEquals(blinks[0], blinks[1], 1f)
        assertEquals(rights("Connected").single(), rights("Assign").single(), 1f)
    }

    // The log filters: 8 dp between the chips, across and down.
    @Test fun debugFilterGaps() {
        launch()
        runBlocking { c.setDebug(true).join() }
        settle()
        try {
            compose.onNodeWithText("Open log").performClick()
            settle()
            fun chip(text: String) = compose.onNodeWithText(text).fetchSemanticsNode().boundsInRoot
            val dp8 = 16f // xhdpi
            assertEquals(dp8, chip("TX").left - chip("All").right, 1f)
            assertEquals(dp8, chip("Scan").top - chip("All").bottom, 1f)
        } finally {
            runBlocking { c.setDebug(false).join() }
        }
    }

    // The Android notification names the effect as the app does, and the app itself only once.
    @Test fun notification() {
        launch()
        val app = ApplicationProvider.getApplicationContext<H4App>()
        app.controller.startEffect(Effect.TRIPLE_STROBE)
        runBlocking { withTimeout(10_000) { app.controller.shown.first { it != null } } }
        val service = Robolectric.buildService(LightService::class.java).create().startCommand(0, 1).get()
        val shown = shadowOf(service).lastForegroundNotification
        assertEquals("3x strobe running", shown.extras.getString(Notification.EXTRA_TITLE))
        assertEquals("Open to stop", shown.extras.getString(Notification.EXTRA_TEXT))
        assertEquals("Stop", shown.actions.single().title)
        app.controller.stopEffect()
    }

    // Clear log asks first.
    @Test fun clearLogAsks() {
        launch()
        runBlocking { c.setDebug(true).join() }
        settle()
        compose.onNodeWithText("Open log").performClick()
        settle()
        BleLog.info("keep me")
        compose.onNodeWithContentDescription("Clear log").performClick()
        shot("check-clear-log")
        compose.onNodeWithText("Cancel").performClick()
        settle()
        assertTrue(BleLog.snapshot().any { it.toString().contains("keep me") })
        compose.onNodeWithContentDescription("Clear log").performClick()
        settle()
        compose.onNodeWithText("Clear").performClick()
        settle()
        assertTrue(BleLog.snapshot().none { it.toString().contains("keep me") })
        runBlocking { c.setDebug(false).join() }
    }

    // Checks: messages are snackbars, above the Effects button on the main screen ...
    @Test fun snackbarMain() {
        launch()
        compose.onNodeWithContentDescription("Lock controls").performClick()
        settle()
        compose.onNodeWithText("Hold 3 seconds to lock / unlock").assertIsDisplayed()
        shot("check-snackbar-main")
    }

    // ... and on top of the effects sheet (its own window), above Stop.
    @Test fun snackbarSheet() {
        launch()
        openSheet()
        main { c.engine.effectToggles.toggleLock(ColorToggle.MULTICOLOR) }
        settle()
        compose.onNodeWithContentDescription("Multicolor").performClick()
        settle()
        compose.onNodeWithText("Multicolor is locked. Hold it to unlock").assertIsDisplayed()
        shot("check-snackbar-sheet")
        main { c.engine.effectToggles.toggleLock(ColorToggle.MULTICOLOR) }
    }

    @Config(qualifiers = "w860dp-h400dp-land-xhdpi")
    @Test fun landscapeSnackbar() {
        launch()
        compose.onNodeWithContentDescription("Lock controls").performClick()
        shot("check-snackbar-landscape")
    }

    // Checks: the Debug screen and Test sequence buttons in Settings only exist in debug mode.
    @Test fun settingsDebugButtons() {
        launch()
        compose.onNodeWithText("Scan", substring = true, ignoreCase = true).performClick()
        settle()
        compose.onNodeWithText("Debug mode").performScrollTo()
        compose.onNodeWithText("Debug screen").assertDoesNotExist()
        compose.onNodeWithText("Test sequence").assertDoesNotExist()
        shot("check-settings-debug-off")
        runBlocking { c.setDebug(true).join() }
        settle()
        compose.onNodeWithText("Test sequence").performScrollTo().assertIsDisplayed()
        shot("check-settings-debug-on")
        // Settings survive between tests in this JVM: leave debug mode off for the others.
        runBlocking { c.setDebug(false).join() }
    }

    // Checks: two lamps that run the same effect apart from each other are out of sync; Sync brings
    // them together and the chip goes away, although the names of the running effects do not change.
    @Test fun syncSameEffect() {
        launch()
        lateinit var vm: MainViewModel
        scenario!!.onActivity { vm = ViewModelProvider(it)[MainViewModel::class.java] }
        main { vm.startEffect(Effect.WIG_WAG) }
        runBlocking { withTimeout(5_000) { c.engine.running.first { it == Effect.WIG_WAG } } }
        settle()
        main { vm.toggleTile(1) } // lamp 2 keeps its own wig-wag
        settle()
        main { vm.toggleTile(1) }
        settle()
        compose.onNodeWithText("Sync").assertIsDisplayed().performClick()
        settle()
        compose.onNodeWithText("Sync").assertDoesNotExist()
    }

    @Test fun mainAccent() {
        launch()
        blueAccent()
        shot("main-accent")
    }

    private fun vm(): MainViewModel {
        lateinit var vm: MainViewModel
        scenario!!.onActivity { vm = ViewModelProvider(it)[MainViewModel::class.java] }
        return vm
    }

    private fun await(what: String, condition: () -> Boolean) {
        val end = System.currentTimeMillis() + 5_000
        while (!condition()) {
            assertTrue("timeout: $what", System.currentTimeMillis() < end)
            Thread.sleep(20)
            ShadowLooper.idleMainLooper()
        }
        settle()
    }

    private fun withGrid(rows: Int, cols: Int, block: () -> Unit) {
        launch()
        runBlocking { c.setGrid(rows, cols).join() }
        settle()
        try {
            block()
        } finally {
            runBlocking { c.setGrid(1, 2).join() }
        }
    }

    // Checks: 16 lamps. Dot, bulb and name, no percentage; on its side only dot and name.
    @Config(qualifiers = "w411dp-h797dp-xhdpi")
    @Test fun grid4x4() = withGrid(4, 4) {
        compose.onAllNodesWithText("75%").fetchSemanticsNodes().let { assertEquals("only the brightness button", 1, it.size) }
        shot("check-grid-4x4")
    }

    @Config(qualifiers = "w846dp-h387dp-land-xhdpi")
    @Test fun landscapeGrid4x4() = withGrid(4, 4) { shot("check-landscape-grid-4x4") }

    @Config(qualifiers = "w846dp-h387dp-land-xhdpi")
    @Test fun landscapeGrid2x2() = withGrid(2, 2) { shot("check-landscape-grid-2x2") }

    // Checks: a long name keeps its first and last letters; empty positions do not ask for a Sync.
    @Test fun longNames() = withGrid(1, 4) {
        runBlocking {
            c.rename(0, "KLightPlusFrontLeft117A2B").join()
            c.rename(1, "Front right fog lamp").join()
        }
        main { c.setBrightness(listOf(0, 1), 40f, true) } // the empty positions 3 and 4 keep 100 %
        settle()
        try {
            compose.onNodeWithText("Sync").assertDoesNotExist()
            shot("check-long-names")
            runBlocking { c.setGrid(1, 2).join() }
            shot("check-long-names-1x2")
        } finally {
            runBlocking { c.rename(0, null).join(); c.rename(1, null).join() }
        }
    }

    // A preset is a copy: a lamp that was off stays off, and it works on all its lamps, whatever is selected.
    @Test fun presetIsAnExactCopy() {
        launch()
        val vm = vm()
        main { vm.toggleTile(0); vm.togglePower() } // only the right lamp is selected: it goes off
        await("right off") { c.config.value.offLamps == setOf(1) }
        runBlocking { c.presets.savePreset(1).join() }
        main { vm.selectAll(); vm.toggleTile(1) } // only the left lamp selected
        compose.onNodeWithContentDescription("Preset 4", substring = true).performClick() // wig-wag on both
        await("wig-wag on both lamps") { (0..1).all { c.fx.effectOf(it) == Effect.WIG_WAG } }
        assertEquals(emptySet<Int>(), c.config.value.offLamps)
        assertTrue(c.presets.presetActive(c.config.value.presets[3]!!))
        compose.onNodeWithContentDescription("Preset 2", substring = true).performClick()
        await("solid, right off again") { c.config.value.offLamps == setOf(1) && c.fx.engines().isEmpty() }
        assertTrue(c.presets.presetActive(c.config.value.presets[1]!!))
        shot("check-preset-right-off")

        // Different things at once: left strobes on its own, right sends Morse.
        main { c.startEffect(Effect.RAPID_STROBE, setOf(0)) }
        await("strobe") { c.fx.effectOf(0) == Effect.RAPID_STROBE }
        main { vm.toggleTile(0); vm.toggleTile(1); c.startMorse("SOS") } // now only right is selected
        await("Morse next to it") { c.fx.effectOf(0) == Effect.RAPID_STROBE && c.fx.effectOf(1) == Effect.MORSE }
        runBlocking { c.presets.savePreset(2).join() }
        main { c.panic() }
        await("panic") { c.fx.engines().isEmpty() && c.config.value.offLamps.isEmpty() }
        compose.onNodeWithContentDescription("Preset 3", substring = true).performClick()
        await("both effects back") { c.fx.effectOf(0) == Effect.RAPID_STROBE && c.fx.effectOf(1) == Effect.MORSE }
        assertTrue(c.presets.presetActive(c.config.value.presets[2]!!))
        main { c.panic(); if (vm.selection.value != null) vm.selectAll() }
        await("panic") { c.fx.engines().isEmpty() }
    }

    // Starting an effect while the lights are off shows "On", and one press on power makes it dark.
    @Test fun effectSwitchesPowerOn() {
        launch()
        val vm = vm()
        main { vm.togglePower() }
        await("off") { !c.config.value.powerOn }
        main { vm.startEffect(Effect.WIG_WAG) }
        await("on") { c.config.value.offLamps.isEmpty() && c.engine.running.value == Effect.WIG_WAG }
        compose.onNodeWithText("On").assertIsDisplayed()
        compose.onNodeWithContentDescription("Lights on").performClick()
        await("dark") { !c.config.value.powerOn && c.fx.engines().isEmpty() }
        // With no lamp selected the power button works on every lamp.
        main { vm.selectAll() }
        settle()
        compose.onNodeWithContentDescription("Lights off").performClick()
        await("all on") { c.config.value.offLamps.isEmpty() }
        compose.onNodeWithContentDescription("Lights on").performClick()
        await("all off") { !c.config.value.powerOn }
        main { vm.selectAll(); c.panic() }
        await("back") { c.config.value.powerOn }
    }

    // Every lamp deselected and selected again: "now" card, tiles and bottom button still agree.
    @Test fun runningAfterReselect() {
        launch()
        val vm = vm()
        main { vm.startEffect(Effect.WIG_WAG) }
        await("wig-wag") { c.engine.running.value == Effect.WIG_WAG }
        for (i in listOf(0, 1, 0, 1)) { main { vm.toggleTile(i) }; settle() }
        compose.onNodeWithText("Wig-wag · ", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Effect running").assertIsDisplayed()
        shot("check-reselect")
        main { vm.stopEffect() }
        await("stopped") { c.fx.engines().isEmpty() }
    }

    // Locked: Effects stays shut (also with a second finger while the lock is held), the effect goes on,
    // greyed-out controls catch their taps, and a triple tap on the background still resets everything.
    @Test fun lockedMeansLocked() {
        launch()
        val vm = vm()
        main { c.startMorse("SOS") }
        await("Morse") { c.engine.running.value == Effect.MORSE }
        compose.onNodeWithText("SOS").assertIsDisplayed() // "SOS · Open", nothing cut
        val root = compose.onAllNodes(isRoot()).onFirst()
        val open = compose.onNodeWithText("SOS").fetchSemanticsNode().boundsInRoot.center
        val lock = compose.onNodeWithContentDescription("Lock controls").fetchSemanticsNode().boundsInRoot.center
        fun sheetOpen() = compose.onAllNodesWithText("Stop effects", substring = true).fetchSemanticsNodes().isNotEmpty()

        root.performTouchInput { down(0, lock) }
        Thread.sleep(100)
        compose.mainClock.advanceTimeBy(100)
        root.performTouchInput { down(1, open); up(1) }
        settle()
        assertTrue("Effects opened while the lock was held", !sheetOpen())
        root.performTouchInput { up(0) }
        settle()

        main { vm.locked.value = true }
        shot("check-locked-running")
        fun tripleTap(at: Offset) {
            repeat(3) { root.performTouchInput { down(at); up() } }
            settle()
        }
        tripleTap(open)
        tripleTap(compose.onNodeWithContentDescription("Brightness 50%").fetchSemanticsNode().boundsInRoot.center)
        tripleTap(compose.onNodeWithContentDescription("Preset 2", substring = true).fetchSemanticsNode().boundsInRoot.center)
        tripleTap(compose.onNodeWithText("Select all").fetchSemanticsNode().boundsInRoot.center)
        tripleTap(compose.onNodeWithText("Stop").fetchSemanticsNode().boundsInRoot.center)
        assertTrue("Effects opened while locked", !sheetOpen())
        assertEquals("a grey button ended the effect", Effect.MORSE, c.engine.running.value)
        tripleTap(compose.onNodeWithText("Color temperature").fetchSemanticsNode().boundsInRoot.center)
        await("panic reset") { c.fx.engines().isEmpty() }
        // Its message lies over the Effects button: locked, a tap there only takes the message away.
        settle()
        compose.onNodeWithText("Panic reset", substring = true).performClick()
        settle()
        assertTrue("Effects opened through the message", !sheetOpen())

        // Already on the Effects page when the lock closes: the page goes away and stays away.
        main { vm.locked.value = false }
        settle()
        openSheet()
        assertTrue(sheetOpen())
        main { vm.locked.value = true }
        settle()
        assertTrue("Effects stayed open", !sheetOpen())
        main { vm.locked.value = false }
        settle()
        assertTrue("Effects came back", !sheetOpen())
    }

    // Turning the phone keeps the colour of the tapped preset and the open "Save preset" dialog.
    @Test fun turningKeepsPreset() {
        launch()
        val vm = vm()
        val wide = mutableStateOf(false)
        scenario!!.onActivity { a ->
            a.setContent {
                H4Theme {
                    CompositionLocalProvider(LocalSnackbar provides remember { BeamSnackbar(c.scope) }) {
                        Box(Modifier.requiredSize(if (wide.value) 860.dp else 400.dp, if (wide.value) 400.dp else 800.dp)) {
                            MainScreen(vm, {}, {}, {}, {}, {}, {})
                        }
                    }
                }
            }
        }
        settle()
        compose.onNodeWithContentDescription("Preset 1", substring = true).performClick()
        settle()
        main { wide.value = true }
        settle()
        compose.onNodeWithContentDescription("Preset 1", substring = true).assertIsSelected()
        main { wide.value = false }
        settle()
        compose.onNodeWithContentDescription("Preset 2", substring = true).performTouchInput { longClick() }
        settle()
        compose.onNodeWithText("Save preset P2?").assertIsDisplayed()
        main { wide.value = true }
        settle()
        compose.onNodeWithText("Save preset P2?").assertIsDisplayed()
        compose.onNodeWithText("Cancel").performClick()
        settle()
    }

    // A message over the Effects button never costs a tap: the first tap opens Effects.
    private fun tapThroughMessage() {
        launch()
        val root = compose.onAllNodes(isRoot()).onFirst()
        val open = compose.onNodeWithText("Effects & strobe").fetchSemanticsNode().boundsInRoot.center
        val empty = compose.onNodeWithText("Color temperature").fetchSemanticsNode().boundsInRoot.center
        repeat(3) { root.performTouchInput { down(empty); up() } }
        settle()
        compose.onNodeWithText("Panic reset", substring = true).assertIsDisplayed()
        root.performTouchInput { down(open); up() }
        settle()
        assertTrue("Effects did not open", compose.onAllNodesWithText("Stop effects", substring = true).fetchSemanticsNodes().isNotEmpty() ||
            compose.onAllNodesWithText("Morse").fetchSemanticsNodes().isNotEmpty())
        compose.onNodeWithText("Panic reset", substring = true).assertDoesNotExist()
    }

    @Test fun messageLetsTapThrough() = tapThroughMessage()

    @Config(qualifiers = "w846dp-h387dp-land-xhdpi")
    @Test fun landscapeMessageLetsTapThrough() = tapThroughMessage()

    // 2x2 on its side: "100%" keeps its distance from the bulb.
    @Config(qualifiers = "w846dp-h387dp-land-xhdpi")
    @Test fun percentClearOfBulb() = withGrid(2, 2) {
        main { c.setBrightness(listOf(0, 1), 100f, true) }
        settle()
        val percent = compose.onAllNodesWithText("100%", useUnmergedTree = true).fetchSemanticsNodes().minBy { it.boundsInRoot.left }.boundsInRoot
        val bulb = compose.onAllNodesWithContentDescription("Light on", useUnmergedTree = true).fetchSemanticsNodes().minBy { it.boundsInRoot.left }.boundsInRoot
        shot("check-landscape-grid-2x2-100")
        assertTrue("gap ${bulb.left - percent.right} px", bulb.left - percent.right >= 24f) // 12 dp
    }

    // Settings with Bluetooth off says so.
    @Test fun settingsBluetoothOff() {
        launch()
        val vm = vm()
        val bluetooth = mutableStateOf(false)
        main { c.bus.demoScan(emptyList()) }
        scenario!!.onActivity { a ->
            a.setContent {
                H4Theme {
                    CompositionLocalProvider(LocalSnackbar provides remember { BeamSnackbar(c.scope) }) {
                        SetupScreen(vm, null, {}, {}, bluetoothOn = bluetooth.value)
                    }
                }
            }
        }
        settle()
        compose.onNodeWithText("Bluetooth is off", substring = true).assertIsDisplayed()
        compose.onNodeWithText("No devices found", substring = true).assertDoesNotExist()
        shot("check-settings-bluetooth-off")
        main { bluetooth.value = true }
        settle()
        compose.onNodeWithText("Bluetooth is off", substring = true).assertDoesNotExist()
        compose.onNodeWithText("No devices found", substring = true).assertExists()
    }
}

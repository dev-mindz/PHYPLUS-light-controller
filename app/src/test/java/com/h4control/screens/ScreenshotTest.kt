package com.h4control.screens

import android.Manifest
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import java.io.File
import androidx.compose.ui.geometry.Offset
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureScreenRoboImage
import com.h4control.H4App
import com.h4control.LightController
import com.h4control.MainActivity
import com.h4control.TestRunner
import com.h4control.audio.MusicFrame
import com.h4control.ble.AdvertData
import com.h4control.ble.BulbFingerprint
import com.h4control.ble.BulbReport
import com.h4control.ble.CharacteristicDump
import com.h4control.ble.DiagDevice
import com.h4control.ble.ScannedDevice
import com.h4control.ble.ServiceDump
import com.h4control.effects.Effect
import com.h4control.effects.EffectTarget
import com.h4control.effects.MusicMode
import com.h4control.ui.BeamColors
import com.h4control.ui.DefaultAccent
import com.h4control.ui.MainViewModel
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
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
        if (::c.isInitialized) runCatching { runBlocking { c.setAccent(null).join() } }
        scenario?.close()
        BeamColors.accent = DefaultAccent
        // Stop this test's background work so it cannot fail the next test.
        runCatching { runBlocking { c.engine.stop(fade = false) } }
        // This test's own Application controller is unused by the screen: stop it.
        val own = ApplicationProvider.getApplicationContext<H4App>().controller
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
            c.savePreset(n).join()
            withTimeout(10_000) { c.config.first { it.presets[n] != null } }
        }
    }

    private fun shot(name: String) {
        settle()
        captureScreenRoboImage("$dir/$name.png")
    }

    private fun openSheet(tab: String? = null) {
        compose.onNodeWithText("Effects & strobe", substring = true, ignoreCase = true).performClick()
        settle()
        tab?.let {
            compose.onNodeWithText(it).performClick()
            settle()
        }
    }

    @Test fun main() {
        launch()
        shot("main")
    }

    @Test fun effects() {
        launch()
        openSheet()
        // Started in code: tapping the tile would scroll the sheet, and tile subtitles are hidden.
        main { c.startEffect(Effect.WIG_WAG) }
        runBlocking { withTimeout(5_000) { c.engine.running.first { it == Effect.WIG_WAG } } }
        shot("effects")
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

    // Landscape checks: each tab's own settings sit in the left pane under the pinned preview.
    @Config(qualifiers = "w860dp-h400dp-land-xhdpi")
    @Test fun landscapePads() {
        launch()
        openSheet("Pads")
        runBlocking { withTimeout(5_000) { c.engine.padMode.first { it } } }
        main { c.engine.padsStrobe.value = true }
        shot("landscape-pads")
    }

    @Config(qualifiers = "w860dp-h400dp-land-xhdpi")
    @Test fun landscapeMusic() {
        launch()
        openSheet("Music")
        shot("landscape-music")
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

    // The custom effect editor (New effect tile at the bottom of the Effects tab).
    @Test fun editor() {
        launch()
        openSheet()
        compose.onNodeWithText("New effect").performScrollTo().performClick()
        settle()
        shot("editor")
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
        runBlocking { withTimeout(5_000) { c.engine.padMode.first { it } } }
        main {
            c.engine.padsStrobe.value = true
            c.engine.pad(0, true) // left pad held: strobing
        }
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
        shot("debug-test")
        // Settings survive between tests in this JVM: leave debug mode off for the others.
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
            c.exportHeader(), left, lamp.advert,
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
        compose.onNodeWithText("Accent colour").performScrollTo()
        shot("accent")
    }

    @Test fun mainAccent() {
        launch()
        blueAccent()
        shot("main-accent")
    }

    // ------------------------------------------------------------------ M3 audit (throwaway branch)

    /**
     * Shoots [name]-0, then swipes up slowly in the middle of the top window (the sheet or
     * dialog when one is open) and shoots again until the picture stops changing.
     */
    private fun scrollShots(name: String, max: Int = 10, xFrac: Float = 0.5f) {
        settle()
        var prev = File("$dir/audit-$name-0.png").also { captureScreenRoboImage(it.path) }.readBytes()
        for (i in 1..max) {
            runCatching {
                compose.onAllNodes(isRoot()).onLast().performTouchInput {
                    val x = width * xFrac
                    down(Offset(x, height * 0.75f))
                    repeat(20) { moveTo(Offset(x, height * (0.75f - 0.02f * (it + 1)))); advanceEventTime(40) }
                    up()
                }
            }
            settle()
            val f = File("$dir/audit-$name-$i.png")
            captureScreenRoboImage(f.path)
            val now = f.readBytes()
            if (now.contentEquals(prev)) { f.delete(); break }
            prev = now
        }
    }

    private fun one(name: String) {
        settle()
        captureScreenRoboImage("$dir/audit-$name.png")
    }

    private fun demoScan() = main {
        c.bus.demoScan(
            listOf(
                ScannedDevice(left, "KLightPlus1A2B3C", -52, true),
                ScannedDevice(right, "KLightPlus4D5E6F", -58, true),
                ScannedDevice("C0:FF:EE:77:88:99", "KLightPlus778899", -71, true),
            ),
        )
    }

    private fun auditMain(prefix: String) {
        launch()
        scrollShots("$prefix-main")
        if (prefix == "l") scrollShots("$prefix-main-left", xFrac = 0.2f)
        if (prefix == "l") scrollShots("$prefix-main-right", xFrac = 0.8f)
        // Debug banner on the main screen.
        runBlocking { c.setDebug(true).join() }
        scrollShots("$prefix-main-debug")
        if (prefix == "l") scrollShots("$prefix-main-debug-right", xFrac = 0.8f)
        runBlocking { c.setDebug(false).join() }
    }

    private fun auditSheet(prefix: String) {
        launch()
        openSheet()
        scrollShots("$prefix-sheet-effects")
        if (prefix == "l") scrollShots("$prefix-sheet-effects-left", xFrac = 0.2f)
        main { c.startEffect(Effect.WIG_WAG) }
        runBlocking { withTimeout(5_000) { c.engine.running.first { it == Effect.WIG_WAG } } }
        one("$prefix-sheet-effects-running")
        main { c.stopEffect() }
        compose.onNodeWithText("Pads").performClick()
        scrollShots("$prefix-sheet-pads")
        if (prefix == "l") scrollShots("$prefix-sheet-pads-left", xFrac = 0.2f)
        compose.onNodeWithText("Music").performClick()
        scrollShots("$prefix-sheet-music")
        if (prefix == "l") scrollShots("$prefix-sheet-music-left", xFrac = 0.2f)
        compose.onNodeWithText("Morse").performClick()
        scrollShots("$prefix-sheet-morse")
        if (prefix == "l") scrollShots("$prefix-sheet-morse-left", xFrac = 0.2f)
    }

    private fun auditSettings(prefix: String) {
        launch()
        compose.onNodeWithText("Scan", substring = true, ignoreCase = true).performClick()
        settle()
        demoScan()
        scrollShots("$prefix-settings")
        if (prefix == "l") scrollShots("$prefix-settings-right", xFrac = 0.8f)
        runCatching {
            compose.onNodeWithContentDescription("Custom colour").performScrollTo().performClick()
            one("$prefix-dialog-accent")
        }
    }

    private fun auditDebug(prefix: String) {
        launch()
        runBlocking { c.setDebug(true).join() }
        settle()
        compose.onNodeWithText("Open log").performClick()
        scrollShots("$prefix-debug-log", max = 1)
        compose.onNodeWithText("Tools").performClick()
        scrollShots("$prefix-debug-tools")
        compose.onNodeWithText("Test").performClick()
        scrollShots("$prefix-debug-test")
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
        main { c.diagnoser.demo(emptyList(), null) }
        one("$prefix-diagnose-empty")
        main { c.diagnoser.demo(devices, null) }
        scrollShots("$prefix-diagnose-list")
        fun ch(id: Int, props: Int, v: ByteArray?) = CharacteristicDump(u(id), props, v, if (v == null) "not readable" else null, emptyList())
        val report = BulbReport(
            c.exportHeader(), left, lamp.advert,
            listOf(
                ServiceDump(u(0x1800), true, listOf(ch(0x2A00, 0x02, "KLightPlus1A2B3C".toByteArray()))),
                ServiceDump(u(0x180A), true, listOf(ch(0x2A26, 0x02, "V2.3".toByteArray()))),
                ServiceDump(u(0xFF01), true, listOf(ch(0xFF02, 0x0C, null), ch(0xFF03, 0x10, null), ch(0xFF10, 0x0A, byteArrayOf(1)))),
            ),
            null, 2140,
        )
        main { c.diagnoser.demo(devices, report) }
        scrollShots("$prefix-diagnose-report")
        main { c.diagnoser.demo(emptyList(), null) }
        runBlocking { c.setDebug(false).join() }
    }

    @Test fun auditPortraitMain() = auditMain("p")
    @Test fun auditPortraitSheet() = auditSheet("p")
    @Test fun auditPortraitSettings() = auditSettings("p")
    @Test fun auditPortraitDebug() = auditDebug("p")

    @Test fun auditPortraitEditor() {
        launch()
        openSheet()
        compose.onNodeWithText("New effect").performScrollTo().performClick()
        scrollShots("p-editor")
    }

    @Test fun auditPortraitPresetDialog() {
        launch()
        runCatching {
            compose.onNodeWithText("P2").performTouchInput { longClick() }
            one("p-dialog-preset")
        }
    }

    @Test fun auditPortraitTips() {
        launch(tips = true)
        one("p-dialog-tips")
    }

    @Config(qualifiers = "w860dp-h400dp-land-xhdpi")
    @Test fun auditLandMain() = auditMain("l")

    @Config(qualifiers = "w860dp-h400dp-land-xhdpi")
    @Test fun auditLandSheet() = auditSheet("l")

    @Config(qualifiers = "w860dp-h400dp-land-xhdpi")
    @Test fun auditLandSettings() = auditSettings("l")

    @Config(qualifiers = "w860dp-h400dp-land-xhdpi")
    @Test fun auditLandDebug() = auditDebug("l")

    @Config(qualifiers = "w860dp-h400dp-land-xhdpi")
    @Test fun auditLandEditor() {
        launch()
        openSheet()
        compose.onNodeWithText("New effect").performScrollTo().performClick()
        scrollShots("l-editor")
    }
}

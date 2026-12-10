package com.h4control.screens

import android.Manifest
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureScreenRoboImage
import com.h4control.H4App
import com.h4control.LightController
import com.h4control.MainActivity
import com.h4control.audio.MusicFrame
import com.h4control.ble.ScannedDevice
import com.h4control.effects.EffectTarget
import com.h4control.effects.MusicMode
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
        c = app.controller
        c.bus.demo = true
        runBlocking {
            withTimeout(10_000) { c.config.first { it.loaded } }
            c.assign(0, left).join()
            c.assign(1, right).join()
            withTimeout(10_000) { c.config.first { it.assignedMacs.size == 2 } }
        }
        c.setColor(listOf(0, 1), 0f)
        c.setBrightness(listOf(0, 1), 75f, final = true)
        runBlocking { withTimeout(10_000) { c.config.first { cfg -> cfg.slots.all { it.state.brightness == 75f } } } }
    }

    @After
    fun tearDown() {
        runBlocking { c.engine.stop(fade = false) }
        scenario?.close()
    }

    private fun launch() {
        scenario = ActivityScenario.launch(MainActivity::class.java)
        settle()
        // Work on the controller the screen really uses.
        scenario!!.onActivity { a ->
            val ui = androidx.lifecycle.ViewModelProvider(a)[com.h4control.ui.MainViewModel::class.java].c
            debug("launch: vm controller same=${ui === c} app same=${a.application === ApplicationProvider.getApplicationContext()}")
            c = ui
            c.bus.demo = true
        }
    }

    private fun debug(line: String) {
        java.io.File(dir).mkdirs()
        java.io.File(dir, "debug.txt").appendText(line + "\n")
    }

    /** Flows updated from other threads reach the UI only when the (paused) main looper runs. */
    private fun settle() {
        repeat(3) {
            Thread.sleep(150)
            ShadowLooper.idleMainLooper()
            compose.waitForIdle()
        }
    }

    private fun shot(name: String) {
        settle()
        captureScreenRoboImage("$dir/$name.png")
    }

    private fun openSheet(tab: String? = null) {
        compose.onNodeWithText("EFFECTS & STROBE", substring = true).performClick()
        compose.waitForIdle()
        tab?.let {
            compose.onNodeWithText(it).performClick()
            compose.waitForIdle()
        }
    }

    @Test fun main() {
        launch()
        shot("main")
    }

    @Test fun effects() {
        launch()
        openSheet()
        compose.onNodeWithText("WIG-WAG").performClick()
        shot("effects")
    }

    @Test fun pads() {
        launch()
        openSheet("PADS")
        shot("pads")
    }

    @Test fun music() {
        launch()
        val frame = MusicFrame(0, bass = 0.82f, hats = 0.45f, level = 0.7f, bassHits = 1, hatHits = 1)
        scenario!!.onActivity {
            c.setMusicMode(MusicMode.BASS_HATS)
            val cfg = c.config.value
            c.engine.startMusic({ frame }, cfg.slots.map { EffectTarget(it.index, it.row, it.col) }, cfg.rows, cfg.cols)
            c.music.demoFrame(frame)
        }
        runBlocking { withTimeout(5_000) { c.engine.running.first { it == com.h4control.effects.Effect.MUSIC } } }
        openSheet("MUSIC")
        settle()
        debug("music: running=${c.engine.running.value} mode=${c.engine.musicMode.value} frame=${c.music.frame.value.bass}")
        shot("music")
    }

    @Test fun connect() {
        launch()
        compose.onNodeWithText("SCAN", substring = true).performClick()
        settle()
        scenario!!.onActivity { c.bus.demoScan(
            listOf(
                ScannedDevice(left, "KLightPlus1A2B3C", -52, true),
                ScannedDevice(right, "KLightPlus4D5E6F", -58, true),
                ScannedDevice("C0:FF:EE:77:88:99", "KLightPlus778899", -71, true),
            ),
        ) }
        settle()
        debug("connect: scan=${c.bus.scanResults.value.size}")
        shot("connect")
    }
}

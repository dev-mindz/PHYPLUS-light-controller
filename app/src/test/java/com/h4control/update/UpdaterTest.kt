package com.h4control.update

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import java.io.File
import java.io.IOException
import kotlinx.coroutines.async
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel

/** The whole path from GitHub's list to the checked APK, with a fake GitHub. Robolectric: runs with -Pscreenshots. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class UpdaterTest {
    private val day = 24 * 60 * 60 * 1000L
    private var time = 1_800_000_000_000L
    private val app get() = ApplicationProvider.getApplicationContext<Application>()
    private val dir get() = File(app.cacheDir, "updates")
    private val main = MainScope()

    private inner class FakeGitHub : UpdateSource {
        var asked = 0
        var fail: Exception? = null
        var list = listOf(releaseJson("v0.21"), releaseJson("v0.22"), releaseJson("preview-dev-v0.22.4", prerelease = true))
        var downloaded = mutableListOf<String>()
        var hang: CompletableDeferred<Unit>? = null
        var bytes = 100L

        override suspend fun releases(): String {
            asked++
            fail?.let { throw it }
            return list.joinToString(",", "[", "]")
        }

        override suspend fun download(url: String, to: File, onBytes: (Long) -> Unit) {
            downloaded += url
            to.writeText("half")
            onBytes(50)
            hang?.await()
            fail?.let { throw it }
            to.writeText("apk")
            onBytes(bytes)
        }
    }

    private val github = FakeGitHub()
    private var wrong: String? = null
    private var crash = false
    private var space = Long.MAX_VALUE
    private lateinit var updater: Updater

    private fun open(installed: Int = 2165) {
        updater = Updater(app, github, installed, { time }, { _, _ -> if (crash) error("crash") else wrong }, { space })
        until { updater.isLoaded }
    }

    @After fun tearDown() {
        // Not runBlocking: a write that still waits needs the main looper.
        val reset = main.async { updater.reset() }
        until { reset.isCompleted }
        main.cancel()
        dir.deleteRecursively()
    }

    private val s get() = updater.state.value

    /** Lets the main looper and the background threads work until [done]. */
    private fun until(done: () -> Boolean) {
        val end = System.currentTimeMillis() + 10_000
        while (true) {
            ShadowLooper.idleMainLooper()
            if (done()) return
            assertTrue("too slow: ${if (::updater.isInitialized) s else null}", System.currentTimeMillis() < end)
            Thread.sleep(5)
        }
    }

    private fun checkOnOpen(): AppRelease? {
        val r = main.async { updater.checkOnOpen() }
        until { r.isCompleted }
        return runBlocking { r.await() }
    }

    private fun checkNow() {
        val before = github.asked
        updater.checkNow()
        until { github.asked > before && !s.checking }
    }

    private fun download() {
        updater.download()
        until { s.progress == null }
    }

    @Test fun onceADayWhenOpened() {
        open()
        assertEquals("0.22", checkOnOpen()?.versionName)
        assertNull(checkOnOpen()) // same day: no second question, no second message
        assertEquals(1, github.asked)
        // Also after the app was closed, and it still knows the version.
        open()
        assertEquals("0.22", s.release?.versionName)
        assertNull(checkOnOpen())
        assertEquals(1, github.asked)
        // Five days closed: one check, not five.
        time += 5 * day
        assertEquals("0.22", checkOnOpen()?.versionName)
        assertEquals(2, github.asked)
    }

    @Test fun autoCheckOff() {
        open()
        updater.setAutoCheck(false)
        assertNull(checkOnOpen())
        assertEquals(0, github.asked)
        checkNow()
        assertEquals("0.22", s.release?.versionName)
    }

    @Test fun laterIsQuietUntilTheNextVersion() {
        open()
        checkOnOpen()
        assertTrue(s.news)
        updater.postpone()
        time += day
        assertNull(checkOnOpen())
        assertFalse(s.news)
        assertEquals("0.22", s.release?.versionName) // still there in Settings
        github.list += releaseJson("v0.23")
        time += day
        assertEquals("0.23", checkOnOpen()?.versionName)
    }

    @Test fun noInternet() {
        open()
        github.fail = IOException("offline")
        assertNull(checkOnOpen())
        assertNull("silent when it checks by itself", s.problem)
        checkNow()
        assertTrue(s.problem!!.contains("internet"))
        // Offline did not use up the day.
        github.fail = null
        assertNotNull(checkOnOpen())
        assertNull(s.problem)
    }

    @Test fun gitHubRefuses() {
        open()
        github.fail = HttpError(403)
        checkNow()
        assertTrue(s.problem!!.contains("in an hour"))
        github.fail = null
        assertNull(checkOnOpen()) // not again the same day by itself
        assertEquals(1, github.asked)
    }

    @Test fun unreadableAnswer() {
        open()
        github.list = listOf("oops")
        checkNow()
        assertTrue(s.problem!!.contains("could not be read"))
    }

    @Test fun testVersionsSwitch() {
        open()
        checkNow()
        assertEquals("0.22", s.release?.versionName)
        updater.setTestVersions(true)
        until { s.release?.versionName == "0.22.4" && !s.checking }
        updater.setTestVersions(false)
        until { s.release?.versionName == "0.22" && !s.checking }
        // Running a test version: the release before it is older, so nothing to offer.
        open(installed = 2204)
        checkNow()
        assertNull(s.release)
        assertNotNull(s.checkedAt)
    }

    @Test fun downloadsChecksAndCleansUp() {
        open()
        checkNow()
        dir.mkdirs()
        File(dir, "BeamCtl-2150.apk").writeText("old")
        download()
        assertTrue(s.ready)
        assertEquals(listOf("BeamCtl-2200.apk"), dir.list()!!.toList())
        // Closed (Android may do that when it gets the install permission) and opened again: still ready.
        open()
        assertTrue(s.ready)
        val apk = main.async { updater.apkToInstall() }
        until { apk.isCompleted }
        assertEquals("apk", runBlocking { apk.await() }!!.readText())
        // Installed: the APK goes away.
        open(installed = 2200)
        assertNull(s.release)
        assertEquals(0, dir.list()!!.size)
    }

    @Test fun badDownloadsAreThrownAway() {
        open()
        checkNow()
        wrong = "This is not BeamCtl."
        download()
        assertEquals(wrong, s.problem)
        wrong = null
        crash = true
        download()
        assertTrue(s.problem!!.contains("could not be checked"))
        crash = false
        github.fail = IOException("broke off")
        download()
        assertTrue(s.problem!!.contains("broke off"))
        github.fail = null
        space = 200
        download()
        assertTrue(s.problem!!.contains("free space"))
        assertFalse(s.ready)
        assertEquals(0, dir.list()!!.size)
        space = Long.MAX_VALUE
        download()
        assertTrue(s.ready)
        // Damaged while it was waiting.
        wrong = "The download is damaged. Try again."
        val apk = main.async { updater.apkToInstall() }
        until { apk.isCompleted }
        assertNull(runBlocking { apk.await() })
        assertFalse(s.ready)
        assertEquals(0, dir.list()!!.size)
    }

    @Test fun stopsADownloadThatIsLargerThanListed() {
        open()
        checkNow()
        github.bytes = 101
        download()
        assertTrue(s.problem!!.contains("has changed on GitHub"))
        assertFalse(s.ready)
        assertEquals(0, dir.list()!!.size)
        github.bytes = 100
        download()
        assertTrue(s.ready)
    }

    @Test fun cancelAndTryAgain() {
        open()
        checkNow()
        github.hang = CompletableDeferred()
        updater.download()
        until { s.progress == 0.5f }
        updater.cancelDownload()
        assertNull(s.progress)
        assertNull(s.problem)
        github.hang = null
        download()
        assertTrue(s.ready)
        assertEquals(2, github.downloaded.size)
    }
}

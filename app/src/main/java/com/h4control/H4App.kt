package com.h4control

import android.app.Application
import com.h4control.ble.BleLog
import com.h4control.update.Updater
import java.io.File

class H4App : Application() {
    lateinit var controller: LightController
        private set

    /** Only used when BuildConfig.UPDATER. */
    val updater by lazy { Updater(this) }

    override fun onCreate() {
        super.onCreate()
        installCrashLog()
        controller = LightController(this)
    }

    /** On a crash, save the stack trace plus the BLE log so it can be shared from the debug screen. */
    private fun installCrashLog() {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            try {
                val text = buildString {
                    appendLine("CRASH in thread ${t.name} at ${java.util.Date()}")
                    appendLine(e.stackTraceToString())
                    if (::controller.isInitialized) append(BleLog.export(controller.debugTools.exportHeader()))
                }
                crashFile(this).writeText(text)
            } catch (_: Throwable) {
            }
            previous?.uncaughtException(t, e)
        }
    }

    companion object {
        fun crashFile(app: Application) = File(app.filesDir, "last-crash.txt")
    }
}

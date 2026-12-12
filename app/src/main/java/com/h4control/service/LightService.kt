package com.h4control.service

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.h4control.H4App
import com.h4control.MainActivity
import com.h4control.R

/**
 * Keeps the process (and therefore the BLE effect loops) alive while an effect runs,
 * including with the screen off. Shows a persistent notification with a Stop action.
 */
class LightService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP_EFFECT) {
            (application as H4App).controller.stopEffect()
            stopSelf()
            return START_NOT_STICKY
        }
        val controller = (application as H4App).controller
        val effect = controller.shown.value?.let { (e, t) -> t ?: e.title }
        if (!goForeground(effect ?: "Effect")) {
            // Missing Bluetooth permission or background-start restriction: effect keeps
            // running while the app is visible, just without screen-off protection.
            stopSelf()
        }
        return START_NOT_STICKY
    }

    private fun goForeground(title: String): Boolean {
        var type = 0
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
                ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
            ) type = type or ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
            // Music mode listens (mic or phone output): keep that allowed with the screen off.
            val mic = (application as H4App).controller.music.source.value != null
            if (mic && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
                ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
            ) type = type or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
        }
        return try {
            ServiceCompat.startForeground(this, NOTIF_ID, buildNotification(title), type)
            true
        } catch (e: Exception) {
            false
        }
    }

    private fun buildNotification(effectName: String): Notification {
        val nm = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL, "Active light effects", NotificationManager.IMPORTANCE_LOW)
            )
        }
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        val stop = PendingIntent.getService(
            this, 1, Intent(this, LightService::class.java).setAction(ACTION_STOP_EFFECT),
            PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("${com.h4control.BuildConfig.APP_NAME}: $effectName running")
            .setContentText("Tap Stop to return to solid driving lights")
            .setContentIntent(open)
            .setOngoing(true)
            .addAction(0, "STOP", stop)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    companion object {
        private const val CHANNEL = "effects"
        private const val NOTIF_ID = 42
        const val ACTION_STOP_EFFECT = "com.h4control.STOP_EFFECT"

        fun start(context: Context) {
            // A connectedDevice foreground service needs BLUETOOTH_CONNECT on Android 12+.
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) !=
                PackageManager.PERMISSION_GRANTED
            ) return
            try {
                ContextCompat.startForegroundService(context, Intent(context, LightService::class.java))
            } catch (_: Exception) {
            }
        }

        fun stop(context: Context) {
            try {
                context.stopService(Intent(context, LightService::class.java))
            } catch (_: Exception) {
            }
        }
    }
}

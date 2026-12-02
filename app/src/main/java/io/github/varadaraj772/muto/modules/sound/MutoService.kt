package io.github.varadaraj772.muto.modules.sound

import io.github.varadaraj772.muto.core.ui.icons.MutoIcons

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.content.ContextCompat
import io.github.varadaraj772.muto.MainActivity
import io.github.varadaraj772.muto.R

class MutoService : Service() {
    private lateinit var detector: ContextDetector
    private lateinit var ringer: RingerController
    private lateinit var preferences: SoundPreferences

    override fun onCreate() {
        super.onCreate()
        preferences = SoundPreferences(this)
        goForeground()
        ringer = RingerController(this)
        detector = ContextDetector(this) { placement, screenOn ->
            val mode = preferences.scenarioFor(placement, screenOn)
            val label = buildString {
                append(placement.name.lowercase().replaceFirstChar { it.uppercase() })
                append(" · screen ")
                append(if (screenOn) "on" else "off")
                append(" → ")
                append(mode.lowercase().replaceFirstChar { it.uppercase() })
            }
            Log.d(TAG, label)

            if (preferences.isPaused()) {
                preferences.setDebugState("Paused · $label")
                return@ContextDetector
            }

            preferences.setDebugState(label)
            ringer.apply(mode)
        }
        detector.start()
    }

    private fun goForeground() {
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "Muto sound automation", NotificationManager.IMPORTANCE_MIN)
        )
        val openApp = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification = Notification.Builder(this, CHANNEL_ID)
            .setContentTitle("Muto is watching your sound")
            .setContentText("Ringer mode follows where your phone is.")
            .setSmallIcon(MutoIcons.Sound)
            .setContentIntent(openApp)
            .setOngoing(true)
            .build()
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        detector.stop()
        ringer.release()
        super.onDestroy()
    }

    companion object {
        private const val TAG = "Muto"
        private const val CHANNEL_ID = "muto_fg"
        private const val NOTIFICATION_ID = 1

        fun start(context: android.content.Context) {
            ContextCompat.startForegroundService(context, Intent(context, MutoService::class.java))
        }

        fun stop(context: android.content.Context) {
            context.stopService(Intent(context, MutoService::class.java))
        }
    }
}

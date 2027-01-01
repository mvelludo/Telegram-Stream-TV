package com.saiesh.tele.core.stream

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.saiesh.tele.R

private const val TAG = "StreamProxyService"
private const val CHANNEL_ID = "tele_stream_proxy"
private const val NOTIFICATION_ID = 1001
private const val ACTION_START = "com.saiesh.tele.action.STREAM_START"
private const val ACTION_STOP = "com.saiesh.tele.action.STREAM_STOP"
private const val IDLE_CHECK_INTERVAL_MS = 30_000L
private const val IDLE_TIMEOUT_MS = 5 * 60_000L

class StreamProxyService : Service() {
    private val handler = Handler(Looper.getMainLooper())
    private var lastActiveTimeMs = System.currentTimeMillis()

    private val idleChecker =
        object : Runnable {
            override fun run() {
                if (TdLibStreamServer.shared.activeStreamCount() > 0) {
                    lastActiveTimeMs = System.currentTimeMillis()
                } else if (System.currentTimeMillis() - lastActiveTimeMs >= IDLE_TIMEOUT_MS) {
                    Log.i(TAG, "Stopping idle StreamProxyService")
                    stopSelf()
                    return
                }
                handler.postDelayed(this, IDLE_CHECK_INTERVAL_MS)
            }
        }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int,
    ): Int {
        if (intent?.action == ACTION_STOP) {
            Log.i(TAG, "Stop requested via notification")
            stopSelf()
            return START_NOT_STICKY
        }
        startForeground(NOTIFICATION_ID, buildNotification())
        TdLibStreamServer.shared.ensureStarted()
        lastActiveTimeMs = System.currentTimeMillis()
        handler.removeCallbacks(idleChecker)
        handler.postDelayed(idleChecker, IDLE_CHECK_INTERVAL_MS)
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        handler.removeCallbacks(idleChecker)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel =
                NotificationChannel(
                    CHANNEL_ID,
                    getString(R.string.stream_notification_channel),
                    NotificationManager.IMPORTANCE_LOW,
                ).apply {
                    setShowBadge(false)
                    setSound(null, null)
                }
            getSystemService(NotificationManager::class.java)?.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        val stopIntent =
            Intent(this, StreamProxyService::class.java).apply {
                action = ACTION_STOP
            }
        val stopPending =
            PendingIntent.getService(
                this,
                0,
                stopIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        return NotificationCompat
            .Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(getString(R.string.stream_notification_text))
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .addAction(0, getString(R.string.stream_notification_stop), stopPending)
            .build()
    }

    companion object {
        fun start(context: Context) {
            val intent =
                Intent(context, StreamProxyService::class.java).apply {
                    action = ACTION_START
                }
            try {
                ContextCompat.startForegroundService(context, intent)
            } catch (e: Exception) {
                Log.w(TAG, "Unable to start StreamProxyService", e)
            }
        }
    }
}

package com.example.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.ForgeLlmApp
import com.example.MainActivity
import com.example.R

/**
 * Foreground Service keeping llama.cpp model loading and token generation alive
 * while preventing Android OS low-memory background kills.
 */
class InferenceService : Service() {

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP_GENERATION -> {
                (application as? ForgeLlmApp)?.container?.llamaBridge?.abortGeneration()
                updateNotification("Idle", "Generation aborted · Memory Guard active")
                return START_NOT_STICKY
            }
            ACTION_STOP_SERVICE -> {
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_UPDATE_STATUS -> {
                val title = intent.getStringExtra(EXTRA_TITLE) ?: "ForgeLLM Engine Active"
                val detail = intent.getStringExtra(EXTRA_DETAIL) ?: "Running local inference"
                val showStop = intent.getBooleanExtra(EXTRA_SHOW_STOP, false)
                promoteOrUpdate(title, detail, showStop)
            }
            else -> {
                promoteOrUpdate("ForgeLLM Engine Ready", "Memory Guard monitoring RAM", false)
            }
        }
        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun promoteOrUpdate(title: String, detail: String, showStopAction: Boolean) {
        val notification = buildNotification(title, detail, showStopAction)
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        }.onFailure {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.notify(NOTIFICATION_ID, notification)
        }
    }

    private fun updateNotification(title: String, detail: String) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(NOTIFICATION_ID, buildNotification(title, detail, showStopAction = false))
    }

    private fun buildNotification(
        title: String,
        detail: String,
        showStopAction: Boolean
    ): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPending = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(detail)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setContentIntent(openPending)

        if (showStopAction) {
            val stopIntent = Intent(this, InferenceService::class.java).apply {
                action = ACTION_STOP_GENERATION
            }
            val stopPending = PendingIntent.getService(
                this,
                1,
                stopIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(0, "Stop", stopPending)
        }

        return builder.build()
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val existing = nm.getNotificationChannel(CHANNEL_ID)
            if (existing == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "Local AI Inference Engine",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "Keeps local GGUF model loading and streaming protected from OS kills."
                    setShowBadge(false)
                }
                nm.createNotificationChannel(channel)
            }
        }
    }

    companion object {
        const val CHANNEL_ID = "forgellm_inference_channel"
        const val NOTIFICATION_ID = 4042
        const val ACTION_UPDATE_STATUS = "com.example.forgellm.ACTION_UPDATE_STATUS"
        const val ACTION_STOP_GENERATION = "com.example.forgellm.ACTION_STOP_GENERATION"
        const val ACTION_STOP_SERVICE = "com.example.forgellm.ACTION_STOP_SERVICE"
        const val EXTRA_TITLE = "extra_title"
        const val EXTRA_DETAIL = "extra_detail"
        const val EXTRA_SHOW_STOP = "extra_show_stop"

        fun updateStatus(
            context: Context,
            title: String,
            detail: String,
            showStop: Boolean
        ) {
            val intent = Intent(context, InferenceService::class.java).apply {
                action = ACTION_UPDATE_STATUS
                putExtra(EXTRA_TITLE, title)
                putExtra(EXTRA_DETAIL, detail)
                putExtra(EXTRA_SHOW_STOP, showStop)
            }
            runCatching {
                ContextCompat.startForegroundService(context, intent)
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, InferenceService::class.java).apply {
                action = ACTION_STOP_SERVICE
            }
            runCatching {
                context.startService(intent)
            }
        }
    }
}

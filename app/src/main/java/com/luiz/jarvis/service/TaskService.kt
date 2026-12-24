package com.luiz.jarvis.service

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
import com.luiz.jarvis.MainActivity

/**
 * Foreground Service de tarefa: mantém uma tarefa longa (IA/pesquisa)
 * viva quando o Luiz sai do app, com notificação visível e botão Parar.
 *
 * Limites honestos: o Android/Samsung pode matar o processo por bateria;
 * tipo dataSync tem limite de horas no Android 15. Não é "ilimitado".
 */
class TaskService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                onStopRequested?.invoke()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
            else -> {
                val status = intent?.getStringExtra(EXTRA_STATUS) ?: "Trabalhando…"
                ensureChannel(this)
                val notification = buildNotification(this, status)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    startForeground(NOTIFICATION_ID, notification,
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
                } else {
                    startForeground(NOTIFICATION_ID, notification)
                }
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        running = false
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL_ID = "jarvis_tarefa"
        private const val NOTIFICATION_ID = 42
        private const val ACTION_STOP = "com.luiz.jarvis.STOP_TASK"
        private const val EXTRA_STATUS = "status"

        @Volatile
        var running: Boolean = false
            private set

        /** Ligado pelo controller: botão Parar da notificação cancela a tarefa. */
        @Volatile
        var onStopRequested: (() -> Unit)? = null

        fun start(context: Context, status: String) {
            val intent = Intent(context, TaskService::class.java)
                .putExtra(EXTRA_STATUS, status)
            try {
                ContextCompat.startForegroundService(context, intent)
                running = true
            } catch (e: Exception) {
                // Android pode recusar FGS a partir de segundo plano; a tarefa
                // continua no app, só sem a proteção do serviço.
                running = false
            }
        }

        fun stop(context: Context) {
            try {
                context.stopService(Intent(context, TaskService::class.java))
            } catch (e: Exception) { /* já parado */ }
            running = false
        }

        private fun ensureChannel(context: Context) {
            val manager = context.getSystemService(NotificationManager::class.java) ?: return
            if (manager.getNotificationChannel(CHANNEL_ID) == null) {
                manager.createNotificationChannel(
                    NotificationChannel(CHANNEL_ID, "Tarefa do Jarvis",
                        NotificationManager.IMPORTANCE_LOW).apply {
                        description = "Mostra quando o Jarvis está trabalhando em segundo plano"
                    }
                )
            }
        }

        private fun buildNotification(context: Context, status: String): Notification {
            val openIntent = PendingIntent.getActivity(
                context, 0,
                Intent(context, MainActivity::class.java),
                PendingIntent.FLAG_IMMUTABLE
            )
            val stopIntent = PendingIntent.getService(
                context, 1,
                Intent(context, TaskService::class.java).setAction(ACTION_STOP),
                PendingIntent.FLAG_IMMUTABLE
            )
            return NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle("Jarvis trabalhando")
                .setContentText(status)
                .setContentIntent(openIntent)
                .addAction(0, "Parar", stopIntent)
                .setOngoing(true)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .build()
        }
    }
}

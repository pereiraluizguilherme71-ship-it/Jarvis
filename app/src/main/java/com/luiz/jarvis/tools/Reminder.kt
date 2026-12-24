package com.luiz.jarvis.tools

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import androidx.core.app.NotificationCompat
import androidx.work.Data
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit

/** Lembrete real: WorkManager agenda, notificação avisa na hora. */
object ReminderScheduler {

    const val CHANNEL_ID = "jarvis_lembretes"

    fun ensureChannel(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) == null) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Lembretes do Jarvis",
                    NotificationManager.IMPORTANCE_HIGH).apply {
                    description = "Avisos dos lembretes que você pediu ao Jarvis"
                }
            )
        }
    }

    fun schedule(context: Context, delayMinutes: Long, text: String) {
        ensureChannel(context)
        val request = OneTimeWorkRequestBuilder<ReminderWorker>()
            .setInitialDelay(delayMinutes.coerceAtLeast(1), TimeUnit.MINUTES)
            .setInputData(Data.Builder().putString(ReminderWorker.KEY_TEXT, text).build())
            .addTag("jarvis_lembrete")
            .build()
        WorkManager.getInstance(context).enqueue(request)
    }
}

class ReminderWorker(context: Context, params: WorkerParameters) : Worker(context, params) {

    override fun doWork(): Result {
        val text = inputData.getString(KEY_TEXT) ?: "Lembrete"
        ReminderScheduler.ensureChannel(applicationContext)
        val notification = NotificationCompat.Builder(applicationContext, ReminderScheduler.CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("Jarvis — lembrete")
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .build()
        val manager = applicationContext.getSystemService(NotificationManager::class.java)
        try {
            manager?.notify((System.currentTimeMillis() % 100000).toInt(), notification)
        } catch (e: SecurityException) {
            // sem permissão de notificação: nada a fazer, mas não quebra
        }
        return Result.success()
    }

    companion object { const val KEY_TEXT = "text" }
}

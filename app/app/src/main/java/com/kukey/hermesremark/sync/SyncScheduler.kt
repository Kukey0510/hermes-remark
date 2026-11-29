package com.kukey.hermesremark.sync

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.work.*
import java.util.Calendar
import java.util.concurrent.TimeUnit

object SyncScheduler {
    private const val OLD_PERIODIC = "memo-periodic-sync"
    private const val OPEN = "memo-open-sync"

    fun schedule(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(OLD_PERIODIC)
        val manager = context.getSystemService(AlarmManager::class.java)
        val now = System.currentTimeMillis()
        for (hour in 8..18) {
            val trigger = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, hour)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
                if (timeInMillis <= now) add(Calendar.DAY_OF_YEAR, 1)
            }.timeInMillis
            manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger, operation(context, hour))
        }
    }

    fun syncNow(context: Context) {
        val request = OneTimeWorkRequestBuilder<SyncWorker>()
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 1, TimeUnit.MINUTES).build()
        WorkManager.getInstance(context).enqueueUniqueWork(OPEN, ExistingWorkPolicy.REPLACE, request)
    }

    private fun operation(context: Context, hour: Int): PendingIntent {
        val intent = Intent(context, SyncAlarmReceiver::class.java).setAction(SyncAlarmReceiver.ACTION_SYNC)
        return PendingIntent.getBroadcast(context, hour, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }
}

package com.kukey.hermesremark.alarm

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.kukey.hermesremark.HermesRemarkApp
import com.kukey.hermesremark.MainActivity
import com.kukey.hermesremark.R
import com.kukey.hermesremark.data.MemoDao
import com.kukey.hermesremark.data.ReminderMuted
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Calendar

class TodayReminderNotification(
    private val context: Context,
    private val dao: MemoDao,
    private val alarms: AlarmScheduler,
) {
    suspend fun update() {
        val manager = context.getSystemService(NotificationManager::class.java)
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            manager.cancel(NOTIFICATION_ID)
            return
        }
        val now = System.currentTimeMillis()
        val tomorrow = Calendar.getInstance().apply {
            timeInMillis = now
            add(Calendar.DAY_OF_YEAR, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val reminders = dao.reminderTodos().filter { memo ->
            val dueAt = memo.dueAt
            val muted = dao.reminderMuted(memo.id)
            !memo.done && memo.deletedAt == null && dueAt != null && dueAt > now && dueAt < tomorrow &&
                (muted == null || memo.updatedAt > muted.mutedAt)
        }.sortedBy { it.dueAt }
        if (reminders.isEmpty()) {
            manager.cancel(NOTIFICATION_ID)
            return
        }
        manager.createNotificationChannel(NotificationChannel(CHANNEL_ID, context.getString(R.string.today_reminder_channel), NotificationManager.IMPORTANCE_LOW))
        val nearest = reminders.first()
        val open = PendingIntent.getActivity(
            context, NOTIFICATION_ID, Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val mute = actionPendingIntent(ACTION_MUTE, nearest.id)
        val hide = actionPendingIntent(ACTION_HIDE, null)
        val summary = context.getString(
            R.string.today_reminder_summary,
            DateFormat.getTimeInstance(DateFormat.SHORT).format(nearest.dueAt),
            nearest.title,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(context.getString(R.string.today_reminders_title, reminders.size))
            .setContentText(summary)
            .setStyle(NotificationCompat.BigTextStyle().bigText(summary))
            .setContentIntent(open)
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .addAction(0, context.getString(R.string.mute_reminder), mute)
            .addAction(0, context.getString(R.string.hide), hide)
            .build()
        manager.notify(NOTIFICATION_ID, notification)
    }

    fun hide() {
        val manager = context.getSystemService(NotificationManager::class.java)
        // Android requires an ongoing notification to be replaced before it can be cancelled.
        val dismissible = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setOngoing(false)
            .setSilent(true)
            .build()
        manager.notify(NOTIFICATION_ID, dismissible)
        manager.cancel(NOTIFICATION_ID)
    }

    suspend fun mute(id: String) {
        dao.muteReminder(ReminderMuted(id, System.currentTimeMillis()))
        alarms.cancel(id)
        update()
    }

    private fun actionPendingIntent(action: String, memoId: String?): PendingIntent {
        val intent = Intent(context, TodayReminderActionReceiver::class.java)
            .setAction(action)
            .putExtra(AlarmScheduler.EXTRA_MEMO_ID, memoId)
        return PendingIntent.getBroadcast(
            context, action.hashCode(), intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    companion object {
        const val CHANNEL_ID = "today"
        const val NOTIFICATION_ID = 0x746f6461
        const val ACTION_MUTE = "com.kukey.hermesremark.action.MUTE_TODAY_REMINDER"
        const val ACTION_HIDE = "com.kukey.hermesremark.action.HIDE_TODAY_REMINDERS"
    }
}

class TodayReminderActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val notification = (context.applicationContext as HermesRemarkApp).container.todayNotification
        if (intent.action == TodayReminderNotification.ACTION_HIDE) {
            notification.hide()
            return
        }
        if (intent.action != TodayReminderNotification.ACTION_MUTE) return
        val id = intent.getStringExtra(AlarmScheduler.EXTRA_MEMO_ID) ?: return
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                notification.mute(id)
            } finally {
                pendingResult.finish()
            }
        }
    }
}

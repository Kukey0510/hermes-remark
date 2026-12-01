package com.kukey.hermesremark.alarm

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.kukey.hermesremark.HermesRemarkApp
import com.kukey.hermesremark.MainActivity
import com.kukey.hermesremark.R
import com.kukey.hermesremark.data.Memo
import com.kukey.hermesremark.data.MemoDao
import com.kukey.hermesremark.data.ReminderMuted
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.text.DateFormat
import java.time.ZoneId

class TodayReminderNotification(
    private val context: Context,
    private val dao: MemoDao,
    private val alarms: AlarmScheduler,
) {
    private val lock = Mutex()
    private val preferences = context.getSharedPreferences("today_reminder", Context.MODE_PRIVATE)

    suspend fun update() = lock.withLock { updateLocked() }

    suspend fun refreshAfterSync() = lock.withLock {
        preferences.edit().remove(HIDDEN).apply()
        updateLocked()
    }

    private suspend fun updateLocked() {
        val manager = context.getSystemService(NotificationManager::class.java)
        if (preferences.getBoolean(HIDDEN, false) ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            manager.cancel(NOTIFICATION_ID)
            return
        }
        val now = System.currentTimeMillis()
        val reminders = todayReminders(
            dao.reminderTodos(), dao.mutedReminders().associateBy(ReminderMuted::memoId),
            now, ZoneId.systemDefault(),
        )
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
        // The OS can remove a stale summary even if delivery is delayed or the process dies.
        val remaining = requireNotNull(reminders.last().dueAt) - System.currentTimeMillis()
        if (remaining <= 0) {
            manager.cancel(NOTIFICATION_ID)
            return
        }
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(context.getString(R.string.today_reminders_title, reminders.size))
            .setContentText(summary)
            .setStyle(NotificationCompat.BigTextStyle().bigText(summary))
            .setContentIntent(open)
            .setOngoing(true)
            .setTimeoutAfter(remaining)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .addAction(0, context.getString(R.string.mute_reminder), mute)
            .addAction(0, context.getString(R.string.hide), hide)
            .build()
        manager.notify(NOTIFICATION_ID, notification)
    }

    suspend fun hide() = lock.withLock {
        preferences.edit().putBoolean(HIDDEN, true).apply()
        val manager = context.getSystemService(NotificationManager::class.java)
        // Replace the ongoing notification before removing it, as specified for Hide.
        val dismissible = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setOngoing(false)
            .setSilent(true)
            .build()
        manager.notify(NOTIFICATION_ID, dismissible)
        manager.cancel(NOTIFICATION_ID)
    }

    suspend fun mute(id: String) = lock.withLock {
        val memo = dao.get(id)
        if (memo != null && memo.dueAt != null && memo.canDeliverReminder(null)) {
            dao.muteReminder(ReminderMuted(id, System.currentTimeMillis()))
            alarms.cancel(id)
        }
        updateLocked()
    }

    internal suspend fun onReminderDue(id: String, deliver: suspend (Memo) -> Unit) =
        lock.withLock {
            val memo = dao.get(id)
            if (memo != null && memo.canDeliverReminder(dao.reminderMuted(id))) deliver(memo)
            updateLocked()
        }

    private fun actionPendingIntent(action: String, memoId: String?): PendingIntent {
        val intent = Intent(context, TodayReminderActionReceiver::class.java)
            .setAction(action)
            .putExtra(AlarmScheduler.EXTRA_MEMO_ID, memoId)
        if (memoId != null) intent.data = Uri.Builder()
            .scheme("hermes-remark").authority("mute").appendPath(memoId).build()
        return PendingIntent.getBroadcast(
            context, action.hashCode(), intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    companion object {
        private const val HIDDEN = "hidden"
        const val CHANNEL_ID = "today"
        const val NOTIFICATION_ID = 0x746f6461
        const val ACTION_MUTE = "com.kukey.hermesremark.action.MUTE_TODAY_REMINDER"
        const val ACTION_HIDE = "com.kukey.hermesremark.action.HIDE_TODAY_REMINDERS"
    }
}

class TodayReminderActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val notification = (context.applicationContext as HermesRemarkApp).container.todayNotification
        val id = intent.getStringExtra(AlarmScheduler.EXTRA_MEMO_ID)
        val hide = intent.action == TodayReminderNotification.ACTION_HIDE
        if (!hide && (intent.action != TodayReminderNotification.ACTION_MUTE || id == null)) return
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                if (hide) notification.hide() else notification.mute(requireNotNull(id))
            } finally {
                pendingResult.finish()
            }
        }
    }
}

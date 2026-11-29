package com.kukey.hermesremark.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.kukey.hermesremark.data.MemoDao
import java.util.concurrent.TimeUnit

class AlarmScheduler(private val context: Context, private val dao: MemoDao) {
    private val alarmManager = context.getSystemService(AlarmManager::class.java)

    suspend fun reschedule() {
        val now = System.currentTimeMillis()
        val end = now + TimeUnit.DAYS.toMillis(7)
        dao.reminderTodos().forEach { memo ->
            cancel(memo.id)
            if (memo.done || memo.deletedAt != null) {
                dao.clearReminderFired(memo.id)
                dao.clearReminderMuted(memo.id)
                return@forEach
            }
            val dueAt = memo.dueAt ?: return@forEach
            val fired = dao.reminderFired(memo.id)
            val muted = dao.reminderMuted(memo.id)
            if (muted != null && memo.updatedAt > muted.mutedAt) dao.clearReminderMuted(memo.id)
            val mayRemindAgain = fired == null || memo.updatedAt > fired.firedAt
            val mayNotify = muted == null || memo.updatedAt > muted.mutedAt
            if (dueAt > now && dueAt <= end && mayRemindAgain && mayNotify) {
                val operation = operation(memo.id)
                if (alarmManager.canScheduleExactAlarms()) {
                    alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, dueAt, operation)
                } else {
                    alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, dueAt, operation)
                }
            }
        }
    }

    fun cancel(id: String) = alarmManager.cancel(operation(id))

    private fun operation(id: String): PendingIntent {
        val intent = Intent(context, ReminderReceiver::class.java)
            .setAction(ACTION_REMIND)
            .setData(Uri.parse("hermes-remark://reminder/$id"))
            .putExtra(EXTRA_MEMO_ID, id)
        return PendingIntent.getBroadcast(context, id.hashCode(), intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    companion object {
        const val ACTION_REMIND = "com.kukey.hermesremark.action.REMIND"
        const val EXTRA_MEMO_ID = "memo_id"
    }
}

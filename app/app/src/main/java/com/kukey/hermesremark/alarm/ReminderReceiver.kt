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
import com.kukey.hermesremark.data.ReminderFired
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getStringExtra(AlarmScheduler.EXTRA_MEMO_ID) ?: return
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val dao = (context.applicationContext as HermesRemarkApp).container.database.memos()
                val memo = dao.get(id)
                if (memo != null && memo.type == "todo" && !memo.done && memo.deletedAt == null && notify(context, id, memo.title, memo.body)) {
                    dao.markReminderFired(ReminderFired(id, System.currentTimeMillis()))
                }
                (context.applicationContext as HermesRemarkApp).container.todayNotification.update()
            } finally {
                pendingResult.finish()
            }
        }
    }

    private fun notify(context: Context, id: String, title: String, body: String): Boolean {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return false
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(CHANNEL_ID, context.getString(R.string.reminder_channel), NotificationManager.IMPORTANCE_HIGH))
        val open = Intent(context, MainActivity::class.java)
            .setAction(Intent.ACTION_VIEW)
            .putExtra(AlarmScheduler.EXTRA_MEMO_ID, id)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val pendingOpen = PendingIntent.getActivity(context, id.hashCode(), open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val excerpt = body.take(60)
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title)
            .setContentText(excerpt)
            .setStyle(NotificationCompat.BigTextStyle().bigText(excerpt))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingOpen)
            .build()
        manager.notify(id.hashCode(), notification)
        return true
    }

    companion object { const val CHANNEL_ID = "reminders" }
}

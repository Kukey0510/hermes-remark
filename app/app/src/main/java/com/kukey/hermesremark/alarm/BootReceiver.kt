package com.kukey.hermesremark.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.kukey.hermesremark.HermesRemarkApp
import com.kukey.hermesremark.sync.SyncScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED && intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        SyncScheduler.schedule(context)
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val container = (context.applicationContext as HermesRemarkApp).container
                container.alarms.reschedule()
                container.todayNotification.update()
            } finally {
                pendingResult.finish()
            }
        }
    }
}

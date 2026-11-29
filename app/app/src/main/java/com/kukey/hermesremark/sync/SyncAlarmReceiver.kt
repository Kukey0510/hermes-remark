package com.kukey.hermesremark.sync

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class SyncAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_SYNC) return
        SyncScheduler.syncNow(context)
        SyncScheduler.schedule(context)
    }

    companion object { const val ACTION_SYNC = "com.kukey.hermesremark.action.SYNC" }
}

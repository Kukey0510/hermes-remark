package com.kukey.hermesremark.sync

import com.kukey.hermesremark.alarm.AlarmScheduler
import com.kukey.hermesremark.alarm.TodayReminderNotification
import com.kukey.hermesremark.data.MemoDao
import com.kukey.hermesremark.data.RemoteApi
import com.kukey.hermesremark.data.Tokens

class SyncEngine(private val dao: MemoDao, private val api: RemoteApi, private val tokens: Tokens, private val alarms: AlarmScheduler, private val todayNotification: TodayReminderNotification) {
    suspend fun sync() {
        var since = dao.maxRev()
        repeat(5) {
            val page = api.memos(since)
            page.items.forEach { remote ->
                val local = dao.get(remote.id)
                if (local == null || remote.rev > local.rev) dao.put(remote)
            }
            since = page.maxRev
            if (!page.hasMore) {
                tokens.lastSyncAt = System.currentTimeMillis()
                alarms.reschedule()
                todayNotification.refreshAfterSync()
                return
            }
        }
        error("Sync exceeded five pages")
    }
}

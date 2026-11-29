package com.kukey.hermesremark

import android.app.Application
import com.kukey.hermesremark.alarm.AlarmScheduler
import com.kukey.hermesremark.alarm.TodayReminderNotification
import com.kukey.hermesremark.data.*
import com.kukey.hermesremark.sync.*

class AppContainer(app: Application) {
    val database = AppDatabase.create(app)
    val tokens = Tokens(app)
    val api = RemoteApi(tokens)
    val alarms = AlarmScheduler(app, database.memos())
    val todayNotification = TodayReminderNotification(app, database.memos(), alarms)
    val syncEngine = SyncEngine(database.memos(), api, tokens, alarms, todayNotification)

    suspend fun deleteMemo(memo: Memo): Boolean {
        database.memos().markDeleted(memo.id, System.currentTimeMillis())
        database.memos().clearReminderFired(memo.id)
        database.memos().clearReminderMuted(memo.id)
        alarms.cancel(memo.id)
        return try {
            api.delete(memo.id)
            todayNotification.update()
            true
        } catch (_: Exception) {
            database.memos().put(memo)
            alarms.reschedule()
            todayNotification.update()
            false
        }
    }
}

class HermesRemarkApp : Application() {
    lateinit var container: AppContainer
    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        SyncScheduler.schedule(this)
    }
}

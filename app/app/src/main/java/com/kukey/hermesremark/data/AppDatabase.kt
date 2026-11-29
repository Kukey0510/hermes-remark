package com.kukey.hermesremark.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(entities = [Memo::class, ReminderFired::class, ReminderMuted::class], version = 3, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun memos(): MemoDao
    companion object {
        fun create(context: Context) = Room.databaseBuilder(context, AppDatabase::class.java, "memos.db")
            .addMigrations(object : androidx.room.migration.Migration(1, 2) {
                override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                    db.execSQL("CREATE TABLE IF NOT EXISTS reminder_fired (memo_id TEXT NOT NULL, fired_at INTEGER NOT NULL, PRIMARY KEY(memo_id))")
                }
            })
            .addMigrations(object : androidx.room.migration.Migration(2, 3) {
                override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                    db.execSQL("CREATE TABLE IF NOT EXISTS reminder_muted (memo_id TEXT NOT NULL, muted_at INTEGER NOT NULL, PRIMARY KEY(memo_id))")
                }
            })
            .build()
    }
}

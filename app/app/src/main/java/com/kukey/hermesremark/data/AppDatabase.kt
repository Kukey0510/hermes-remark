package com.kukey.hermesremark.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(entities = [Memo::class], version = 1, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun memos(): MemoDao
    companion object { fun create(context: Context) = Room.databaseBuilder(context, AppDatabase::class.java, "memos.db").build() }
}

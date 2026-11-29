package com.kukey.hermesremark.data

import androidx.room.Entity
import androidx.room.ColumnInfo
import androidx.room.PrimaryKey

@Entity(tableName = "reminder_fired")
data class ReminderFired(
    @PrimaryKey @ColumnInfo(name = "memo_id") val memoId: String,
    @ColumnInfo(name = "fired_at") val firedAt: Long,
)

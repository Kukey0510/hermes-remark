package com.kukey.hermesremark.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "reminder_muted")
data class ReminderMuted(
    @PrimaryKey @ColumnInfo(name = "memo_id") val memoId: String,
    @ColumnInfo(name = "muted_at") val mutedAt: Long,
)

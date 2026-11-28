package com.kukey.hermesremark.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "memos")
data class Memo(
    @PrimaryKey val id: String,
    val type: String,
    val title: String,
    val body: String,
    val dueAt: Long?,
    val done: Boolean,
    val pinned: Boolean,
    val createdAt: Long,
    val updatedAt: Long,
    val deletedAt: Long?,
    val rev: Long,
)

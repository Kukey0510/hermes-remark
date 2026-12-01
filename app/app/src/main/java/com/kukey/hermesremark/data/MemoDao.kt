package com.kukey.hermesremark.data

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface MemoDao {
    @Query("SELECT * FROM memos WHERE type = :type AND deletedAt IS NULL ORDER BY CASE WHEN :type = 'todo' THEN done ELSE 0 END, pinned DESC, CASE WHEN dueAt IS NULL THEN 1 ELSE 0 END, dueAt, updatedAt DESC")
    fun observeActive(type: String): Flow<List<Memo>>
    @Query("SELECT * FROM memos WHERE id = :id LIMIT 1") fun observe(id: String): Flow<Memo?>
    @Query("SELECT * FROM memos WHERE id = :id LIMIT 1") suspend fun get(id: String): Memo?
    @Query("SELECT * FROM memos WHERE type = 'todo'") suspend fun reminderTodos(): List<Memo>
    @Query("SELECT COALESCE(MAX(rev), 0) FROM memos") suspend fun maxRev(): Long
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun put(memo: Memo)
    @Query("UPDATE memos SET deletedAt = :whenDeleted WHERE id = :id") suspend fun markDeleted(id: String, whenDeleted: Long)
    @Query("SELECT * FROM reminder_fired WHERE memo_id = :id LIMIT 1") suspend fun reminderFired(id: String): ReminderFired?
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun markReminderFired(value: ReminderFired)
    @Query("DELETE FROM reminder_fired WHERE memo_id = :id") suspend fun clearReminderFired(id: String)
    @Query("SELECT * FROM reminder_muted WHERE memo_id = :id LIMIT 1") suspend fun reminderMuted(id: String): ReminderMuted?
    @Query("SELECT * FROM reminder_muted") suspend fun mutedReminders(): List<ReminderMuted>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun muteReminder(value: ReminderMuted)
    @Query("DELETE FROM reminder_muted WHERE memo_id = :id") suspend fun clearReminderMuted(id: String)
}

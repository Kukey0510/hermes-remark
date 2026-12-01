package com.kukey.hermesremark.alarm

import com.kukey.hermesremark.data.Memo
import com.kukey.hermesremark.data.ReminderMuted
import java.time.Instant
import java.time.ZoneId

// Plain JVM checks so the Android project does not need another dependency.
object ReminderBoundaryChecks {
    private val zone = ZoneId.of("Asia/Shanghai")
    private val midnight = Instant.parse("2026-12-02T16:00:00Z").toEpochMilli()
    private val now = midnight - 3_600_000
    private val memo = Memo(
        id = "todo-1", type = "todo", title = "测试提醒", body = "",
        dueAt = midnight - 1_000, done = false, pinned = false,
        createdAt = now - 10_000, updatedAt = now - 10_000, deletedAt = null, rev = 1,
    )

    @JvmStatic
    fun main(args: Array<String>) {
        completionAndDeletionRemoveSummary()
        localSnapshotExpiresAcrossMidnight()
        persistedMuteSuppressesSummaryAndDelivery()
        println("ReminderBoundaryChecks: 3 passed")
    }

    private fun completionAndDeletionRemoveSummary() {
        check(todayReminders(listOf(memo), emptyMap(), now, zone) == listOf(memo))
        check(todayReminders(listOf(memo.copy(done = true)), emptyMap(), now, zone).isEmpty())
        check(todayReminders(listOf(memo.copy(deletedAt = now)), emptyMap(), now, zone).isEmpty())
        check(todayReminders(emptyList(), emptyMap(), now, zone).isEmpty())
    }

    private fun localSnapshotExpiresAcrossMidnight() {
        val nextDay = memo.copy(id = "todo-2", dueAt = midnight + 60_000)
        check(todayReminders(listOf(nextDay, memo), emptyMap(), now, zone) == listOf(memo))
        check(todayReminders(listOf(memo), emptyMap(), requireNotNull(memo.dueAt), zone).isEmpty())
        check(todayReminders(listOf(memo, nextDay), emptyMap(), midnight, zone) == listOf(nextDay))
        check(todayReminders(listOf(memo), emptyMap(), midnight, zone).isEmpty())
    }

    private fun persistedMuteSuppressesSummaryAndDelivery() {
        val savedMute = ReminderMuted(memo.id, now)
        val localMemos = listOf(memo)
        val reloadedMutes = mapOf(savedMute.memoId to savedMute.copy())
        check(todayReminders(localMemos, reloadedMutes, now + 1, zone).isEmpty())
        check(!localMemos.single().canDeliverReminder(reloadedMutes[memo.id]))
        check(!localMemos.single().done && localMemos.single().deletedAt == null)

        val edited = memo.copy(updatedAt = now + 1, dueAt = midnight - 500)
        check(edited.canDeliverReminder(reloadedMutes[edited.id]))
        check(todayReminders(listOf(edited), reloadedMutes, now + 1, zone) == listOf(edited))
    }
}

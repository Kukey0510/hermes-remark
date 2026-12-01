package com.kukey.hermesremark.alarm

import com.kukey.hermesremark.data.Memo
import com.kukey.hermesremark.data.ReminderMuted
import java.time.Instant
import java.time.ZoneId

internal fun Memo.canDeliverReminder(muted: ReminderMuted?): Boolean =
    type == "todo" && !done && deletedAt == null &&
        (muted == null || updatedAt > muted.mutedAt)

internal fun todayReminders(
    memos: List<Memo>,
    muted: Map<String, ReminderMuted>,
    now: Long,
    zone: ZoneId,
): List<Memo> {
    val tomorrow = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        .plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
    return memos.filter { memo ->
        val dueAt = memo.dueAt
        dueAt != null && dueAt > now && dueAt < tomorrow &&
            memo.canDeliverReminder(muted[memo.id])
    }.sortedBy { it.dueAt }
}

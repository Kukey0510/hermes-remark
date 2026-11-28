# T-003 · Android 提醒（本地闹钟 + 系统通知）

**前置**：T-002 已合入（列表/同步/删除可用）。

**目标**：`design.md` §4「提醒」全部实现，做到「手机灭屏也能在到期时弹通知」。

## 必须实现的点

1. `AlarmScheduler`：同步完成后遍历 `type=todo AND due_at != null AND done=0 AND deleted_at=null`，为**未来 7 天内**的排 `setExactAndAllowWhileIdle`；已过期的跳过（不补跳迟到 30 分钟以上的）。
2. `ReminderReceiver`：收到闹钟 → 查本地 Room 拿标题/正文 → 发通知 → 通知渠道 `reminders`（`IMPORTANCE_HIGH`）。
3. `BootReceiver`：`BOOT_COMPLETED` / `MY_PACKAGE_REPLACED` → 重排全部闹钟。
4. 权限：
   - `POST_NOTIFICATIONS` 运行时申请（两台机都是 13+，首启向导里就申请，别等第一次到期）
   - **精准闹钟用 `USE_EXACT_ALARM`**（自用侧载，不受 Play 政策约束，装完即授权），同时声明 `SCHEDULE_EXACT_ALARM` 作为回退；`canScheduleExactAlarms()` 为 false 时退化为 `setAndAllowWhileIdle`，并在设置页给一行「去开启精准提醒」的跳转
5. 通知点击进详情页（`PendingIntent` 带 `id`）；通知文案：标题 + 正文前 60 字。
6. `done` 或删除后要 `cancel()` 对应闹钟（否则已完成的还会弹）。
7. 不做通知分组/摘要、不做重复提醒（不实现「每天提醒」）。

## 验收（需要真机，由小赫协助，你只需保证代码与说明齐）

- 交一份 `app/README.md` 的「真机验收步骤」小节：造一条 2 分钟后的待办 → 灭屏 → 应弹通知 → 点通知进详情 → 标记已完成（用 curl）后同步 → 再等到点不应再弹
- 说明 Android 12/13 权限路径（截图不需要，写清点哪几处）
- `./gradlew :app:assembleDebug` 能过（同上，装不上 SDK 就说明）

## 不许做的

- 不许用 WorkManager 做「定时弹提醒」（会被系统延迟；提醒必须是 `AlarmManager`）
- **允许并要求**申请 `USE_EXACT_ALARM`（自用侧载，不收 Play 政策约束）；不要只申请 `SCHEDULE_EXACT_ALARM` 就完事 —— Android 14+ 它默认不授予，Redmi 那台（Android 16）会直接卡住
- 不许前台服务常驻

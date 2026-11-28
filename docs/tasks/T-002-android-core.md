# T-002 · Android 骨架（列表 / 详情 / 设置 / 同步 / 删除）

**目标**：把 `docs/design.md` §4 的「屏幕 + 同步 + 删除」实现到可用状态。提醒（闹钟+通知）是 T-003，本批只留好接口位。

## 工程骨架

```
app/
├── settings.gradle.kts / build.gradle.kts / gradle.properties
├── gradle/libs.versions.toml           # 版本全部锁死
├── gradle/wrapper/                     # gradle-wrapper.properties + 走 CI 的 gradlew
└── app/
    ├── build.gradle.kts
    ├── src/main/AndroidManifest.xml
    └── src/main/java/com/kukey/hermesremark/
        ├── HermesRemarkApp.kt
        ├── data/{Memo.kt, MemoDao.kt, AppDatabase.kt, RemoteApi.kt, Tokens.kt}
        ├── sync/{SyncWorker.kt, SyncScheduler.kt, SyncEngine.kt}
        ├── alarm/AlarmScheduler.kt      # 只留空实现 + TODO，T-003 填
        └── ui/{ListScreen.kt, DetailScreen.kt, SettingsScreen.kt, Theme.kt, AppNav.kt}
```

## 必须实现的点

1. **首启向导**：没配置地址/token 时进设置页；「测试连接」打 `GET /api/health`，成功才允许进列表。
2. **列表**：两个 Tab（待办 / 便签），排序照 `api.md`；下拉刷新手动同步；顶部显示「上次同步 HH:mm」或「离线」。
3. **详情**：只读渲染（待办显示到期时间与完成态，**不提供勾选**）；右上删除 → 二次确认（文案含「30 天内可在服务器恢复」）。
4. **删除**：`DELETE /api/memos/{id}` 用 `app` token；乐观本地标删，失败回滚 + 提示。
5. **同步**：`SyncEngine` 按 `api.md` 的同步算法（`since_rev` 增量、最多 5 轮、单次 500 条）；WorkManager 周期 15 分钟（`KEEP`）+ App 打开时同步一次；失败退避 1/2/4 分钟最多 3 次。
6. **证书 pin**：`res/xml/network_security_config.xml` 只信任打进 assets 的自签 CA（用户可在设置页看到指纹）。开发期允许 `debug` 变体放开（`network_security_config_debug.xml`）。
7. **无硬编码**：地址默认值只能是空 / `https://`，token 空。
8. 全部字符串走 `strings.xml`（中文默认 + 英文可选）。

## 验收（你能做的部分）

- `./gradlew :app:assembleDebug` 能过（若环境装不上 Android SDK，说明清楚，并保证 `libs.versions.toml` / 各 `build.gradle.kts` 语法与依赖版本正确，CI 会做最终编译）
- `./gradlew :app:lintDebug` 无 error（warning 可接受）
- 手工 review 清单：Manifest 权限只申请 `INTERNET` + `POST_NOTIFICATIONS` + `RECEIVE_BOOT_COMPLETED` + `USE_EXACT_ALARM` + `SCHEDULE_EXACT_ALARM`（后两个在 T-003 用）；没有 `WRITE_EXTERNAL_STORAGE`、没有后台定位类权限
- `minSdk 31` / `targetSdk 36` / `compileSdk 36`（两台目标机已确认 Android 12 与 Android 16）

## 不许做的

- 不许引入 Hilt/Koin/Dagger（手写装配）；不许引入 Retrofit（用 OkHttp + 手写 JSON）；不许引入 Paging/图片库
- 不许加新建/编辑入口（权限模型只到「读 + 删」）
- 不许把 token 写进日志、不许在通知里显示服务器地址

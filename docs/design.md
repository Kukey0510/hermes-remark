# hermes-remark 设计稿（v1.0 · 2026-11-28 冻结）

> **唯一总纲**。接口契约见 `api.md`（冻结，实现方不得自行改名/加字段），威胁模型与防护见 `security.md`，环境事实见 `environment.md`。
> 与本文件冲突的一切旧讨论作废。

## 1. 定位与边界

一台没有备忘录软件的安卓手机（ZTE，另有 redmi 备用安装）需要一个**便签 + 待办 App**，数据存在自己的服务器上，由 Hermes（服务器侧 AI）负责增改，手机端只读 + 可删。

| 谁 | 能力 |
|---|---|
| Hermes（服务器侧，`admin` token） | 新建 / 编辑 / 删除 / 查全部 |
| 手机 App（`app` token） | 读列表与详情 / 删除单条 |
| 任何人（无 token） | 什么都做不了，只能拿到 401 |

**不做**：多用户、分享、附件/图片、富文本、云同步到第三方、网页版、iOS。

## 2. 数据模型

单表 `memos`（SQLite）：

| 字段 | 类型 | 说明 |
|---|---|---|
| `id` | TEXT PK | `uuid4().hex`，32 位小写十六进制 |
| `type` | TEXT | `todo` \| `note` |
| `title` | TEXT | 1~200 字；`note` 允许空串 |
| `body` | TEXT | 0~20000 字，纯文本，保留换行 |
| `due_at` | INTEGER NULL | Unix 毫秒；仅 `todo` 可非空 |
| `done` | INTEGER | 0/1；仅 `todo` 有意义 |
| `pinned` | INTEGER | 0/1，置顶 |
| `created_at` | INTEGER | Unix 毫秒 |
| `updated_at` | INTEGER | Unix 毫秒，每次写都更新 |
| `deleted_at` | INTEGER NULL | 软删时间戳；NULL = 未删 |
| `rev` | INTEGER | 单调递增版本号，用于增量同步 |

规则：

1. **`rev` 是全局单调（单表取 max+1）**，每次写（含软删）都变。客户端只拿 `since_rev` 之后的。
2. **软删**：DELETE 只写 `deleted_at` + 新 `rev`，行保留 30 天，之后由每日清理任务真删。
3. `type=note` 时服务端强制 `due_at=NULL AND done=0`（宽松接受但会归零，不报错）。
4. 排序（服务端默认返回顺序，客户端可自行重排）：`deleted_at IS NULL` → `pinned DESC` → `todo` 在前（未完成优先、`due_at` 升序、`due_at IS NULL` 排最后）→ `note` 按 `updated_at DESC`。
5. 长度超限返回 422，不静默截断。

## 3. 服务端架构

技术栈：Python 3.11+ / FastAPI / uvicorn / sqlite3（stdlib，**不用 ORM**）/ pytest。

```
server/
├── app/
│   ├── main.py          # FastAPI 实例、路由挂载、中间件顺序、启动自检
│   ├── config.py        # 环境变量读取（见 environment.md）
│   ├── auth.py          # token 校验 + scope 白名单 + 失败计数封锁
│   ├── ratelimit.py     # 令牌桶：per-token 60/min，per-IP 60/min（未认证）
│   ├── db.py            # sqlite 连接、WAL、建表迁移、rev 分配
│   ├── models.py        # 请求/响应 Pydantic 模型
│   ├── routes_memos.py  # /api/memos 全套
│   ├── logging_setup.py # JSON 行日志 + 轮转（50MB 上限）
│   └── cleanup.py       # 每日：软删超 30 天真删
├── tests/               # pytest，见 §10 验收
├── requirements.txt     # fastapi/uvicorn/pytest 固定版本
├── Dockerfile           # python:3.11-slim
└── run.sh               # 本地起服务的唯一入口
```

中间件顺序（从外到内，顺序不能反）：

1. `BodyLimit`：Content-Length / 实际字节 > 64KB → 413
2. `IPRateLimit`：未认证按 IP 计数
3. `Auth`：解析 `Authorization: Bearer`，校验 token 与 scope，失败计数
4. `TokenRateLimit`：每 token 60/min
5. 路由

**scope 白名单在路由层写死**（不是中间件里判断，也不看请求体）：

```python
SCOPES = {
    "GET /api/memos": {"admin", "app"},
    "GET /api/memos/{id}": {"admin", "app"},
    "POST /api/memos": {"admin"},
    "PATCH /api/memos/{id}": {"admin"},
    "DELETE /api/memos/{id}": {"admin", "app"},
}
```

任何未列出的方法/路径 → 404（不泄露存在性），列出的但 scope 不符 → 403。

**关闭**：`docs_url=None, redoc_url=None, openapi_url=None`；不挂 StaticFiles；不加 CORS（App 用原生 HttpClient，不需要）。

## 4. Android 端架构

技术栈：Kotlin / Jetpack Compose / Room / OkHttp / WorkManager / AlarmManager。`minSdk 31`、`targetSdk 36`、`compileSdk 36`。

> 两台目标机已确认：ZTE = **Android 12（API 31）**，Redmi = **Android 16（API 36）**（2026-11-28 用户报）。因此可以砍掉所有低版本分支：`minSdk 31` 起步。
> Android 16 强制全屏边到边（不可关闭），Compose 必须用 `WindowInsets` 处理安全区，别让内容压到状态栏/导航条下面。

```
app/
├── app/src/main/java/com/kukey/hermesremark/
│   ├── HermesRemarkApp.kt        # Application：初始化 DB、同步调度
│   ├── data/                     # Room 实体/DAO/数据库、RemoteApi（OkHttp + 证书 pin）
│   ├── sync/                     # SyncWorker（增量拉取）、SyncScheduler
│   ├── alarm/                    # AlarmScheduler、BootReceiver、ReminderReceiver、通知构建
│   ├── ui/                       # 首屏列表、详情、设置（地址+token）、主题
│   └── di/                       # 手写依赖装配，不引入 Hilt
└── app/src/main/res/xml/         # network_security_config（证书 pin）
```

**屏幕（只有三个）**

1. **列表**：顶部两个 Tab「待办 / 便签」；待办按未完成 → 到期时间排序，已完成的灰掉排底部；便签按置顶 + 更新时间排。右上角刷新（手动同步）、齿轮进设置。
2. **详情**：只读渲染。待办显示到期时间与完成态（**不能勾选**，勾选是 Hermes 的事）；便签显示全文。右上角「删除」→ 二次确认对话框。
3. **设置**：服务器地址（默认 `https://<服务器IP>:9443`）、token 输入、证书指纹显示、「测试连接」按钮、上次同步时间、同步间隔说明。

**删除**：长按列表项 或 详情页按钮 → 对话框「删除后 30 天内可在服务器恢复」→ 确认 → `DELETE` → 本地标 `deleted_at`（乐观更新），失败则回滚并 toast。

**同步**

- 触发：App 打开 / 手动刷新 / WorkManager 周期任务（15 分钟，最小间隔）
- 增量：`GET /api/memos?since_rev=<本地最大 rev>`，服务端返回 `rev > since_rev` 的行（含软删墓碑），逐条 upsert 到 Room
- 首次全量：`since_rev=0`
- 失败：保留本地数据，列表顶部显示「离线，数据为 <时间> 的」；不重试轰炸（退避 1/2/4 分钟，最多 3 次）
- 不做双向编辑同步：手机端只发 DELETE

**提醒**

- 同步后遍历 `type=todo AND due_at IS NOT NULL AND done=0 AND deleted_at IS NULL`，对未来 7 天内的排 `AlarmManager.setExactAndAllowWhileIdle`
- 过了 30 分钟以上未触发的到期项不补跳（避免开机后一次性弹一堆）
- `BOOT_COMPLETED` → 重排全部
- 通知渠道 `reminders`（IMPORTANCE_HIGH），点通知进详情
- 权限：两台机分别是 Android 12 与 Android 16，**都要**运行时申请 `POST_NOTIFICATIONS`（13+ 才有，属于两端都要处理的正常路径）
- 精准闹钟：**用 `USE_EXACT_ALARM`**（自用侧载，不发布 Play，不受其政策限制）→ 安装即授权、无需用户去设置里找开关；同时声明 `SCHEDULE_EXACT_ALARM` 作为回退，并在设置页提供「去开启精准提醒」入口
  - 理由：Android 14+ 对 `SCHEDULE_EXACT_ALARM` 默认**不授予**，用户必须手动开；Redmi 是 Android 16，走那条路会在第一次用时就卡住
- 通知内容：标题 + 正文前 60 字，不带服务器地址/token

## 5. 同步与冲突

- 服务端是唯一真相。手机端只上删除。
- 两台手机共用同一份数据：一台删了，另一台下次增量同步拿到墓碑，本地标删。
- 冲突（几乎不可能发生）：以服务端 `rev` 大者为准；客户端不产生数据，所以不存在写冲突。

## 6. 安全

见 `security.md`（威胁模型 + 14 条硬性防护，实现时必须逐条对上）。

## 7. 构建与交付

| 环节 | 做法 |
|---|---|
| 服务端代码 | Codex Cloud 写 → 推分支 → 小赫 review + 部署 |
| 服务端部署 | 服务器 `~/.hermes/venvs/remark` 独立 venv，Docker 运行（内存 256m / CPU 0.5 / 日志轮转），systemd user unit `hermes-remark` |
| APK 编译 | GitHub Actions（`ubuntu-latest` 自带 Android SDK），`workflow_dispatch` → `assembleDebug` → 传 Release |
| 装机 | APK 放服务器，手机浏览器打开下载安装（允许未知来源） |
| 验收 | 小赫跑 pytest + curl 全套 + 手机真机验证清单 |

## 8. 目录与产物

```
hermes-remark/
├── README.md
├── docs/           # 本目录（设计稿 / 契约 / 防护 / 环境 / 任务书）
├── server/         # FastAPI 服务端（Codex 写）
└── app/            # Android 工程（Codex 写）
```

## 9. 验收标准（可勾）

服务端（T-001）：

- [ ] `pytest` 全绿，覆盖：正常 CRUD、app token 打 POST/PATCH 得 403、无 token 得 401、错 token 5 次/分钟锁 IP、单条 DELETE 与批量删除不存在、61 次/分钟得 429、65KB 请求体得 413、`id` 非 32 hex 得 404、软删后 GET 列表不含、`/docs` 与 `/openapi.json` 返回 404
- [ ] `curl` 实测：建 3 条（todo/note/置顶）→ 列表顺序正确 → 增量 `since_rev` 只回新增 → 删一条 → 列表少一条 → 30 天清理 SQL 可跑
- [ ] 日志文件不出现 token 全文与正文内容

Android（T-002/T-003）：

- [ ] 首启向导能填地址 + token，测试连接返回 200
- [ ] 列表拉到服务器数据，两个 Tab 分组正确
- [ ] 删除需要二次确认，删完服务器再 GET 已不含
- [ ] 造一条 2 分钟后的待办 → 手机灭屏也能弹通知（真机验证）
- [ ] 断网打开 App 显示本地缓存 + 「离线」提示
- [ ] 关掉 App 等 15 分钟周期同步，服务器新加的事项自动出现（真机验证）

## 10. 已知未知（实现时按最保守处理）

- ~~ZTE 机型的 Android 版本未确认~~ → **已确认（2026-11-28 用户报）：ZTE = Android 12，Redmi = Android 16**，故 `minSdk 31` / `targetSdk 36`
- 国产 ROM 后台策略未知（ZTE 的 MyOS / 小米的 HyperOS）→ WorkManager 用 `ExistingPeriodicWorkPolicy.KEEP`，并在设置页给一句「若不同步，请在系统设置里允许自启动」
- 服务器公网带宽有限 → 同步只拉增量，单次上限 500 条
- 装机方式未验：ZTE 装第三方 APK 是否需要额外开关（装之前先允许「未知来源」）

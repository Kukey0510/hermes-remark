# hermes-remark

给一台没有备忘录软件的安卓手机做的**便签 + 待办 App**：数据存在自己的服务器上，由 Hermes（服务器侧 AI）负责增改，手机端只读 + 可删，到点手机本地弹通知。

## 现状

| 项 | 状态 |
|---|---|
| 设计稿 | ✅ v1.0 冻结（2026-11-28） |
| API 契约 | ✅ v1 冻结 |
| 服务端代码 | ❌ 未写（T-001） |
| Android 代码 | ❌ 未写（T-002 / T-003） |
| 部署 / 出包 | ❌ 未做 |

## 分工

- **Codex Cloud / 编码代理**：只写代码 + 写单测，不部署、不碰服务器、不出包
- **小赫**：review、部署服务端、跑 GitHub Actions 出 APK、真机验收、日常维护

## 阅读顺序（写代码前必读，别跳）

1. `docs/design.md` —— 唯一总纲：定位、数据模型、两端架构、验收标准
2. `docs/api.md` —— 接口契约（**已冻结，不许改名/加字段**）
3. `docs/security.md` —— 威胁模型 + 14 条硬性防护（每条都要在代码里对上）
4. `docs/environment.md` —— 服务器/手机/CI 真实情况 + 7 条硬约束
5. 你负责的那份任务书：`docs/tasks/T-001-server.md` / `T-002-android-core.md` / `T-003-android-reminder.md`

## 目录

```
hermes-remark/
├── docs/         # 设计稿 / 契约 / 防护 / 环境 / 任务书
├── server/       # FastAPI + SQLite（端口 9443，自签 HTTPS）
└── app/          # Android（Kotlin + Compose + Room）
```

## 本地跑（服务端）

```bash
cd server
python3 -m venv .venv && . .venv/bin/activate
pip install -r requirements.txt
REMARK_DB=/tmp/remark.db REMARK_TOKENS=/tmp/tokens.json ./run.sh   # 未配 TLS 时起 HTTP，仅本地调试
pytest -q
```

## App 装在哪

APK 由 GitHub Actions 出（`workflow_dispatch` → Release），手机浏览器下载安装。服务器**没有** Android SDK，别指望在服务器编译。

## 红线

1. 端口 9443 挂公网，`app` token 只能读 + 删单条，任何写操作必须 403。
2. 数据只存服务器 `~/.hermes/data/hermes_remark/remark.db`，不上传第三方。
3. 手机端不提供新建/编辑入口——权限模型就是「Hermes 写、手机读 + 删」。
4. 不写死 IP / token / 路径；不新增文档之外的依赖。

## 真机验收清单（每次出包后照这个走）

1. 首启向导填地址 + token → 点「测试连接」返回成功
2. 列表能拉到服务器数据，待办 / 便签两个 Tab 分组正确
3. 打开条目详情，点击右上角「删除」 → 二次确认 → 服务器再 GET 已不含这条
4. 断网打开 App → 显示本地缓存 + 「离线」提示
5. 关掉 App 等 15 分钟周期同步 → 服务器新加的事项自动出现
6. 造一条 2 分钟后的待办 → 灭屏 → 到点弹系统通知（T-003 后）
7. 第二台手机装同一 APK → A 删一条，B 下次同步也消失

## 出包（GitHub Actions）

```bash
gh workflow run android.yml --ref main -R Kukey0510/hermes-remark
gh release view apk-r<N> -R Kukey0510/hermes-remark --json assets   # 产物是 app-debug.apk
```

手动机，不 push 触发（省 Actions 额度）。仓库已公开，公开库 Actions 免费不限量。

## Hermes 侧改数据

服务器上 `~/.hermes/scripts/remark.py`（软链到 `~/.local/bin/remark`）：

```bash
remark add "交电费" --due "2026-11-30 09:00"
remark add "随手记" --note --body "正文"
remark list / remark done 1 / remark edit 1 --due "..." / remark rm 1
```

凭据从 `~/.hermes/data/hermes_remark/tokens.json` 的 `admin` 读，走本机 9443 + 一张私有 CA 校验。

## 给接手的 AI 的一句话

> 读 `docs/design.md` 和 `docs/api.md`，然后按 `docs/tasks/T-001-server.md` 把服务端写出来，pytest 真跑，把原始输出贴回来；不要部署、不要改契约。

# 需求 · IDEA-021 hermes-remark（便签 / 备忘录）

一句话立项：给那台没有备忘录软件的 ZTE 手机做一个**独立 App**（不是 relay 插件），服务器与手机两端都能管理，Hermes 能直接把事项推上去、到点手机弹通知。

状态：立项 · 需求已澄清（v3，2026-11-28）· 待拍板 1 项（联网方式：是否继续用 tailscale）

## 用户原话

### 2026-11-28 首轮

> idea2归档，idea8归档，idea19归档，新建idea，hermes-remark，做一个新app，我打算做一个便签+备忘录给zte那台手机用，因为那台手机没有备忘录软件，设计是hermes你可以推备忘录事项给手机（通过tail），服务器和本地都可以管理（增删改查），能做到吗

「通过 tail」按 **Tailscale** 理解。

### 2026-11-28 第三轮（定案）

> 1.仓库包名都可以
> 2.两种条目都要
> 3.我可能需要两个手机都装这玩意，如果好用的话，如果不需要tail就更好了

据此：仓库 `Kukey0510/hermes-remark`、包名 `com.kukey.hermesremark` 已定；条目分**待办 todo** 与**自由便签 note** 两类；**多设备**（ZTE + redmi）共用同一份数据，删除两台同步；联网方式见下节「不装 tailscale 的三条路」，待拍板。

### 2026-11-28 澄清轮（逐条对应我上一轮的提问）

> 1.额外加一层指的是？
> 2.我打算做一个新app哦而不是依附在relay上面，所以叫 hermes-remark 而不是relay-remark，你可以参考开源的备忘录项目而不是relay的框架（通信可以参考relay）
> 3.本地管理 暂时只安卓 手机端
> 4.提醒我希望弹出通知
> 5.可以只你编辑，但是删除需要手机端可以触发

### 本轮据此改掉的结论

- ❌ 原推荐的「网页 App + PWA」作废：用户要的是独立 App，不是浏览器页面。
- ❌ 「额外加一层（Web Push）」不再需要：原生 App 自己用本地闹钟排提醒，不靠服务器推送。
- ✅ 路线定为 **C · 独立 APK**（Kotlin），通信链路参考 relay（HTTP 走 tailscale），界面与提醒实现参考开源备忘录项目。

## 结论：能做到，成本集中在「出包 + 装机」这一环

服务器上没有 Android SDK（只有 OpenJDK 17），所以编译放 GitHub Actions —— relay 的 `localvision-apk.yml` 已跑通这套（debug 包 → 传 Release → 手机下载安装）。小 App 一轮 5~10 分钟，比 relay 的 25~31 分钟轻得多。

## 已核实背景（2026-11-28 实查）

| 事实 | 怎么核的 |
|---|---|
| ZTE 手机在 tailnet 在线：`zte-a2322` / `<PHONE_TS_IP>`，active（tx 13.6MB / rx 17.5MB） | `tailscale status` |
| 服务器 tailnet 域名 `<TAILNET_HOST>`（MagicDNS 后缀 `<TAILNET_SUFFIX>`） | `tailscale status --json` |
| 服务器**没有** Android SDK，只有 java 17；`gradle` / `sdkmanager` 都没有 | `which gradle sdkmanager`、`ls ~/Android/Sdk` |
| 出包可行路径＝GitHub Actions：`ubuntu-latest` 自带 SDK，relay 的 workflow＝`setup-java 17` + 装 platform + `assembleDebug` + `softprops/action-gh-release` 传 Release | 读 `~/projects/hermes-relay/.github/workflows/localvision-apk.yml` |
| 服务器侧 Python 齐（aiohttp / fastapi / uvicorn），服务端零新依赖 | `python3 -c import` |
| relay 的通知通道是**反向**的（手机→服务器抓取手机通知），没有「服务端下发系统通知」的接口 | `plugin/relay/channels/notifications.py`、`GatewayEventMapper.kt` |
| 所以「弹通知」不能靠服务器推，靠 **App 自己在手机里排本地闹钟** | 上一条的推论，也是本方案核心 |

## 开源备忘录取材（2026-11-28 检索，元数据来自搜索页，未逐个 clone 实跑）

| 项目 | 情况 | 对本项目的作用 |
|---|---|---|
| **Notally**（OmGodse/Notally，2.2k★ / GPL-3.0） | Kotlin，极简，**自带 reminders**、列表、标签、置顶、搜索；APK 仅 1.4MB | 提醒与列表的实现参考（AlarmManager 排程 + 开机重排） |
| **NotallyX**（Crustack/NotallyX） | Notally 扩展版，加撤销/重做、桌面小组件、可点链接，更活跃 | 同上，参考价值更高 |
| Fossify Notes（FossifyOrg/Notes，GPLv3） | 纯文本/清单 + 小组件，无账号 | 界面简洁度参考 |

**不建议直接 fork**：GPL-3.0 会传染整个 App，且要先读懂别人几万行；自写核心只有数据表 + 列表 + 编辑器 + 闹钟重排，1~2 千行可控。

## 架构（v2）

```
        服务器（这台机器，Hermes 侧）
        ┌────────────────────────────────┐
        │ FastAPI + SQLite               │
        │ /api/memos GET/POST/PATCH/DELETE│
        │ 可选：定时扫 due_at 抄一份到 QQ  │
        └───────────────┬────────────────┘
                        │ HTTP over Tailscale（<SERVER_TS_IP>:PORT）
                        │ 手机已装 tailscale，无需公网端口
        ┌───────────────┴────────────────┐
        │ ZTE 手机 · hermes-remark App   │
        │ Room 本地库（离线可读）          │
        │ 打开时 + WorkManager 定期同步    │
        │ 同步后按 due_at 排 AlarmManager  │
        │ 到点 → 系统通知（本地，不联网）   │
        │ 界面：列表 + 详情 + 删除          │
        └────────────────────────────────┘
```

**关键点**：提醒是**手机本地闹钟**，不依赖服务器推送、不依赖 PWA，断网也会响；服务器只负责「数据在哪、谁改过」。

## 权限模型（按第 5 条）

| 操作 | Hermes / 服务器 | 手机 App |
|---|---|---|
| 新建 | ✅（API / CLI） | ❌ 不提供入口 |
| 编辑（标题 / 内容 / 时间 / 优先级） | ✅ | ❌ |
| 删除 | ✅ | ✅ 列表里滑删或长按删 |
| 查看 | ✅ | ✅ |

实现上用两个 token：`admin`（Hermes，所有方法）、`app`（手机，只允许 GET + DELETE）。手机 UI 干脆不画新建/编辑按钮。
> 如理解有偏（比如手机端其实也想能新建一条），说一声就改。

## 数据模型

`id / type(todo|note) / title / body / due_at(可空，仅 todo) / done(仅 todo) / pinned / created_at / updated_at / deleted_at(软删) / rev(同步版本号)`

- **todo**：标题 + 时间 + 完成勾选，到点弹通知。
- **note**：标题可空 + 长文本，不排闹钟，列表里排在待办之下（可按置顶）。
- 多设备冲突按 `updated_at` 后写胜；删除是软删（`deleted_at`），另一台同步时一并消失。

## 联网方式：不装 tailscale 的三条路（已实查服务器现状）

服务器现状（2026-11-28 实查）：公网 IP `<SERVER_IP>`；对外监听 22 / 80（Caddy 默认站，无域名无证书）/ 8642 / 9119；**443 被 `derper` 占用**（Tailscale 自建 DERP）；没有任何域名与 HTTPS 证书。

| 路线 | 手机要装什么 | 服务器要改什么 | 优点 / 代价 |
|---|---|---|---|
| **A · 继续用 tailscale** | tailscale App（两台各装一个，登录同一账号） | 不用改，服务只听 tailscale IP | 零公网暴露、当天能用；代价是两台手机都要常开 tailscale |
| **B · Cloudflare Tunnel（需域名）** | 什么都不用装 | 加一个 cloudflared 服务 + 在 Cloudflare 配子域 | 有真证书的 `https://remark.你的域名`、不开端口、无感；代价是要有域名 + 走 Cloudflare |
| **C · 公网端口 + 自签 HTTPS** | 什么都不用装 | 新开一个端口（如 9443）+ 自签证书 + App 内 pin 证书 + token | 零依赖；代价是往公网暴露一个写数据库的接口，443 还被 derper 占着，只能用非标端口 |

**已定（2026-11-28 第四轮）**：走 C 的改良版 —— 公网开一个端口，服务只做「读 + 删单条」，防护做在服务端而不是 UI。用户原话：「类似之前小游戏那样，暴露一个没啥操作的脚本和端口……删的方面做好防护只允许删就行了」。

## 已定方案：一个端口 + 两个 token

- 端口 **9443**（443 被 derper 占、80 归 Caddy、8642/9119 归 Hermes；9443 实测空闲）
- 服务：FastAPI + uvicorn，systemd user unit `hermes-remark`，库 `~/.hermes/data/hermes_remark/remark.db`
- 传输：自签 HTTPS（内容和 token 不裸奔），App 内 pin 这张证书；嫌麻烦可先 HTTP 跑通再换
- 防火墙现状（实查）：服务器本机 `ufw` 是 inactive、`iptables INPUT ACCEPT`，端口一开就通；腾讯云安全组若有限制需在控制台放行（8767 等端口此前公网可达，估计较宽松）
- token 两个（32 字节随机，存 `tokens.json` 权限 600）：
  - `admin`：GET / POST / PATCH / DELETE（Hermes 用）
  - `app`：**只** GET + DELETE 单条（手机用）

### 删除防护（服务端强制，不靠 UI）

| # | 措施 |
|---|---|
| 1 | 路由级权限白名单：app token 命中 POST / PATCH / PUT 一律 403，与请求体无关 |
| 2 | 没有批量删除接口；DELETE 只接受单个 `id`（32 hex 校验） |
| 3 | 软删（写 `deleted_at`），保留 30 天，我这边可一键恢复 |
| 4 | 限流：每 token 60 次/分钟，超限 429 |
| 5 | 认证失败 5 次/分钟锁该 IP 10 分钟 |
| 6 | 请求体上限 64KB，禁上传、禁任何文件路径参数 |
| 7 | 关闭 `/docs` 与 `/openapi.json`（FastAPI 默认会把整套接口暴露出来） |
| 8 | 日志只记 method / path / status / token 前 6 位，不记正文 |
| 9 | 不挂静态目录、不反代别的服务：这个端口只有这一个应用 |
| 10 | App 端删除要二次确认（长按 → 弹确认），防误触 |

**代价说清楚**：端口挂到公网后，互联网上任何人都能敲到它，安全性全靠 token 强度加上面十条。便签不是密码级内容，我判断可接受；要更稳，之后加 Cloudflare 隧道只需改 App 里的地址。

## 待拍板

无。剩下的都是执行：放行端口（若安全组有限制）、写服务端、写 App、出包、装机。

## 还没验证的项

- ZTE 装第三方 APK 有没有额外限制（要先允许「未知来源」）
- ~~Android 版本号~~ **已确认（2026-11-28 用户报）：ZTE = Android 12，Redmi = Android 16** → `minSdk 31` / `targetSdk 36`
- 精准闹钟：Android 14+ 对 `SCHEDULE_EXACT_ALARM` 默认不授予，Redmi（16）会卡 → 改用 `USE_EXACT_ALARM`（自用侧载不受 Play 政策约束），`SCHEDULE_EXACT_ALARM` 留作回退
- 国产 ROM 后台策略会不会杀 WorkManager（ZTE 的省电设置未知，最大不确定项）
- 手机 tailscale 常连时 HTTP 同步的稳定性（HTTP 轮询没有 relay 那个 WSS 断连不重连的坑，但要实测）

## 红线

- 数据只存在这台服务器，不上传任何第三方服务。
- **服务器地址与 token 一律在 App 设置页里配置**：仓库、代码、证书里都不写死任何 IP / 域名 / 端口，换机器只改 App 里那一栏。
- 服务走公网 9443 + 自签 HTTPS（App 内 pin 私有 CA）+ 双 token，**不依赖 tailscale**；tailscale 只是服务器上既有的基础设施（443 被它的 derper 占用），与本项目无关。

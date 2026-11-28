# 环境事实（2026-11-28 实查，动手前不用再探测）

> 给外部编码代理（Codex Cloud / Cursor）看的：**你不在服务器上，读不到下面这些路径**，所以事实全写在这里。

## 服务器

| 项 | 值 |
|---|---|
| 公网 IP | `<SERVER_IP>`（腾讯云，广东） |
| tailscale | `<SERVER_TS_IP>`（`<TAILNET_HOST>`） |
| CPU / 内存 | 4 核 / 3.6G（当前可用 ~2.0G，swap 5.9G 已用 1.3G） |
| 磁盘 | 40G，**已用 84%，剩 6.1G**（日志必须轮转） |
| OS | Ubuntu 24.04，内核 6.8 |
| Docker | 29.9.1 可用 |
| Java | OpenJDK 17（**没有 Android SDK**，所以 APK 不在服务器编） |
| Python | 3.11+；Hermes 主环境已有 fastapi/uvicorn/aiohttp，但本服务**必须用独立 venv `~/.hermes/venvs/remark`**，不污染主环境 |
| 已占端口 | 22 / 80（Caddy 默认站）/ **443（tailscale derper）** / 8642（hermes api）/ 8767（desktop bridge）/ 9119（hermes serve） |
| 本服务端口 | **9443（实测空闲）** |
| 防火墙 | `ufw` inactive，`iptables INPUT ACCEPT`（端口开了就通；腾讯云安全组若有限制需用户在控制台放行） |

## 目标手机

| 项 | 值 |
|---|---|
| 型号串 | `zte-a2322`（tailscale 主机名 `ZTE A2322`） |
| tailscale IP | `<PHONE_TS_IP>`（在线） |
| Android 版本 | **Android 12（API 31）** — 2026-11-28 用户报 |
| 第二台 | `redmi-k60-ultra`（`<PHONE2_TS_IP>`，主机名 `Redmi K60 Ultra`），**Android 16（API 36）**，装同一 APK |
| 结论 | `minSdk 31` / `targetSdk 36` / `compileSdk 36`，无需低版本分支 |
| 装机方式 | APK 放服务器，手机浏览器下载安装，需允许「未知来源」 |

## 仓库与 CI

| 项 | 值 |
|---|---|
| 仓库 | `github.com/Kukey0510/hermes-remark`（**私有**） |
| 默认分支 | `main` |
| 认证 | 服务器上的 `gh` 已登录 `Kukey0510`（scopes: repo / workflow / gist） |
| APK CI | 参照 `Kukey0510/hermes-relay` 的 `.github/workflows/localvision-apk.yml`：`ubuntu-latest` + `setup-java 17` + 装 `platforms;android-34` + `assembleDebug` + `softprops/action-gh-release` |
| 出包耗时 | 小工程一轮 5~10 分钟（relay 的 25~31 分钟是因为它大） |
| 签名 | 用 debug 签名（自用装机，不上架），不做 release keystore |

## 数据与凭据落点（部署时由小赫创建，代理不要伪造）

```
~/.hermes/data/hermes_remark/
├── remark.db        # SQLite（WAL）
├── tokens.json      # {"admin": "...", "app": "..."}，权限 600
├── tls/cert.pem     # 自签证书（10 年）
└── tls/key.pem
```

服务只从环境变量读路径，不写死：

| 变量 | 说明 |
|---|---|
| `REMARK_DB` | sqlite 路径 |
| `REMARK_TOKENS` | token 文件路径 |
| `REMARK_TLS_CERT` / `REMARK_TLS_KEY` | 证书路径，未设置则起 HTTP（仅本地调试） |
| `REMARK_PORT` | 默认 9443 |
| `REMARK_LOG_DIR` | 日志目录 |

## 硬约束（违反即退回重写）

1. **不新增第三方依赖**：服务端只用 `fastapi` + `uvicorn` + `pytest`（版本在 `requirements.txt` 锁死）；App 只用 Room / Compose / OkHttp / WorkManager / Material3，走版本目录（`libs.versions.toml`）锁死。
2. **不写死绝对路径**，一律环境变量或 `BuildConfig`。
3. 纯文本 **UTF-8 无 BOM + LF**（在 Windows 上写容易存成 CRLF/BOM）。
4. 只交**完整文件**，不要 diff 片段。
5. **不许部署、不许调服务器、不许碰生产目录**；服务端由小赫部署，APK 由 CI 出。
6. 测试必须**真跑**并把原始输出贴回来（服务端 pytest 你能跑；Android 编译你若装不上 SDK 就说明白，别假装编译通过）。
7. App 里**不出现任何 IP、token、域名硬编码**——地址与 token 全部由用户在设置页填。

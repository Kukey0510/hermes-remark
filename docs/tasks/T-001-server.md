# T-001 · 服务端（FastAPI + SQLite）

**目标**：把 `docs/design.md` §2~§3 与 `docs/api.md` 全部实现，服务端能独立跑起来、pytest 全绿。

## 你要交的东西

```
server/
├── app/main.py            # 中间件顺序见 design.md §3
├── app/config.py
├── app/auth.py
├── app/ratelimit.py
├── app/db.py
├── app/models.py
├── app/routes_memos.py
├── app/logging_setup.py
├── app/cleanup.py
├── tests/test_api.py      # 至少覆盖下面 9 条
├── tests/test_limits.py
├── requirements.txt       # fastapi / uvicorn[standard] / pytest / httpx，固定版本
├── Dockerfile             # python:3.11-slim，非 root 用户
├── run.sh                 # 本地起服务（读环境变量）
└── README.md              # 怎么跑、怎么建库、tokens.json 从哪来
```

## 必须实现的点（缺一算未完成）

1. 中间件顺序：BodyLimit → IPRateLimit → Auth → TokenRateLimit → 路由。
2. scope 白名单在路由层，`app` 打 POST/PATCH 返回 403（不看请求体）。
3. `rev` 全局单调；DELETE 只软删；`app` 看不到墓碑（`include_deleted` 只对 admin 生效）。
4. 限流与失败封锁按 `security.md` 第 4、5 条，超限带 `Retry-After`。
5. 请求体 64KB → 413（先看 Content-Length，再实际读字节）。
6. 关闭 `/docs` `/redoc` `/openapi.json`；错误不带堆栈。
7. 日志 JSON 行 + 轮转（10MB × 5），只记 method/path/status/token 前 6 位/耗时。
8. `cleanup.py`：软删超 30 天真删（提供 `python -m app.cleanup --now` 便于测试）。
9. 全参数化 SQL，sqlite 开 WAL。

## 验收（你自己跑，把原始输出贴回来）

```bash
cd server
python3 -m venv .venv && . .venv/bin/activate
pip install -r requirements.txt
pytest -q
# 然后手工 curl 一轮（脚本写在 README「验收」节里，照跑即可）
```

pytest 至少覆盖：正常 CRUD、app token POST→403、无 token→401、错 token 连打 6 次→封锁、第 61 次/分钟→429、65KB 体→413、`id` 非 32hex→404、软删后列表不含但 admin 带 `include_deleted` 能看到、`/docs`→404。

## 不许做的

- 不许装 ORM、不许新增 fastapi/uvicorn/pytest 以外的依赖。
- 不许写死路径或端口。
- 不许开 CORS、不许挂静态目录、不许加文件上传。
- 不许改 `api.md` 的字段名/状态码。

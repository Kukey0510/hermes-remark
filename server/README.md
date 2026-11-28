# Hermes Remark server

Python 3.11、FastAPI 和 SQLite 实现的单用户便签服务。数据库会在首次启动时自动建表并切换到 WAL 模式。

## 本地运行

```bash
python3 -m venv .venv
. .venv/bin/activate
pip install -r requirements.txt
python -c 'import json,secrets; print(json.dumps({"admin":secrets.token_hex(32),"app":secrets.token_hex(32)}))' > tokens.json
chmod 600 tokens.json
export REMARK_DB="$PWD/remark.db"
export REMARK_TOKENS="$PWD/tokens.json"
export REMARK_LOG_DIR="$PWD/logs"
./run.sh
```

`tokens.json` 必须由部署者生成，格式为 `{"admin":"...","app":"..."}`；不要提交它。`REMARK_PORT` 默认 9443。本地未设置 TLS 变量时使用 HTTP；部署时同时设置 `REMARK_TLS_CERT` 与 `REMARK_TLS_KEY`。

清理 30 天以前的墓碑：

```bash
python -m app.cleanup --now
```

## 验收

先在另一个终端从 `tokens.json` 取出 admin token，并按服务的 HTTP/HTTPS 配置设置地址：

```bash
BASE=http://127.0.0.1:9443
ADMIN=$(python -c 'import json;print(json.load(open("tokens.json"))["admin"])')
AUTH="Authorization: Bearer $ADMIN"

# 建 todo、note、置顶 note
curl -i -H "$AUTH" -H 'Content-Type: application/json' -d '{"type":"todo","title":"交电费","body":"","due_at":1795622400000,"pinned":false}' "$BASE/api/memos"
curl -i -H "$AUTH" -H 'Content-Type: application/json' -d '{"type":"note","title":"普通","body":"文本","pinned":false}' "$BASE/api/memos"
curl -i -H "$AUTH" -H 'Content-Type: application/json' -d '{"type":"note","title":"置顶","body":"文本","pinned":true}' "$BASE/api/memos"

# 检查固定排序；记录 max_rev 后再创建一条，并以 since_rev 增量读取
curl -sS -H "$AUTH" "$BASE/api/memos"
REV=$(curl -sS -H "$AUTH" "$BASE/api/memos" | python -c 'import json,sys;print(json.load(sys.stdin)["data"]["max_rev"])')
NEW=$(curl -sS -H "$AUTH" -H 'Content-Type: application/json' -d '{"type":"note","title":"增量","body":""}' "$BASE/api/memos")
ID=$(printf '%s' "$NEW" | python -c 'import json,sys;print(json.load(sys.stdin)["data"]["item"]["id"])')
curl -sS -H "$AUTH" "$BASE/api/memos?since_rev=$REV"

# 软删后普通列表减少；admin 可查看墓碑；最后执行清理任务
curl -i -X DELETE -H "$AUTH" "$BASE/api/memos/$ID"
curl -sS -H "$AUTH" "$BASE/api/memos"
curl -sS -H "$AUTH" "$BASE/api/memos?include_deleted=true"
python -m app.cleanup --now
```

生产容器必须由部署方按安全文档增加内存、CPU 与 Docker 日志轮转限制，并挂载 `/data`；本仓库不执行部署。

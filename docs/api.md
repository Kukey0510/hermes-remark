# API 契约（v1 · 冻结）

> **实现方不得改字段名、不得加必填参数、不得改状态码。** 需要新增能力时先改本文件并升版本号。
> Base URL：`https://<server>:9443`

## 通用

请求头：

```
Authorization: Bearer <token>      # 除 /api/health 外必须
Content-Type: application/json     # 仅 POST/PATCH
```

响应统一包一层：

```json
{"ok": true, "data": <payload>}
```

```json
{"ok": false, "error": {"code": "FORBIDDEN", "message": "token scope does not allow this method"}}
```

错误码表（HTTP 状态 → `code`）：

| HTTP | code | 场景 |
|---|---|---|
| 400 | `BAD_REQUEST` | JSON 解析失败 / 字段类型错 |
| 401 | `UNAUTHORIZED` | 缺 token / token 不匹配 |
| 403 | `FORBIDDEN` | token 有效但 scope 不允许 |
| 404 | `NOT_FOUND` | id 不存在 / 已真删 / 路径不存在 |
| 409 | `CONFLICT` | `rev` 前置条件不满足（见 PATCH） |
| 413 | `TOO_LARGE` | 请求体 > 64KB |
| 422 | `VALIDATION` | 字段长度/取值不合法 |
| 429 | `RATE_LIMITED` | 超限；带 `Retry-After` 头（秒） |
| 500 | `INTERNAL` | 未预期异常（不返回堆栈） |

统一约束：

- `id` 必须是 32 位小写十六进制，否则直接 404（不做格式错误提示）
- 单次响应最多 500 行；客户端靠 `since_rev` 翻页
- 所有时间戳为 Unix **毫秒**（整数）
- 请求体上限 64KB

## 端点

### GET `/api/health`

无鉴权。用于「测试连接」。

```json
{"ok": true, "data": {"service": "hermes-remark", "version": "1", "server_time": 1795619370000}}
```

### GET `/api/memos`

scope：`admin` / `app`

查询参数：

| 参数 | 类型 | 默认 | 说明 |
|---|---|---|---|
| `since_rev` | int | 0 | 只返回 `rev > since_rev` 的行（含软删墓碑） |
| `include_deleted` | bool | false | 仅 `admin` 可设 true；`app` 传 true 被忽略 |
| `type` | string | 空 | `todo` / `note`，空=全部 |
| `limit` | int | 500 | 1~500 |

响应：

```json
{"ok": true, "data": {"items": [<Memo>], "max_rev": 42, "has_more": false}}
```

排序固定（服务端返回顺序）：`deleted_at IS NULL` 优先 → `pinned DESC` → `todo` 在 `note` 前 → 未完成在前 → `due_at ASC`（NULL 最后）→ `updated_at DESC`。

### GET `/api/memos/{id}`

scope：`admin` / `app`。软删的行对 `app` 返回 404，对 `admin` 正常返回（带 `deleted_at`）。

### POST `/api/memos`

scope：`admin`。请求体：

```json
{"type": "todo", "title": "交电费", "body": "", "due_at": 1795622400000, "pinned": false}
```

- `type` 必填；`title` 必填（`note` 允许空串，`todo` 必须非空 ≤200）
- 服务端补 `id / created_at / updated_at / rev / done=0 / deleted_at=null`
- 响应：`201` + `{"ok":true,"data":{"item": <Memo>}}`

### PATCH `/api/memos/{id}`

scope：`admin`。请求体只放要改的字段，全部可选：

```json
{"title": "交电费（改）", "due_at": 1795626000000, "done": true, "pinned": true, "body": "..."}
```

- `id / created_at / rev` 不可写，传了忽略
- 可选并发保护：带 `"if_rev": 41`，不匹配返回 409
- 响应：`{"ok":true,"data":{"item": <Memo>}}`
- 改 `type` 不允许 → 422

### DELETE `/api/memos/{id}`

scope：`admin` / `app`。

- 软删：写 `deleted_at` + 新 `rev`
- 已软删再删：幂等，返回 200 同一个 item
- 不存在/格式错：404
- 响应：`{"ok":true,"data":{"deleted": true, "id": "<id>", "rev": 43}}`

**没有批量删除端点，`app` 也没有任何写/改端点。**

## Memo 对象

```json
{
  "id": "3f2a9c1b4d5e6f708192a3b4c5d6e7f8",
  "type": "todo",
  "title": "交电费",
  "body": "",
  "due_at": 1795622400000,
  "done": false,
  "pinned": false,
  "created_at": 1795619000000,
  "updated_at": 1795619000000,
  "deleted_at": null,
  "rev": 41
}
```

布尔字段在 JSON 里用真布尔（不是 0/1），DB 里存 0/1，转换在序列化层做。

## 客户端同步算法（App 侧照此实现）

```
1. since = Room 里 max(rev)（空库=0）
2. GET /api/memos?since_rev=<since>&limit=500
3. 对 items 逐条：本地不存在 → insert；存在且 rev 更大 → update（含 deleted_at 非空 → 本地标删但保留行）
4. has_more = true → since = max_rev，回到 2（最多 5 轮，防一条巨量同步卡死）
5. 重排闹钟：对未来 7 天的 todo 排 AlarmManager
6. 记录 last_sync_at
```

## 变更记录

| 版本 | 日期 | 内容 |
|---|---|---|
| v1 | 2026-11-28 | 首版冻结 |

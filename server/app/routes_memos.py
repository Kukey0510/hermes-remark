import json
import re
import time
import uuid

from fastapi import APIRouter, Request
from fastapi.responses import JSONResponse

from .models import memo_dict, validate_create, validate_patch

router = APIRouter()
ID_RE = re.compile(r"^[0-9a-f]{32}$")
SCOPES = {
    "GET /api/memos": {"admin", "app"},
    "GET /api/memos/{id}": {"admin", "app"},
    "POST /api/memos": {"admin"},
    "PATCH /api/memos/{id}": {"admin"},
    "DELETE /api/memos/{id}": {"admin", "app"},
}


def success(data, status=200):
    return JSONResponse({"ok": True, "data": data}, status_code=status)


def failure(status, code, message, headers=None):
    return JSONResponse({"ok": False, "error": {"code": code, "message": message}}, status_code=status, headers=headers)


def allowed(request: Request, pattern: str):
    if request.state.scope not in SCOPES[f"{request.method} {pattern}"]:
        return failure(403, "FORBIDDEN", "token scope does not allow this method")
    return None


async def body_json(request: Request):
    try:
        return json.loads((await request.body()).decode("utf-8"))
    except (json.JSONDecodeError, UnicodeDecodeError):
        raise TypeError("request body is not valid JSON")


@router.get("/api/health")
def health():
    return success({"service": "hermes-remark", "version": "1", "server_time": int(time.time() * 1000)})


@router.get("/api/memos")
def list_memos(request: Request, since_rev: int = 0, include_deleted: bool = False, type: str | None = None, limit: int = 500):
    if (denied := allowed(request, "/api/memos")):
        return denied
    if since_rev < 0 or limit < 1 or limit > 500 or type not in (None, "todo", "note"):
        return failure(422, "VALIDATION", "invalid query parameters")
    include = include_deleted and request.state.scope == "admin"
    with request.app.state.db.connect() as conn:
        rows = conn.execute(
            """SELECT * FROM memos
               WHERE rev > ? AND (? = 1 OR deleted_at IS NULL)
                 AND (? IS NULL OR type = ?)
               ORDER BY deleted_at IS NOT NULL, pinned DESC, type != 'todo',
                 CASE WHEN type='todo' THEN done ELSE 0 END,
                 CASE WHEN type='todo' AND due_at IS NULL THEN 1 ELSE 0 END,
                 CASE WHEN type='todo' THEN due_at END ASC, updated_at DESC
               LIMIT ?""",
            (since_rev, int(include), type, type, limit + 1),
        ).fetchall()
    shown = rows[:limit]
    return success({"items": [memo_dict(r) for r in shown], "max_rev": max((r["rev"] for r in shown), default=since_rev), "has_more": len(rows) > limit})


@router.get("/api/memos/{memo_id}")
def get_memo(memo_id: str, request: Request):
    if (denied := allowed(request, "/api/memos/{id}")):
        return denied
    if not ID_RE.fullmatch(memo_id):
        return failure(404, "NOT_FOUND", "memo not found")
    with request.app.state.db.connect() as conn:
        row = conn.execute("SELECT * FROM memos WHERE id = ?", (memo_id,)).fetchone()
    if row is None or (row["deleted_at"] is not None and request.state.scope == "app"):
        return failure(404, "NOT_FOUND", "memo not found")
    return success({"item": memo_dict(row)})


@router.post("/api/memos")
async def create_memo(request: Request):
    if (denied := allowed(request, "/api/memos")):
        return denied
    try:
        values = validate_create(await body_json(request))
    except TypeError as exc:
        return failure(400, "BAD_REQUEST", str(exc))
    except ValueError as exc:
        return failure(422, "VALIDATION", str(exc))
    now, memo_id = int(time.time() * 1000), uuid.uuid4().hex
    with request.app.state.db.connect() as conn:
        rev = request.app.state.db.next_rev(conn)
        conn.execute("INSERT INTO memos (id,type,title,body,due_at,done,pinned,created_at,updated_at,deleted_at,rev) VALUES (?,?,?,?,?,0,?,?,?,NULL,?)", (memo_id, values["type"], values["title"], values["body"], values["due_at"], int(values["pinned"]), now, now, rev))
        row = conn.execute("SELECT * FROM memos WHERE id = ?", (memo_id,)).fetchone()
    return success({"item": memo_dict(row)}, 201)


@router.patch("/api/memos/{memo_id}")
async def patch_memo(memo_id: str, request: Request):
    if (denied := allowed(request, "/api/memos/{id}")):
        return denied
    if not ID_RE.fullmatch(memo_id):
        return failure(404, "NOT_FOUND", "memo not found")
    try:
        values = validate_patch(await body_json(request))
    except TypeError as exc:
        return failure(400, "BAD_REQUEST", str(exc))
    except ValueError as exc:
        return failure(422, "VALIDATION", str(exc))
    with request.app.state.db.connect() as conn:
        row = conn.execute("SELECT * FROM memos WHERE id = ?", (memo_id,)).fetchone()
        if row is None:
            return failure(404, "NOT_FOUND", "memo not found")
        if "if_rev" in values and values.pop("if_rev") != row["rev"]:
            return failure(409, "CONFLICT", "revision does not match")
        kind = row["type"]
        merged = {key: values.get(key, row[key]) for key in ("title", "body", "due_at", "done", "pinned")}
        if not merged["title"] and kind == "todo":
            return failure(422, "VALIDATION", "invalid title")
        if kind == "note":
            merged["due_at"], merged["done"] = None, False
        rev, now = request.app.state.db.next_rev(conn), int(time.time() * 1000)
        conn.execute("UPDATE memos SET title=?,body=?,due_at=?,done=?,pinned=?,updated_at=?,rev=? WHERE id=?", (merged["title"], merged["body"], merged["due_at"], int(merged["done"]), int(merged["pinned"]), now, rev, memo_id))
        row = conn.execute("SELECT * FROM memos WHERE id = ?", (memo_id,)).fetchone()
    return success({"item": memo_dict(row)})


@router.delete("/api/memos/{memo_id}")
def delete_memo(memo_id: str, request: Request):
    if (denied := allowed(request, "/api/memos/{id}")):
        return denied
    if not ID_RE.fullmatch(memo_id):
        return failure(404, "NOT_FOUND", "memo not found")
    with request.app.state.db.connect() as conn:
        row = conn.execute("SELECT * FROM memos WHERE id = ?", (memo_id,)).fetchone()
        if row is None:
            return failure(404, "NOT_FOUND", "memo not found")
        rev = row["rev"]
        if row["deleted_at"] is None:
            rev, now = request.app.state.db.next_rev(conn), int(time.time() * 1000)
            conn.execute("UPDATE memos SET deleted_at=?,updated_at=?,rev=? WHERE id=?", (now, now, rev, memo_id))
    return success({"deleted": True, "id": memo_id, "rev": rev})

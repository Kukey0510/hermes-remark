from typing import Any


FIELDS = ("id", "type", "title", "body", "due_at", "done", "pinned", "created_at", "updated_at", "deleted_at", "rev")


def memo_dict(row: Any) -> dict:
    result = {key: row[key] for key in FIELDS}
    result["done"] = bool(result["done"])
    result["pinned"] = bool(result["pinned"])
    return result


def validate_create(data: object) -> dict:
    if not isinstance(data, dict):
        raise ValueError("request body must be an object")
    kind = data.get("type")
    title = data.get("title")
    body = data.get("body", "")
    due_at = data.get("due_at")
    pinned = data.get("pinned", False)
    if kind not in ("todo", "note"):
        raise ValueError("type must be todo or note")
    if not isinstance(title, str) or len(title) > 200 or (kind == "todo" and not title):
        raise ValueError("invalid title")
    if not isinstance(body, str) or len(body) > 20000:
        raise ValueError("invalid body")
    if due_at is not None and (isinstance(due_at, bool) or not isinstance(due_at, int)):
        raise TypeError("due_at must be an integer or null")
    if not isinstance(pinned, bool):
        raise TypeError("pinned must be boolean")
    return {"type": kind, "title": title, "body": body, "due_at": due_at if kind == "todo" else None, "pinned": pinned}


def validate_patch(data: object) -> dict:
    if not isinstance(data, dict):
        raise ValueError("request body must be an object")
    if "type" in data:
        raise ValueError("type cannot be changed")
    out = {}
    for key in ("title", "body"):
        if key in data:
            if not isinstance(data[key], str) or len(data[key]) > (200 if key == "title" else 20000):
                raise ValueError(f"invalid {key}")
            out[key] = data[key]
    for key in ("done", "pinned"):
        if key in data:
            if not isinstance(data[key], bool):
                raise TypeError(f"{key} must be boolean")
            out[key] = data[key]
    if "due_at" in data:
        if data["due_at"] is not None and (isinstance(data["due_at"], bool) or not isinstance(data["due_at"], int)):
            raise TypeError("due_at must be an integer or null")
        out["due_at"] = data["due_at"]
    if "if_rev" in data:
        if isinstance(data["if_rev"], bool) or not isinstance(data["if_rev"], int):
            raise TypeError("if_rev must be integer")
        out["if_rev"] = data["if_rev"]
    return out

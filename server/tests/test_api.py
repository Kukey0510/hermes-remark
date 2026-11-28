import pytest


def auth(client, scope="admin"):
    return {"Authorization": f"Bearer {client.tokens[scope]}"}


def create(client, **overrides):
    data = {"type": "todo", "title": "pay bill", "body": "details", "due_at": 2000, "pinned": False}
    data.update(overrides)
    response = client.post("/api/memos", headers=auth(client), json=data)
    assert response.status_code == 201
    return response.json()["data"]["item"]


def test_crud_revision_and_note_normalization(client):
    item = create(client)
    note = create(client, type="note", title="", due_at=9)
    assert note["due_at"] is None and note["done"] is False
    assert note["rev"] > item["rev"]
    got = client.get(f"/api/memos/{item['id']}", headers=auth(client))
    assert got.json()["data"]["item"]["title"] == "pay bill"
    changed = client.patch(f"/api/memos/{item['id']}", headers=auth(client), json={"title": "paid", "done": True, "if_rev": item["rev"]})
    assert changed.status_code == 200
    changed_item = changed.json()["data"]["item"]
    assert changed_item["done"] is True and changed_item["rev"] > note["rev"]
    assert client.patch(f"/api/memos/{item['id']}", headers=auth(client), json={"if_rev": 1}).status_code == 409


def test_scope_auth_and_hidden_methods(client):
    assert client.get("/api/memos").status_code == 401
    assert client.post("/api/memos", headers=auth(client, "app"), content=b"not json").status_code == 403
    item = create(client)
    assert client.patch(f"/api/memos/{item['id']}", headers=auth(client, "app"), content=b"not json").status_code == 403
    assert client.delete("/api/memos", headers=auth(client)).status_code == 404


def test_soft_delete_visibility_and_id_format(client):
    item = create(client)
    deleted = client.delete(f"/api/memos/{item['id']}", headers=auth(client, "app"))
    assert deleted.status_code == 200
    assert client.delete(f"/api/memos/{item['id']}", headers=auth(client)).json() == deleted.json()
    assert client.get("/api/memos", headers=auth(client)).json()["data"]["items"] == []
    admin_items = client.get("/api/memos?include_deleted=true", headers=auth(client)).json()["data"]["items"]
    assert admin_items[0]["deleted_at"] is not None
    assert client.get("/api/memos?include_deleted=true", headers=auth(client, "app")).json()["data"]["items"] == []
    assert client.get(f"/api/memos/{item['id']}", headers=auth(client, "app")).status_code == 404
    assert client.get("/api/memos/not-hex", headers=auth(client)).status_code == 404


def test_incremental_sorting_and_limits(client):
    old = create(client, title="later", due_at=9000)
    pinned = create(client, type="note", title="pinned", pinned=True)
    newest = create(client, title="soon", due_at=1000)
    data = client.get("/api/memos", headers=auth(client)).json()["data"]
    assert [x["id"] for x in data["items"]] == [pinned["id"], newest["id"], old["id"]]
    incremental = client.get(f"/api/memos?since_rev={pinned['rev']}", headers=auth(client)).json()["data"]
    assert [x["id"] for x in incremental["items"]] == [newest["id"]]


@pytest.mark.parametrize("path", ["/docs", "/redoc", "/openapi.json"])
def test_api_documentation_disabled(client, path):
    assert client.get(path, headers=auth(client)).status_code == 404

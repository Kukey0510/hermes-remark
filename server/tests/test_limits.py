from test_api import auth


def test_fifth_bad_token_blocks_ip(client):
    bad = {"Authorization": "Bearer wrong"}
    for _ in range(4):
        assert client.get("/api/memos", headers=bad).status_code == 401
    blocked = client.get("/api/memos", headers=bad)
    assert blocked.status_code == 403
    assert blocked.headers["Retry-After"] == "600"
    assert client.get("/api/memos", headers=auth(client)).status_code == 403


def test_sixty_first_token_request_is_limited(client):
    for _ in range(60):
        assert client.get("/api/memos", headers=auth(client)).status_code == 200
    response = client.get("/api/memos", headers=auth(client))
    assert response.status_code == 429
    assert int(response.headers["Retry-After"]) > 0


def test_body_limit_declared_and_actual(client):
    payload = b"x" * (65 * 1024)
    actual = client.post("/api/memos", headers={**auth(client), "Content-Type": "application/json"}, content=payload)
    assert actual.status_code == 413
    assert actual.json()["error"]["code"] == "TOO_LARGE"


def test_validation_and_json_errors(client):
    malformed = client.post("/api/memos", headers={**auth(client), "Content-Type": "application/json"}, content=b"{")
    assert malformed.status_code == 400
    too_long = client.post("/api/memos", headers=auth(client), json={"type": "todo", "title": "x" * 201, "body": ""})
    assert too_long.status_code == 422

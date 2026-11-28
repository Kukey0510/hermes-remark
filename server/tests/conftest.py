import json
import os
import tempfile
from pathlib import Path

import pytest
from fastapi.testclient import TestClient


# app.main performs the required startup self-check at import time. Give that
# module-level ASGI instance isolated test paths before test modules import it.
_bootstrap = Path(tempfile.mkdtemp(prefix="hermes-remark-tests-"))
(_bootstrap / "tokens.json").write_text(json.dumps({"admin": "bootstrap-admin", "app": "bootstrap-app"}), encoding="utf-8")
os.environ.setdefault("REMARK_DB", str(_bootstrap / "remark.db"))
os.environ.setdefault("REMARK_TOKENS", str(_bootstrap / "tokens.json"))
os.environ.setdefault("REMARK_LOG_DIR", str(_bootstrap / "logs"))


# 必须放在 conftest.py：pytest 只在 conftest 与测试模块自身的命名空间里找 fixture，
# 定义在 test_api.py 里的 fixture 对 test_limits.py 不可见（会让整文件报 fixture not found）。
@pytest.fixture
def client(tmp_path, monkeypatch):
    from app.main import create_app

    tokens = {"admin": "a" * 64, "app": "b" * 64}
    token_file = tmp_path / "tokens.json"
    token_file.write_text(json.dumps(tokens), encoding="utf-8")
    monkeypatch.setenv("REMARK_DB", str(tmp_path / "remark.db"))
    monkeypatch.setenv("REMARK_TOKENS", str(token_file))
    monkeypatch.setenv("REMARK_LOG_DIR", str(tmp_path / "logs"))
    with TestClient(create_app()) as test_client:
        setattr(test_client, "tokens", tokens)
        yield test_client

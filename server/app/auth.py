import json
import secrets
import time
from collections import defaultdict, deque
from pathlib import Path
from threading import Lock


class Authenticator:
    def __init__(self, tokens_path: str):
        raw = json.loads(Path(tokens_path).read_text(encoding="utf-8"))
        if set(raw) != {"admin", "app"} or not all(isinstance(v, str) and v for v in raw.values()):
            raise RuntimeError("tokens.json must contain non-empty admin and app tokens")
        self.tokens = raw
        self.failures = defaultdict(deque)
        self.blocked = {}
        self.lock = Lock()

    def authenticate(self, header: str | None, ip: str) -> tuple[str | None, str, int | None]:
        now = time.monotonic()
        with self.lock:
            until = self.blocked.get(ip, 0)
            if until > now:
                return None, "blocked", max(1, int(until - now + 0.999))
        candidate = header[7:] if header and header.startswith("Bearer ") else ""
        for scope, token in self.tokens.items():
            if secrets.compare_digest(candidate, token):
                return scope, token[:6], None
        with self.lock:
            q = self.failures[ip]
            while q and q[0] <= now - 60:
                q.popleft()
            q.append(now)
            if len(q) >= 5:
                self.blocked[ip] = now + 600
                return None, "blocked", 600
        return None, candidate[:6], None

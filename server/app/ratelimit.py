import time
from collections import defaultdict, deque
from threading import Lock


class WindowLimiter:
    def __init__(self, limit: int = 60, window: int = 60):
        self.limit, self.window = limit, window
        self.events = defaultdict(deque)
        self.lock = Lock()

    def check(self, key: str) -> int | None:
        now = time.monotonic()
        with self.lock:
            q = self.events[key]
            while q and q[0] <= now - self.window:
                q.popleft()
            if len(q) >= self.limit:
                return max(1, int(self.window - (now - q[0]) + 0.999))
            q.append(now)
        return None

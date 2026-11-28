import sqlite3
from contextlib import contextmanager
from pathlib import Path


SCHEMA = """
CREATE TABLE IF NOT EXISTS memos (
 id TEXT PRIMARY KEY, type TEXT NOT NULL CHECK(type IN ('todo','note')),
 title TEXT NOT NULL, body TEXT NOT NULL, due_at INTEGER, done INTEGER NOT NULL,
 pinned INTEGER NOT NULL, created_at INTEGER NOT NULL, updated_at INTEGER NOT NULL,
 deleted_at INTEGER, rev INTEGER NOT NULL UNIQUE
);
CREATE INDEX IF NOT EXISTS memos_rev ON memos(rev);
"""


class Database:
    def __init__(self, path: str):
        self.path = path

    def initialize(self) -> None:
        Path(self.path).parent.mkdir(parents=True, exist_ok=True)
        with self.connect() as conn:
            conn.executescript(SCHEMA)

    @contextmanager
    def connect(self):
        conn = sqlite3.connect(self.path, timeout=10)
        conn.row_factory = sqlite3.Row
        conn.execute("PRAGMA journal_mode=WAL")
        conn.execute("PRAGMA foreign_keys=ON")
        try:
            yield conn
            conn.commit()
        except Exception:
            conn.rollback()
            raise
        finally:
            conn.close()

    @staticmethod
    def next_rev(conn: sqlite3.Connection) -> int:
        row = conn.execute("SELECT COALESCE(MAX(rev), 0) + 1 AS rev FROM memos").fetchone()
        return int(row["rev"])

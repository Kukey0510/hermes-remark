import argparse
import time

from .config import get_settings
from .db import Database


def cleanup(now_ms: int | None = None) -> int:
    db = Database(get_settings().db_path)
    db.initialize()
    cutoff = (now_ms if now_ms is not None else int(time.time() * 1000)) - 30 * 24 * 60 * 60 * 1000
    with db.connect() as conn:
        cursor = conn.execute("DELETE FROM memos WHERE deleted_at IS NOT NULL AND deleted_at < ?", (cutoff,))
        return cursor.rowcount


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description="Purge memos soft-deleted over 30 days ago")
    parser.add_argument("--now", nargs="?", const=int(time.time() * 1000), type=int, help="use current time, or an optional Unix-ms value")
    args = parser.parse_args()
    print(f"deleted {cleanup(args.now)} memo(s)")

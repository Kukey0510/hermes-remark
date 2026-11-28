import json
import logging
from logging.handlers import RotatingFileHandler
from pathlib import Path


def setup_logging(log_dir: str) -> logging.Logger:
    Path(log_dir).mkdir(parents=True, exist_ok=True)
    logger = logging.getLogger("hermes_remark.access")
    logger.setLevel(logging.INFO)
    logger.handlers.clear()
    handler = RotatingFileHandler(Path(log_dir) / "access.jsonl", maxBytes=10 * 1024 * 1024, backupCount=5, encoding="utf-8")
    handler.setFormatter(logging.Formatter("%(message)s"))
    logger.addHandler(handler)
    logger.propagate = False
    return logger


def log_line(logger: logging.Logger, **values) -> None:
    logger.info(json.dumps(values, ensure_ascii=False, separators=(",", ":")))

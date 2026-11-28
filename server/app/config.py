import os
from dataclasses import dataclass


@dataclass(frozen=True)
class Settings:
    db_path: str
    tokens_path: str
    log_dir: str
    port: int
    tls_cert: str | None
    tls_key: str | None


def get_settings() -> Settings:
    return Settings(
        db_path=os.environ.get("REMARK_DB", "remark.db"),
        tokens_path=os.environ.get("REMARK_TOKENS", "tokens.json"),
        log_dir=os.environ.get("REMARK_LOG_DIR", "logs"),
        port=int(os.environ.get("REMARK_PORT", "9443")),
        tls_cert=os.environ.get("REMARK_TLS_CERT"),
        tls_key=os.environ.get("REMARK_TLS_KEY"),
    )

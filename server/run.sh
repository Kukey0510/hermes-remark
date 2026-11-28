#!/bin/sh
set -eu

: "${REMARK_DB:=remark.db}"
: "${REMARK_TOKENS:=tokens.json}"
: "${REMARK_LOG_DIR:=logs}"
: "${REMARK_PORT:=9443}"
export REMARK_DB REMARK_TOKENS REMARK_LOG_DIR REMARK_PORT

set -- app.main:app --host 0.0.0.0 --port "$REMARK_PORT" --workers 1 \
  --limit-concurrency 50 --timeout-keep-alive 15
if [ -n "${REMARK_TLS_CERT:-}" ] || [ -n "${REMARK_TLS_KEY:-}" ]; then
  [ -n "${REMARK_TLS_CERT:-}" ] && [ -n "${REMARK_TLS_KEY:-}" ] || {
    echo "REMARK_TLS_CERT and REMARK_TLS_KEY must be set together" >&2
    exit 2
  }
  set -- "$@" --ssl-certfile "$REMARK_TLS_CERT" --ssl-keyfile "$REMARK_TLS_KEY"
fi
exec uvicorn "$@"

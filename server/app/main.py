import time

from fastapi import FastAPI, Request
from fastapi.exceptions import RequestValidationError
from fastapi.responses import JSONResponse
from starlette.exceptions import HTTPException

from .auth import Authenticator
from .config import get_settings
from .db import Database
from .logging_setup import log_line, setup_logging
from .ratelimit import WindowLimiter
from .routes_memos import router

MAX_BODY = 64 * 1024


def error(status: int, code: str, message: str, retry: int | None = None):
    headers = {"Retry-After": str(retry)} if retry is not None else None
    return JSONResponse({"ok": False, "error": {"code": code, "message": message}}, status_code=status, headers=headers)


def create_app() -> FastAPI:
    settings = get_settings()
    app = FastAPI(docs_url=None, redoc_url=None, openapi_url=None)
    app.state.db = Database(settings.db_path)
    app.state.db.initialize()
    app.state.auth = Authenticator(settings.tokens_path)
    app.state.ip_limiter = WindowLimiter()
    app.state.token_limiter = WindowLimiter()
    app.state.logger = setup_logging(settings.log_dir)

    @app.middleware("http")
    async def security_chain(request: Request, call_next):
        started = time.monotonic()
        token_prefix = ""
        response = None
        try:
            # 1. BodyLimit: reject declared size before reading, then enforce bytes read.
            raw_length = request.headers.get("content-length")
            if raw_length:
                try:
                    if int(raw_length) > MAX_BODY:
                        response = error(413, "TOO_LARGE", "request body exceeds 64KB")
                except ValueError:
                    response = error(400, "BAD_REQUEST", "invalid Content-Length")
            if response is None:
                body = await request.body()
                if len(body) > MAX_BODY:
                    response = error(413, "TOO_LARGE", "request body exceeds 64KB")
            ip = request.client.host if request.client else "unknown"
            auth_header = request.headers.get("authorization")
            # Health is the sole public endpoint; all other paths follow IP -> auth -> token.
            if response is None and request.url.path != "/api/health":
                # 2. IPRateLimit applies to traffic not presenting a credential.
                if not auth_header:
                    if (retry := app.state.ip_limiter.check(ip)) is not None:
                        response = error(429, "RATE_LIMITED", "IP rate limit exceeded", retry)
                # 3. Auth, including failure lockout.
                if response is None:
                    scope, token_prefix, retry = app.state.auth.authenticate(auth_header, ip)
                    if scope is None:
                        response = error(403 if retry else 401, "FORBIDDEN" if retry else "UNAUTHORIZED", "authentication temporarily blocked" if retry else "invalid or missing token", retry)
                    else:
                        request.state.scope = scope
                        # 4. TokenRateLimit.
                        if (retry := app.state.token_limiter.check(token_prefix)) is not None:
                            response = error(429, "RATE_LIMITED", "token rate limit exceeded", retry)
            if response is None:
                response = await call_next(request)
        except Exception:
            app.state.logger.exception("internal request error")
            response = error(500, "INTERNAL", "internal server error")
        log_line(app.state.logger, method=request.method, path=request.url.path, status=response.status_code, token=token_prefix, duration_ms=round((time.monotonic() - started) * 1000, 3))
        return response

    @app.exception_handler(HTTPException)
    async def http_error(_request, exc):
        if exc.status_code in (404, 405):
            return error(404, "NOT_FOUND", "path not found")
        return error(exc.status_code, "BAD_REQUEST", "request rejected")

    @app.exception_handler(RequestValidationError)
    async def validation_error(_request, _exc):
        return error(400, "BAD_REQUEST", "invalid field type")

    app.include_router(router)
    return app


app = create_app()

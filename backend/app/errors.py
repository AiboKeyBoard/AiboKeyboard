import logging
import traceback

from fastapi import FastAPI, Request
from fastapi.exceptions import RequestValidationError
from fastapi.responses import JSONResponse
from starlette.exceptions import HTTPException as StarletteHTTPException

logger = logging.getLogger("aibokey.errors")


class ApiError(Exception):
    def __init__(self, status_code: int, code: str, message: str, headers: dict[str, str] | None = None):
        super().__init__(code)
        self.status_code = status_code
        self.code = code
        self.message = message
        self.headers = headers


def request_id_of(request: Request) -> str:
    return getattr(request.state, "request_id", "unknown")


def error_response(
    status_code: int, code: str, message: str, request_id: str, headers: dict[str, str] | None = None
) -> JSONResponse:
    return JSONResponse(
        status_code=status_code,
        content={"error": {"code": code, "message": message, "request_id": request_id}},
        headers=headers,
    )


_HTTP_CODES = {
    404: ("NOT_FOUND", "The requested resource does not exist."),
    405: ("METHOD_NOT_ALLOWED", "This method is not allowed for the requested resource."),
    413: ("PAYLOAD_TOO_LARGE", "The request body is too large."),
}


def install_error_handlers(app: FastAPI) -> None:
    @app.exception_handler(ApiError)
    async def _api_error(request: Request, exc: ApiError) -> JSONResponse:
        return error_response(exc.status_code, exc.code, exc.message, request_id_of(request), exc.headers)

    @app.exception_handler(RequestValidationError)
    async def _validation_error(request: Request, exc: RequestValidationError) -> JSONResponse:
        # Never echo the offending input back: it may be the user's private message.
        fields = sorted({".".join(str(part) for part in err.get("loc", ()) if part != "body") for err in exc.errors()})
        detail = ", ".join(f for f in fields if f) or "request body"
        return error_response(422, "VALIDATION_ERROR", f"Invalid request field(s): {detail}.", request_id_of(request))

    @app.exception_handler(StarletteHTTPException)
    async def _http_error(request: Request, exc: StarletteHTTPException) -> JSONResponse:
        code, message = _HTTP_CODES.get(exc.status_code, ("HTTP_ERROR", "The request could not be processed."))
        return error_response(exc.status_code, code, message, request_id_of(request))

    @app.exception_handler(Exception)
    async def _unhandled(request: Request, exc: Exception) -> JSONResponse:
        # Log the type and stack frames only; exception messages can contain user text.
        frames = "".join(traceback.format_tb(exc.__traceback__))
        logger.error("unhandled_exception type=%s request_id=%s\n%s", type(exc).__name__, request_id_of(request), frames)
        return error_response(500, "INTERNAL_ERROR", "An unexpected error occurred.", request_id_of(request))

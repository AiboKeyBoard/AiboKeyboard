from typing import Annotated

from fastapi import APIRouter, Depends, Request, Response
from sqlalchemy.ext.asyncio import AsyncSession

from app.errors import ApiError, request_id_of
from app.schemas.translation import (
    DetectionRequest,
    DetectionResponse,
    ErrorResponse,
    HealthResponse,
    LanguagesResponse,
    ScreenTranslationRequest,
    ScreenTranslationResponse,
    TranslationRequest,
    TranslationResponse,
)
from app.security.auth import AuthContext, get_current_user, get_session
from app.security.rate_limit import enforce_rate_limit
from app.services.quota_service import QuotaService
from app.services.translation_service import TranslationService

_ERRORS = {
    status: {"model": ErrorResponse, "description": description}
    for status, description in {
        400: "Unsupported language or language pair",
        401: "Authentication required",
        402: "Quota exceeded",
        403: "Feature requires Plus",
        413: "Payload, text or segment limits exceeded",
        422: "Invalid request body, or the provider rejected the text",
        429: "Rate limit exceeded (see Retry-After)",
        502: "Provider returned an invalid response",
        503: "Provider unavailable or not configured",
        504: "Provider timed out",
    }.items()
}

api = APIRouter(prefix="/api/v1", tags=["translation"])
health = APIRouter(tags=["health"])


def _service(request: Request) -> TranslationService:
    return request.app.state.translation_service


def _quota(request: Request) -> QuotaService:
    return request.app.state.quota_service


@api.post("/translations", response_model=TranslationResponse, responses=_ERRORS, summary="Translate text")
async def create_translation(
    body: TranslationRequest,
    request: Request,
    auth: Annotated[AuthContext, Depends(get_current_user)],
    session: Annotated[AsyncSession, Depends(get_session)],
) -> TranslationResponse:
    request.state.auth_user_id = auth.user.id
    await enforce_rate_limit(request)
    quota = _quota(request)
    await quota.reserve(session, auth.user, "chat_translation")
    service = _service(request)
    try:
        return await service.translate(body, request_id_of(request))
    except ApiError as exc:
        if exc.status_code in {502, 503, 504}:
            await quota.refund(session, auth.user, "chat_translation")
        raise


@api.get(
    "/languages",
    response_model=LanguagesResponse,
    responses={503: _ERRORS[503]},
    summary="Languages and capabilities of the configured provider",
)
async def list_languages(request: Request, response: Response) -> LanguagesResponse:
    response.headers["Cache-Control"] = "public, max-age=3600"
    return _service(request).languages()


@api.post("/languages/detect", response_model=DetectionResponse, responses=_ERRORS, summary="Detect the language of text")
async def detect_language(
    body: DetectionRequest,
    request: Request,
    auth: Annotated[AuthContext, Depends(get_current_user)],
    session: Annotated[AsyncSession, Depends(get_session)],
) -> DetectionResponse:
    request.state.auth_user_id = auth.user.id
    await enforce_rate_limit(request)
    quota = _quota(request)
    await quota.reserve(session, auth.user, "chat_translation")
    service = _service(request)
    try:
        return await service.detect(body, request_id_of(request))
    except ApiError as exc:
        if exc.status_code in {502, 503, 504}:
            await quota.refund(session, auth.user, "chat_translation")
        raise


@api.post(
    "/screen-translations",
    response_model=ScreenTranslationResponse,
    responses=_ERRORS,
    summary="Translate OCR-extracted screen text segments",
)
async def create_screen_translation(
    body: ScreenTranslationRequest,
    request: Request,
    auth: Annotated[AuthContext, Depends(get_current_user)],
    session: Annotated[AsyncSession, Depends(get_session)],
) -> ScreenTranslationResponse:
    request.state.auth_user_id = auth.user.id
    service = _service(request)
    await enforce_rate_limit(request, cost=1 + service.unique_segment_count(body) // 10)
    quota = _quota(request)
    await quota.reserve(session, auth.user, "screen_translation")
    try:
        return await service.translate_screen(body, request_id_of(request))
    except ApiError as exc:
        if exc.status_code in {502, 503, 504}:
            await quota.refund(session, auth.user, "screen_translation")
        raise


@health.get("/health", response_model=HealthResponse, summary="Legacy health alias")
@health.get("/health/live", response_model=HealthResponse, summary="Liveness probe")
async def get_health_live(request: Request) -> HealthResponse:
    return HealthResponse(status="ok", translation_available=_service(request).available)


@health.get("/health/ready", response_model=HealthResponse, summary="Readiness probe")
async def get_health_ready(request: Request) -> HealthResponse:
    from app.db.session import check_db

    db_ok = await check_db(request.app.state.session_factory)
    available = _service(request).available and db_ok
    if not db_ok:
        raise ApiError(503, "NOT_READY", "Database is not ready.")
    return HealthResponse(status="ok", translation_available=available)

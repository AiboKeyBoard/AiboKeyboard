from typing import Annotated

from fastapi import APIRouter, Depends, Request
from sqlalchemy import select
from sqlalchemy.ext.asyncio import AsyncSession

from app.errors import request_id_of
from app.schemas.auth import (
    AuthTokensResponse,
    DeleteAccountResponse,
    GoogleAuthRequest,
    GoogleNonceResponse,
    MeResponse,
    QuotaBucket,
    RefreshRequest,
    SubscriptionInfo,
)
from app.schemas.translation import ErrorResponse
from app.security.auth import AuthContext, get_current_user, get_session
from app.security.rate_limit import enforce_rate_limit
from app.services.auth_service import AuthService
from app.services.quota_service import QuotaService

auth_api = APIRouter(prefix="/api/v1", tags=["auth"])

_AUTH_ERRORS = {
    401: {"model": ErrorResponse, "description": "Authentication failed"},
    429: {"model": ErrorResponse, "description": "Rate limited"},
    503: {"model": ErrorResponse, "description": "Auth not configured"},
}


def _auth_service(request: Request) -> AuthService:
    return request.app.state.auth_service


def _quota_service(request: Request) -> QuotaService:
    return request.app.state.quota_service


@auth_api.post("/auth/nonce", response_model=GoogleNonceResponse, responses={429: _AUTH_ERRORS[429]})
async def auth_nonce(request: Request) -> GoogleNonceResponse:
    await enforce_rate_limit(request)
    nonce, expires_in = _auth_service(request).issue_google_nonce()
    return GoogleNonceResponse(nonce=nonce, expires_in=expires_in)


@auth_api.post("/auth/google", response_model=AuthTokensResponse, responses=_AUTH_ERRORS)
async def auth_google(
    body: GoogleAuthRequest,
    request: Request,
    session: Annotated[AsyncSession, Depends(get_session)],
) -> AuthTokensResponse:
    await enforce_rate_limit(request, cost=2.0)
    service = _auth_service(request)
    claims = await service.verify_google_id_token(body.id_token)
    service.verify_google_nonce(body.nonce, claims)
    user = await service.upsert_google_user(session, claims)
    tokens = await service.issue_tokens(session, user)
    return AuthTokensResponse(**tokens)


@auth_api.post("/auth/refresh", response_model=AuthTokensResponse, responses=_AUTH_ERRORS)
async def auth_refresh(
    body: RefreshRequest,
    request: Request,
    session: Annotated[AsyncSession, Depends(get_session)],
) -> AuthTokensResponse:
    await enforce_rate_limit(request, cost=1.0)
    tokens = await _auth_service(request).refresh(session, body.refresh_token)
    return AuthTokensResponse(**tokens)


@auth_api.post("/auth/logout", status_code=204, responses=_AUTH_ERRORS)
async def auth_logout(
    body: RefreshRequest,
    request: Request,
    session: Annotated[AsyncSession, Depends(get_session)],
) -> None:
    await enforce_rate_limit(request)
    await _auth_service(request).logout(session, body.refresh_token)


@auth_api.get("/me", response_model=MeResponse, responses={401: _AUTH_ERRORS[401]})
async def get_me(
    request: Request,
    auth: Annotated[AuthContext, Depends(get_current_user)],
    session: Annotated[AsyncSession, Depends(get_session)],
) -> MeResponse:
    from app.db.models import Subscription

    quota = await _quota_service(request).snapshot(session, auth.user)
    sub = await session.scalar(
        select(Subscription)
        .where(Subscription.user_id == auth.user.id)
        .order_by(Subscription.updated_at.desc())
    )
    subscription = None
    if sub is not None:
        subscription = SubscriptionInfo(
            status=sub.status,
            product_id=sub.product_id,
            base_plan_id=sub.base_plan_id,
            current_period_end=sub.current_period_end.isoformat() if sub.current_period_end else None,
            auto_renewing=sub.auto_renewing,
        )
    return MeResponse(
        user_id=auth.user.id,
        email=auth.user.email,
        obfuscated_account_id=auth.user.obfuscated_account_id,
        plan=quota["plan"],  # type: ignore[arg-type]
        subscription=subscription,
        quota={
            "chat": QuotaBucket(**quota["chat"]),
            "screen": QuotaBucket(**quota["screen"]),
        },
    )


@auth_api.delete("/me", response_model=DeleteAccountResponse, responses={401: _AUTH_ERRORS[401]})
async def delete_me(
    request: Request,
    auth: Annotated[AuthContext, Depends(get_current_user)],
    session: Annotated[AsyncSession, Depends(get_session)],
) -> DeleteAccountResponse:
    # Re-load user in this session before delete.
    from app.db.models import User

    user = await session.scalar(select(User).where(User.id == auth.user.id))
    if user is not None:
        await _auth_service(request).delete_account(session, user)
    return DeleteAccountResponse(deleted=True)


# Silence unused import warning for request_id_of in this module (kept for consistency with other routes).
_ = request_id_of

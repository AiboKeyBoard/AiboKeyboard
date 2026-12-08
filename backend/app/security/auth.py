from __future__ import annotations

import uuid
from datetime import UTC, datetime, timedelta
from typing import Annotated

import jwt
from fastapi import Depends, Request
from sqlalchemy import select
from sqlalchemy.ext.asyncio import AsyncSession, async_sessionmaker

from app.config.settings import Settings
from app.db.models import User
from app.errors import ApiError

_LAST_SEEN_UPDATE_INTERVAL = timedelta(minutes=15)


class AuthContext:
    def __init__(self, user: User, access_jti: str):
        self.user = user
        self.access_jti = access_jti


def create_access_token(user: User, settings: Settings) -> str:
    now = datetime.now(UTC)
    payload = {
        "iss": settings.jwt_issuer,
        "aud": settings.jwt_audience,
        "sub": user.id,
        "jti": str(uuid.uuid4()),
        "iat": int(now.timestamp()),
        "exp": int((now + timedelta(minutes=settings.jwt_access_token_minutes)).timestamp()),
        "typ": "access",
    }
    return jwt.encode(payload, settings.jwt_secret_key.get_secret_value(), algorithm="HS256")


def decode_access_token(token: str, settings: Settings) -> dict:
    try:
        payload = jwt.decode(
            token,
            settings.jwt_secret_key.get_secret_value(),
            algorithms=["HS256"],
            issuer=settings.jwt_issuer,
            audience=settings.jwt_audience,
            options={"require": ["exp", "iat", "sub", "iss", "aud"]},
        )
    except jwt.PyJWTError as exc:
        raise ApiError(401, "UNAUTHENTICATED", "Sign in to continue.") from exc
    if payload.get("typ") != "access" or not payload.get("sub"):
        raise ApiError(401, "UNAUTHENTICATED", "Sign in to continue.")
    return payload


async def get_session(request: Request):
    factory: async_sessionmaker[AsyncSession] = request.app.state.session_factory
    async with factory() as session:
        yield session


async def get_current_user(
    request: Request,
    session: Annotated[AsyncSession, Depends(get_session)],
) -> AuthContext:
    header = request.headers.get("Authorization", "")
    if not header.startswith("Bearer "):
        raise ApiError(401, "UNAUTHENTICATED", "Sign in to continue.")
    token = header[7:].strip()
    if not token:
        raise ApiError(401, "UNAUTHENTICATED", "Sign in to continue.")
    settings: Settings = request.app.state.settings
    payload = decode_access_token(token, settings)
    user = await session.scalar(select(User).where(User.id == payload["sub"], User.deleted_at.is_(None)))
    if user is None:
        raise ApiError(401, "UNAUTHENTICATED", "Sign in to continue.")
    now = datetime.now(UTC)
    last_seen = user.last_seen_at
    if last_seen is not None and last_seen.tzinfo is None:
        last_seen = last_seen.replace(tzinfo=UTC)
    if last_seen is None or (now - last_seen) >= _LAST_SEEN_UPDATE_INTERVAL:
        user.last_seen_at = now
        await session.commit()
        await session.refresh(user)
    request.state.auth_user_id = user.id
    return AuthContext(user=user, access_jti=str(payload.get("jti", "")))

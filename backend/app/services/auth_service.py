from __future__ import annotations

import asyncio
import hmac
import secrets
import time
from datetime import UTC, datetime, timedelta

from google.auth.transport import requests as google_requests
from google.oauth2 import id_token
from sqlalchemy import select, update
from sqlalchemy.ext.asyncio import AsyncSession

from app.config.settings import Settings
from app.db.models import RefreshToken, User
from app.errors import ApiError
from app.security.auth import create_access_token
from app.security.crypto import hmac_sha256_hex, new_refresh_token, sha256_hex


def _invalid_google_token() -> ApiError:
    return ApiError(401, "INVALID_GOOGLE_TOKEN", "Google sign-in failed. Try again.")


class AuthService:
    def __init__(self, settings: Settings):
        self.settings = settings
        self._sqlite_refresh_lock = asyncio.Lock()

    # --- Google sign-in nonce -------------------------------------------------------------

    def _nonce_signature(self, body: str) -> str:
        return hmac_sha256_hex(f"google-nonce:{body}", self.settings.jwt_secret_key.get_secret_value())

    def issue_google_nonce(self) -> tuple[str, int]:
        """Short-lived signed nonce. The app passes it to Google, which echoes it in the ID token."""
        ttl = self.settings.google_nonce_ttl_seconds
        body = f"{int(time.time()) + ttl}.{secrets.token_urlsafe(16)}"
        return f"{body}.{self._nonce_signature(body)}", ttl

    def verify_google_nonce(self, nonce: str | None, claims: dict) -> None:
        """An ID token that carries a nonce is only accepted with the matching, unexpired server nonce."""
        token_nonce = claims.get("nonce")
        if not nonce and not token_nonce and self.settings.app_env != "production":
            return
        if not nonce or not token_nonce or not hmac.compare_digest(str(token_nonce), nonce):
            raise _invalid_google_token()
        parts = nonce.split(".")
        if len(parts) != 3 or not parts[0].isdigit():
            raise _invalid_google_token()
        if not hmac.compare_digest(self._nonce_signature(f"{parts[0]}.{parts[1]}"), parts[2]):
            raise _invalid_google_token()
        if int(parts[0]) < int(time.time()):
            raise _invalid_google_token()

    # --- Google ID token ------------------------------------------------------------------

    async def verify_google_id_token(self, token: str) -> dict:
        if self.settings.app_env == "test" and token.startswith("test."):
            # Deterministic test tokens: test.<sub>.<email>
            parts = token.split(".", 2)
            if len(parts) != 3 or not parts[1]:
                raise _invalid_google_token()
            return {"sub": parts[1], "email": parts[2], "email_verified": True}
        if not self.settings.google_web_client_id:
            raise ApiError(503, "AUTH_NOT_CONFIGURED", "Google sign-in is not configured.")
        try:
            claims = await asyncio.to_thread(
                id_token.verify_oauth2_token,
                token,
                google_requests.Request(),
                self.settings.google_web_client_id,
            )
        except ValueError as exc:
            raise _invalid_google_token() from exc
        if claims.get("email_verified") not in (True, "true"):
            raise _invalid_google_token()
        return claims

    async def upsert_google_user(self, session: AsyncSession, claims: dict) -> User:
        sub = str(claims.get("sub") or "")
        email = str(claims.get("email") or "")
        if not sub:
            raise _invalid_google_token()
        user = await session.scalar(select(User).where(User.google_sub == sub))
        now = datetime.now(UTC)
        if user is None:
            user = User(google_sub=sub, email=email, last_seen_at=now)
            session.add(user)
        else:
            if user.deleted_at is not None:
                user.deleted_at = None
            user.email = email or user.email
            user.last_seen_at = now
        await session.commit()
        await session.refresh(user)
        return user

    # --- Session tokens -------------------------------------------------------------------

    def _new_refresh_row(self, user_id: str) -> tuple[RefreshToken, str]:
        raw_refresh = new_refresh_token()
        row = RefreshToken(
            user_id=user_id,
            token_hash=sha256_hex(raw_refresh),
            expires_at=datetime.now(UTC) + timedelta(days=self.settings.refresh_token_days),
        )
        return row, raw_refresh

    def _token_response(self, user: User, raw_refresh: str) -> dict[str, str | int]:
        return {
            "access_token": create_access_token(user, self.settings),
            "refresh_token": raw_refresh,
            "token_type": "Bearer",
            "expires_in": self.settings.jwt_access_token_minutes * 60,
        }

    async def issue_tokens(self, session: AsyncSession, user: User) -> dict[str, str | int]:
        row, raw_refresh = self._new_refresh_row(user.id)
        session.add(row)
        await session.commit()
        return self._token_response(user, raw_refresh)

    async def _revoke_all(self, session: AsyncSession, user_id: str) -> None:
        await session.execute(
            update(RefreshToken)
            .where(RefreshToken.user_id == user_id, RefreshToken.revoked_at.is_(None))
            .values(revoked_at=datetime.now(UTC))
        )
        await session.commit()

    async def refresh(self, session: AsyncSession, raw_refresh: str) -> dict[str, str | int]:
        if self.settings.database_url.startswith("postgresql"):
            return await self._rotate(session, raw_refresh)
        # SQLite (local dev and tests) shares one connection between sessions, so there are no row locks
        # to rely on: serialize rotations in-process instead.
        async with self._sqlite_refresh_lock:
            return await self._rotate(session, raw_refresh)

    async def _rotate(self, session: AsyncSession, raw_refresh: str) -> dict[str, str | int]:
        token_hash = sha256_hex(raw_refresh)
        row = await session.scalar(select(RefreshToken).where(RefreshToken.token_hash == token_hash))
        if row is None:
            raise ApiError(401, "INVALID_REFRESH_TOKEN", "Session expired. Sign in again.")
        # Copy scalars now: ORM attributes must not be touched after a rollback in async code.
        row_id, user_id, expires = row.id, row.user_id, row.expires_at
        if row.revoked_at is not None or row.replaced_by_id is not None:
            # Reuse detection: revoke every session of this user.
            await self._revoke_all(session, user_id)
            raise ApiError(401, "REFRESH_TOKEN_REUSED", "Session revoked. Sign in again.")
        if expires.tzinfo is None:
            expires = expires.replace(tzinfo=UTC)
        if expires < datetime.now(UTC):
            raise ApiError(401, "INVALID_REFRESH_TOKEN", "Session expired. Sign in again.")

        user = await session.scalar(select(User).where(User.id == user_id, User.deleted_at.is_(None)))
        if user is None:
            raise ApiError(401, "INVALID_REFRESH_TOKEN", "Session expired. Sign in again.")

        # Atomic claim: of two concurrent requests with the same token only one matches this UPDATE.
        # The claim and the replacement token are committed together.
        claimed = await session.execute(
            update(RefreshToken)
            .where(RefreshToken.id == row_id, RefreshToken.revoked_at.is_(None))
            .values(revoked_at=datetime.now(UTC))
            .execution_options(synchronize_session=False)
        )
        if claimed.rowcount != 1:
            await session.rollback()
            await self._revoke_all(session, user_id)
            raise ApiError(401, "REFRESH_TOKEN_REUSED", "Session revoked. Sign in again.")

        new_row, new_raw = self._new_refresh_row(user_id)
        session.add(new_row)
        await session.flush()
        await session.execute(
            update(RefreshToken)
            .where(RefreshToken.id == row_id)
            .values(replaced_by_id=new_row.id)
            .execution_options(synchronize_session=False)
        )
        await session.commit()
        return self._token_response(user, new_raw)

    async def logout(self, session: AsyncSession, raw_refresh: str) -> None:
        token_hash = sha256_hex(raw_refresh)
        row = await session.scalar(select(RefreshToken).where(RefreshToken.token_hash == token_hash))
        if row is None:
            return
        row.revoked_at = datetime.now(UTC)
        await session.commit()

    async def delete_account(self, session: AsyncSession, user: User) -> None:
        await session.delete(user)
        await session.commit()

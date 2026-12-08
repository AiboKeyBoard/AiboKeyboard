from __future__ import annotations

import asyncio
import logging
from datetime import UTC, datetime, timedelta
from typing import Literal

import httpx
from google.auth.exceptions import GoogleAuthError
from sqlalchemy import select, text
from sqlalchemy.ext.asyncio import AsyncSession

from app.config.settings import Settings
from app.db.models import QuotaLedger, Subscription, User
from app.errors import ApiError
from app.security.crypto import hmac_sha256_hex
from app.services.billing_service import BillingService, plan_for_subscription

logger = logging.getLogger("aibokey.quota")

Metric = Literal["chat_translation", "screen_translation"]

_RESYNC_RETRY_INTERVAL = timedelta(minutes=15)

_sqlite_quota_locks: dict[str, asyncio.Lock] = {}


class QuotaService:
    def __init__(self, settings: Settings, billing: BillingService | None = None):
        self.settings = settings
        self._billing = billing
        self._resync_attempts: dict[str, datetime] = {}

    def _subject_hash(self, google_sub: str) -> str:
        secret = self.settings.token_encryption_key.get_secret_value()
        return hmac_sha256_hex(f"quota-sub:{google_sub}", secret)

    async def effective_plan(self, session: AsyncSession, user: User, now: datetime | None = None) -> str:
        """Verifies cached user.plan against the latest subscription record if present."""
        plan = str(user.plan)
        if plan != "plus":
            return "free"
        sub = await session.scalar(
            select(Subscription)
            .where(Subscription.user_id == user.id)
            .order_by(Subscription.updated_at.desc())
        )
        if sub is None:
            return plan
        now = now or datetime.now(UTC)
        derived = plan_for_subscription(sub.status, sub.current_period_end, now=now)
        end = sub.current_period_end
        if end is not None and end.tzinfo is None:
            end = end.replace(tzinfo=UTC)
        if derived == "plus" and end is not None and end <= now:
            if not sub.auto_renewing:
                derived = "free"
            elif end + timedelta(hours=self.settings.subscription_stale_grace_hours) <= now:
                # The period ended and no renewal notification arrived: ask Google Play instead of trusting it.
                derived = await self._recheck_stale_subscription(session, sub, user, end, now)
        if derived != plan:
            user.plan = derived
            await session.commit()
        return derived

    async def _recheck_stale_subscription(
        self, session: AsyncSession, sub: Subscription, user: User, end: datetime, now: datetime
    ) -> str:
        sub_id = str(sub.id)
        last_attempt = self._resync_attempts.get(sub_id)
        if self._billing is not None and (last_attempt is None or now - last_attempt >= _RESYNC_RETRY_INTERVAL):
            if len(self._resync_attempts) > 10_000:
                self._resync_attempts.clear()
            self._resync_attempts[sub_id] = now
            try:
                return await self._billing.resync_subscription(session, sub, user)
            except (ApiError, httpx.HTTPError, GoogleAuthError, ValueError) as exc:
                # Raised before anything is written, so the session is still clean.
                logger.warning("subscription_resync_failed reason=%s", type(exc).__name__)
        # Google Play could not be reached: keep Plus for a bounded time, then fail closed.
        cutoff = end + timedelta(hours=self.settings.subscription_stale_cutoff_hours)
        return "plus" if cutoff > now else "free"

    async def prune_expired(self, session: AsyncSession, now: datetime | None = None) -> None:
        """Deletes ledger rows of finished quota periods so usage counters do not outlive their purpose."""
        now = now or datetime.now(UTC)
        await session.execute(
            text(
                """
                DELETE FROM quota_ledger
                WHERE (length(period_key) = 10 AND period_key < :day_cutoff)
                   OR (length(period_key) = 7 AND period_key < :month_cutoff)
                """
            ),
            {
                "day_cutoff": (now - timedelta(days=1)).strftime("%Y-%m-%d"),
                "month_cutoff": now.strftime("%Y-%m"),
            },
        )
        await session.commit()

    def limits_for(self, plan: str) -> dict[str, int | str]:
        if plan == "plus":
            return {
                "chat_translation": self.settings.plus_monthly_chat_quota,
                "screen_translation": self.settings.plus_monthly_screen_quota,
                "chat_period": "month",
                "screen_period": "month",
            }
        return {
            "chat_translation": self.settings.free_daily_chat_quota,
            "screen_translation": self.settings.free_monthly_screen_quota,
            "chat_period": "day",
            "screen_period": "month",
        }

    def period_key(self, plan: str, metric: Metric, now: datetime | None = None) -> str:
        now = now or datetime.now(UTC)
        limits = self.limits_for(plan)
        period = limits["chat_period"] if metric == "chat_translation" else limits["screen_period"]
        if period == "day":
            return now.strftime("%Y-%m-%d")
        return now.strftime("%Y-%m")

    def reset_at(self, plan: str, metric: Metric, now: datetime | None = None) -> datetime:
        now = now or datetime.now(UTC)
        limits = self.limits_for(plan)
        period = limits["chat_period"] if metric == "chat_translation" else limits["screen_period"]
        if period == "day":
            tomorrow = (now + timedelta(days=1)).date()
            return datetime(tomorrow.year, tomorrow.month, tomorrow.day, tzinfo=UTC)
        if now.month == 12:
            return datetime(now.year + 1, 1, 1, tzinfo=UTC)
        return datetime(now.year, now.month + 1, 1, tzinfo=UTC)

    async def snapshot(self, session: AsyncSession, user: User) -> dict:
        plan = await self.effective_plan(session, user)
        limits = self.limits_for(plan)
        subject_hash = self._subject_hash(str(user.google_sub))
        chat_key = self.period_key(plan, "chat_translation")
        screen_key = self.period_key(plan, "screen_translation")
        chat_used = await self._used(session, subject_hash, "chat_translation", chat_key)
        screen_used = await self._used(session, subject_hash, "screen_translation", screen_key)
        chat_limit = int(limits["chat_translation"])
        screen_limit = int(limits["screen_translation"])
        return {
            "plan": plan,
            "chat": {
                "limit": chat_limit,
                "used": chat_used,
                "remaining": max(0, chat_limit - chat_used),
                "period_key": chat_key,
                "resets_at": self.reset_at(plan, "chat_translation").isoformat(),
            },
            "screen": {
                "limit": screen_limit,
                "used": screen_used,
                "remaining": max(0, screen_limit - screen_used),
                "period_key": screen_key,
                "resets_at": self.reset_at(plan, "screen_translation").isoformat(),
            },
        }

    async def _used(self, session: AsyncSession, subject_hash: str, metric: Metric, period_key: str) -> int:
        row = await session.scalar(
            select(QuotaLedger).where(
                QuotaLedger.subject_hash == subject_hash,
                QuotaLedger.metric == metric,
                QuotaLedger.period_key == period_key,
            )
        )
        return row.used_count if row else 0

    def _quota_exceeded(self, plan: str, metric: Metric) -> ApiError:
        return ApiError(
            402,
            "QUOTA_EXCEEDED",
            "Translation quota exceeded. Upgrade to Plus or wait for reset.",
            headers={"X-Quota-Reset-At": self.reset_at(plan, metric).isoformat()},
        )

    async def reserve(self, session: AsyncSession, user: User, metric: Metric) -> None:
        # Copy scalars before any rollback; accessing ORM attrs after rollback can trigger sync IO.
        google_sub = str(user.google_sub)
        plan = await self.effective_plan(session, user)
        subject_hash = self._subject_hash(google_sub)
        limits = self.limits_for(plan)
        limit = int(limits[metric])
        if limit <= 0:
            raise ApiError(
                403,
                "FEATURE_REQUIRES_PLUS",
                "This feature requires AIbokey Plus.",
            )
        period_key = self.period_key(plan, metric)
        use_postgres = self.settings.database_url.startswith("postgresql")
        if use_postgres:
            result = await session.execute(
                text(
                    """
                    INSERT INTO quota_ledger (subject_hash, metric, period_key, used_count)
                    VALUES (:subject_hash, :metric, :period_key, 1)
                    ON CONFLICT (subject_hash, metric, period_key)
                    DO UPDATE SET used_count = quota_ledger.used_count + 1
                    WHERE quota_ledger.used_count < :limit
                    RETURNING used_count
                    """
                ),
                {"subject_hash": subject_hash, "metric": metric, "period_key": period_key, "limit": limit},
            )
            row = result.first()
            await session.commit()
            if row is None:
                raise self._quota_exceeded(plan, metric)
            return

        lock = _sqlite_quota_locks.setdefault(f"{subject_hash}:{metric}:{period_key}", asyncio.Lock())
        async with lock:
            existing = await session.scalar(
                select(QuotaLedger).where(
                    QuotaLedger.subject_hash == subject_hash,
                    QuotaLedger.metric == metric,
                    QuotaLedger.period_key == period_key,
                )
            )
            if existing is None:
                session.add(
                    QuotaLedger(subject_hash=subject_hash, metric=metric, period_key=period_key, used_count=1)
                )
                try:
                    await session.commit()
                except Exception:
                    await session.rollback()
                    existing = await session.scalar(
                        select(QuotaLedger).where(
                            QuotaLedger.subject_hash == subject_hash,
                            QuotaLedger.metric == metric,
                            QuotaLedger.period_key == period_key,
                        )
                    )
                    if existing is None or existing.used_count >= limit:
                        raise self._quota_exceeded(plan, metric)
                    existing.used_count += 1
                    await session.commit()
                return
            if existing.used_count >= limit:
                await session.rollback()
                raise self._quota_exceeded(plan, metric)
            existing.used_count += 1
            await session.commit()

    async def refund(self, session: AsyncSession, user: User, metric: Metric) -> None:
        plan = str(user.plan)
        subject_hash = self._subject_hash(str(user.google_sub))
        period_key = self.period_key(plan, metric)
        if self.settings.database_url.startswith("postgresql"):
            await session.execute(
                text(
                    """
                    UPDATE quota_ledger
                    SET used_count = GREATEST(0, used_count - 1)
                    WHERE subject_hash = :subject_hash AND metric = :metric AND period_key = :period_key
                    """
                ),
                {"subject_hash": subject_hash, "metric": metric, "period_key": period_key},
            )
            await session.commit()
            return
        row = await session.scalar(
            select(QuotaLedger).where(
                QuotaLedger.subject_hash == subject_hash,
                QuotaLedger.metric == metric,
                QuotaLedger.period_key == period_key,
            )
        )
        if row is not None and row.used_count > 0:
            row.used_count -= 1
            await session.commit()

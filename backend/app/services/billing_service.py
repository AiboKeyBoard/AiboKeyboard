from __future__ import annotations

import asyncio
import base64
import json
import logging
from datetime import UTC, datetime
from typing import Any
from urllib.parse import quote

import httpx
from google.auth.transport import requests as google_requests
from google.oauth2 import id_token, service_account
from sqlalchemy import select
from sqlalchemy.ext.asyncio import AsyncSession

from app.config.settings import Settings
from app.db.models import Subscription, User
from app.errors import ApiError
from app.security.crypto import decrypt_secret, encrypt_secret, sha256_hex

logger = logging.getLogger("aibokey.billing")

_ACTIVE_STATUSES = {"active", "grace_period"}


def plan_for_subscription(status: str, period_end: datetime | None, now: datetime | None = None) -> str:
    """Only active, grace_period, or unexpired canceled subscriptions grant Plus access."""
    now = now or datetime.now(UTC)
    if status in _ACTIVE_STATUSES:
        return "plus"
    if status == "canceled" and period_end is not None:
        end = period_end if period_end.tzinfo is not None else period_end.replace(tzinfo=UTC)
        if end > now:
            return "plus"
    return "free"


class BillingService:
    def __init__(self, settings: Settings):
        self.settings = settings

    def _package_name(self) -> str:
        return self.settings.google_play_package_name

    def _enc_key(self) -> str:
        return self.settings.token_encryption_key.get_secret_value()

    async def verify_and_link(
        self,
        session: AsyncSession,
        user: User,
        purchase_token: str,
        product_id: str,
        *,
        play_client: httpx.AsyncClient | None = None,
    ) -> Subscription:
        if product_id != self.settings.plus_product_id:
            raise ApiError(400, "INVALID_PRODUCT", "Unknown subscription product.")
        token_hash = sha256_hex(purchase_token)
        existing = await session.scalar(select(Subscription).where(Subscription.purchase_token_hash == token_hash))
        if existing is not None and existing.user_id != user.id:
            raise ApiError(409, "PURCHASE_ALREADY_LINKED", "This purchase is already linked to another account.")

        details = await self._fetch_subscription(purchase_token, play_client=play_client)
        package = details.get("packageName") or details.get("package_name")
        if package and package != self._package_name():
            raise ApiError(400, "INVALID_PURCHASE", "Purchase package does not match this app.")

        obfuscated = (
            (details.get("externalAccountIdentifiers") or {}).get("obfuscatedExternalAccountId")
            or details.get("obfuscatedExternalAccountId")
        )
        if obfuscated:
            if obfuscated != user.obfuscated_account_id:
                raise ApiError(400, "PURCHASE_ACCOUNT_MISMATCH", "This purchase belongs to a different account.")
        elif self.settings.require_purchase_account_binding and existing is None:
            # The app always starts the billing flow with setObfuscatedAccountId, so a new purchase without
            # it was not made for this signed-in account.
            raise ApiError(400, "PURCHASE_ACCOUNT_MISMATCH", "This purchase is not linked to your account.")

        status = self._map_status(details)
        period_end = self._period_end(details)
        base_plan = self._base_plan_id(details)
        acknowledged = bool(details.get("acknowledgementState") in (1, "ACKNOWLEDGEMENT_STATE_ACKNOWLEDGED", True))

        if existing is None:
            existing = Subscription(
                user_id=user.id,
                product_id=product_id,
                base_plan_id=base_plan,
                purchase_token_hash=token_hash,
                purchase_token_encrypted=encrypt_secret(purchase_token, self._enc_key()),
                status=status,
                current_period_end=period_end,
                auto_renewing=bool(details.get("autoRenewing") or details.get("autoRenewingEnabled")),
                acknowledged=acknowledged,
            )
            session.add(existing)
        else:
            existing.status = status
            existing.current_period_end = period_end
            existing.base_plan_id = base_plan
            existing.auto_renewing = bool(details.get("autoRenewing") or details.get("autoRenewingEnabled"))
            existing.acknowledged = acknowledged
            existing.purchase_token_encrypted = encrypt_secret(purchase_token, self._enc_key())

        user.plan = plan_for_subscription(status, period_end)

        await session.commit()
        await session.refresh(existing)

        if not existing.acknowledged:
            # Google refunds purchases that stay unacknowledged for 3 days, so only record success.
            # A failed attempt is retried the next time the app verifies or restores the purchase.
            if await self._acknowledge(purchase_token, product_id, play_client=play_client):
                existing.acknowledged = True
                await session.commit()

        return existing

    async def resync_subscription(
        self,
        session: AsyncSession,
        subscription: Subscription,
        user: User,
        *,
        play_client: httpx.AsyncClient | None = None,
    ) -> str:
        """Re-reads a linked subscription from Google Play (e.g. after a missed RTDN). Returns the plan."""
        purchase_token = self.decrypt_purchase_token(subscription.purchase_token_encrypted)
        if not purchase_token:
            raise ApiError(400, "INVALID_PURCHASE", "Stored purchase could not be read.")
        details = await self._fetch_subscription(purchase_token, subscription.product_id, play_client=play_client)
        status = self._map_status(details)
        period_end = self._period_end(details)
        subscription.status = status
        subscription.current_period_end = period_end
        subscription.auto_renewing = bool(details.get("autoRenewing") or details.get("autoRenewingEnabled"))
        plan = plan_for_subscription(status, period_end)
        user.plan = plan
        await session.commit()
        return plan

    async def apply_rtdn(
        self,
        session: AsyncSession,
        purchase_token: str,
        product_id: str | None = None,
        notification_type: int | None = None,
        *,
        play_client: httpx.AsyncClient | None = None,
    ) -> None:
        token_hash = sha256_hex(purchase_token)
        row = await session.scalar(select(Subscription).where(Subscription.purchase_token_hash == token_hash))
        details = await self._fetch_subscription(
            purchase_token,
            product_id or (row.product_id if row else None),
            play_client=play_client,
            notification_type=notification_type,
        )
        status = self._map_status(details)
        period_end = self._period_end(details)
        if row is None:
            # Notification for unknown token: ignore quietly after logging.
            logger.info("rtdn_unknown_token status=%s", status)
            return
        row.status = status
        row.current_period_end = period_end
        row.auto_renewing = bool(details.get("autoRenewing") or details.get("autoRenewingEnabled"))
        user = await session.scalar(select(User).where(User.id == row.user_id))
        if user is not None:
            user.plan = plan_for_subscription(status, period_end)
        await session.commit()

    async def verify_pubsub_oidc(self, authorization_header: str | None) -> None:
        if self.settings.app_env == "test":
            if authorization_header == "Bearer test-pubsub":
                return
            raise ApiError(401, "INVALID_PUBSUB_TOKEN", "Invalid Pub/Sub authentication.")
        audience = self.settings.pubsub_verification_audience.strip()
        expected_email = self.settings.pubsub_service_account_email.strip()
        if not audience or not expected_email:
            raise ApiError(503, "RTDN_NOT_CONFIGURED", "Pub/Sub webhook verification is not configured.")
        if not authorization_header or not authorization_header.startswith("Bearer "):
            raise ApiError(401, "INVALID_PUBSUB_TOKEN", "Invalid Pub/Sub authentication.")
        token = authorization_header[7:].strip()
        if not token:
            raise ApiError(401, "INVALID_PUBSUB_TOKEN", "Invalid Pub/Sub authentication.")
        try:
            claims = await asyncio.to_thread(
                id_token.verify_oauth2_token,
                token,
                google_requests.Request(),
                audience=audience,
            )
        except ValueError as exc:
            raise ApiError(401, "INVALID_PUBSUB_TOKEN", "Invalid Pub/Sub authentication.") from exc
        if claims.get("email") != expected_email or claims.get("email_verified") is not True:
            raise ApiError(401, "INVALID_PUBSUB_TOKEN", "Invalid Pub/Sub authentication.")

    def decode_pubsub_message(self, body: dict[str, Any]) -> dict[str, Any]:
        message = body.get("message") or {}
        data_b64 = message.get("data")
        if not data_b64:
            raise ApiError(400, "BAD_REQUEST", "Missing Pub/Sub message data.")
        try:
            raw = base64.b64decode(data_b64)
            return json.loads(raw.decode("utf-8"))
        except (ValueError, json.JSONDecodeError) as exc:
            raise ApiError(400, "BAD_REQUEST", "Invalid Pub/Sub message data.") from exc

    async def _fetch_subscription(
        self,
        purchase_token: str,
        product_id: str | None = None,
        notification_type: int | None = None,
        *,
        play_client: httpx.AsyncClient | None = None,
    ) -> dict[str, Any]:
        if self.settings.app_env == "test":
            # test tokens encode status: "active|grace_period|on_hold|canceled|canceled_past|expired|revoked"
            # Format: test:<status>:<obfuscated_account_id?>
            parts = purchase_token.split(":")
            status = parts[1] if len(parts) > 1 else "active"
            obfuscated = parts[2] if len(parts) > 2 else None
            # Google RTDN notificationType 13 = expired, 12 = revoked, 3 = canceled, 5 = on_hold
            if notification_type == 13:
                status = "expired"
            elif notification_type == 12:
                status = "revoked"
            elif notification_type == 3:
                status = "canceled"
            elif notification_type == 5:
                status = "on_hold"
            now = datetime.now(UTC)
            if status == "canceled_past":
                status = "canceled"
                expiry = now.replace(year=now.year - 1)
            else:
                expiry = now.replace(year=now.year + 1)
            return {
                "packageName": self._package_name(),
                "subscriptionState": f"SUBSCRIPTION_STATE_{status.upper()}",
                "acknowledgementState": "ACKNOWLEDGEMENT_STATE_PENDING",
                "autoRenewing": status in _ACTIVE_STATUSES,
                "lineItems": [
                    {
                        "productId": product_id or self.settings.plus_product_id,
                        "expiryTime": expiry.isoformat().replace("+00:00", "Z"),
                        "offerDetails": {"basePlanId": "monthly"},
                    }
                ],
                "externalAccountIdentifiers": {"obfuscatedExternalAccountId": obfuscated} if obfuscated else {},
            }

        access_token = await self._google_access_token()
        pkg = quote(self._package_name(), safe="")
        tok = quote(purchase_token, safe="")
        url = (
            f"https://androidpublisher.googleapis.com/androidpublisher/v3/applications/"
            f"{pkg}/purchases/subscriptionsv2/tokens/{tok}"
        )
        client = play_client or httpx.AsyncClient(timeout=20.0)
        owns_client = play_client is None
        try:
            response = await client.get(url, headers={"Authorization": f"Bearer {access_token}"})
        finally:
            if owns_client:
                await client.aclose()
        if response.status_code >= 400:
            raise ApiError(400, "INVALID_PURCHASE", "Could not verify this purchase with Google Play.")
        return response.json()

    async def _acknowledge(
        self,
        purchase_token: str,
        product_id: str,
        *,
        play_client: httpx.AsyncClient | None = None,
    ) -> bool:
        if self.settings.app_env == "test":
            return True
        access_token = await self._google_access_token()
        pkg = quote(self._package_name(), safe="")
        prod = quote(product_id, safe="")
        tok = quote(purchase_token, safe="")
        url = (
            f"https://androidpublisher.googleapis.com/androidpublisher/v3/applications/"
            f"{pkg}/purchases/subscriptions/{prod}/tokens/{tok}:acknowledge"
        )
        client = play_client or httpx.AsyncClient(timeout=20.0)
        owns_client = play_client is None
        try:
            response = await client.post(url, headers={"Authorization": f"Bearer {access_token}"}, json={})
        except httpx.HTTPError:
            logger.warning("play_acknowledge_failed reason=network")
            return False
        finally:
            if owns_client:
                await client.aclose()
        if response.status_code >= 400:
            logger.warning("play_acknowledge_failed status=%s", response.status_code)
            return False
        return True

    async def _google_access_token(self) -> str:
        raw = self.settings.google_play_service_account_json
        if raw is None or not raw.get_secret_value():
            raise ApiError(503, "BILLING_NOT_CONFIGURED", "Google Play billing is not configured.")
        info = json.loads(raw.get_secret_value())
        credentials = service_account.Credentials.from_service_account_info(
            info,
            scopes=["https://www.googleapis.com/auth/androidpublisher"],
        )
        await asyncio.to_thread(credentials.refresh, google_requests.Request())
        return credentials.token

    def _map_status(self, details: dict[str, Any]) -> str:
        state = str(details.get("subscriptionState") or details.get("status") or "").lower()
        mapping = {
            "subscription_state_active": "active",
            "subscription_state_in_grace_period": "grace_period",
            "subscription_state_on_hold": "on_hold",
            "subscription_state_canceled": "canceled",
            "subscription_state_expired": "expired",
            "subscription_state_revoked": "revoked",
            "active": "active",
            "grace_period": "grace_period",
            "on_hold": "on_hold",
            "canceled": "canceled",
            "expired": "expired",
            "revoked": "revoked",
        }
        for key, value in mapping.items():
            if key in state:
                return value
        return "expired"

    def _period_end(self, details: dict[str, Any]) -> datetime | None:
        items = details.get("lineItems") or []
        if items:
            expiry = items[0].get("expiryTime")
            if expiry:
                return _parse_rfc3339(expiry)
        expiry = details.get("expiryTimeMillis")
        if expiry:
            return datetime.fromtimestamp(int(expiry) / 1000, tz=UTC)
        return None

    def _base_plan_id(self, details: dict[str, Any]) -> str:
        items = details.get("lineItems") or []
        if items:
            offer = items[0].get("offerDetails") or {}
            return str(offer.get("basePlanId") or "")
        return ""

    def decrypt_purchase_token(self, encrypted: str) -> str | None:
        return decrypt_secret(encrypted, self._enc_key())


def _parse_rfc3339(value: str) -> datetime:
    if value.endswith("Z"):
        value = value[:-1] + "+00:00"
    return datetime.fromisoformat(value).astimezone(UTC)

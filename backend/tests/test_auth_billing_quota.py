import asyncio
import base64
import json

import pytest

from tests.conftest import DEEPSEEK_URL, auth_headers, completion, sign_in, translation_content


def test_google_sign_in_issues_tokens(client):
    tokens = sign_in(client, sub="abc", email="a@example.com")
    assert tokens["token_type"] == "Bearer"
    assert tokens["access_token"]
    assert tokens["refresh_token"]
    assert tokens["expires_in"] > 0


def test_invalid_google_token_rejected(client):
    response = client.post("/api/v1/auth/google", json={"id_token": "not-a-test-token"})
    assert response.status_code == 401
    assert response.json()["error"]["code"] == "INVALID_GOOGLE_TOKEN"


def test_me_and_delete_account(client):
    headers = auth_headers(client, sub="del-me", email="del@example.com")
    me = client.get("/api/v1/me", headers=headers)
    assert me.status_code == 200
    body = me.json()
    assert body["email"] == "del@example.com"
    assert body["plan"] == "free"
    assert body["quota"]["chat"]["remaining"] == body["quota"]["chat"]["limit"]

    deleted = client.delete("/api/v1/me", headers=headers)
    assert deleted.status_code == 200
    assert deleted.json()["deleted"] is True
    assert client.get("/api/v1/me", headers=headers).status_code == 401


def test_refresh_rotation_and_reuse_detection(client):
    tokens = sign_in(client, sub="refresh-user", email="r@example.com")
    first = client.post("/api/v1/auth/refresh", json={"refresh_token": tokens["refresh_token"]})
    assert first.status_code == 200
    rotated = first.json()

    replay = client.post("/api/v1/auth/refresh", json={"refresh_token": tokens["refresh_token"]})
    assert replay.status_code == 401
    assert replay.json()["error"]["code"] == "REFRESH_TOKEN_REUSED"

    assert client.post("/api/v1/auth/refresh", json={"refresh_token": rotated["refresh_token"]}).status_code == 401


def test_quota_exceeded(client_factory, router):
    client = client_factory(free_daily_chat_quota=1)
    router.post(DEEPSEEK_URL).mock(return_value=completion(translation_content("Hello")))
    headers = auth_headers(client)
    body = {"text": "hi", "source_language": "en", "target_language": "ja"}

    assert client.post("/api/v1/translations", json=body, headers=headers).status_code == 200
    exceeded = client.post("/api/v1/translations", json=body, headers=headers)
    assert exceeded.status_code == 402
    assert exceeded.json()["error"]["code"] == "QUOTA_EXCEEDED"


def test_provider_failure_refunds_quota(client_factory, router):
    client = client_factory(free_daily_chat_quota=1, provider_max_retries=0)
    router.post(DEEPSEEK_URL).mock(return_value=completion(None, status=503))
    headers = auth_headers(client)
    body = {"text": "hi", "source_language": "en", "target_language": "ja"}

    assert client.post("/api/v1/translations", json=body, headers=headers).status_code == 503
    me = client.get("/api/v1/me", headers=headers).json()
    assert me["quota"]["chat"]["used"] == 0


def test_screen_requires_plus_when_free_screen_quota_zero(client_factory, router):
    client = client_factory(free_monthly_screen_quota=0)
    router.post(DEEPSEEK_URL).mock(return_value=completion(translation_content("Hello")))
    headers = auth_headers(client)

    response = client.post(
        "/api/v1/screen-translations",
        json={"segments": [{"id": "s1", "text": "hi"}], "source_language": "en", "target_language": "ja"},
        headers=headers,
    )
    assert response.status_code == 403
    assert response.json()["error"]["code"] == "FEATURE_REQUIRES_PLUS"


def test_google_play_verify_links_subscription(client):
    headers = auth_headers(client, sub="plus-user", email="plus@example.com")
    me = client.get("/api/v1/me", headers=headers).json()
    account_id = me["obfuscated_account_id"]

    verified = client.post(
        "/api/v1/billing/google/verify",
        json={"purchase_token": f"test:active:{account_id}", "product_id": "aibokey_plus"},
        headers=headers,
    )
    assert verified.status_code == 200
    assert verified.json()["plan"] == "plus"


def test_purchase_token_cannot_be_shared(client):
    headers_a = auth_headers(client, sub="owner", email="a@example.com")
    account_a = client.get("/api/v1/me", headers=headers_a).json()["obfuscated_account_id"]
    token = f"test:active:{account_a}"
    assert client.post(
        "/api/v1/billing/google/verify",
        json={"purchase_token": token, "product_id": "aibokey_plus"},
        headers=headers_a,
    ).status_code == 200

    headers_b = auth_headers(client, sub="thief", email="b@example.com")
    shared = client.post(
        "/api/v1/billing/google/verify",
        json={"purchase_token": token, "product_id": "aibokey_plus"},
        headers=headers_b,
    )
    assert shared.status_code == 409
    assert shared.json()["error"]["code"] == "PURCHASE_ALREADY_LINKED"


def test_rtdn_expires_subscription(client):
    headers = auth_headers(client, sub="rtdn-user", email="rtdn@example.com")
    account_id = client.get("/api/v1/me", headers=headers).json()["obfuscated_account_id"]
    purchase_token = f"test:active:{account_id}"
    assert client.post(
        "/api/v1/billing/google/verify",
        json={"purchase_token": purchase_token, "product_id": "aibokey_plus"},
        headers=headers,
    ).json()["plan"] == "plus"

    body = {
        "message": {
            "data": base64.b64encode(
                json.dumps(
                    {
                        "subscriptionNotification": {
                            "purchaseToken": purchase_token,
                            "subscriptionId": "aibokey_plus",
                            "notificationType": 13,
                        }
                    }
                ).encode()
            ).decode()
        },
        "subscription": "projects/test/subscriptions/rtdn",
    }
    response = client.post(
        "/api/v1/billing/google/rtdn",
        json=body,
        headers={"Authorization": "Bearer test-pubsub"},
    )
    assert response.status_code == 204
    assert client.get("/api/v1/me", headers=headers).json()["plan"] == "free"


@pytest.mark.asyncio
async def test_concurrent_quota_reservations_do_not_exceed_limit(client_factory, router):
    client = client_factory(free_daily_chat_quota=5)
    router.post(DEEPSEEK_URL).mock(return_value=completion(translation_content("Hello")))
    headers = auth_headers(client)
    body = {"text": "hi", "source_language": "en", "target_language": "ja"}

    def one():
        return client.post("/api/v1/translations", json=body, headers=headers).status_code

    results = await asyncio.gather(*[asyncio.to_thread(one) for _ in range(12)])
    assert results.count(200) == 5
    assert results.count(402) == 7


def test_delete_and_resignup_does_not_reset_daily_quota(client_factory, router):
    client = client_factory(free_daily_chat_quota=1)
    router.post(DEEPSEEK_URL).mock(return_value=completion(translation_content("Hello")))
    body = {"text": "hi", "source_language": "en", "target_language": "ja"}

    headers1 = auth_headers(client, sub="abuser-sub", email="abuser@example.com")
    assert client.post("/api/v1/translations", json=body, headers=headers1).status_code == 200
    assert client.post("/api/v1/translations", json=body, headers=headers1).status_code == 402

    # Delete account and sign in again with the same Google sub
    assert client.delete("/api/v1/me", headers=headers1).status_code == 200
    headers2 = auth_headers(client, sub="abuser-sub", email="abuser@example.com")
    assert client.post("/api/v1/translations", json=body, headers=headers2).status_code == 402


def test_on_hold_and_past_canceled_subscriptions_do_not_grant_plus(client):
    headers_hold = auth_headers(client, sub="hold-user", email="hold@example.com")
    acc_hold = client.get("/api/v1/me", headers=headers_hold).json()["obfuscated_account_id"]
    res_hold = client.post(
        "/api/v1/billing/google/verify",
        json={"purchase_token": f"test:on_hold:{acc_hold}", "product_id": "aibokey_plus"},
        headers=headers_hold,
    )
    assert res_hold.status_code == 200
    assert res_hold.json()["plan"] == "free"

    headers_past = auth_headers(client, sub="past-user", email="past@example.com")
    acc_past = client.get("/api/v1/me", headers=headers_past).json()["obfuscated_account_id"]
    res_past = client.post(
        "/api/v1/billing/google/verify",
        json={"purchase_token": f"test:canceled_past:{acc_past}", "product_id": "aibokey_plus"},
        headers=headers_past,
    )
    assert res_past.status_code == 200
    assert res_past.json()["plan"] == "free"


def test_purchase_token_path_traversal_rejected(client):
    headers = auth_headers(client, sub="inject-user", email="inject@example.com")
    for bad in ("../../other/endpoint", "token?foo=bar", "token/slash", "tok..en12345"):
        res = client.post(
            "/api/v1/billing/google/verify",
            json={"purchase_token": bad, "product_id": "aibokey_plus"},
            headers=headers,
        )
        assert res.status_code == 422


def _run_db(client, fn):
    """Runs an async DB callback on the app's own event loop and session factory."""

    async def go():
        async with client.app.state.session_factory() as session:
            return await fn(session)

    return client.portal.call(go)


def _set_subscription_period_end(client, period_end):
    from sqlalchemy import select

    from app.db.models import Subscription

    async def update(session):
        sub = await session.scalar(select(Subscription))
        sub.current_period_end = period_end
        await session.commit()

    _run_db(client, update)


def _plus_user(client, sub: str) -> dict[str, str]:
    headers = auth_headers(client, sub=sub, email=f"{sub}@example.com")
    account_id = client.get("/api/v1/me", headers=headers).json()["obfuscated_account_id"]
    verified = client.post(
        "/api/v1/billing/google/verify",
        json={"purchase_token": f"test:active:{account_id}", "product_id": "aibokey_plus"},
        headers=headers,
    )
    assert verified.json()["plan"] == "plus"
    return headers


def test_purchase_without_account_binding_is_rejected(client_factory):
    client = client_factory()
    headers = auth_headers(client, sub="unbound", email="unbound@example.com")
    body = {"purchase_token": "test:active", "product_id": "aibokey_plus"}

    rejected = client.post("/api/v1/billing/google/verify", json=body, headers=headers)
    assert rejected.status_code == 400
    assert rejected.json()["error"]["code"] == "PURCHASE_ACCOUNT_MISMATCH"
    assert client.get("/api/v1/me", headers=headers).json()["plan"] == "free"

    relaxed = client_factory(require_purchase_account_binding=False)
    relaxed_headers = auth_headers(relaxed, sub="unbound", email="unbound@example.com")
    assert relaxed.post("/api/v1/billing/google/verify", json=body, headers=relaxed_headers).status_code == 200


def test_stale_active_subscription_is_rechecked_with_google_play(client):
    from datetime import UTC, datetime, timedelta

    headers = _plus_user(client, "stale-renewed")
    now = datetime.now(UTC)
    _set_subscription_period_end(client, now - timedelta(days=2))

    me = client.get("/api/v1/me", headers=headers).json()

    # The (test) Play API reports a renewed subscription, so Plus stays and the period is refreshed.
    assert me["plan"] == "plus"
    period_end = datetime.fromisoformat(me["subscription"]["current_period_end"])
    if period_end.tzinfo is None:
        period_end = period_end.replace(tzinfo=UTC)
    assert period_end > now


def test_stale_subscription_fails_closed_when_google_play_is_unreachable(client, monkeypatch):
    from datetime import UTC, datetime, timedelta

    from app.errors import ApiError

    headers = _plus_user(client, "stale-unreachable")

    async def unreachable(*args, **kwargs):
        raise ApiError(400, "INVALID_PURCHASE", "Could not verify this purchase with Google Play.")

    monkeypatch.setattr(client.app.state.billing_service, "_fetch_subscription", unreachable)
    now = datetime.now(UTC)

    # Shortly after the period ended: benefit of the doubt.
    _set_subscription_period_end(client, now - timedelta(days=2))
    assert client.get("/api/v1/me", headers=headers).json()["plan"] == "plus"

    # Past the hard cutoff with no confirmation from Google Play: no more Plus.
    _set_subscription_period_end(client, now - timedelta(days=5))
    assert client.get("/api/v1/me", headers=headers).json()["plan"] == "free"


def test_quota_ledger_prunes_finished_periods(client):
    from datetime import UTC, datetime, timedelta

    from sqlalchemy import select

    from app.db.models import QuotaLedger

    now = datetime.now(UTC)
    today = now.strftime("%Y-%m-%d")
    yesterday = (now - timedelta(days=1)).strftime("%Y-%m-%d")
    three_days_ago = (now - timedelta(days=3)).strftime("%Y-%m-%d")
    this_month = now.strftime("%Y-%m")
    last_month = (now.replace(day=1) - timedelta(days=1)).strftime("%Y-%m")

    async def scenario(session):
        for key in (three_days_ago, yesterday, today, last_month, this_month):
            session.add(QuotaLedger(subject_hash="h" * 64, metric="chat_translation", period_key=key, used_count=3))
        await session.commit()
        await client.app.state.quota_service.prune_expired(session, now)
        return set((await session.scalars(select(QuotaLedger.period_key))).all())

    assert _run_db(client, scenario) == {yesterday, today, this_month}


@pytest.mark.asyncio
async def test_concurrent_refresh_with_the_same_token_succeeds_at_most_once(client):
    tokens = sign_in(client, sub="racer", email="racer@example.com")

    def one():
        return client.post("/api/v1/auth/refresh", json={"refresh_token": tokens["refresh_token"]}).status_code

    results = await asyncio.gather(*[asyncio.to_thread(one) for _ in range(6)])
    assert results.count(200) == 1
    assert results.count(401) == 5


def test_access_token_requires_issuer_and_audience(client):
    import time

    import jwt

    headers = auth_headers(client, sub="jwt-user", email="jwt@example.com")
    user_id = client.get("/api/v1/me", headers=headers).json()["user_id"]
    secret = "test-jwt-secret-key-at-least-32-bytes-long"
    base = {"sub": user_id, "typ": "access", "iat": int(time.time()), "exp": int(time.time()) + 600}

    for extra in ({}, {"iss": "aibokey-api", "aud": "another-service"}, {"iss": "someone-else", "aud": "aibokey-app"}):
        forged = jwt.encode({**base, **extra}, secret, algorithm="HS256")
        assert client.get("/api/v1/me", headers={"Authorization": f"Bearer {forged}"}).status_code == 401

    valid = jwt.encode({**base, "iss": "aibokey-api", "aud": "aibokey-app"}, secret, algorithm="HS256")
    assert client.get("/api/v1/me", headers={"Authorization": f"Bearer {valid}"}).status_code == 200


def test_google_sign_in_nonce_is_enforced(client, monkeypatch):
    service = client.app.state.auth_service
    issued = client.post("/api/v1/auth/nonce")
    assert issued.status_code == 200
    nonce = issued.json()["nonce"]
    assert issued.json()["expires_in"] > 0

    token_nonce = {"value": nonce}

    async def fake_verify(token):
        return {"sub": "nonce-user", "email": "nonce@example.com", "email_verified": True, "nonce": token_nonce["value"]}

    monkeypatch.setattr(service, "verify_google_id_token", fake_verify)
    url = "/api/v1/auth/google"
    id_token = "google-id-token-placeholder"

    assert client.post(url, json={"id_token": id_token, "nonce": nonce}).status_code == 200
    # The ID token carries a nonce, so leaving it out or sending another one is a replay attempt.
    assert client.post(url, json={"id_token": id_token}).status_code == 401
    other = client.post("/api/v1/auth/nonce").json()["nonce"]
    assert client.post(url, json={"id_token": id_token, "nonce": other}).status_code == 401

    # A nonce the server did not sign, and one that expired.
    body = "9999999999.attacker-chosen-value"
    forged = f"{body}.{'0' * 64}"
    token_nonce["value"] = forged
    assert client.post(url, json={"id_token": id_token, "nonce": forged}).status_code == 401
    expired_body = "1000000000.abcdefghijklmnop"
    expired = f"{expired_body}.{service._nonce_signature(expired_body)}"
    token_nonce["value"] = expired
    assert client.post(url, json={"id_token": id_token, "nonce": expired}).status_code == 401


def test_google_sign_in_nonce_is_mandatory_in_production():
    from app.errors import ApiError
    from app.services.auth_service import AuthService
    from tests.conftest import make_settings

    service = AuthService(
        make_settings(
            app_env="production",
            database_url="postgresql+asyncpg://u:p@localhost/db?sslmode=require",
            jwt_secret_key="x" * 32,
            google_web_client_id="c.apps.googleusercontent.com",
        )
    )
    with pytest.raises(ApiError) as exc_info:
        service.verify_google_nonce(None, {"sub": "someone"})
    assert exc_info.value.code == "INVALID_GOOGLE_TOKEN"

    nonce, _ = service.issue_google_nonce()
    service.verify_google_nonce(nonce, {"sub": "someone", "nonce": nonce})


@pytest.mark.asyncio
async def test_failed_play_acknowledgement_is_not_recorded_as_success(monkeypatch):
    import httpx

    from app.services.billing_service import BillingService
    from tests.conftest import make_settings

    service = BillingService(make_settings(app_env="development"))

    async def fake_access_token():
        return "play-access-token"

    monkeypatch.setattr(service, "_google_access_token", fake_access_token)

    async def acknowledge(status: int) -> bool:
        transport = httpx.MockTransport(lambda request: httpx.Response(status, json={}))
        async with httpx.AsyncClient(transport=transport) as play:
            return await service._acknowledge("purchase-token", "aibokey_plus", play_client=play)

    assert await acknowledge(200) is True
    assert await acknowledge(500) is False


@pytest.mark.asyncio
async def test_pubsub_oidc_fails_closed_when_unconfigured():
    from app.errors import ApiError
    from app.services.billing_service import BillingService
    from tests.conftest import make_settings

    settings = make_settings(
        app_env="development",
        pubsub_verification_audience="",
        pubsub_service_account_email="",
    )
    service = BillingService(settings)
    with pytest.raises(ApiError) as exc_info:
        await service.verify_pubsub_oidc("Bearer some.jwt.token")
    assert exc_info.value.status_code == 503
    assert exc_info.value.code == "RTDN_NOT_CONFIGURED"

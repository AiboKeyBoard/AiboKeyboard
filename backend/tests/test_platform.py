import logging

import pytest
from pydantic import ValidationError

from app.main import create_app
from app.security.logging import redact
from app.security.rate_limit import TokenBucketRateLimiter, _bucket_address
from tests.conftest import DEEPSEEK_URL, auth_headers, completion, make_settings, translation_content


def test_health_is_minimal(client):
    response = client.get("/health/live")

    assert response.status_code == 200
    assert response.json() == {"status": "ok", "translation_available": True}
    assert "deepseek" not in response.text


def test_legacy_health_alias(client):
    assert client.get("/health").status_code == 200


def test_unknown_route_uses_error_envelope(client):
    response = client.get("/nope")

    assert response.status_code == 404
    error = response.json()["error"]
    assert error["code"] == "NOT_FOUND"
    assert error["request_id"] == response.headers["x-request-id"]


def test_method_not_allowed_envelope(client):
    assert client.get("/api/v1/translations").json()["error"]["code"] == "METHOD_NOT_ALLOWED"


def test_client_supplied_request_id_is_ignored(client):
    response = client.get("/health/live", headers={"x-request-id": "attacker-chosen"})

    assert response.headers["x-request-id"] != "attacker-chosen"


def test_openapi_documents_all_endpoints_and_schemas(client):
    spec = client.get("/openapi.json").json()

    for path in (
        "/api/v1/translations",
        "/api/v1/languages",
        "/api/v1/languages/detect",
        "/api/v1/screen-translations",
        "/api/v1/auth/google",
        "/api/v1/me",
        "/health/live",
        "/health/ready",
    ):
        assert path in spec["paths"]
    schemas = spec["components"]["schemas"]
    for name in ("TranslationRequest", "TranslationResponse", "ScreenTranslationRequest", "ErrorResponse", "DetectionResponse"):
        assert name in schemas
    assert "429" in spec["paths"]["/api/v1/translations"]["post"]["responses"]


def test_docs_disabled_in_production():
    settings = make_settings(
        app_env="production",
        database_url="postgresql+asyncpg://user:pass@localhost:5432/aibokey?sslmode=require",
        google_web_client_id="client.apps.googleusercontent.com",
        jwt_secret_key="x" * 32,
    )
    app = create_app(settings)
    assert app.docs_url is None


def test_rate_limit_returns_429_with_retry_after(client_factory, router):
    client = client_factory(rate_limit_per_minute=2)
    router.post(DEEPSEEK_URL).mock(return_value=completion(translation_content("Hello")))
    body = {"text": "hi", "source_language": "en", "target_language": "ja"}
    headers = auth_headers(client)

    assert client.post("/api/v1/translations", json=body, headers=headers).status_code == 200
    assert client.post("/api/v1/translations", json=body, headers=headers).status_code == 200
    response = client.post("/api/v1/translations", json=body, headers=headers)

    assert response.status_code == 429
    assert response.json()["error"]["code"] == "RATE_LIMITED"
    assert int(response.headers["retry-after"]) >= 1


def test_auth_endpoint_rate_limit_uses_proxy_ip(client_factory):
    client = client_factory(rate_limit_per_minute=1, trust_proxy_headers=True)

    first = client.post(
        "/api/v1/auth/google",
        json={"id_token": "test.user-a.a@example.com"},
        headers={"X-Forwarded-For": "1.1.1.1, 203.0.113.7"},
    )
    second = client.post(
        "/api/v1/auth/google",
        json={"id_token": "test.user-b.b@example.com"},
        headers={"X-Forwarded-For": "2.2.2.2, 203.0.113.7"},
    )

    assert first.status_code == 200
    assert second.status_code == 429


def test_forwarded_for_is_ignored_unless_trusted(client_factory):
    client = client_factory(rate_limit_per_minute=1)

    assert client.post(
        "/api/v1/auth/google",
        json={"id_token": "test.u1.a@example.com"},
        headers={"X-Forwarded-For": "1.1.1.1"},
    ).status_code == 200
    assert client.post(
        "/api/v1/auth/google",
        json={"id_token": "test.u2.b@example.com"},
        headers={"X-Forwarded-For": "2.2.2.2"},
    ).status_code == 429


def test_ipv6_addresses_in_one_subnet_share_a_rate_limit(client_factory):
    client = client_factory(rate_limit_per_minute=1, trust_proxy_headers=True)

    first = client.post(
        "/api/v1/auth/google",
        json={"id_token": "test.u1.a@example.com"},
        headers={"X-Forwarded-For": "2001:db8:1:2::1"},
    )
    same_subnet = client.post(
        "/api/v1/auth/google",
        json={"id_token": "test.u2.b@example.com"},
        headers={"X-Forwarded-For": "2001:db8:1:2:ffff::9"},
    )
    other_subnet = client.post(
        "/api/v1/auth/google",
        json={"id_token": "test.u3.c@example.com"},
        headers={"X-Forwarded-For": "2001:db8:1:3::1"},
    )

    assert first.status_code == 200
    assert same_subnet.status_code == 429
    assert other_subnet.status_code == 200


def test_rate_limit_bucket_addresses():
    assert _bucket_address("203.0.113.7") == "203.0.113.7"
    assert _bucket_address("::ffff:203.0.113.7") == "203.0.113.7"
    assert _bucket_address("2001:db8:1:2:aaaa:bbbb:cccc:dddd") == "2001:db8:1:2::/64"
    assert _bucket_address("testclient") == "testclient"


def test_private_responses_are_not_cacheable_or_sniffable(client, router):
    router.post(DEEPSEEK_URL).mock(return_value=completion(translation_content("Hello")))
    headers = auth_headers(client)

    translated = client.post(
        "/api/v1/translations",
        json={"text": "hi", "source_language": "en", "target_language": "ja"},
        headers=headers,
    )
    rejected = client.post("/api/v1/translations", json={"text": "hi"}, headers=headers)
    languages = client.get("/api/v1/languages")

    for response in (translated, rejected):
        assert response.headers["cache-control"] == "no-store"
        assert response.headers["x-content-type-options"] == "nosniff"
        assert response.headers["x-frame-options"] == "DENY"
        assert "strict-transport-security" in response.headers
    assert languages.headers["cache-control"] == "public, max-age=3600"
    assert languages.headers["x-content-type-options"] == "nosniff"


def test_oversized_body_rejection_carries_security_headers(client_factory):
    client = client_factory(max_body_bytes=1024)

    response = client.post("/api/v1/translations", content=b"x" * 2048, headers={"Content-Type": "application/json"})

    assert response.status_code == 413
    assert response.headers["cache-control"] == "no-store"
    assert response.headers["x-content-type-options"] == "nosniff"


def test_cors_allows_only_the_headers_the_api_uses(client_factory):
    client = client_factory(cors_allow_origins=["https://app.example"])
    preflight = {"Origin": "https://app.example", "Access-Control-Request-Method": "POST"}

    allowed = client.options(
        "/api/v1/translations",
        headers={**preflight, "Access-Control-Request-Headers": "content-type, authorization"},
    )
    disallowed = client.options(
        "/api/v1/translations",
        headers={**preflight, "Access-Control-Request-Headers": "x-aibokey-api-key"},
    )

    assert allowed.status_code == 200
    assert disallowed.status_code == 400


async def test_token_bucket_refills_over_time():
    now = [0.0]
    limiter = TokenBucketRateLimiter(per_minute=60, clock=lambda: now[0])

    for _ in range(60):
        assert await limiter.acquire("ip") is None
    wait = await limiter.acquire("ip")
    assert wait == pytest.approx(1.0)
    now[0] += 1.0
    assert await limiter.acquire("ip") is None
    assert await limiter.acquire("other-ip") is None


async def test_token_bucket_evicts_old_clients():
    now = [0.0]
    limiter = TokenBucketRateLimiter(per_minute=10, max_clients=4, clock=lambda: now[0])
    for i in range(6):
        now[0] += 1
        await limiter.acquire(f"ip{i}")
    assert len(limiter._buckets) <= 4


def test_request_text_never_reaches_logs(client, router, caplog):
    router.post(DEEPSEEK_URL).mock(return_value=completion(translation_content("Very private reply")))
    secret = "my bank PIN is 4821"
    headers = auth_headers(client)

    logger = logging.getLogger("aibokey")
    logger.addHandler(caplog.handler)
    try:
        with caplog.at_level(logging.DEBUG, logger="aibokey"):
            client.post(
                "/api/v1/translations",
                json={"text": secret, "source_language": "en", "target_language": "si"},
                headers=headers,
            )
    finally:
        logger.removeHandler(caplog.handler)

    assert caplog.records, "expected access/service log lines"
    assert secret not in caplog.text
    assert "Very private reply" not in caplog.text


def test_redaction_of_credentials():
    assert "sk-supersecret123" not in redact("key sk-supersecret123 used")
    assert redact("Authorization: Bearer abc.def-ghi") == "Authorization: Bearer [REDACTED]"
    assert "hunter2" not in redact('api_key="hunter2"')
    assert "[REDACTED]" in redact("eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiIxIn0.signature")


def test_mock_provider_forbidden_in_production():
    with pytest.raises(ValidationError):
        make_settings(
            app_env="production",
            translation_providers=["mock"],
            database_url="postgresql+asyncpg://u:p@localhost/db?sslmode=require",
            google_web_client_id="c.apps.googleusercontent.com",
            jwt_secret_key="x" * 32,
        )


def test_production_requires_secure_database_and_secrets():
    with pytest.raises(ValidationError):
        make_settings(app_env="production", database_url="sqlite+aiosqlite:///:memory:", jwt_secret_key="x" * 32)
    with pytest.raises(ValidationError):
        make_settings(
            app_env="production",
            database_url="postgresql+asyncpg://u:p@localhost/db?sslmode=require",
            jwt_secret_key="short",
            google_web_client_id="c.apps.googleusercontent.com",
        )
    with pytest.raises(ValidationError):
        make_settings(
            app_env="production",
            database_url="postgresql+asyncpg://u:p@localhost/db?sslmode=require",
            jwt_secret_key="x" * 32,
            token_encryption_key="dev-only-fernet-key-please-change!!",
            google_web_client_id="c.apps.googleusercontent.com",
        )


def test_provider_list_parses_csv(monkeypatch):
    monkeypatch.setenv("TRANSLATION_PROVIDERS", "Gemini, OpenRouter, deepseek")
    from app.config.settings import Settings

    assert Settings(_env_file=None).translation_providers == ["gemini", "openrouter", "deepseek"]

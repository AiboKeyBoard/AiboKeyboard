import json
from collections.abc import Iterator

import httpx
import pytest
import respx
from fastapi.testclient import TestClient

from app.config.settings import Settings
from app.main import create_app

GEMINI_URL = "https://gemini.test/v1beta/openai/chat/completions"
DEEPSEEK_URL = "https://deepseek.test/chat/completions"
OPENROUTER_URL = "https://openrouter.test/api/v1/chat/completions"


def make_settings(**overrides) -> Settings:
    values = dict(
        app_env="test",
        translation_providers=["deepseek"],
        gemini_api_key="test-gemini-key",
        gemini_base_url="https://gemini.test/v1beta/openai/",
        gemini_model="gemini-3.5-flash-lite",
        gemini_reasoning_effort="minimal",
        deepseek_api_key="test-deepseek-key",
        deepseek_base_url="https://deepseek.test",
        openrouter_api_key="test-openrouter-key",
        openrouter_base_url="https://openrouter.test/api/v1",
        openrouter_model="vendor/model",
        openrouter_app_url="https://aibokey.example",
        retry_base_delay_seconds=0,
        provider_max_retries=2,
        rate_limit_per_minute=1000,
        database_url="sqlite+aiosqlite:///:memory:",
        jwt_secret_key="test-jwt-secret-key-at-least-32-bytes-long",
        token_encryption_key="test-token-encryption-key-32-bytes!!",
        google_web_client_id="test-google-client.apps.googleusercontent.com",
        google_play_package_name="com.aibokey.keyboard",
        free_daily_chat_quota=100,
        free_monthly_screen_quota=50,
        plus_monthly_chat_quota=1000,
        plus_monthly_screen_quota=30,
    )
    values.update(overrides)
    return Settings(_env_file=None, **values)


def completion(content: str | dict | None, finish_reason: str = "stop", status: int = 200) -> httpx.Response:
    if isinstance(content, dict):
        content = json.dumps(content, ensure_ascii=False)
    return httpx.Response(
        status,
        json={
            "id": "gen-1",
            "object": "chat.completion",
            "choices": [{"index": 0, "finish_reason": finish_reason, "message": {"role": "assistant", "content": content}}],
        },
    )


def translation_content(text: str, detected: str | None = "si", uncertain: bool = False) -> dict:
    return {"translation": text, "detected_source_language": detected, "uncertain": uncertain}


def sign_in(client: TestClient, sub: str = "google-user-1", email: str = "user@example.com") -> dict:
    response = client.post("/api/v1/auth/google", json={"id_token": f"test.{sub}.{email}"})
    assert response.status_code == 200, response.text
    return response.json()


def auth_headers(client: TestClient, sub: str = "google-user-1", email: str = "user@example.com") -> dict[str, str]:
    tokens = sign_in(client, sub=sub, email=email)
    return {"Authorization": f"Bearer {tokens['access_token']}"}


@pytest.fixture
def router() -> Iterator[respx.MockRouter]:
    with respx.mock(assert_all_called=False, assert_all_mocked=True) as mock:
        yield mock


@pytest.fixture
def client_factory(router):
    clients: list[TestClient] = []

    def factory(**overrides) -> TestClient:
        client = TestClient(create_app(make_settings(**overrides)))
        client.__enter__()
        clients.append(client)
        return client

    yield factory
    for client in clients:
        client.__exit__(None, None, None)


@pytest.fixture
def client(client_factory) -> TestClient:
    return client_factory()


@pytest.fixture
def authed(client) -> tuple[TestClient, dict[str, str]]:
    return client, auth_headers(client)

"""Opt-in checks against a real provider. Never run in CI by default.

    RUN_LIVE_TESTS=1 DEEPSEEK_API_KEY=... pytest tests/test_live_provider.py -m live
"""

import os

import pytest
from fastapi.testclient import TestClient

from app.config.settings import Settings
from app.main import create_app

pytestmark = [
    pytest.mark.live,
    pytest.mark.skipif(os.environ.get("RUN_LIVE_TESTS") != "1", reason="set RUN_LIVE_TESTS=1 to call a real provider"),
]


@pytest.fixture(scope="module")
def live_client():
    settings = Settings()  # reads real credentials from the environment / .env
    assert "mock" not in settings.translation_providers, "live tests must not use the mock provider"
    with TestClient(create_app(settings)) as client:
        yield client


def test_live_sinhala_to_english(live_client):
    response = live_client.post(
        "/api/v1/translations",
        json={"text": "මම හෙට ඔයාව හමුවෙන්න එන්නම්.", "source_language": "si", "target_language": "en"},
    )
    assert response.status_code == 200, response.text
    text = response.json()["translated_text"].lower()
    assert "tomorrow" in text


def test_live_preserves_url_and_number(live_client):
    response = live_client.post(
        "/api/v1/translations",
        json={"text": "Meet me at 7:30, details: https://example.com/x", "source_language": "en", "target_language": "ja"},
    )
    assert response.status_code == 200, response.text
    out = response.json()["translated_text"]
    assert "https://example.com/x" in out
    assert "7:30" in out or "7時30分" in out


def test_live_detection(live_client):
    response = live_client.post("/api/v1/languages/detect", json={"text": "こんにちは、お元気ですか?"})
    assert response.status_code == 200, response.text
    assert response.json()["language"] == "ja"
    assert response.json()["confidence"] is None

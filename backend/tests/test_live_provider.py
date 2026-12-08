"""Opt-in checks against a real provider. Never run in CI by default.

    cd backend
    RUN_LIVE_TESTS=1 python -m pytest tests/test_live_provider.py -m live
"""

import os
from pathlib import Path

import pytest
from fastapi.testclient import TestClient

from app.config.settings import Settings
from app.main import create_app
from tests.conftest import auth_headers

pytestmark = [
    pytest.mark.live,
    pytest.mark.skipif(os.environ.get("RUN_LIVE_TESTS") != "1", reason="set RUN_LIVE_TESTS=1 to call a real provider"),
]


@pytest.fixture(scope="module")
def live_client():
    # Keep real provider settings, but use local test auth/DB so no production data is touched.
    backend_dir = Path(__file__).resolve().parents[1]
    settings = Settings(
        _env_file=(backend_dir.parent / ".env", backend_dir / ".env"),
        app_env="test",
        database_url="sqlite+aiosqlite:///:memory:",
        free_daily_chat_quota=100,
    )
    assert "mock" not in settings.translation_providers, "live tests must not use the mock provider"
    with TestClient(create_app(settings)) as client:
        client.headers.update(auth_headers(client))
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
    assert any(time in out for time in ("7:30", "7時30分", "7時半")), out


@pytest.mark.parametrize(
    "source,text,politeness,expected,unexpected",
    [
        ("en", "zapped out", None, ("පට්ට", "මහන්සි"), "වෙහෙසට පත්වී"),
        ("en", "zapped out", "polite", ("වෙහෙස",), "පට්ට"),
        ("auto", "lamo", None, ("පුක", "හිනා"), None),
        ("auto", "LMAO", "polite", ("හොඳටම", "හිනා"), "පුක"),
    ],
)
def test_live_sinhala_slang_register(live_client, source, text, politeness, expected, unexpected):
    body = {"text": text, "source_language": source, "target_language": "si", "mode": "natural"}
    if politeness is not None:
        body["politeness"] = politeness

    response = live_client.post("/api/v1/translations", json=body)

    assert response.status_code == 200, response.text
    result = response.json()
    assert result["detected_source_language"] == "en"
    out = result["translated_text"]
    assert all(token in out for token in expected), out
    assert unexpected is None or unexpected not in out
    assert text.casefold() not in out.casefold()


def test_live_sinhala_translates_laughter_from_context(live_client):
    response = live_client.post(
        "/api/v1/translations",
        json={"text": "I'm dead 💀 that was hilarious", "source_language": "en", "target_language": "si"},
    )
    assert response.status_code == 200, response.text
    out = response.json()["translated_text"]
    assert "💀" in out
    assert "හිනා" in out or "විහිළු" in out, out


def test_live_sinhala_preserves_lamo_as_a_name(live_client):
    response = live_client.post(
        "/api/v1/translations",
        json={"text": "I met Lamo yesterday.", "source_language": "en", "target_language": "si"},
    )
    assert response.status_code == 200, response.text
    out = response.json()["translated_text"]
    assert any(name in out for name in ("Lamo", "ලාමෝ", "ලැමෝ", "ලමෝ")), out
    assert "හිනා" not in out


def test_live_detection(live_client):
    response = live_client.post("/api/v1/languages/detect", json={"text": "こんにちは、お元気ですか?"})
    assert response.status_code == 200, response.text
    assert response.json()["language"] == "ja"
    assert response.json()["confidence"] is None

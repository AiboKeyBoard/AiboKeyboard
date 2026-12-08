"""Legacy BYOK headers must be ignored; they never select a caller-supplied provider."""

from tests.conftest import DEEPSEEK_URL, OPENROUTER_URL, auth_headers, completion, translation_content

BODY = {"text": "hi", "source_language": "en", "target_language": "ja"}


def test_unauthenticated_translation_is_rejected(client, router):
    router.post(DEEPSEEK_URL).mock(return_value=completion(translation_content("こんにちは", "en")))

    response = client.post("/api/v1/translations", json=BODY)

    assert response.status_code == 401
    assert response.json()["error"]["code"] == "UNAUTHENTICATED"


def test_legacy_byok_headers_do_not_override_server_provider(client, router):
    deepseek = router.post(DEEPSEEK_URL).mock(return_value=completion(translation_content("こんにちは", "en")))
    openrouter = router.post(OPENROUTER_URL).mock(return_value=completion(translation_content("こんにちは", "en")))
    headers = {
        **auth_headers(client),
        "X-AIbokey-Provider": "openrouter",
        "X-AIbokey-Api-Key": "or-user-key",
    }

    response = client.post("/api/v1/translations", json=BODY, headers=headers)

    assert response.status_code == 200
    assert response.json()["provider"] == "deepseek"
    assert deepseek.called
    assert not openrouter.called
    assert deepseek.calls.last.request.headers["authorization"] == "Bearer test-deepseek-key"


def test_partial_legacy_byok_headers_are_ignored(client, router):
    router.post(DEEPSEEK_URL).mock(return_value=completion(translation_content("こんにちは", "en")))
    base = auth_headers(client)

    for extra in (
        {"X-AIbokey-Provider": "deepseek"},
        {"X-AIbokey-Api-Key": "user-key-123"},
        {"X-AIbokey-Provider": "mock", "X-AIbokey-Api-Key": "x"},
    ):
        response = client.post("/api/v1/translations", json=BODY, headers={**base, **extra})
        assert response.status_code == 200
        assert response.json()["provider"] == "deepseek"


def test_legacy_user_key_never_appears_in_the_response(client, router):
    router.post(DEEPSEEK_URL).mock(return_value=completion(None, status=401))

    response = client.post(
        "/api/v1/translations",
        json=BODY,
        headers={
            **auth_headers(client),
            "X-AIbokey-Provider": "deepseek",
            "X-AIbokey-Api-Key": "very-secret-user-key",
        },
    )

    assert "very-secret-user-key" not in response.text
    assert "very-secret-user-key" not in str(response.headers)

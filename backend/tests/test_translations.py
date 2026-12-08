import json

import httpx
import pytest

from tests.conftest import DEEPSEEK_URL, GEMINI_URL, OPENROUTER_URL, auth_headers, completion, translation_content

SINHALA = "මම හෙට ඔයාව හමුවෙන්න එන්නම්."


def post(client, **body):
    payload = {"text": SINHALA, "source_language": "si", "target_language": "en", "mode": "natural"}
    payload.update(body)
    return client.post("/api/v1/translations", json=payload, headers=auth_headers(client))


def test_successful_translation_matches_contract(client, router):
    route = router.post(DEEPSEEK_URL).mock(return_value=completion(translation_content("I'll come to see you tomorrow.")))

    response = post(client)

    assert response.status_code == 200
    data = response.json()
    assert data["translated_text"] == "I'll come to see you tomorrow."
    assert data["source_language"] == "si"
    assert data["target_language"] == "en"
    assert data["mode"] == "natural"
    assert data["detected_source_language"] == "si"
    assert data["uncertain"] is False
    assert data["provider"] == "deepseek"
    assert len(data["request_id"]) == 32
    assert response.headers["x-request-id"] == data["request_id"]

    sent = route.calls.last.request
    assert sent.headers["authorization"] == "Bearer test-deepseek-key"
    body = json.loads(sent.content)
    assert body["model"] == "deepseek-flash"
    assert body["response_format"] == {"type": "json_object"}
    assert body["thinking"] == {"type": "disabled"}
    assert body["stream"] is False
    assert "json" in body["messages"][0]["content"].lower()
    assert json.loads(body["messages"][1]["content"]) == {"text": SINHALA}


def test_direct_mode_uses_direct_prompt_and_zero_temperature(client, router):
    route = router.post(DEEPSEEK_URL).mock(return_value=completion(translation_content("I tomorrow you meet will come.")))

    response = post(client, mode="direct")

    assert response.status_code == 200
    assert response.json()["mode"] == "direct"
    body = json.loads(route.calls.last.request.content)
    assert body["temperature"] == 0.0
    assert "Mode: DIRECT" in body["messages"][0]["content"]


def test_politeness_hint_is_forwarded(client, router):
    route = router.post(DEEPSEEK_URL).mock(return_value=completion(translation_content("明日伺います。", "en")))

    response = post(client, text="I'll visit tomorrow.", source_language="en", target_language="ja", politeness="polite")

    assert response.status_code == 200
    prompt = json.loads(route.calls.last.request.content)["messages"][0]["content"]
    assert "敬語" in prompt
    assert "English chat to Sinhala examples" not in prompt


@pytest.mark.parametrize(
    "source,text,politeness,expected,other_register",
    [
        ("en", "zapped out", None, "පට්ට මහන්සියෙන් ඉන්නේ", "මුළුමනින්ම වෙහෙසට පත්වී ඉන්නේ"),
        ("en", "zapped out", "polite", "මුළුමනින්ම වෙහෙසට පත්වී ඉන්නේ", "පට්ට මහන්සියෙන් ඉන්නේ"),
        ("auto", "lamo", None, "පුකෙනුත් හිනා යනවා", "හොඳටම හිනා යනවා"),
        ("auto", "LMAO", "polite", "හොඳටම හිනා යනවා", "පුකෙනුත් හිනා යනවා"),
    ],
)
def test_sinhala_slang_prompt_uses_requested_register(client, router, source, text, politeness, expected, other_register):
    route = router.post(DEEPSEEK_URL).mock(return_value=completion(translation_content(expected, "en")))
    register = {} if politeness is None else {"politeness": politeness}

    response = post(client, text=text, source_language=source, target_language="si", **register)

    assert response.status_code == 200
    assert response.json()["translated_text"] == expected
    assert response.json()["detected_source_language"] == "en"
    system, user = json.loads(route.calls.last.request.content)["messages"]
    assert "Mode: NATURAL" in system["content"]
    assert "texting abbreviations and obvious misspellings in context" in system["content"]
    assert expected in system["content"]
    assert other_register not in system["content"]
    assert json.loads(user["content"]) == {"text": text}
    assert route.call_count == 1


def test_auto_detection_reports_detected_language(client, router):
    router.post(DEEPSEEK_URL).mock(return_value=completion(translation_content("I'm coming tomorrow.", "si")))

    response = post(client, text="mama heta enawa", source_language="auto")

    assert response.status_code == 200
    assert response.json()["source_language"] == "auto"
    assert response.json()["detected_source_language"] == "si"


def test_unknown_detected_language_is_not_reported(client, router):
    router.post(DEEPSEEK_URL).mock(return_value=completion(translation_content("Hello", "xx")))

    response = post(client, source_language="auto")

    assert response.json()["detected_source_language"] is None


def test_unsupported_target_language(client, router):
    response = post(client, target_language="tlh")

    assert response.status_code == 400
    assert response.json()["error"]["code"] == "UNSUPPORTED_LANGUAGE"
    assert not router.calls


def test_same_source_and_target_is_rejected(client, router):
    response = post(client, source_language="en", target_language="en")

    assert response.status_code == 400
    assert response.json()["error"]["code"] == "UNSUPPORTED_LANGUAGE_PAIR"


def test_invalid_mode_and_missing_fields_are_validation_errors(client):
    assert post(client, mode="poetic").status_code == 422
    response = client.post("/api/v1/translations", json={"text": "hi"}, headers=auth_headers(client))
    assert response.status_code == 422
    assert response.json()["error"]["code"] == "VALIDATION_ERROR"


def test_validation_error_does_not_echo_user_text(client):
    secret = "my secret message 12345"
    response = post(client, text=secret, mode="bogus")

    assert response.status_code == 422
    assert secret not in response.text


def test_whitespace_only_text_is_rejected(client):
    assert post(client, text="   \n ").status_code == 422


def test_text_over_configured_limit(client_factory):
    client = client_factory(max_text_chars=10)

    response = post(client, text="x" * 11)

    assert response.status_code == 413
    assert response.json()["error"]["code"] == "TEXT_TOO_LONG"


def test_oversized_body_is_rejected_before_parsing(client_factory, router):
    client = client_factory(max_body_bytes=1024)

    response = post(client, text="a" * 5000)

    assert response.status_code == 413
    assert response.json()["error"]["code"] == "PAYLOAD_TOO_LARGE"
    assert not router.calls


def test_oversized_chunked_body_is_rejected(client_factory):
    client = client_factory(max_body_bytes=1024)

    def chunks():
        yield b'{"text": "'
        for _ in range(20):
            yield b"a" * 100
        yield b'", "target_language": "en"}'

    headers = {"content-type": "application/json", **auth_headers(client)}
    response = client.post("/api/v1/translations", content=chunks(), headers=headers)

    assert response.status_code == 413


def test_provider_timeout_retries_then_returns_504(client, router):
    route = router.post(DEEPSEEK_URL).mock(side_effect=httpx.ReadTimeout("slow"))

    response = post(client)

    assert response.status_code == 504
    assert response.json()["error"]["code"] == "PROVIDER_TIMEOUT"
    assert route.call_count == 3  # 1 attempt + 2 retries


def test_transient_server_error_is_retried(client, router):
    route = router.post(DEEPSEEK_URL).mock(
        side_effect=[httpx.Response(503), completion(translation_content("Hello"))]
    )

    response = post(client)

    assert response.status_code == 200
    assert route.call_count == 2


def test_rate_limited_provider_honours_retry_after(client, router):
    route = router.post(DEEPSEEK_URL).mock(
        side_effect=[httpx.Response(429, headers={"retry-after": "0"}), completion(translation_content("Hello"))]
    )

    assert post(client).status_code == 200
    assert route.call_count == 2


def test_provider_bad_request_is_not_retried(client, router):
    route = router.post(DEEPSEEK_URL).mock(return_value=httpx.Response(400, json={"error": {"message": "bad"}}))

    response = post(client)

    assert response.status_code == 422
    assert response.json()["error"]["code"] == "TRANSLATION_REJECTED"
    assert route.call_count == 1


def test_provider_auth_failure_maps_to_503_without_leaking_details(client, router):
    router.post(DEEPSEEK_URL).mock(return_value=httpx.Response(401, json={"error": {"message": "invalid key sk-abc"}}))

    response = post(client)

    assert response.status_code == 503
    assert response.json()["error"]["code"] == "PROVIDER_UNAVAILABLE"
    assert "sk-abc" not in response.text


def test_malformed_json_content_is_retried_then_502(client, router):
    route = router.post(DEEPSEEK_URL).mock(return_value=completion("not json at all"))

    response = post(client)

    assert response.status_code == 502
    assert response.json()["error"]["code"] == "PROVIDER_BAD_RESPONSE"
    assert route.call_count == 3


def test_empty_content_is_retried(client, router):
    route = router.post(DEEPSEEK_URL).mock(
        side_effect=[completion(""), completion(translation_content("Hello"))]
    )

    assert post(client).status_code == 200
    assert route.call_count == 2


def test_truncated_output_is_rejected(client, router):
    router.post(DEEPSEEK_URL).mock(return_value=completion('{"translation": "Hel', finish_reason="length"))

    assert post(client).status_code == 502


def test_content_filter_is_rejected_without_retry(client, router):
    route = router.post(DEEPSEEK_URL).mock(return_value=completion(None, finish_reason="content_filter"))

    response = post(client)

    assert response.status_code == 422
    assert route.call_count == 1


def test_code_fenced_json_is_accepted(client, router):
    fenced = "```json\n" + json.dumps(translation_content("Hello")) + "\n```"
    router.post(DEEPSEEK_URL).mock(return_value=completion(fenced))

    assert post(client).json()["translated_text"] == "Hello"


def test_runaway_output_is_rejected(client, router):
    router.post(DEEPSEEK_URL).mock(return_value=completion(translation_content("blah " * 500)))

    assert post(client, text="hi").status_code == 502


def test_dropped_url_marks_translation_uncertain(client, router):
    router.post(DEEPSEEK_URL).mock(return_value=completion(translation_content("See the link")))

    response = post(client, text="බලන්න https://example.com/a?b=1")

    assert response.status_code == 200
    assert response.json()["uncertain"] is True


def test_provider_uncertain_flag_is_passed_through(client, router):
    router.post(DEEPSEEK_URL).mock(return_value=completion(translation_content("Maybe tomorrow?", uncertain=True)))

    assert post(client, text="heta da?").json()["uncertain"] is True


def test_fallback_to_openrouter_when_deepseek_is_down(client_factory, router):
    client = client_factory(translation_providers=["deepseek", "openrouter"], provider_max_retries=0)
    router.post(DEEPSEEK_URL).mock(return_value=httpx.Response(503))
    openrouter = router.post(OPENROUTER_URL).mock(return_value=completion(translation_content("Hello")))

    response = post(client)

    assert response.status_code == 200
    assert response.json()["provider"] == "openrouter"
    sent = openrouter.calls.last.request
    assert sent.headers["authorization"] == "Bearer test-openrouter-key"
    assert sent.headers["http-referer"] == "https://aibokey.example"
    assert sent.headers["x-openrouter-title"] == "AIbokey"
    body = json.loads(sent.content)
    assert body["model"] == "vendor/model"
    assert "thinking" not in body


def test_fallback_gemini_to_deepseek_then_openrouter(client_factory, router):
    client = client_factory(
        translation_providers=["gemini", "deepseek", "openrouter"],
        provider_max_retries=0,
    )
    gemini = router.post(GEMINI_URL).mock(return_value=httpx.Response(503))
    deepseek = router.post(DEEPSEEK_URL).mock(return_value=httpx.Response(503))
    openrouter = router.post(OPENROUTER_URL).mock(return_value=completion(translation_content("Hello")))

    response = post(client)

    assert response.status_code == 200
    assert response.json()["provider"] == "openrouter"
    assert gemini.call_count == 1
    assert deepseek.call_count == 1
    assert openrouter.call_count == 1


def test_gemini_is_primary_when_available(client_factory, router):
    client = client_factory(translation_providers=["gemini", "deepseek", "openrouter"])
    gemini = router.post(GEMINI_URL).mock(return_value=completion(translation_content("I'll come tomorrow.")))
    deepseek = router.post(DEEPSEEK_URL).mock(return_value=completion(translation_content("Hello")))
    openrouter = router.post(OPENROUTER_URL).mock(return_value=completion(translation_content("Hello")))

    response = post(client)

    assert response.status_code == 200
    assert response.json()["provider"] == "gemini"
    assert response.json()["translated_text"] == "I'll come tomorrow."
    sent = json.loads(gemini.calls.last.request.content)
    assert sent["model"] == "gemini-3.5-flash-lite"
    assert sent["reasoning_effort"] == "minimal"
    assert sent["response_format"] == {"type": "json_object"}
    assert gemini.calls.last.request.headers["authorization"] == "Bearer test-gemini-key"
    assert not deepseek.called
    assert not openrouter.called


def test_fallback_to_deepseek_when_gemini_is_down(client_factory, router):
    client = client_factory(translation_providers=["gemini", "deepseek", "openrouter"], provider_max_retries=0)
    router.post(GEMINI_URL).mock(return_value=httpx.Response(503))
    deepseek = router.post(DEEPSEEK_URL).mock(return_value=completion(translation_content("Hello")))
    openrouter = router.post(OPENROUTER_URL).mock(return_value=completion(translation_content("Hello")))

    response = post(client)

    assert response.status_code == 200
    assert response.json()["provider"] == "deepseek"
    assert deepseek.called
    assert not openrouter.called


def test_no_fallback_when_provider_rejects_the_text(client_factory, router):
    client = client_factory(translation_providers=["deepseek", "openrouter"])
    router.post(DEEPSEEK_URL).mock(return_value=httpx.Response(400))
    openrouter = router.post(OPENROUTER_URL).mock(return_value=completion(translation_content("Hello")))

    assert post(client).status_code == 422
    assert not openrouter.called


def test_missing_credentials_skip_provider(client_factory, router):
    client = client_factory(translation_providers=["deepseek", "openrouter"], deepseek_api_key=None)
    router.post(OPENROUTER_URL).mock(return_value=completion(translation_content("Hello")))

    assert post(client).json()["provider"] == "openrouter"


def test_missing_gemini_key_skips_to_deepseek(client_factory, router):
    client = client_factory(
        translation_providers=["gemini", "deepseek", "openrouter"],
        gemini_api_key=None,
    )
    deepseek = router.post(DEEPSEEK_URL).mock(return_value=completion(translation_content("Hello")))
    openrouter = router.post(OPENROUTER_URL).mock(return_value=completion(translation_content("Hello")))

    assert post(client).json()["provider"] == "deepseek"
    assert deepseek.called
    assert not openrouter.called


def test_no_configured_provider_returns_503(client_factory):
    client = client_factory(deepseek_api_key=None)

    response = post(client)

    assert response.status_code == 503
    assert response.json()["error"]["code"] == "PROVIDER_NOT_CONFIGURED"
    assert client.get("/health").json() == {"status": "ok", "translation_available": False}

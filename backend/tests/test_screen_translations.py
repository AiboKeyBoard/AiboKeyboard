import json

import httpx

from tests.conftest import DEEPSEEK_URL, auth_headers, completion, translation_content


def batch_reply(request: httpx.Request, drop: set[str] = frozenset(), prefix: str = "EN:") -> httpx.Response:
    payload = json.loads(json.loads(request.content)["messages"][1]["content"])
    segments = [
        {"id": s["id"], "translation": f"{prefix}{s['text']}", "detected_source_language": "ja", "uncertain": False}
        for s in payload["segments"]
        if s["id"] not in drop
    ]
    return completion({"segments": segments})


def is_batch(request: httpx.Request) -> bool:
    return "segments" in json.loads(json.loads(request.content)["messages"][1]["content"])


def post(client, segments, **extra):
    body = {"segments": segments, "source_language": "ja", "target_language": "en", "mode": "natural"}
    body.update(extra)
    return client.post("/api/v1/screen-translations", json=body, headers=auth_headers(client))


def test_segments_keep_ids_and_order(client, router):
    router.post(DEEPSEEK_URL).mock(side_effect=batch_reply)

    response = post(client, [{"id": "m3", "text": "こんにちは"}, {"id": "m1", "text": "元気?"}])

    assert response.status_code == 200
    segments = response.json()["segments"]
    assert [s["id"] for s in segments] == ["m3", "m1"]
    assert segments[0] == {
        "id": "m3",
        "status": "ok",
        "translated_text": "EN:こんにちは",
        "detected_source_language": "ja",
        "uncertain": False,
        "error_code": None,
    }


def test_sinhala_screen_translation_preserves_slang_context(client, router):
    route = router.post(DEEPSEEK_URL).mock(side_effect=batch_reply)
    segments = [{"id": "m1", "text": "lamo"}, {"id": "m2", "text": "zapped out"}]

    response = post(client, segments, source_language="auto", target_language="si")

    assert response.status_code == 200
    system, user = json.loads(route.calls.last.request.content)["messages"]
    assert "texting abbreviations and obvious misspellings in context" in system["content"]
    assert "පුකෙනුත් හිනා යනවා" in system["content"]
    assert json.loads(user["content"])["segments"] == [
        {"id": "u0", "text": "lamo"}, {"id": "u1", "text": "zapped out"},
    ]


def test_duplicate_texts_are_translated_once(client, router):
    route = router.post(DEEPSEEK_URL).mock(side_effect=batch_reply)

    response = post(client, [{"id": "a", "text": "10:42"}, {"id": "b", "text": "はい"}, {"id": "c", "text": " はい "}])

    assert route.call_count == 1
    sent = json.loads(json.loads(route.calls.last.request.content)["messages"][1]["content"])
    assert [s["text"] for s in sent["segments"]] == ["10:42", "はい"]
    texts = {s["id"]: s["translated_text"] for s in response.json()["segments"]}
    assert texts["b"] == texts["c"] == "EN:はい"


def test_whitespace_segments_are_skipped(client, router):
    router.post(DEEPSEEK_URL).mock(side_effect=batch_reply)

    segments = post(client, [{"id": "a", "text": "はい"}, {"id": "b", "text": "   "}]).json()["segments"]

    assert segments[1]["status"] == "skipped"


def test_segment_missing_from_batch_is_retried_individually(client, router):
    def reply(request):
        if is_batch(request):
            return batch_reply(request, drop={"u1"})
        return completion(translation_content("Thanks", "ja"))

    route = router.post(DEEPSEEK_URL).mock(side_effect=reply)

    segments = post(client, [{"id": "a", "text": "はい"}, {"id": "b", "text": "ありがとう"}]).json()["segments"]

    assert [s["status"] for s in segments] == ["ok", "ok"]
    assert segments[1]["translated_text"] == "Thanks"
    assert route.call_count == 2


def test_partial_failure_is_reported_per_segment(client_factory, router):
    client = client_factory(provider_max_retries=0)

    def reply(request):
        if is_batch(request):
            return batch_reply(request, drop={"u1"})
        return httpx.Response(503)

    router.post(DEEPSEEK_URL).mock(side_effect=reply)

    response = post(client, [{"id": "a", "text": "はい"}, {"id": "b", "text": "ありがとう"}])

    assert response.status_code == 200
    a, b = response.json()["segments"]
    assert a["status"] == "ok"
    assert b == {
        "id": "b",
        "status": "error",
        "translated_text": None,
        "detected_source_language": None,
        "uncertain": False,
        "error_code": "PROVIDER_UNAVAILABLE",
    }


def test_total_failure_returns_single_error(client_factory, router):
    client = client_factory(provider_max_retries=0)
    router.post(DEEPSEEK_URL).mock(side_effect=httpx.ConnectError("down"))

    response = post(client, [{"id": "a", "text": "はい"}])

    assert response.status_code == 503
    assert response.json()["error"]["code"] == "PROVIDER_UNAVAILABLE"


def test_large_inputs_are_split_into_batches(client_factory, router):
    client = client_factory(screen_batch_size=5)
    route = router.post(DEEPSEEK_URL).mock(side_effect=batch_reply)

    segments = [{"id": f"s{i}", "text": f"メッセージ{i}"} for i in range(12)]
    response = post(client, segments)

    assert response.status_code == 200
    assert route.call_count == 3
    assert all(s["status"] == "ok" for s in response.json()["segments"])


def test_too_many_segments(client_factory, router):
    client = client_factory(max_screen_segments=3)

    response = post(client, [{"id": str(i), "text": "x"} for i in range(4)])

    assert response.status_code == 413
    assert response.json()["error"]["code"] == "TOO_MANY_SEGMENTS"
    assert not router.calls


def test_total_text_limit(client_factory):
    client = client_factory(max_screen_total_chars=10)

    response = post(client, [{"id": "a", "text": "123456"}, {"id": "b", "text": "789012"}])

    assert response.json()["error"]["code"] == "SCREEN_TEXT_TOO_LARGE"


def test_segment_length_limit(client_factory):
    client = client_factory(max_segment_chars=5)

    assert post(client, [{"id": "a", "text": "123456"}]).json()["error"]["code"] == "SEGMENT_TOO_LONG"


def test_duplicate_ids_and_bad_ids_are_rejected(client):
    assert post(client, [{"id": "a", "text": "x"}, {"id": "a", "text": "y"}]).status_code == 422
    assert post(client, [{"id": "has space", "text": "x"}]).status_code == 422
    assert post(client, []).status_code == 422

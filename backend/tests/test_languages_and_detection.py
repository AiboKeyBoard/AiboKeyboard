from tests.conftest import DEEPSEEK_URL, auth_headers, completion


def test_languages_lists_capabilities(client):
    response = client.get("/api/v1/languages")

    assert response.status_code == 200
    assert "max-age" in response.headers["cache-control"]
    data = response.json()
    assert data["auto_detection"] is True
    assert data["provider"] == "deepseek"
    by_code = {lang["code"]: lang for lang in data["languages"]}
    for code in ("en", "si", "ta", "ja", "es", "fr", "ko"):
        assert by_code[code]["translation"] is True
    assert by_code["si"]["quality"] == "limited"
    assert by_code["si"]["native_name"] == "සිංහල"
    assert by_code["en"]["quality"] == "good"


def test_detect_returns_code_and_no_fabricated_confidence(client, router):
    router.post(DEEPSEEK_URL).mock(return_value=completion({"language": "SI"}))

    response = client.post(
        "/api/v1/languages/detect", json={"text": "mama heta enawa"}, headers=auth_headers(client)
    )

    assert response.status_code == 200
    data = response.json()
    assert data["language"] == "si"
    assert data["confidence"] is None
    assert data["provider"] == "deepseek"


def test_detect_undetermined(client, router):
    router.post(DEEPSEEK_URL).mock(return_value=completion({"language": "und"}))

    assert (
        client.post("/api/v1/languages/detect", json={"text": "?!"}, headers=auth_headers(client)).json()["language"]
        == "und"
    )


def test_detect_bad_payload_is_502(client_factory, router):
    client = client_factory(provider_max_retries=0)
    router.post(DEEPSEEK_URL).mock(return_value=completion({"lang": 5}))

    assert (
        client.post("/api/v1/languages/detect", json={"text": "hello"}, headers=auth_headers(client)).status_code
        == 502
    )


def test_detect_validation(client):
    assert client.post("/api/v1/languages/detect", json={"text": ""}, headers=auth_headers(client)).status_code == 422


def test_mock_provider_detects_by_script(client_factory):
    client = client_factory(translation_providers=["mock"])
    headers = auth_headers(client)

    def detect(text):
        return client.post("/api/v1/languages/detect", json={"text": text}, headers=headers).json()["language"]

    assert detect("මම හෙට එන්නම්") == "si"
    assert detect("வணக்கம்") == "ta"
    assert detect("こんにちは、元気ですか") == "ja"
    assert detect("안녕하세요") == "ko"
    assert detect("hello there") == "en"


def test_mock_output_is_clearly_labelled(client_factory):
    client = client_factory(translation_providers=["mock"])

    response = client.post(
        "/api/v1/translations",
        json={"text": "hello", "source_language": "en", "target_language": "ja"},
        headers=auth_headers(client),
    )

    assert response.json()["translated_text"].startswith("[MOCK")
    assert response.json()["provider"] == "mock"

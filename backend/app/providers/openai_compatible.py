import asyncio
import logging
import random
import time
from typing import Any

import httpx

from app.providers.base import (
    Mode,
    ProviderAuthError,
    ProviderBadResponse,
    ProviderError,
    ProviderRequestRejected,
    ProviderTimeout,
    ProviderTranslation,
    ProviderUnavailable,
    TranslationJob,
    TranslationProvider,
)
from app.providers.languages import LLM_LANGUAGES, Language, by_code
from app.providers.prompts import batch_messages, detection_messages, parse_json_content, translation_messages
from app.providers.validation import missing_protected_tokens, plausible_length

logger = logging.getLogger("aibokey.provider")

_MAX_RETRY_AFTER_SECONDS = 5.0


class OpenAICompatibleProvider(TranslationProvider):
    """Chat-completions provider for OpenAI-compatible APIs (DeepSeek, OpenRouter)."""

    def __init__(
        self,
        *,
        name: str,
        base_url: str,
        api_key: str,
        model: str,
        timeout_seconds: float,
        max_retries: int,
        max_concurrency: int,
        max_output_tokens: int,
        retry_base_delay: float = 0.5,
        extra_headers: dict[str, str] | None = None,
        extra_body: dict[str, Any] | None = None,
        transport: httpx.AsyncBaseTransport | None = None,
        semaphore: asyncio.Semaphore | None = None,
    ):
        self.name = name
        self.model = model
        self.max_retries = max_retries
        self.max_output_tokens = max_output_tokens
        self.retry_base_delay = retry_base_delay
        self.extra_body = extra_body or {}
        self._languages = LLM_LANGUAGES
        self._by_code = by_code(LLM_LANGUAGES)
        # Short-lived providers (one per request with a user-supplied key) share a semaphore so that
        # creating a new provider does not create a new concurrency allowance.
        self._semaphore = semaphore or asyncio.Semaphore(max_concurrency)
        headers = {"Authorization": f"Bearer {api_key}", "Content-Type": "application/json", **(extra_headers or {})}
        self._client = httpx.AsyncClient(
            base_url=base_url.rstrip("/") + "/",
            headers=headers,
            timeout=httpx.Timeout(timeout_seconds, connect=min(5.0, timeout_seconds)),
            limits=httpx.Limits(max_connections=max_concurrency * 2, max_keepalive_connections=max_concurrency),
            transport=transport,
        )

    def languages(self) -> tuple[Language, ...]:
        return self._languages

    async def aclose(self) -> None:
        await self._client.aclose()

    # ---- public API -------------------------------------------------------------------------

    async def translate(self, job: TranslationJob) -> ProviderTranslation:
        messages = translation_messages(job, self._by_code)
        data = await self._complete_json(messages, self._token_budget(job.text), temperature=_temperature(job.mode))
        return self._to_translation(job.text, data)

    async def translate_batch(
        self, items: list[tuple[str, str]], source_language: str, target_language: str, mode: Mode
    ) -> dict[str, ProviderTranslation]:
        messages = batch_messages(items, source_language, target_language, mode, self._by_code)
        total_text = "".join(text for _, text in items)
        budget = min(self.max_output_tokens * 4, self._token_budget(total_text) + 32 * len(items))
        data = await self._complete_json(messages, budget, temperature=_temperature(mode))
        segments = data.get("segments")
        if not isinstance(segments, list):
            raise ProviderBadResponse("batch response missing 'segments' list")
        sources = dict(items)
        results: dict[str, ProviderTranslation] = {}
        for entry in segments:
            if not isinstance(entry, dict):
                continue
            key = entry.get("id")
            if key not in sources or key in results:
                continue
            try:
                results[key] = self._to_translation(sources[key], entry)
            except ProviderBadResponse:
                continue  # caller retries missing keys individually
        return results

    async def detect(self, text: str) -> tuple[str, float | None]:
        data = await self._complete_json(detection_messages(text), 32, temperature=0.0)
        code = data.get("language")
        if not isinstance(code, str):
            raise ProviderBadResponse("detection response missing 'language'")
        # LLM chat completions expose no calibrated confidence, so none is reported.
        return _normalize_code(code), None

    # ---- internals --------------------------------------------------------------------------

    def _token_budget(self, text: str) -> int:
        # Non-Latin scripts can need several tokens per character; keep a floor for JSON overhead.
        return max(64, min(self.max_output_tokens, len(text) * 4 + 64))

    def _to_translation(self, source_text: str, data: dict) -> ProviderTranslation:
        translated = data.get("translation")
        if not isinstance(translated, str) or not translated.strip():
            raise ProviderBadResponse("missing or empty 'translation'")
        if not plausible_length(source_text, translated):
            raise ProviderBadResponse("translation length implausible")
        uncertain = bool(data.get("uncertain", False))
        if missing_protected_tokens(source_text, translated):
            uncertain = True
        detected = data.get("detected_source_language")
        detected = _normalize_code(detected) if isinstance(detected, str) else None
        if detected is not None and detected not in self._by_code:
            detected = None
        return ProviderTranslation(text=translated, detected_source_language=detected, uncertain=uncertain)

    async def _complete_json(self, messages: list[dict[str, str]], max_tokens: int, temperature: float) -> dict:
        body: dict[str, Any] = {
            "messages": messages,
            "response_format": {"type": "json_object"},
            "max_tokens": max_tokens,
            "temperature": temperature,
            "stream": False,
            **self.extra_body,
        }
        if self.model:
            body["model"] = self.model

        last_error: ProviderError | None = None
        for attempt in range(self.max_retries + 1):
            started = time.perf_counter()
            try:
                async with self._semaphore:
                    content = await self._post(body)
                data = parse_json_content(content)
                logger.info(
                    "provider_call provider=%s attempt=%d status=ok duration_ms=%.0f",
                    self.name, attempt + 1, (time.perf_counter() - started) * 1000,
                )
                return data
            except ProviderError as exc:
                last_error = exc
            except (ValueError, TypeError):
                last_error = ProviderBadResponse("content was not a JSON object")

            logger.warning(
                "provider_call provider=%s attempt=%d status=%s detail=%s duration_ms=%.0f",
                self.name, attempt + 1, last_error.code, last_error.detail, (time.perf_counter() - started) * 1000,
            )
            if not last_error.retryable or attempt == self.max_retries:
                break
            await asyncio.sleep(self._backoff(attempt, last_error))
        assert last_error is not None
        raise last_error

    def _backoff(self, attempt: int, error: ProviderError) -> float:
        retry_after = getattr(error, "retry_after", None)
        if retry_after is not None:
            return min(retry_after, _MAX_RETRY_AFTER_SECONDS)
        return self.retry_base_delay * (2**attempt) * (0.5 + random.random())

    async def _post(self, body: dict[str, Any]) -> str:
        try:
            response = await self._client.post("chat/completions", json=body)
        except httpx.TimeoutException as exc:
            raise ProviderTimeout(type(exc).__name__) from None
        except httpx.TransportError as exc:
            raise ProviderUnavailable(type(exc).__name__) from None

        status = response.status_code
        if status in (401, 402, 403):
            raise ProviderAuthError(f"http {status}")
        if status == 429:
            raise ProviderUnavailable("http 429", retry_after=_parse_retry_after(response))
        if status >= 500:
            raise ProviderUnavailable(f"http {status}")
        if status in (400, 413, 422):
            raise ProviderRequestRejected(f"http {status}")
        if status >= 400:
            raise ProviderUnavailable(f"http {status}")

        try:
            payload = response.json()
            choice = payload["choices"][0]
        except (ValueError, KeyError, IndexError, TypeError):
            raise ProviderBadResponse("malformed completion payload") from None

        if isinstance(choice, dict) and choice.get("error"):
            raise ProviderUnavailable("upstream error in choice")
        finish = choice.get("finish_reason") if isinstance(choice, dict) else None
        if finish == "content_filter":
            raise ProviderRequestRejected("content_filter")
        if finish == "length":
            raise ProviderBadResponse("output truncated (finish_reason=length)")
        content = (choice.get("message") or {}).get("content") if isinstance(choice, dict) else None
        if not isinstance(content, str) or not content.strip():
            # DeepSeek documents that JSON mode may occasionally return empty content.
            raise ProviderBadResponse("empty content")
        return content


def _temperature(mode: Mode) -> float:
    return 0.3 if mode == "natural" else 0.0


def _normalize_code(code: str) -> str:
    code = code.strip()
    if "-" in code:
        base, region = code.split("-", 1)
        normalized = f"{base.lower()}-{region.upper()}"
        return normalized if normalized == "zh-TW" else base.lower()
    return code.lower()


def _parse_retry_after(response: httpx.Response) -> float | None:
    value = response.headers.get("retry-after")
    if value is None:
        return None
    try:
        return max(0.0, float(value))
    except ValueError:
        return None

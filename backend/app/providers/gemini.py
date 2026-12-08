import asyncio

import httpx

from app.config.settings import Settings
from app.providers.openai_compatible import OpenAICompatibleProvider


def build_gemini(
    settings: Settings,
    transport: httpx.AsyncBaseTransport | None = None,
    semaphore: asyncio.Semaphore | None = None,
) -> OpenAICompatibleProvider:
    assert settings.gemini_api_key is not None
    # https://ai.google.dev/gemini-api/docs/openai — OpenAI-compatible chat completions.
    extra_body: dict = {}
    if settings.gemini_reasoning_effort:
        # Keep translation latency low on Flash-Lite / Flash models.
        extra_body["reasoning_effort"] = settings.gemini_reasoning_effort
    return OpenAICompatibleProvider(
        name="gemini",
        base_url=settings.gemini_base_url,
        api_key=settings.gemini_api_key.get_secret_value(),
        model=settings.gemini_model,
        timeout_seconds=settings.provider_timeout_seconds,
        max_retries=settings.provider_max_retries,
        max_concurrency=settings.provider_max_concurrency,
        max_output_tokens=settings.max_output_tokens,
        retry_base_delay=settings.retry_base_delay_seconds,
        extra_body=extra_body,
        transport=transport,
        semaphore=semaphore,
    )

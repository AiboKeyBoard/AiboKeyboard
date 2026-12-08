import asyncio

import httpx

from app.config.settings import Settings
from app.providers.openai_compatible import OpenAICompatibleProvider


def build_openrouter(
    settings: Settings,
    transport: httpx.AsyncBaseTransport | None = None,
    semaphore: asyncio.Semaphore | None = None,
) -> OpenAICompatibleProvider:
    assert settings.openrouter_api_key is not None
    headers: dict[str, str] = {}
    if settings.openrouter_app_url:
        headers["HTTP-Referer"] = settings.openrouter_app_url
    if settings.openrouter_app_title:
        headers["X-OpenRouter-Title"] = settings.openrouter_app_title
    return OpenAICompatibleProvider(
        name="openrouter",
        base_url=settings.openrouter_base_url,
        api_key=settings.openrouter_api_key.get_secret_value(),
        model=settings.openrouter_model,
        timeout_seconds=settings.provider_timeout_seconds,
        max_retries=settings.provider_max_retries,
        max_concurrency=settings.provider_max_concurrency,
        max_output_tokens=settings.max_output_tokens,
        retry_base_delay=settings.retry_base_delay_seconds,
        extra_headers=headers,
        transport=transport,
        semaphore=semaphore,
    )

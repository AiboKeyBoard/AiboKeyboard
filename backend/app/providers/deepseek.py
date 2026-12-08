import asyncio

import httpx

from app.config.settings import Settings
from app.providers.openai_compatible import OpenAICompatibleProvider


def build_deepseek(
    settings: Settings,
    transport: httpx.AsyncBaseTransport | None = None,
    semaphore: asyncio.Semaphore | None = None,
) -> OpenAICompatibleProvider:
    assert settings.deepseek_api_key is not None
    return OpenAICompatibleProvider(
        name="deepseek",
        base_url=settings.deepseek_base_url,
        api_key=settings.deepseek_api_key.get_secret_value(),
        model=settings.deepseek_model,
        timeout_seconds=settings.provider_timeout_seconds,
        max_retries=settings.provider_max_retries,
        max_concurrency=settings.provider_max_concurrency,
        max_output_tokens=settings.max_output_tokens,
        retry_base_delay=settings.retry_base_delay_seconds,
        # https://api-docs.deepseek.com/guides/thinking_mode: thinking is on by default and adds latency.
        extra_body={"thinking": {"type": settings.deepseek_thinking}},
        transport=transport,
        semaphore=semaphore,
    )

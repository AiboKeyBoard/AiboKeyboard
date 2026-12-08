import asyncio
import logging

import httpx

from app.config.settings import Settings
from app.providers.base import (
    Mode,
    ProviderError,
    ProviderTranslation,
    TranslationJob,
    TranslationProvider,
)
from app.providers.deepseek import build_deepseek
from app.providers.gemini import build_gemini
from app.providers.languages import Language
from app.providers.mock import MockProvider
from app.providers.openrouter import build_openrouter

logger = logging.getLogger("aibokey.provider")


class NoProviderConfigured(Exception):
    pass


class ProviderChain(TranslationProvider):
    """Tries providers in order, falling back on errors that another provider could plausibly avoid."""

    def __init__(self, providers: list[TranslationProvider]):
        if not providers:
            raise NoProviderConfigured()
        self.providers = providers
        self.primary = providers[0]
        self.name = self.primary.name
        self.is_mock = self.primary.is_mock
        self.supports_detection = all(p.supports_detection for p in providers)

    def languages(self) -> tuple[Language, ...]:
        # Only advertise languages every provider in the chain can serve, so fallback never changes capabilities.
        common = {lang.code for lang in self.primary.languages()}
        for provider in self.providers[1:]:
            common &= {lang.code for lang in provider.languages()}
        return tuple(lang for lang in self.primary.languages() if lang.code in common)

    async def _run(self, operation: str, call):
        last: ProviderError | None = None
        for provider in self.providers:
            try:
                return provider.name, await call(provider)
            except ProviderError as exc:
                last = exc
                if not exc.fallback:
                    break
                logger.warning("provider_fallback from=%s operation=%s code=%s", provider.name, operation, exc.code)
        assert last is not None
        raise last

    async def translate_with_provider(self, job: TranslationJob) -> tuple[str, ProviderTranslation]:
        return await self._run("translate", lambda p: p.translate(job))

    async def translate(self, job: TranslationJob) -> ProviderTranslation:
        return (await self.translate_with_provider(job))[1]

    async def translate_batch_with_provider(
        self, items: list[tuple[str, str]], source_language: str, target_language: str, mode: Mode
    ) -> tuple[str, dict[str, ProviderTranslation]]:
        return await self._run(
            "translate_batch", lambda p: p.translate_batch(items, source_language, target_language, mode)
        )

    async def translate_batch(self, items, source_language, target_language, mode):
        return (await self.translate_batch_with_provider(items, source_language, target_language, mode))[1]

    async def detect_with_provider(self, text: str) -> tuple[str, tuple[str, float | None]]:
        return await self._run("detect", lambda p: p.detect(text))

    async def detect(self, text: str) -> tuple[str, float | None]:
        return (await self.detect_with_provider(text))[1]

    async def aclose(self) -> None:
        for provider in self.providers:
            await provider.aclose()


def build_provider_chain(
    settings: Settings,
    transport: httpx.AsyncBaseTransport | None = None,
    semaphore: asyncio.Semaphore | None = None,
) -> ProviderChain | None:
    """Builds the chain. `semaphore`, when given, replaces each provider's own concurrency limit."""
    providers: list[TranslationProvider] = []
    for name in settings.translation_providers:
        if name == "gemini":
            if settings.gemini_api_key and settings.gemini_api_key.get_secret_value():
                providers.append(build_gemini(settings, transport, semaphore))
            else:
                logger.warning("provider_skipped name=gemini reason=missing_api_key")
        elif name == "deepseek":
            if settings.deepseek_api_key and settings.deepseek_api_key.get_secret_value():
                providers.append(build_deepseek(settings, transport, semaphore))
            else:
                logger.warning("provider_skipped name=deepseek reason=missing_api_key")
        elif name == "openrouter":
            if settings.openrouter_api_key and settings.openrouter_api_key.get_secret_value():
                providers.append(build_openrouter(settings, transport, semaphore))
            else:
                logger.warning("provider_skipped name=openrouter reason=missing_api_key")
        elif name == "mock":
            logger.warning("provider_enabled name=mock: responses are NOT real translations")
            providers.append(MockProvider())
    if not providers:
        logger.error("no translation provider configured; translation endpoints will return 503")
        return None
    return ProviderChain(providers)

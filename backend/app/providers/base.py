from abc import ABC, abstractmethod
from dataclasses import dataclass
from typing import Literal

from app.providers.languages import Language

Mode = Literal["natural", "direct"]


@dataclass(frozen=True)
class TranslationJob:
    text: str
    source_language: str  # language code or "auto"
    target_language: str
    mode: Mode = "natural"
    politeness: str | None = None


@dataclass(frozen=True)
class ProviderTranslation:
    text: str
    detected_source_language: str | None = None
    uncertain: bool = False


class ProviderError(Exception):
    """Base class for provider failures. `retryable` errors may succeed on retry or with another provider."""

    code = "PROVIDER_ERROR"
    retryable = False
    fallback = True

    def __init__(self, detail: str = ""):
        # `detail` must never contain user text; it is used in logs.
        super().__init__(detail or self.code)
        self.detail = detail


class ProviderTimeout(ProviderError):
    code = "PROVIDER_TIMEOUT"
    retryable = True


class ProviderUnavailable(ProviderError):
    code = "PROVIDER_UNAVAILABLE"
    retryable = True

    def __init__(self, detail: str = "", retry_after: float | None = None):
        super().__init__(detail)
        self.retry_after = retry_after


class ProviderBadResponse(ProviderError):
    code = "PROVIDER_BAD_RESPONSE"
    retryable = True


class ProviderAuthError(ProviderError):
    code = "PROVIDER_AUTH_ERROR"


class ProviderRequestRejected(ProviderError):
    """The provider refused this specific input (content policy, context length). Another provider won't help."""

    code = "PROVIDER_REJECTED"
    fallback = False


class TranslationProvider(ABC):
    name: str
    is_mock: bool = False
    supports_detection: bool = True

    @abstractmethod
    def languages(self) -> tuple[Language, ...]: ...

    @abstractmethod
    async def translate(self, job: TranslationJob) -> ProviderTranslation: ...

    @abstractmethod
    async def translate_batch(
        self, items: list[tuple[str, str]], source_language: str, target_language: str, mode: Mode
    ) -> dict[str, ProviderTranslation]:
        """Translates (key, text) pairs. May omit keys it failed to translate; callers retry those individually."""

    @abstractmethod
    async def detect(self, text: str) -> tuple[str, float | None]:
        """Returns (language code or 'und', confidence or None when not meaningful)."""

    async def aclose(self) -> None:
        return None

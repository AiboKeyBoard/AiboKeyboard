import asyncio
import logging
import time

from app.config.settings import Settings
from app.errors import ApiError
from app.providers.base import (
    ProviderAuthError,
    ProviderBadResponse,
    ProviderError,
    ProviderRequestRejected,
    ProviderTimeout,
    ProviderTranslation,
    TranslationJob,
)
from app.providers.registry import ProviderChain
from app.schemas.translation import (
    DetectionRequest,
    DetectionResponse,
    LanguageInfo,
    LanguagesResponse,
    ScreenSegmentResult,
    ScreenTranslationRequest,
    ScreenTranslationResponse,
    TranslationRequest,
    TranslationResponse,
)

logger = logging.getLogger("aibokey.service")

_BATCH_MAX_CHARS = 3000


def provider_error_to_api(exc: ProviderError) -> ApiError:
    if isinstance(exc, ProviderTimeout):
        return ApiError(504, "PROVIDER_TIMEOUT", "The translation service took too long to respond. Please try again.")
    if isinstance(exc, ProviderRequestRejected):
        return ApiError(422, "TRANSLATION_REJECTED", "The translation service could not process this text.")
    if isinstance(exc, ProviderBadResponse):
        return ApiError(502, "PROVIDER_BAD_RESPONSE", "The translation service returned an invalid result. Please try again.")
    if isinstance(exc, ProviderAuthError):
        return ApiError(503, "PROVIDER_UNAVAILABLE", "The translation service is temporarily unavailable.")
    return ApiError(503, "PROVIDER_UNAVAILABLE", "The translation service is temporarily unavailable. Please try again.")


class TranslationService:
    def __init__(self, chain: ProviderChain | None, settings: Settings):
        self.chain = chain
        self.settings = settings
        self._languages_cache: LanguagesResponse | None = None

    @property
    def available(self) -> bool:
        return self.chain is not None

    def _require_chain(self) -> ProviderChain:
        if self.chain is None:
            raise ApiError(503, "PROVIDER_NOT_CONFIGURED", "Translation is not configured on this server.")
        return self.chain

    # ---- languages --------------------------------------------------------------------------

    def languages(self) -> LanguagesResponse:
        chain = self._require_chain()
        if self._languages_cache is None:
            self._languages_cache = LanguagesResponse(
                languages=[
                    LanguageInfo(
                        code=lang.code,
                        name=lang.name,
                        native_name=lang.native_name,
                        translation=True,
                        detection=chain.supports_detection,
                        quality=lang.quality,
                    )
                    for lang in chain.languages()
                ],
                auto_detection=chain.supports_detection,
                provider=chain.name,
            )
        return self._languages_cache

    def _validate_pair(self, chain: ProviderChain, source: str, target: str) -> None:
        supported = {lang.code for lang in chain.languages()}
        if target not in supported:
            raise ApiError(400, "UNSUPPORTED_LANGUAGE", f"Target language '{target}' is not supported.")
        if source == "auto":
            if not chain.supports_detection:
                raise ApiError(400, "AUTO_DETECTION_UNAVAILABLE", "Automatic language detection is not available.")
            return
        if source not in supported:
            raise ApiError(400, "UNSUPPORTED_LANGUAGE", f"Source language '{source}' is not supported.")
        if source == target:
            raise ApiError(400, "UNSUPPORTED_LANGUAGE_PAIR", "Source and target languages must be different.")

    # ---- single translation -----------------------------------------------------------------

    async def translate(self, request: TranslationRequest, request_id: str) -> TranslationResponse:
        chain = self._require_chain()
        self._validate_pair(chain, request.source_language, request.target_language)
        if len(request.text) > self.settings.max_text_chars:
            raise ApiError(413, "TEXT_TOO_LONG", f"Text exceeds the {self.settings.max_text_chars}-character limit.")

        job = TranslationJob(
            text=request.text,
            source_language=request.source_language,
            target_language=request.target_language,
            mode=request.mode,
            politeness=request.politeness,
        )
        started = time.perf_counter()
        try:
            provider_name, result = await chain.translate_with_provider(job)
        except ProviderError as exc:
            raise provider_error_to_api(exc) from None
        finally:
            logger.info(
                "translate request_id=%s chars=%d mode=%s pair=%s-%s duration_ms=%.0f",
                request_id, len(request.text), request.mode, request.source_language, request.target_language,
                (time.perf_counter() - started) * 1000,
            )
        return TranslationResponse(
            translated_text=result.text,
            source_language=request.source_language,
            target_language=request.target_language,
            mode=request.mode,
            detected_source_language=result.detected_source_language,
            uncertain=result.uncertain,
            provider=provider_name,
            request_id=request_id,
        )

    # ---- detection --------------------------------------------------------------------------

    async def detect(self, request: DetectionRequest, request_id: str) -> DetectionResponse:
        chain = self._require_chain()
        if not chain.supports_detection:
            raise ApiError(400, "AUTO_DETECTION_UNAVAILABLE", "Automatic language detection is not available.")
        if len(request.text) > self.settings.max_text_chars:
            raise ApiError(413, "TEXT_TOO_LONG", f"Text exceeds the {self.settings.max_text_chars}-character limit.")
        try:
            provider_name, (code, confidence) = await chain.detect_with_provider(request.text)
        except ProviderError as exc:
            raise provider_error_to_api(exc) from None
        return DetectionResponse(language=code, confidence=confidence, provider=provider_name, request_id=request_id)

    # ---- screen translation -----------------------------------------------------------------

    def unique_segment_count(self, request: ScreenTranslationRequest) -> int:
        return len({s.text.strip() for s in request.segments if s.text.strip()})

    async def translate_screen(self, request: ScreenTranslationRequest, request_id: str) -> ScreenTranslationResponse:
        chain = self._require_chain()
        self._validate_pair(chain, request.source_language, request.target_language)
        settings = self.settings
        if len(request.segments) > settings.max_screen_segments:
            raise ApiError(413, "TOO_MANY_SEGMENTS", f"At most {settings.max_screen_segments} segments are allowed.")
        if any(len(s.text) > settings.max_segment_chars for s in request.segments):
            raise ApiError(413, "SEGMENT_TOO_LONG", f"Each segment may contain at most {settings.max_segment_chars} characters.")
        if sum(len(s.text) for s in request.segments) > settings.max_screen_total_chars:
            raise ApiError(413, "SCREEN_TEXT_TOO_LARGE", f"Total text exceeds {settings.max_screen_total_chars} characters.")

        # De-duplicate identical text (e.g. repeated timestamps or names) so each is translated once.
        unique: dict[str, str] = {}
        for segment in request.segments:
            text = segment.text.strip()
            if text and text not in unique:
                unique[text] = f"u{len(unique)}"
        items = [(key, text) for text, key in unique.items()]

        results: dict[str, ProviderTranslation] = {}
        failures: dict[str, str] = {}
        provider_used = chain.name
        started = time.perf_counter()

        async def run_chunk(chunk: list[tuple[str, str]]) -> None:
            nonlocal provider_used
            try:
                provider_used, translated = await chain.translate_batch_with_provider(
                    chunk, request.source_language, request.target_language, request.mode
                )
            except ProviderError as exc:
                if not isinstance(exc, ProviderBadResponse):
                    for key, _ in chunk:
                        failures[key] = provider_error_to_api(exc).code
                    return
                translated = {}
            results.update(translated)
            missing = [(key, text) for key, text in chunk if key not in translated]
            await asyncio.gather(*(run_single(key, text) for key, text in missing))

        async def run_single(key: str, text: str) -> None:
            job = TranslationJob(text, request.source_language, request.target_language, request.mode)
            try:
                results[key] = await chain.translate(job)
            except ProviderError as exc:
                failures[key] = provider_error_to_api(exc).code

        await asyncio.gather(*(run_chunk(chunk) for chunk in _chunks(items, settings.screen_batch_size)))

        logger.info(
            "screen_translate request_id=%s segments=%d unique=%d ok=%d failed=%d duration_ms=%.0f",
            request_id, len(request.segments), len(items), len(results), len(failures),
            (time.perf_counter() - started) * 1000,
        )

        if items and not results:
            # Nothing succeeded: surface a single actionable error instead of N identical failures.
            first_code = next(iter(failures.values()), "PROVIDER_UNAVAILABLE")
            raise _api_error_for_code(first_code)

        segments_out: list[ScreenSegmentResult] = []
        for segment in request.segments:
            text = segment.text.strip()
            if not text:
                segments_out.append(ScreenSegmentResult(id=segment.id, status="skipped"))
                continue
            key = unique[text]
            if key in results:
                r = results[key]
                segments_out.append(
                    ScreenSegmentResult(
                        id=segment.id,
                        status="ok",
                        translated_text=r.text,
                        detected_source_language=r.detected_source_language,
                        uncertain=r.uncertain,
                    )
                )
            else:
                segments_out.append(
                    ScreenSegmentResult(id=segment.id, status="error", error_code=failures.get(key, "PROVIDER_BAD_RESPONSE"))
                )
        return ScreenTranslationResponse(
            segments=segments_out,
            source_language=request.source_language,
            target_language=request.target_language,
            mode=request.mode,
            provider=provider_used,
            request_id=request_id,
        )


def _chunks(items: list[tuple[str, str]], size: int) -> list[list[tuple[str, str]]]:
    chunks: list[list[tuple[str, str]]] = []
    current: list[tuple[str, str]] = []
    chars = 0
    for item in items:
        if current and (len(current) >= size or chars + len(item[1]) > _BATCH_MAX_CHARS):
            chunks.append(current)
            current, chars = [], 0
        current.append(item)
        chars += len(item[1])
    if current:
        chunks.append(current)
    return chunks


def _api_error_for_code(code: str) -> ApiError:
    mapping = {
        "PROVIDER_TIMEOUT": ProviderTimeout(),
        "TRANSLATION_REJECTED": ProviderRequestRejected(),
        "PROVIDER_BAD_RESPONSE": ProviderBadResponse(),
    }
    return provider_error_to_api(mapping.get(code, ProviderError()))

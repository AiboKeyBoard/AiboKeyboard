from app.providers.base import Mode, ProviderTranslation, TranslationJob, TranslationProvider
from app.providers.languages import LLM_LANGUAGES, Language

_SCRIPT_RANGES: tuple[tuple[int, int, str], ...] = (
    (0x0D80, 0x0DFF, "si"),
    (0x0B80, 0x0BFF, "ta"),
    (0x3040, 0x30FF, "ja"),
    (0xAC00, 0xD7AF, "ko"),
    (0x4E00, 0x9FFF, "zh"),
    (0x0600, 0x06FF, "ar"),
    (0x0900, 0x097F, "hi"),
    (0x0E00, 0x0E7F, "th"),
    (0x0400, 0x04FF, "ru"),
)


def guess_language_by_script(text: str) -> str:
    counts: dict[str, int] = {}
    latin = 0
    for ch in text:
        cp = ord(ch)
        if ch.isascii() and ch.isalpha():
            latin += 1
            continue
        for start, end, code in _SCRIPT_RANGES:
            if start <= cp <= end:
                counts[code] = counts.get(code, 0) + 1
                break
    if counts.get("ja") and counts.get("zh"):
        counts["ja"] += counts.pop("zh")  # kana present: Japanese text using kanji
    best = max(counts.items(), key=lambda item: item[1], default=(None, 0))
    if best[0] and best[1] >= latin:
        return best[0]
    return "en" if latin else "und"


class MockProvider(TranslationProvider):
    """Development-only provider. Output is NOT a translation; it is labelled with a [MOCK] prefix."""

    name = "mock"
    is_mock = True
    supports_detection = True

    def languages(self) -> tuple[Language, ...]:
        return LLM_LANGUAGES

    async def translate(self, job: TranslationJob) -> ProviderTranslation:
        detected = guess_language_by_script(job.text) if job.source_language == "auto" else job.source_language
        return ProviderTranslation(
            text=f"[MOCK {job.mode} {detected}->{job.target_language}] {job.text}",
            detected_source_language=detected if detected != "und" else None,
        )

    async def translate_batch(
        self, items: list[tuple[str, str]], source_language: str, target_language: str, mode: Mode
    ) -> dict[str, ProviderTranslation]:
        return {
            key: await self.translate(TranslationJob(text, source_language, target_language, mode)) for key, text in items
        }

    async def detect(self, text: str) -> tuple[str, float | None]:
        return guess_language_by_script(text), None

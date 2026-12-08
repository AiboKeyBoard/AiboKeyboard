from typing import Annotated, Literal

from pydantic import AfterValidator, BaseModel, ConfigDict, Field, field_validator

# Hard ceilings independent of runtime configuration; configured limits are enforced in the service.
HARD_TEXT_LIMIT = 10_000
LANGUAGE_CODE_PATTERN = r"^[a-z]{2,3}(-[A-Za-z0-9]{2,8})?$"

TranslationMode = Literal["natural", "direct"]
Politeness = Literal["casual", "neutral", "polite"]


class _Strict(BaseModel):
    model_config = ConfigDict(extra="forbid", str_strip_whitespace=False)


def _require_visible_text(value: str) -> str:
    if not value.strip():
        raise ValueError("must contain non-whitespace text")
    return value


VisibleText = Annotated[str, AfterValidator(_require_visible_text)]


class TranslationRequest(_Strict):
    text: VisibleText = Field(min_length=1, max_length=HARD_TEXT_LIMIT, examples=["මම හෙට ඔයාව හමුවෙන්න එන්නම්."])
    source_language: str = Field(
        default="auto", pattern=r"^(auto|[a-z]{2,3}(-[A-Za-z0-9]{2,8})?)$", examples=["si"]
    )
    target_language: str = Field(pattern=LANGUAGE_CODE_PATTERN, examples=["en"])
    mode: TranslationMode = "natural"
    politeness: Politeness | None = Field(
        default=None, description="Target register override, independent of mode. When omitted, match the source tone."
    )


class TranslationResponse(BaseModel):
    translated_text: str
    source_language: str
    target_language: str
    mode: TranslationMode
    detected_source_language: str | None = Field(
        description="Language the provider identified, when source_language was 'auto' or the provider reported it."
    )
    uncertain: bool = Field(
        default=False,
        description="True when the provider flagged ambiguity or the output failed a preservation check "
        "(e.g. a URL was dropped). Clients should ask the user to review.",
    )
    provider: str
    request_id: str


class DetectionRequest(_Strict):
    text: VisibleText = Field(min_length=1, max_length=HARD_TEXT_LIMIT)


class DetectionResponse(BaseModel):
    language: str = Field(description="Detected language code, or 'und' when undetermined.")
    confidence: float | None = Field(
        description="Provider-reported confidence in [0, 1]. Null when the provider does not report a meaningful score."
    )
    provider: str
    request_id: str


class LanguageInfo(BaseModel):
    code: str
    name: str
    native_name: str
    translation: bool
    detection: bool
    quality: Literal["good", "limited"]


class LanguagesResponse(BaseModel):
    languages: list[LanguageInfo]
    auto_detection: bool
    provider: str


class ScreenSegment(_Strict):
    id: str = Field(min_length=1, max_length=64, pattern=r"^[A-Za-z0-9_.:\-]+$")
    text: str = Field(min_length=1, max_length=HARD_TEXT_LIMIT, description="Whitespace-only segments are skipped.")


class ScreenTranslationRequest(_Strict):
    segments: list[ScreenSegment] = Field(min_length=1, max_length=500)
    source_language: str = Field(default="auto", pattern=r"^(auto|[a-z]{2,3}(-[A-Za-z0-9]{2,8})?)$")
    target_language: str = Field(pattern=LANGUAGE_CODE_PATTERN)
    mode: TranslationMode = "natural"

    @field_validator("segments")
    @classmethod
    def _unique_ids(cls, segments: list[ScreenSegment]) -> list[ScreenSegment]:
        if len({s.id for s in segments}) != len(segments):
            raise ValueError("segment ids must be unique")
        return segments


class ScreenSegmentResult(BaseModel):
    id: str
    status: Literal["ok", "error", "skipped"]
    translated_text: str | None = None
    detected_source_language: str | None = None
    uncertain: bool = False
    error_code: str | None = None


class ScreenTranslationResponse(BaseModel):
    segments: list[ScreenSegmentResult]
    source_language: str
    target_language: str
    mode: TranslationMode
    provider: str
    request_id: str


class HealthResponse(BaseModel):
    status: Literal["ok"]
    translation_available: bool


class ErrorBody(BaseModel):
    code: str
    message: str
    request_id: str


class ErrorResponse(BaseModel):
    error: ErrorBody

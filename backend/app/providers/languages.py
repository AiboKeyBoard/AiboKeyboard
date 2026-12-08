from dataclasses import dataclass
from typing import Literal


@dataclass(frozen=True)
class Language:
    code: str
    name: str
    native_name: str
    quality: Literal["good", "limited"] = "good"


# Languages offered to clients. General-purpose LLMs translate these competently; "limited" marks
# lower-resource languages where output should be reviewed (Sinhala, Tamil and romanized Sinhala
# in particular). Revisit with evaluation results from tests/quality before widening the list.
LLM_LANGUAGES: tuple[Language, ...] = (
    Language("en", "English", "English"),
    Language("si", "Sinhala", "සිංහල", "limited"),
    Language("ta", "Tamil", "தமிழ்", "limited"),
    Language("ja", "Japanese", "日本語"),
    Language("ko", "Korean", "한국어"),
    Language("zh", "Chinese (Simplified)", "简体中文"),
    Language("zh-TW", "Chinese (Traditional)", "繁體中文"),
    Language("es", "Spanish", "Español"),
    Language("fr", "French", "Français"),
    Language("de", "German", "Deutsch"),
    Language("it", "Italian", "Italiano"),
    Language("pt", "Portuguese", "Português"),
    Language("ru", "Russian", "Русский"),
    Language("ar", "Arabic", "العربية"),
    Language("hi", "Hindi", "हिन्दी"),
    Language("bn", "Bengali", "বাংলা", "limited"),
    Language("id", "Indonesian", "Bahasa Indonesia"),
    Language("ms", "Malay", "Bahasa Melayu"),
    Language("th", "Thai", "ไทย"),
    Language("vi", "Vietnamese", "Tiếng Việt"),
    Language("tr", "Turkish", "Türkçe"),
    Language("nl", "Dutch", "Nederlands"),
)


def by_code(languages: tuple[Language, ...]) -> dict[str, Language]:
    return {lang.code: lang for lang in languages}

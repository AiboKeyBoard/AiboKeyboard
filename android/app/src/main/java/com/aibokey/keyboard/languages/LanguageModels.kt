package com.aibokey.keyboard.languages

enum class Quality { GOOD, LIMITED }

data class Language(
    val code: String,
    val name: String,
    val nativeName: String,
    val quality: Quality = Quality.GOOD,
    val detection: Boolean = true,
) {
    val shortLabel: String get() = code.substringBefore('-').uppercase()
}

object Languages {
    const val AUTO = "auto"

    /**
     * Offline fallback mirroring the backend registry. The list from GET /api/v1/languages replaces it
     * whenever the server is reachable, so capabilities are never assumed beyond what the server reports.
     */
    val bundled: List<Language> = listOf(
        Language("en", "English", "English"),
        Language("si", "Sinhala", "සිංහල", Quality.LIMITED),
        Language("ta", "Tamil", "தமிழ்", Quality.LIMITED),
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
        Language("bn", "Bengali", "বাংলা", Quality.LIMITED),
        Language("id", "Indonesian", "Bahasa Indonesia"),
        Language("ms", "Malay", "Bahasa Melayu"),
        Language("th", "Thai", "ไทย"),
        Language("vi", "Vietnamese", "Tiếng Việt"),
        Language("tr", "Turkish", "Türkçe"),
        Language("nl", "Dutch", "Nederlands"),
    )
}

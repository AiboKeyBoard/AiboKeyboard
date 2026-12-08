# Testing

## Summary of the latest run (2026-10-12, Windows 11 host)

| Suite | Command | Result |
| --- | --- | --- |
| Backend unit/integration (provider HTTP mocked with respx) | `pytest -q` in `backend/` | 65 passed, 3 skipped (live tests) |
| Backend container | `docker build` + run with `TRANSLATION_PROVIDERS=mock` | Healthy; `/health` and `/api/v1/translations` OK; runs as uid 10001, read-only FS |
| Android JVM tests | `gradlew :app:testDebugUnitTest` | 113 passed (13 classes), re-run 2026-11-17 |
| Android emulator tests | `gradlew :app:connectedDebugAndroidTest` | 16 passed, 0 skipped (Pixel 9 AVD, Android API 37, backend in mock mode), re-run 2026-11-17 |
| Screen translation, manual | Keyboard screen icon in the Settings app → Android consent ("Share entire screen") → results | Debug build + mock backend: Settings text recognised and translated, status bar dropped, mock banner shown; afterwards no capture service, notification or active projection (`dumpsys`). Screenshots: [keyboard toolbar](screenshots/keyboard-toolbar.png), [consent](screenshots/screen-consent.png), [results](screenshots/screen-translation-result.png) |
| Release build | `gradlew :app:assembleRelease` (R8 minify + resource shrink) | Builds (45 MB universal APK). Signed locally with the debug key: share-to-translate error path worked, and screen capture + OCR ran under R8 (no backend configured, so it ended in the "service unavailable" message as expected) |
| Secrets check | key-pattern search over the source tree and unpacked debug/release APKs, with a known string as positive control | No API keys or provider hosts in source (except placeholders and dummy test values) or in either APK |

**Not done:** live calls to DeepSeek or OpenRouter (no keys were available), a human quality review of real
translations, physical-device testing, testing on API levels below 37, TalkBack walk-through by a screen-reader user.

## Backend

```powershell
cd backend
python -m venv .venv
.\.venv\Scripts\pip install -r requirements-dev.txt
$env:PYTHONIOENCODING="utf-8"      # Windows consoles: avoids cp1252 errors printing Sinhala test names
.\.venv\Scripts\python -m pytest -q
```

What is covered (`backend/tests/`):

- `test_translations.py`: request validation, natural/direct prompts, politeness hint, unsupported languages and
  pairs, text limits, provider error mapping (timeout, 429 with Retry-After, 5xx, auth, content filter, truncated
  output, runaway output, invalid JSON, code-fenced JSON, empty content), retries, fallback from DeepSeek to
  OpenRouter, no fallback on rejection, missing keys, a dropped URL sets `uncertain`, oversized and chunked bodies
  rejected with 413, validation errors never echo user text.
- `test_screen_translations.py`: de-duplication, batching, per-segment partial failure, individual retry of items
  missing from a batch, whitespace segments skipped, all-failed → single error, segment/size limits, unique ids.
- `test_languages_and_detection.py`: capability list and quality flags, cache header, detection with
  `confidence: null`, undetermined language, invalid detection output, mock labelling.
- `test_platform.py`: error envelope for 404/405, server-generated request ids, OpenAPI coverage, docs disabled in
  production, rate limiting (including spoofed `X-Forwarded-For`), log redaction, **request text never appears in
  logs**, mock refused in production.
- `test_user_credentials.py`: a caller's own provider key is forwarded to the chosen provider, its connection
  pool is closed after success and failure on all three endpoints, such requests share one concurrency limit,
  malformed credentials are rejected before any provider call, the key never appears in a response.
- `test_quality_dataset.py`: dataset is well-formed and covers the required categories.

### Live provider tests (opt-in, cost money)

```powershell
$env:RUN_LIVE_TESTS="1"; $env:DEEPSEEK_API_KEY="..."; .\.venv\Scripts\python -m pytest -m live tests/test_live_provider.py
```

These have **not** been run in this repository.

### Translation quality

`backend/tests/quality/dataset.json` has 34 cases: Sinhala script, Singlish, code-mixed Sinhala/English,
English→Sinhala/Japanese/Korean/Tamil, politeness, idioms, URLs, numbers, emoji and prompt-injection attempts.
Each case has notes and optional `must_contain` / `must_not_contain` checks (for example, a URL must survive).

```powershell
.\.venv\Scripts\python tests/quality/evaluate.py --base-url http://localhost:8000 --out quality-report.md
```

The script calls the running backend and writes a Markdown sheet for a bilingual reviewer to score
adequacy/fluency/tone. It only automates the mechanical checks; it does not claim to score meaning. No report from a
real provider is included because none has been produced yet.

## Android

```powershell
cd android
$env:JAVA_HOME="C:\Program Files\Android\Android Studio\jbr"   # JDK 21; newer system JDKs are too new for AGP
.\gradlew.bat :app:testDebugUnitTest
```

JVM tests (`android/app/src/test/`):

| Class | Covers |
| --- | --- |
| `TranslationRepositoryTest` | Real Retrofit against MockWebServer: wire format, every backend error code, Retry-After, non-JSON errors, timeouts, dropped connections, offline/metered short-circuit, local validation, mock flag |
| `TranslationControllerTest` | Stale responses never replace newer ones, cancel, retry, mode switch + session cache, cache cleared on session end, sensitive fields block requests, code-point-aware preview editing |
| `SourceCaptureTest` | Fake editor: capture of selection vs. surrounding text, exact replacement, refusal when text/cursor/selection changed, truncated windows, surrogate pairs at the window edge |
| `InputFieldPolicyTest` | Password / visible / web / numeric password and incognito are sensitive; Enter action; numeric layouts; auto-caps |
| `KeyboardModelTest` | Shift once / double-tap caps lock / timeout, auto-caps never overrides caps lock, symbols, three-mode script cycle (English → Sinhala → Singlish) and direct selection, same bottom row on every layout, rows fit 10 key units, script and letters key labels, Singlish key hints only on the Latin page, top-row digits when held |
| `BackspaceUnitTest` | One backspace removes a whole emoji (single and multi-code-point, only the last of several flags, after long text) but only one code point of Latin or Sinhala text |
| `EmojiDataTest` | Every category has emoji and a distinct tab, no emoji is listed twice, no entry contains plain text, and one backspace removes exactly what one tap typed |
| `TranslationApiCredentialsTest` | The client key is sent with translation, detection and screen translation only, never with the language list or health check, and never when missing or not header-safe |
| `SinhalaPhoneticTest` | Golden table for [phonetic scheme v2](sinhala-phonetic-spec.md): every vowel and consonant (all 41, including ඞ ඦ ඬ), pili, `ru` → ෘ only after a consonant, ං/ඃ, rakaransaya/yansaya (ZWJ sequences), plain repaya, sannaka letters and plain clusters, everyday words, every example in the alphabet guide, capitals, pass-through characters, key hints |
| `SinhalaComposerTest` | Backspace undoes one keystroke (a long-pressed letter is one step), finish/clear, engine accepts letters only, long-word limit, direct engine never composes |
| `SinhalaSkeletonTest` | Chat spellings reach the intended word (wada→වැඩ, lanka→ලංකා, hoda→හොඳ, budda→බුද්ධ ...), different words stay apart, NFC handling |
| `SinhalaRomanizerTest` | Sinhala words written the chat way (ගෙදර → gedara, හොඳ → honda), alternative spellings (hoda, kema, adha, vada) |
| `SinglishSuggesterTest` | Singlish words from the Sinhala list, completions, Sinhala-script reading last, no autocorrect, spelling variants not offered as suggestions, English words in Singlish, learned spellings, prediction, English mode noticing Singlish |
| `SinhalaSuggesterTest` | Typed form first, ranking by frequency, autocorrect only for unknown forms, completions, learned words, limits |
| `EnglishSpellerTest` | Swaps, missing apostrophe, two-edit fallback, typo-likelihood ranking, capitalisation, completions, learned words |
| `AutoCorrectTest` | Never names mid-sentence or parts of URLs, emails, handles, numbers |
| `TextEditsTest` | Backspace-slide word boundaries: trailing spaces, punctuation stays with its word, Sinhala words, never past the start |
| `NextWordsTest` | Predictions need two uses, case-insensitive matching, Sinhala pairs, decay when full, round trip, previous word only after a finished word and a space |
| `UserDictionaryTest`, `UserWordsStoreTest` | Learning thresholds, trimming, round trip, per-language files, clear all |
| `DictionariesTest`, `SuggestionRunnerTest` | Lazy asset loading, missing asset, stale results dropped |
| `DictionaryAssetsTest` | The real shipped word lists: sizes, key words, and real suggestions (wada → වැඩ, teh → the, recieve → receive), Singlish recognised in English mode (ehema, wadak, nisa stay; teh, dknt are still corrected) and Singlish mode |
| `LanguageSelectionTest` | Favorites → recents → all, unsupported recents dropped, accent-insensitive search in English and native names |
| `LanguageRepositoryTest` | Server list replaces the bundled list, cached offline, corrupt cache ignored, failures keep the current list |
| `SettingsRepositoryTest` | Real DataStore on a temp file: defaults, same-language pair prevention, swap, bounded recents, favorites, reset keeps onboarding |
| `ScreenSegmentBuilderTest` | OCR block reading order (rows, chat bubbles), status-bar and letterless filtering, line normalisation, segment/total limits with dropped count, truncation without splitting surrogate pairs |
| `ScreenTranslationRepositoryTest` | MockWebServer: request carries only ids and text, ok/skipped/error mapped in screen order, missing segments reported, whole-request errors, offline/empty short-circuit |

### Emulator tests

`android/app/src/androidTest/.../TranslationKeyboardImeTest` enables the AIbokey IME via shell, opens a debug-only
activity with a text field and a password field (`src/debug/`, not in release builds), and taps keys through their
accessibility nodes. It covers typing and backspace, shift and symbols, the Sinhala layout, Singlish composing
(`kaa` → කා, backspace steps back, space finishes the word), the emoji panel (typing a flag and a heart, each removed
by one backspace), password-field lockout, empty-field message, translate → preview → insert only on confirm, and
refusal to insert after the text changed.

The two translation tests need the backend reachable from the emulator in **mock** mode; they are skipped (not
failed) otherwise.

`KeystoreSecretCipherTest` exercises the real Android Keystore cipher used for stored secrets: round trip without
plaintext at rest, a fresh ciphertext each time, and rejection of modified, truncated or foreign data.

`MlKitOcrEngineTest` runs the bundled ML Kit models on text drawn into a bitmap: Latin lines come back in reading
order through `ScreenSegmentBuilder`, the Japanese model reads Japanese, and a blank image yields no segments.

The MediaProjection capture itself is not automated: Android's consent dialog belongs to System UI and differs
between versions, so it was exercised by hand (see the summary table).

```powershell
# terminal 1 (backend/)
$env:TRANSLATION_PROVIDERS="mock"; .\.venv\Scripts\python -m uvicorn app.main:create_app --factory --port 8080
# terminal 2 (android/), with an emulator running
.\gradlew.bat :app:connectedDebugAndroidTest -PaibokeyDebugApiUrl=http://10.0.2.2:8080
```

Tips from getting this to pass:

- Use a hardware-accelerated emulator (`-gpu host`) with at least 4 GB RAM. With software rendering, system apps
  showed "isn't responding" dialogs over the test activity. The test dismisses such dialogs, but slow emulators
  still time out.
- Disable animations (`settings put global window_animation_scale 0`, same for `transition_animation_scale`,
  `animator_duration_scale`).
- Right after installing, `ime enable` can report "Unknown input method" for a few seconds.

## Manual checks still recommended before a release

- Real-provider translations for the quality dataset, reviewed by native speakers (Sinhala/Singlish especially).
- Physical devices with gesture and 3-button navigation, small screens, landscape, dark mode, large font sizes.
- TalkBack: explore keys, translate, insert.
- Popular messaging apps (WhatsApp, Messenger, Telegram, SMS): insert replaces exactly the typed message.
- Screen translation on real chat screens in each OCR script, on Android 10–13 (older consent dialog), with
  "Share one app", and in apps that block capture (expect the "No readable text" message).

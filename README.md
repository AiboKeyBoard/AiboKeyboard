# AIbokey

An Android keyboard that translates what you type before you send it, plus a small FastAPI backend that talks to
LLM translation providers (DeepSeek, OpenRouter). Type in Sinhala, Singlish or any supported language, tap
**Translate**, review or edit the result, tap **Insert**, and send it yourself.

> Status: Production-oriented. Google Sign-In, Freemium + Google Play Billing quotas, Azure-ready FastAPI backend with
> PostgreSQL, and Play Store package id `com.aibokey.keyboard`. Real-provider translation quality should still be
> measured with your API keys before a wide release. See [Known limitations](#known-limitations).

## What works today

| Feature | State | How it was verified |
| --- | --- | --- |
| Keyboard (Kotlin `InputMethodService`): QWERTY, symbols, shift / caps lock, rolling multi-touch, key repeat, haptics | Implemented | Emulator UI tests (API 37) + JVM tests |
| Sinhala phonetic typing (Singlish → Sinhala while typing, on the same QWERTY keys, with key hints, step-back backspace, rakaransaya/yansaya) | Implemented on `udula` | JVM golden tests ([scheme](docs/sinhala-phonetic-spec.md)); emulator test written, see [testing](docs/testing.md) |
| Word suggestions and spell check, offline (Sinhala ~60k words from Wikipedia + everyday words, English ~69k from SCOWL): chat spelling finds the intended word (`wada` → වැඩ, `lanka` → ලංකා, `hoda` → හොඳ), English typos (`teh` → the), optional autocorrect with Backspace undo, local learning, long-press letter variants | Implemented on `udula` | JVM tests incl. real-dictionary checks; strip and long-press not yet run on a device |
| Translate in the keyboard: preview, edit, natural/direct toggle, insert only on confirm | Implemented | Emulator end-to-end test against the backend in mock mode |
| Insert is refused if the message changed after translating | Implemented | JVM + emulator tests |
| Translation disabled in password / PIN / incognito fields | Implemented | JVM + emulator tests |
| Language picker (search, favorites, recents, swap, auto-detect) in app and keyboard | Implemented | JVM tests for ordering, search and settings rules; UI not exercised by automated tests |
| Incoming-message translator: share sheet, text-selection "Translate with AIbokey", paste button, manual | Implemented | Release-build smoke test on emulator (share flow, error path) |
| Onboarding / activation, settings, privacy, help screens | Implemented | Onboarding seen on emulator; other screens compile but have no automated UI tests |
| Backend `POST /api/v1/translations`, `GET /api/v1/languages`, `POST /api/v1/languages/detect`, `POST /api/v1/screen-translations`, `GET /health` | Implemented | 65 pytest tests with mocked provider HTTP |
| DeepSeek and OpenRouter providers with fallback | Implemented | Mocked HTTP only; live test is opt-in and has not been run |
| Screen translation: one-shot capture after Android's consent dialog, on-device OCR (ML Kit: Latin, Chinese, Japanese, Korean, Devanagari), batch translation, results with copy | Implemented; started from the keyboard toolbar, a Quick Settings tile or the app | OCR emulator tests on rendered text; JVM tests for segment ordering/limits and the API mapping; manual emulator run of the full flow in debug (mock backend) and release builds (screenshots in [docs/screenshots](docs/screenshots)) |

**After Translate** (Settings) decides what happens when the translation of your message is ready: **Review**
(you tap Insert), **Insert** (it replaces your message), or **Insert & send** (default: it replaces your message and
presses Send when the app's Enter key is a Send action; in apps like WhatsApp you tap their send button).
Uncertain translations are always shown for review first.

**Translate copied messages** (Settings, on by default): when you copy a message and open the keyboard, it is
translated into your own language and shown with the original. Passwords, codes, links, text marked sensitive,
older copies and text already in your language are skipped.

## Repository layout

```
android/   Android app + keyboard (Kotlin, Jetpack Compose for app screens, custom View for keys)
backend/   FastAPI service, provider adapters, tests, quality dataset
docs/      architecture, api, privacy, testing, deployment
```

## Quick start

### 1. Backend

Requirements: Python 3.12 (or Docker).

```powershell
cd backend
python -m venv .venv
.\.venv\Scripts\pip install -r requirements-dev.txt
copy ..\.env.example ..\.env        # then edit ..\.env and set DEEPSEEK_API_KEY and/or OPENROUTER_API_KEY
.\.venv\Scripts\python -m uvicorn app.main:create_app --factory --port 8000 --env-file ..\.env
```

No API key yet? Run with clearly labelled fake output:

```powershell
$env:TRANSLATION_PROVIDERS="mock"; .\.venv\Scripts\python -m uvicorn app.main:create_app --factory --port 8000
```

With Docker (from the repository root, after creating `.env`):

```powershell
docker compose up --build
```

Check it: `curl http://localhost:8000/health` should return `{"status":"ok","translation_available":true}`.

Docker publishes the API on `127.0.0.1` only (the emulator still reaches it via `10.0.2.2`). To test from a physical
phone on your Wi-Fi, set `API_BIND=0.0.0.0` in `.env`; anyone on that network can then reach the API.

> Windows: if binding port 8000 fails with "access forbidden" (WinError 10013), that port is inside a Hyper-V
> reserved range (`netsh interface ipv4 show excludedportrange protocol=tcp`). Use another port, e.g. `--port 8080`
> or `API_PORT=8080` for Docker, and build the app with the matching URL (below).

### 2. Android app

Requirements: Android Studio (its bundled JDK 21), Android SDK 36. Min Android 8.0 (API 26).

```powershell
cd android
$env:JAVA_HOME="C:\Program Files\Android\Android Studio\jbr"
.\gradlew.bat :app:installDebug
```

Debug builds call `http://10.0.2.2:8000` (the host machine as seen from the emulator). Override it with
`-PaibokeyDebugApiUrl=http://10.0.2.2:8080` or, for a phone on the same Wi-Fi, your computer's LAN address
(for example `-PaibokeyDebugApiUrl=http://192.168.1.20:8000`; start the backend with `--host 0.0.0.0` and allow
Python through Windows Firewall on private networks). Cleartext HTTP is allowed only in debug builds (add your LAN IP to
`android/app/src/debug/res/xml/network_security_config.xml`); release builds
require HTTPS.

Release builds require HTTPS: `.\gradlew.bat :app:assembleRelease -PaibokeyApiUrl=https://your-api.example.com`
(see [docs/deployment.md](docs/deployment.md)).

### 3. Enable the keyboard

Open **AIbokey** and follow the activation steps, or: Settings → System → Keyboard → On-screen keyboard →
Manage keyboards → enable **AIbokey Keyboard**, then pick it with the keyboard switcher.

Android shows a standard warning that a keyboard "may be able to collect all the text you type". AIbokey only
sends text when you tap Translate; see [docs/privacy.md](docs/privacy.md).

### 4. Translate text on your screen

Tap the screen-capture icon (a frame around lines of text) in the keyboard toolbar, the **Translate screen** Quick Settings tile (add it via the tile editor),
or **Translate my screen** in the app. Android asks to share your screen; choose **Share entire screen**. AIbokey
grabs one frame, reads the text on the device, and shows the translations. Only the recognised text is sent to the
backend, never the image.

## Tests

```powershell
# Backend (from backend/)
$env:PYTHONIOENCODING="utf-8"; .\.venv\Scripts\python -m pytest -q

# Android JVM tests (from android/)
.\gradlew.bat :app:testDebugUnitTest

# Android emulator tests: start an emulator and the backend in mock mode first
.\gradlew.bat :app:connectedDebugAndroidTest -PaibokeyDebugApiUrl=http://10.0.2.2:8080
```

Details, latest results and what is not covered: [docs/testing.md](docs/testing.md).

## Known limitations

- **Translation quality is unmeasured.** The 34-case dataset in `backend/tests/quality/` and
  `tests/quality/evaluate.py` produce a human-review sheet; they have not been run against a real provider here.
- **Sinhala, Tamil and Bengali are marked "limited"**: LLM quality for these languages, and especially for romanized
  Singlish, varies by model. The app shows a "please review" note for them.
- **DeepSeek data retention is not verified** by this project; read their current policy before deploying.
- **Screen translation cannot read Sinhala, Tamil, Arabic, Thai or Cyrillic script**: ML Kit has no on-device model
  for them. You pick the script of the text on screen (Latin by default); results for the wrong script are poor.
- Screen translation asks for Android's screen-sharing consent **every time** (an Android 14+ rule for one-shot
  captures). Apps that block screenshots (banking, some chat apps, incognito tabs) capture as black and yield no text.
  Results are shown as a list, not overlaid on the original app.
- OCR adds about 11 MB of native code per CPU architecture: the universal release APK is about 45 MB. A Play App
  Bundle delivers one architecture per device (estimated, not measured with bundletool, at roughly 14 MB extra).
- **Three modes on one key**: ABC (English), සිං (Latin keys composed into Sinhala with
  [phonetic scheme v2](docs/sinhala-phonetic-spec.md)) and Singlish (Sinhala kept in English letters, with Singlish
  suggestions made from the Sinhala word list and no autocorrect). English mode also notices Singlish words and does
  not correct them into English. There is no alphabetic or Wijesekara Sinhala layout.
- **Sinhala keys are exact; suggestions do the guessing**: `sinhala` types සින්හල and the strip offers සිංහල. The
  Sinhala word list comes from formal Wikipedia text plus a hand-written everyday list, so slang coverage is limited
  until users teach it words. The scheme ([research](docs/sinhala-typing-research.md)) needs native-speaker review.
- Next-word prediction learns from your own typing (it starts empty). No glide typing, voice input or number row.
- The emoji panel is a fixed set in eight categories: no recents, search or skin-tone picker.
- There is no dedicated keyboard-switch key: press and hold the script key, then slide to ⌨, to switch to another
  keyboard.
- Translation history is not stored (by design in this version).
- Screen translation on Free is gated by `FREE_MONTHLY_SCREEN_QUOTA` (default 0 → Plus required).

## Documentation

- [Product direction and delivery plan](docs/product-plan.md) — preserves the working English keyboard; plans Sinhala, AI, voice and paid features
- [Sinhala phonetic typing scheme](docs/sinhala-phonetic-spec.md)
- [Sinhala alphabet on the keyboard, with examples](docs/sinhala-keyboard-alphabet.md)
- [Dictionary sources and licences](docs/dictionary-sources.md)
- [Themes and paid entitlements](docs/themes-and-entitlements.md)
- [Language understanding and correction quality](docs/ai-input-quality-plan.md)
- [Competitor research and Play Store planning, 24 October 2026](docs/product-research-2026-10-24.md)
- [Architecture](docs/architecture.md)
- [API reference](docs/api.md)
- [Privacy](docs/privacy.md)
- [Testing](docs/testing.md)
- [Deployment](docs/deployment.md)

# Architecture

```
┌──────────────────────── Android device ────────────────────────┐        ┌──────────── Backend (FastAPI) ────────────┐
│                                                                 │        │                                           │
│  Any app's text field                                           │        │  /api/v1/translations                     │
│        ▲ InputConnection                                        │ HTTPS  │  /api/v1/languages[/detect]               │
│  TranslationKeyboardService (IME) ──┐                           │ ─────▶ │  /api/v1/screen-translations   ──▶ ProviderChain
│  App screens (Compose) ─────────────┼─▶ TranslationRepository ──┼────────│  /health                         DeepSeek → OpenRouter
│  IncomingTranslationActivity ───────┘     (Retrofit/OkHttp)     │        │                                  (or Mock in dev)
│                                                                 │        │  middleware: request id, body limit,      │
│  DataStore: preferences + cached language list                  │        │  rate limit, redacted logging             │
└─────────────────────────────────────────────────────────────────┘        └───────────────────────────────────────────┘
```

The server's provider API keys exist only on the backend. The APK contains only the backend's base URL and the Google
Web client id. Users sign in with Google; the backend enforces Freemium / Plus quotas and verifies Play Billing
purchases. JWT access/refresh tokens are stored encrypted on device (Android Keystore).

## Android

Single Gradle module `android/app`, package `com.aibokey.keyboard`. The keyboard service and the app activities
run in the same process and share one `AppContainer` (manual dependency injection in `AIbokeyApp`).

| Package | Responsibility |
| --- | --- |
| `keyboard/` | The IME: `TranslationKeyboardService`, canvas-drawn `KeyboardView`, `KeyboardLayouts`, `KeyboardModel` (shift/script/layout state), `EmojiPanel` + `EmojiData`, `BackspaceUnit`, `InputFieldPolicy`, `SourceCapture`, `TranslationController` |
| `keyboard/engine/` | `InputEngine` boundary: `DirectEngine` (commit each key: English, symbols) and `SinhalaPhoneticEngine`. New input languages plug in here |
| `keyboard/sinhala/` | `SinhalaPhonetic` (deterministic Singlish → Sinhala transliteration, key hints, long-press variants) and `SinhalaComposer` (keystroke groups of the current word) |
| `keyboard/suggest/` | Offline suggestions: `WordList` (dictionary assets), `SinhalaSkeleton` + `SinhalaSuggester`, `EnglishSpeller`, `SinglishSuggester` (Singlish in English letters, built from the Sinhala list by `SinhalaRomanizer`) and `EnglishWithSinglish` (English mode that notices Singlish), `UserDictionary` / `UserWordsStore` (learned words), `Dictionaries` (lazy loading per `SuggestLanguage`), `SuggestionRunner` (background, stale results dropped), `AutoCorrect` (safety rules), `NextWords` (learned word pairs) and `BundledPairs` (shipped word pairs), combined by `ContextPairs` for context and next-word prediction |
| `translation/` | Retrofit API, DTOs, `DefaultTranslationRepository` (validation, network checks, error mapping), user-facing error strings |
| `languages/` | Bundled fallback list, server-driven `LanguageRepository`, picker ordering/search (`LanguageSelection`) |
| `settings/` | `SettingsRepository` over Jetpack DataStore |
| `screen/` | `ScreenCaptureService` (one-frame MediaProjection capture), `MlKitOcrEngine`, `ScreenSegmentBuilder` (reading order, filtering, limits), `ScreenTranslationRepository`, Quick Settings tile |
| `ui/` | Compose screens: onboarding, home, language picker, translator (test + incoming), screen translation, settings, privacy, help |

### Keyboard translation flow

1. User taps **Translate** in the keyboard toolbar.
2. `InputFieldPolicy` has already classified the field. Password, PIN and incognito fields are *sensitive*: the panel
   says translation is off and nothing is read or sent.
3. `SourceCapture.capture` reads the selection, or else the text before and after the cursor (up to 2000 chars per
   side), into a `SourceSnapshot`. It never splits a surrogate pair at the window edge.
4. `TranslationController.translate` assigns a generation number and calls the repository. A response from an older
   generation is dropped, so a slow reply can never overwrite a newer one. Cancel, a new request, leaving the field,
   or the field becoming sensitive all invalidate the in-flight request.
5. The panel shows the translation with notes: mock output, provider-flagged uncertainty, limited-quality languages.
   The user can edit it (keys then type into the preview), switch natural/direct (cached per session), retry,
   or dismiss.
6. **Insert** calls `SourceCapture.replace`: inside a batch edit it finishes composing, re-reads the field and
   verifies it still matches the snapshot, then deletes exactly the captured range and commits the translation.
   If the user typed or moved the cursor since translating, nothing is replaced and the panel says so.
7. **After Translate** (setting): Review (step 6 waits for Insert), Insert (replace at once), or Insert & send
   (replace, then `performEditorAction(IME_ACTION_SEND)` only when the field's Enter action is Send; other apps
   keep their own send button, which a keyboard cannot press). Uncertain or mock translations always wait for
   review. Otherwise Enter sends the editor's own action only when the user presses Enter.

The session cache of translations lives in memory and is cleared when the input session ends.

### Sinhala phonetic typing

In Sinhala phonetic mode the keyboard shows the English QWERTY keys (`LayoutId.LATIN` with `Script.SINGLISH`, the same rows,
so geometry and touch handling are identical) with a Sinhala hint on each key. Letters go to `SinhalaPhoneticEngine`,
which keeps the raw keystrokes of the current word and shows `SinhalaPhonetic.transliterate(raw)` as the editor's
composing text (`setComposingText`). Backspace removes one raw keystroke. Space, Enter, punctuation, symbols, script
or keyboard switch, Translate, screen translation and hiding the keyboard finish the word (`finishComposingText`).
If the cursor moves or the app changes the text (`onUpdateSelection` no longer matches the composing word), the word
is kept as written and composition restarts. In the translation preview's edit mode the word is composed inside the
preview instead of the editor. Everything is local; nothing is sent while typing. Scheme: [sinhala-phonetic-spec.md](sinhala-phonetic-spec.md).

### Suggestions and spell check

The top row holds the tools or, while a word is being typed, the suggestion strip: [tools] [typed word] [best]
[second]. Translate stays visible at the end of the row. Suggestions are computed off the main thread by
`SuggestionRunner`; a newer keystroke cancels an older request.

- **Sinhala:** typed keys are transliterated exactly (always the first candidate), then reduced to a lossy Latin
  "skeleton" by `SinhalaSkeleton` (ද/ඩ → d, න/ණ/ං → n, long = short vowels, sannaka nasals optional...). Dictionary
  words are indexed by the same skeleton, so `wada` finds වැඩ and `hoda` finds හොඳ with one rule table for both sides.
  Words starting with the skeleton follow as completions, then words one letter away.
- **English:** the word before the cursor (English keeps committing keys directly, no composing), decoded like
  Gboard (`TouchDecoder`, after Ouyang et al. 2017): the keyboard records where on each key the finger landed, a
  Gaussian spatial model scores each tap against every key, and a trie search with edit costs finds words reachable
  through neighbouring keys, missing letters (cheap for doubled letters), extra taps (cheap for repeated letters) and
  swaps; apostrophes are optional. Score = typing cost + 0.6 × rarity (subtitle frequencies). The typed word is
  scored too and only replaced when the best candidate wins by a margin, plus more if the typed word is real.
- **Mixed Sinhala/English:** in Sinhala mode each word is also looked up in English; it stays English (shown first,
  applied at Space) when its English probability beats the Sinhala readings by a bias that depends on the previous
  word (after Sinhala ×30, after English ×1, otherwise ×4; short words ×5 unless after English). Otherwise the
  English word is offered in the last slot.
- **Autocorrect** (off by default) replaces a word at Space only if it is unknown and has a close, common correction;
  never names mid-sentence or parts of URLs, emails, handles or numbers. Backspace right after restores the typed
  word, which is then not corrected again in that session.
- **Learning:** picked suggestions are learned at once; an unknown word is learned after three uses only when the
  keyboard had no correction for it (so repeated typos are not learned); each undone autocorrection counts as one
  use of the typed spelling (see privacy.md).
- **Field rules:** `InputFieldPolicy.allowSuggestions` is off for passwords, email/URL fields and
  `TYPE_TEXT_FLAG_NO_SUGGESTIONS`; `allowLearning` is also off in incognito fields.
- Dictionaries: `assets/dictionaries/si.tsv` and `en.tsv`, built by `tools/dictionary/` (sources and licences in
  [dictionary-sources.md](dictionary-sources.md)). Adding a language = a new `SuggestLanguage` with its asset and a
  `WordSuggester`.

### Long-press variants

Holding a key in Sinhala phonetic mode (350 ms) opens a bar of related letters drawn on the keyboard canvas
(`d`: ද ඩ ධ ඪ ඳ ඬ, `n`: න ණ ඤ ඥ ඞ ං ...). The list is the scheme's own key sequences, displayed through the
transliterator, so it always matches what typing produces. A picked letter is typed as one keystroke group behind an
internal separator character, so it never merges with earlier keys and one Backspace removes it. Each variant is also
an accessibility action on the key.

### Keyboard view

`KeyboardView` draws all keys on one canvas (no per-key views) and supports multiple pointers (rolling typing),
key repeat for backspace and nearest-key fallback for taps in gaps. Each key is exposed to accessibility services as an
`ExploreByTouchHelper` virtual view with a spoken label ("Shift on", "Delete", the editor's action for Enter, ...),
and the tree is invalidated when the layout, shift state or editor action changes. The UI tests drive the
keyboard through these accessibility nodes.

Every row is 10 key units wide and the bottom row is the same on every layout: mode key, emoji, script, comma,
space, full stop, Enter. The space bar shows the language being typed and the script key shows the mode it switches
to: ABC (English) → `සිං` (Sinhala letters) → Singlish (English letters) → ABC. Enter shows the editor's action
(search, send, next, previous, done). Holding the script key opens a menu with the other two modes and, when Android
offers it, ⌨ for the next keyboard; it replaces a dedicated globe key.

`EmojiPanel` replaces the keys at exactly the keyboard's height, so the IME window does not resize. It lists a fixed
set from `EmojiData` in eight categories and hides emoji the device font cannot draw (`Paint.hasGlyph`). The keyboard
view stays laid out but invisible while the panel or the language picker is shown.

`BackspaceUnit` decides how much one backspace removes: a whole emoji (flag pair, variation selector, skin tone or
ZWJ sequence, found with `BreakIterator`), otherwise a single code point, so Sinhala vowel signs are still deleted
one at a time. The service only reads the text before the cursor for this in non-sensitive fields.

On Android 15+ IME windows are edge-to-edge; the root view is padded by navigation-bar and display-cutout insets so
the bottom row never sits under the system's hide-keyboard / switcher buttons.

### Incoming messages

`IncomingTranslationActivity` handles `ACTION_SEND` (text/plain) and `ACTION_PROCESS_TEXT`, i.e. the share sheet and
the text-selection toolbar. It opens the translator in "incoming" mode: source auto-detect, target = the user's own
language, translated immediately because the user explicitly chose to share the text. The in-app translator also
has a **Paste** button that reads the clipboard only when tapped. There is no accessibility service.

**Copied messages:** while the keyboard is visible it listens for clipboard changes, and it checks the clipboard
when it opens (`translateCopiedMessage`). `CopiedText.shouldTranslate` accepts only recent (2 min), non-sensitive
text that is not LinguaFlow's own copy, not password/code/link-like and not already in the user's language. It is
translated with source auto and target = the user's language (`Origin.CLIPBOARD`); the panel shows the original
and offers Copy, never Insert. Each clip (timestamp + text hash) is handled once.

**Clipboard history:** the keyboard's clipboard button opens `ClipboardPanel` in place of the keys (like the emoji
panel). `ClipboardHistory` keeps recent copies for an hour (at most 30) and pinned copies until unpinned (at most 30),
newest first. The service records the system clip from a listener registered for the service's lifetime and when the
keyboard opens; as the default keyboard it may read the clipboard. Copies marked sensitive, one-time codes and
password-like words are never kept; each system clip is recorded once, so a deleted copy does not come back. The
history is stored in `clipboard_history.tsv` in the app's files dir (excluded from backup) and never leaves the phone.
Settings → Keyboard → Clipboard history turns it off and deletes it; the button then pastes the current clip as before.

### Screen translation

1. Entry points: the keyboard toolbar's screen icon (the keyboard hides itself first), the **Translate screen**
   Quick Settings tile, or the app. All open `ScreenTranslationActivity`, a translucent activity in its own task that
   draws nothing until the capture is done, so the frame shows the app underneath rather than AIbokey.
2. The activity launches `MediaProjectionManager.createScreenCaptureIntent()`. Android shows its consent dialog on
   every capture; declining closes the activity.
3. On consent, `ScreenCaptureService` starts as a foreground service of type `mediaProjection` (required since
   Android 10, and before obtaining the projection since Android 14). It mirrors the screen into an `ImageReader`,
   waits 350 ms for the consent dialog to animate away, takes the newest frame (3 s timeout), then releases the
   virtual display and projection and stops itself. The bitmap is handed over through an in-process
   `ScreenCaptureBus` keyed by a session id; it is never written to disk or put in an `Intent`.
4. `MlKitOcrEngine` runs the bundled ML Kit recognizer for the script the user picked (Latin, Chinese, Japanese,
   Korean or Devanagari; remembered in settings). Switching script re-runs OCR on the held bitmap without a new
   capture.
5. `ScreenSegmentBuilder` drops blocks in the status bar and blocks without letters, orders blocks top-to-bottom and
   left-to-right within a row, and applies the backend's limits (50 segments, 1000 characters each, 8000 total),
   reporting how many blocks were left out.
6. `ScreenTranslationRepository` sends the segments to `POST /api/v1/screen-translations` with source `auto` and the
   user's own language as target. Per-segment `ok` / `error` / `skipped` results are mapped back in screen order;
   a segment missing from the response is shown as an error rather than hidden.
7. Results are a list of cards (translation, original, uncertainty note, copy). The target language can be changed,
   which re-translates the same segments. Nothing is saved; the bitmap reference is dropped when the screen closes.

## Backend

```
app/
  main.py            create_app(): settings, provider chain, middleware, routers, lifespan
  api/routes.py      thin HTTP layer + rate limiting
  services/          TranslationService: validation against provider capabilities, limits, screen batching
  providers/         OpenAICompatibleProvider (DeepSeek, OpenRouter), MockProvider, ProviderChain, prompts, output checks
  schemas/           Pydantic request/response models (extra fields rejected)
  security/          request-id + body-size middleware, token-bucket limiter, log redaction
  config/settings.py environment configuration
```

- **Providers.** DeepSeek and OpenRouter both expose OpenAI-compatible chat completions, so one adapter handles both,
  with per-provider headers/body (`thinking: disabled` for DeepSeek, attribution headers for OpenRouter). Responses are
  requested as JSON objects and parsed strictly. Timeouts, 429 and 5xx errors are retried with backoff (honouring
  `Retry-After`, capped). Any remaining failure (timeout, outage, rate limit, bad key, invalid output) falls
  through to the next provider in `TRANSLATION_PROVIDERS`. A content rejection does not, since another provider
  should not be used to get around it.
- **Prompting.** The user's text is passed as data; the system prompt says to translate it and to ignore any
  instructions inside it. Natural mode allows idiomatic rephrasing; direct mode stays close to the source.
  Singlish is treated as Sinhala.
- **Output checks.** URLs and e-mail addresses in the source must survive translation, and the output length must
  be plausible. A failed check sets `uncertain: true` rather than silently passing bad output.
- **Capabilities.** `GET /languages` returns the intersection of what the configured providers support, with
  quality flags. The client never assumes a language works unless the server lists it.
- **Screen translation.** Segments are de-duplicated, chunked into batched provider calls, and missing or invalid
  batch items are retried individually. Each segment gets `ok`, `error` (with a code) or `skipped`.
- **Privacy.** Request and response text is never logged (a test asserts this). Nothing is persisted.

## Key decisions

| Decision | Why |
| --- | --- |
| Backend proxy instead of calling providers from the app | Keys never ship in the APK; providers can be swapped or rate-limited centrally |
| Custom canvas keyboard instead of the deprecated `KeyboardView` | Full control of layout, accessibility and theming |
| Translate on demand, not while typing | No keystroke streaming; predictable cost; user decides what is sent |
| Snapshot verification before insert | A late insert must never destroy text the user typed after translating |
| Manual DI | The IME and app share a process; a DI framework adds little at this size |
| On-device OCR, text-only upload | Screenshots can contain anything; only the recognised text the user asked to translate leaves the device |
| One-shot capture instead of a live overlay | No continuous recording, no `SYSTEM_ALERT_WINDOW` or accessibility permission; Android 14+ requires fresh consent per capture anyway |
| Bundled ML Kit models instead of Play-services-downloaded ones | Works offline and without Google Play services; costs about 11 MB of native code per CPU architecture |

# Privacy

AIbokey treats everything you type and everything on your screen as potentially sensitive.

## What leaves the device

| Workflow | What is sent | Where |
| --- | --- | --- |
| Keyboard "Translate" | The text in the current field (selection, or text around the cursor, max 2000 chars), source/target language codes, mode | Your AIbokey backend, then the configured LLM provider |
| Incoming translator (manual, share, "Translate" text-selection action, paste button) | The text you submitted | Same as above |
| Screen translation | Only the text recognised on the device (up to 50 segments, 8000 characters), source "auto", target language, mode. The screenshot never leaves the device | Same as above |
| Language list | Nothing personal (plain GET) | Your AIbokey backend |

Nothing is sent while you type. Text is sent only when you tap **Translate**, **Detect** or **Retry**, or after you
approve a screen capture.

## Screen translation

- Capture starts only when you tap the Quick Settings tile or the in-app button, and
  only after you approve Android's own "Share your screen" dialog. Android asks again for every capture.
- AIbokey takes **one frame** and stops: the capture service, its notification and the screen-sharing indicator
  end within about a second (verified on the emulator with `dumpsys media_projection`). There is no continuous
  recording and no accessibility service.
- The frame is held in memory only, never written to disk, and dropped when you leave the results screen.
- Text recognition (Google ML Kit, bundled models) runs on the device. Per Google's
  [ML Kit data disclosure](https://developers.google.com/ml-kit/android-data-disclosure) (read 2026-10-12), the SDK
  sends Google diagnostics and usage analytics: device and app information, per-installation identifiers,
  performance metrics, API configuration (such as image format and resolution), input/output sizes, event types and
  error codes. Images and recognised text are not in that list. Declare this in the Play Data safety form.
- The status bar area and text without letters (clocks, counters) are dropped before anything is sent.
- Apps that set `FLAG_SECURE` (banking, some chat apps, incognito tabs) appear black to every capture. AIbokey
  does not try to work around this.
- Results are not saved. **Copy** puts a translation on the clipboard only when you tap it.

## Copied messages

With **Translate copied messages** on (Settings, on by default), the keyboard reads the clipboard when it opens
and when you copy something while it is open. If the copied text is a message copied in the last two minutes,
it is sent for translation into your language without a tap. It is skipped, and nothing is sent, when:

- the copying app marked it sensitive (password managers, one-time codes; Android's `IS_SENSITIVE` flag),
- it looks like a password, code, link or email address, or has no letters,
- it is already in your language, it was copied by LinguaFlow itself, or it is longer than the text limit,
- the focused field is a password or incognito field.

Each copied text is considered once. The clipboard is not stored. Turn the setting off to stop all clipboard
reading by the keyboard.

Never sent: keystrokes in password/PIN fields (translation is disabled there), contacts, other apps' conversation history, screenshots, and clipboard contents unless you tap **Paste** or **Translate copied messages** is on (see above).

## Backend

- The server's provider API keys live only on the server (`.env` / Azure Key Vault), never in the APK.
- Users sign in with Google. The backend stores Google account id (`sub`), email, subscription status, encrypted Play purchase tokens, and per-period quota usage counts in PostgreSQL. Translation message text is **not** stored.
- Account deletion: in-app Settings → Delete account, or `DELETE /api/v1/me`. This removes the user row (Google account id, email) and the related sign-in sessions and subscription records, including the encrypted purchase tokens.
- Quota counters are kept separately from the account so that deleting and re-creating an account cannot reset a free quota. Each counter row holds only a keyed hash (HMAC-SHA256) of the Google account id, the quota type, the period (a day or a month) and a count. It contains no email or account id and cannot be reversed without the server key. Rows are deleted automatically once their period is over: daily counters within two days, monthly counters after the month ends. Declare this retention in the Play Data safety form.
- JWT access/refresh tokens on the device are encrypted with the Android Keystore before DataStore persistence and are excluded from backups.
- The backend does **not** log request or response text. Logs contain request id, route, status, latency, text length and provider name only. JWTs, refresh tokens and purchase tokens are redacted.
- Rate limiting is keyed by authenticated user id (metered routes) or client IP (auth endpoints), backed by the database so multiple Azure Container Apps replicas share limits.

## Translation providers

The backend forwards the text to the first available provider in `TRANSLATION_PROVIDERS`.

### DeepSeek (`https://api.deepseek.com`)

- API format: OpenAI-compatible `POST /chat/completions` (verified against https://api-docs.deepseek.com on 2026-10-12).
- Models documented on that date: `deepseek-flash`, `deepseek-v4-pro`. We default to `deepseek-flash` with thinking mode disabled (`{"thinking": {"type": "disabled"}}`) for latency.
- JSON output: `response_format: {"type": "json_object"}`. The docs warn that it "may occasionally return empty content", so the backend treats empty content as a retryable provider error.
- **Retention: not verified by this project.** Operators must read DeepSeek's current privacy policy and terms (linked from https://platform.deepseek.com) before deploying, and update this section. DeepSeek is operated from the People's Republic of China, which may matter for your users' data-residency expectations.

### OpenRouter (`https://openrouter.ai/api/v1`)

- API format: OpenAI-compatible `POST /chat/completions`, with optional `HTTP-Referer` and `X-OpenRouter-Title` (`X-Title` also accepted) attribution headers (verified against https://openrouter.ai/docs/api-reference/overview on 2026-10-12).
- Per https://openrouter.ai/docs/guides/privacy/data-collection (read 2026-10-12): OpenRouter "does not store your prompts or responses" unless the account owner opts in to private logging or to OpenRouter's use of inputs/outputs. Both are off by default. It stores request metadata (token counts, latency). It may sample prompts for anonymous categorization.
- OpenRouter routes to an upstream model provider whose own retention policy applies. Operators should restrict routing to zero-data-retention providers in their OpenRouter privacy settings if required.

### Mock

`TRANSLATION_PROVIDERS=mock` returns `[MOCK]`-prefixed fake output for local development. It never contacts a network service and is refused when `APP_ENV=production`.

## On the device

- Preferences (languages, favorites, recents, mode, theme, keyboard height) are stored in Jetpack DataStore in app-private storage.
- Translation history is **off** and not implemented as persistent storage in this version; no translated text is written to disk.
- Word suggestions and spell check run entirely on the phone from bundled word lists; nothing is sent while typing.
- **Learned words** (Settings → Suggestions & spelling → "Learn words I type", on by default): words you pick from the
  suggestion strip, unknown words you type three or more times that the keyboard had no correction for, and words
  whose autocorrection you undo, are saved with a use count in app-private files
  (`user_words_english.tsv`, `user_words_sinhala.tsv`, at most 5,000 words each). Nothing is learned in password or
  incognito fields, or in fields that ask for no suggestions. App backup and device transfer are disabled, so these
  files never leave the phone. "Clear learned words" deletes them; turning learning off stops adding words.
- "Clear cached data" deletes the cached language list. "Reset preferences" deletes all preferences.
- Permissions: `INTERNET`, `ACCESS_NETWORK_STATE`, and for screen translation `FOREGROUND_SERVICE` and `FOREGROUND_SERVICE_MEDIA_PROJECTION` (Android requires a foreground service to hold a screen capture). These grant no access by themselves; each capture still needs your consent in Android's dialog. No notification, contacts, storage, microphone or accessibility permission is requested.
- Crash reports: no crash-reporting SDK is bundled. The only third-party SDK that contacts the network on its own is
  ML Kit's usage analytics (see Screen translation above).

## Sensitive fields

The keyboard disables translation, and sends nothing, when the focused field is a password (`TYPE_TEXT_VARIATION_PASSWORD`, `VISIBLE_PASSWORD`, `WEB_PASSWORD`, `NUMBER_PASSWORD`) or the app sets `IME_FLAG_NO_PERSONALIZED_LEARNING` (incognito).

# Handover: the `updated` branch

This branch is Kavindu's `production-play-store` app (package `com.aibokey.keyboard`) with Udula's keyboard work
from the `udula` branch merged in. Kavindu's layout, look, sign-in, billing and backend are unchanged. This note
lists what changed, what was added, and what is still needed before release.

## What was kept from `production-play-store`

- The keyboard layout and toolbar, the emoji panel, the clipboard button, and the emoji-aware Backspace.
- The script key, now with three modes: **ABC** (English) → **සිං** (Sinhala letters, typed phonetically) →
  **Singlish** (Sinhala kept in English letters). His alphabetic Sinhala layout was removed on request.
  Holding that key opens a menu with the other modes and ⌨ for the next keyboard.
- Google sign-in, Plus subscription and quota, account deletion, and the panel's Sign in and Upgrade buttons.
- The backend, Alembic migrations and Azure (Bicep) deployment, all untouched.

## What changed

| Area | Before (`production-play-store`) | Now (`updated`) |
| --- | --- | --- |
| Singlish (සිං) | Shows Latin keys; the translator interprets Singlish | Keys are composed into Sinhala while typing with [phonetic scheme v2](sinhala-phonetic-spec.md): `mama` → මම, `kohomada` → කොහොමද. The word stays underlined until Space; Backspace undoes one key at a time |
| Key labels in Singlish | Latin only | Each key also shows the Sinhala letter it types (Settings → Keyboard → "Show Sinhala letters on keys") |
| Long-press in Singlish | Not available | Hold a letter for related letters (`d` → ද ඩ ධ ඪ ඳ ඬ); the variants are also exposed as accessibility actions |
| After a translation | "Confirm before inserting" switch | **After Translate**: Review, Insert, or Insert & send (default). Send is pressed only when the field's Enter action is Send. Uncertain or mock translations always wait for review. The old confirm setting is still read, so existing users keep their choice |
| Alphabetic Sinhala layout | Third step of the script key (සිං) | Removed on request |
| Clipboard button | Pastes the current copy | Opens the clipboard history (recent copies for an hour, pinned ones kept). With history off in Settings, it pastes as before |
| Singlish in English letters | Typed in English mode, where autocorrect fights it | A **Singlish** mode with Singlish suggestions and no autocorrect. English mode also notices Singlish words (ehema, wadak) and leaves them alone |

## What was added

- **Offline suggestions** above the keys, for English and Singlish. Tap a word to use it. The tools button on the
  left of the strip brings back the toolbar.
- **Gentle autocorrect at Space** (`teh` → the, `hoda` → හොඳ). Backspace right after undoes it, and the word is not
  corrected again in that field. The safety rules skip names mid-sentence, URLs, emails, handles and numbers.
- **Touch-aware English correction**: where each letter was touched helps pick the intended word.
- **Context and next-word prediction** (`NextWords`, `BundledPairs`): the keyboard learns which words the user types
  after which, and ships 60,000 word pairs each for English (Tatoeba) and Sinhala (Wikipedia), so prediction works
  from the first day. Singlish pairs are made from the Sinhala ones. The user's own pairs count more.
  - Suggestions and corrections take the previous word into account.
  - After Space, the strip offers the user's usual next words.
  - Pairs are kept on the phone only, never in private fields, and cleared together with learned words.
  - The research behind this, and what to build next, is in [suggestion-research.md](suggestion-research.md).
- **Learned words**: words the user picks, or types repeatedly, are kept on the phone only. They are never learned
  in password or private fields. Settings has a "Clear learned words" button.
- **Singlish in English letters** (`SinglishSuggester`, `EnglishWithSinglish`, `SinhalaRomanizer`):
  - There is no hand-made Singlish list: every word of the Sinhala dictionary is written the chat way (ගෙදර → gedara),
    with the common alternative spellings (හොඳ → honda, hoda; අද → ada, adha).
  - Singlish mode suggests Singlish completions, puts the word in Sinhala letters in the last slot, never
    autocorrects, and gives English words English suggestions.
  - English mode decides per word, from both word lists and the previous word, whether it reads as Singlish. If so it
    shows Singlish suggestions and does not autocorrect; English typos (teh, dknt) are still fixed.
  - The user's own spellings and word pairs are learned on the phone, so the keyboard follows how each person writes.
  - Loading the Singlish list takes about a second on a desktop JVM (in the background); not yet timed on a phone.
- **Clipboard history** (`ClipboardHistory`, `ClipboardPanel`): the clipboard button now opens the copies from the
  last hour, newest first, with pin, delete and Clear. Passwords, codes and copies marked sensitive are never kept;
  the history stays on the phone. Settings → Keyboard → Clipboard history turns it off (and deletes it), and the
  button then pastes the last copy as before.
- **Gestures**, modelled on Samsung Keyboard and Gboard (research in [suggestion-research.md](suggestion-research.md)):
  - Slide on the space bar to move the cursor. Hold the space bar to turn the keyboard into a trackpad (up and down
    move between lines).
  - Hold Backspace and slide left to select whole words, then let go to delete them.
  - Shift held + Backspace deletes forward.
  - Hold a top-row key for its digit (q → 1), or turn on Settings → Keyboard → Number row for a row of digits
    above the letters (the symbol pages then get taller keys, so the keyboard keeps its size).
  - Hold the script key for a menu: the other script, or ⌨ to switch keyboard.
  - These run in `KeyboardView` (touch) and `TranslationKeyboardService` (editing), and have not yet been tried on a
    phone.
- **Dictionaries** in `android/app/src/main/assets/dictionaries/`: Sinhala (about 60k words, from Sinhala Wikipedia
  plus a hand-written everyday list) and English (about 70k, SCOWL with subtitle frequencies). Licences are in
  `NOTICE.md` and Settings → Dictionary credits. Build scripts are in `tools/dictionary/`, and the method is in
  [dictionary-sources.md](dictionary-sources.md).
- **Translate copied messages** (on by default): copy a message, open the keyboard, and it is translated into the
  user's language with a Copy button. Passwords, codes, links, sensitive clips, old copies and text already in that
  language are skipped.
- **Tests**: 26 new unit test files for the engine, suggestions, autocorrect, learning and dictionaries, plus a
  Singlish key-hint test in `KeyboardModelTest`.
- **CI**: `.github/workflows/android-apk.yml` also builds the `updated` branch.

Code layout: `keyboard/engine/` (input engines), `keyboard/sinhala/` (scheme v2), `keyboard/suggest/`
(suggestions). See [architecture.md](architecture.md).

## Known gaps

- The keyboard toolbar has no screen-translation button, because Kavindu's layout has none. Screen translation is
  still available in the app.
- The Sinhala everyday word list and scheme v2 need a native speaker's review.
- The bundled Sinhala word pairs come from Wikipedia, so Sinhala predictions lean formal until the keyboard has
  learned the user's own pairs. No glide typing or voice input.
- On Windows, 8 DataStore tests (`SettingsRepositoryTest`, `TokenStoreTest`) fail because Windows cannot rename the
  temp file. They use the same DataStore version as `production-play-store`, and CI on Linux passes them. The other
  240 tests pass, and the debug APK builds.
- Backend: 100 tests pass and 3 are skipped (the live-provider tests, which are opt-in). In about one run in three,
  `test_quota_ledger_prunes_finished_periods` fails; it passes on its own.
  - Likely cause: the test's in-memory SQLite shares one connection with the app's background prune task.
  - This is a test-setup race, not a production bug, but worth a look.

## What Kavindu should do

### Backend

1. **Share the deployed API URL** (the Azure Container Apps HTTPS address) so the app can be built against it:
   `-PaibokeyApiUrl=https://…` for release and `-PaibokeyDebugApiUrl=https://…` for debug. The default
   `https://api.aibokey.example` is a placeholder.
2. Confirm that production runs with `APP_ENV=production`. That refuses the mock provider, weak secrets and the test
   purchase-token path.
3. Run `alembic upgrade head` against the production database before routing traffic to a new revision.
4. Set spending limits in the DeepSeek and OpenRouter dashboards, and confirm the DeepSeek model name in use.
5. Check that `GOOGLE_WEB_CLIENT_ID`, the Play service account JSON, `TOKEN_ENCRYPTION_KEY` and `JWT_SECRET_KEY`
   are in Key Vault, and that RTDN Pub/Sub pushes reach the billing endpoint.
6. No backend change is needed for this branch: suggestions and autocorrect run fully on the phone.

### Android

1. **Review and merge `updated`** into `production-play-store`, or tell Udula what to change.
2. **Use one shared signing key.** Android installs a new build over an old one only when both are signed with the
   same key. Today every machine, and every CI run, uses its own debug key, so testers must uninstall first. Add a
   shared debug keystore (as a CI secret) and keep the release keystore safe. Losing it means the app can never be
   updated on Play.
3. **Raise `versionCode`** in `android/app/build.gradle.kts` for every build uploaded to Play (it is `1` now).
4. The package id changed from `com.example.linguaflow` to `com.aibokey.keyboard`. Phones that have the old app see
   AIbokey as a separate new app, not an update. Uninstall the old one, then enable AIbokey in Settings →
   Languages & input.
5. Build the release bundle with the real API URL and the Google Web client ID (see [deployment.md](deployment.md)).
6. Add the dictionary attributions (CC BY-SA 4.0 for the Sinhala list and the English frequencies, plus SCOWL's
   notice) to the Play listing or website. They are already shown in the app.

### Testing on a phone

1. Install the debug APK from the `updated` CI run, or build one with `.\gradlew.bat :app:assembleDebug`.
2. Try English typing (`teh ` → the, then Backspace to undo), Sinhala (`kohomada`, holding `d`), Singlish in
   English letters (`geda`, `ehema` in English mode), next-word
   prediction, clipboard history (copy, pin, delete, Clear), emoji, copying a message, and each After Translate option, in WhatsApp and in a plain notes app.

# LinguaFlow product direction and delivery plan

Updated: 24 October 2026. Work branch: `udula`, as requested by Udula Harith. Status: planning; the features below have not been implemented by this documentation change.

## Agreed direction

- The user reports that the existing English keyboard works well. Preserve its key positions, touch behavior, shift, symbols, enter actions, haptics and editor integration as the baseline.
- Add familiar Helakuru-style Sinhala phonetic typing with stronger accuracy, useful suggestions, predictable correction and easy recovery.
- Plan free and paid visual themes as part of the product.
- Provide voice typing after verifying implementation, device support and recognition quality.
- Improve automatic language understanding, including Singlish, mixed-language messages, regional expressions, contemporary slang and international chat usage.
- Prepare for Google Play distribution and a paid plan.
- Keep this work and subsequent related changes on the named branch. No changes to `main`, merges or production releases are part of this planning step.

## Current state versus planned work

| Capability | Observed in this checkout | Direction |
| --- | --- | --- |
| English keyboard | Implemented; user confirms it works well. | Preserve; run regression checks when shared components change. |
| Sinhala typing | Two compact alphabetic pages; no phonetic composer. | Add a separate offline Sinhala engine and full required character access. |
| Suggestions/autocorrection | Not implemented in the keyboard flow. | Add Sinhala-first suggestions and reversible gentle correction. |
| Language detection | Backend detection endpoint and translation-time detection exist. | Add local input-language hints, mixed-language handling and user override; benchmark Singlish separately. |
| Voice typing | No `SpeechRecognizer`, `RecognizerIntent`, voice-entry flow or `RECORD_AUDIO` declaration found in Android source. README also lists voice as absent. | Treat as planned, not working. A microphone on another installed keyboard is not evidence of a LinguaFlow implementation. |
| Themes | System/light/dark preference and light/dark palettes. | Keep defaults; add a theme catalogue and premium entitlements. |
| Translation | Provider-backed translation, previews, mode switching and insertion safeguards. | Improve meaning preservation, slang handling and editing; measure live quality. |
| Billing | No purchase/entitlement implementation. | Verified Play Billing plus usage accounting before selling access. |

This is source inspection plus the user's English-typing experience, not a fresh runtime certification.

## Product behavior

### 1. Preserve the working English keyboard

Add a Sinhala engine behind an input-mode boundary instead of replacing the entire keyboard. The English path continues to commit the same key outputs and obey editor actions. Theme selection changes rendering, not hit targets or the English key map. Candidate/voice panels must not unexpectedly resize or obscure the working layout.

Before shared changes, capture baseline behaviors for English typing, selection replacement, rapid multi-touch input, shift/caps, symbols, deletion, keyboard switching and send/newline actions. Any intended change to those behaviors should be reviewed separately.

### 2. Add Sinhala as a real input method

Offer English/raw Singlish and Sinhala phonetic as clearly distinct choices. Add Wijesekara when its complete reviewed layout is ready. The translated output language is independent of the input layout.

The Sinhala pipeline should be: keystrokes → reversible composing buffer → exact phonetic mapping → ranked optional candidates → explicit or boundary-based commit. Compose locally and offline; use cloud AI for user-requested translation or rewriting.

Support all agreed Sinhala letters, පිලි, hal kirima, rakaransaya, yansaya and repaya. Include bilingual key hints and long-press alternatives. Define selection/cursor changes, undo, focus loss and backspace behavior before building UI. Do not make users understand hidden joiner characters.

### 3. Make AI understand context without taking over

Separate script detection, language identification, phonetic conversion, typo correction and semantic translation. A model good at translating does not automatically solve the other tasks.

For normal typing, use local script checks, a language model/lexicon evaluated for the enabled languages, and the user's explicit input mode. Return an ambiguous/mixed result when appropriate. Do not switch key layouts because a single word could belong to another language.

When the user taps Translate, classify/translate the submitted message in one provider request where practical. Preserve slang, tone, emojis, names, numbers and negation. Ask for a small clarification only when ambiguity materially changes meaning. Give a visible language override.

Regional and Gen Z understanding comes from a reviewed, maintained dataset and native-speaker evaluation. It must cover multiple communities, spellings, ages and contexts. A location or an age label is not needed to use a phrase. Do not infer the user's district, ethnicity or age to choose corrections.

See the [AI/input quality plan](ai-input-quality-plan.md) for examples, data design, evaluation and release gates.

### 4. Build voice as a verified capability

Proposed flow: tap microphone → request permission/explain provider on first use → show listening state → editable transcript → optionally Translate → review and insert. Stop on cancel, focus loss, sensitive fields, app interruption or timeout. Never send a message automatically.

Begin by evaluating the Android recognition service on target phones for Sinhala and English. Check on-device service and language-model availability where the API permits. On older versions use compatible capability checks and test utterances. A recognizer service existing does not guarantee Sinhala, offline support or accurate code-switching.

Android documents that the standard service may stream audio to remote servers. Its on-device availability check is API 31+, recognition-support queries are API 33+, and language detection/switching options are API 34+ and implementation-dependent. Do not label a network recognizer offline or promise automatic multilingual voice on every supported Android version. [SpeechRecognizer](https://developer.android.com/reference/android/speech/SpeechRecognizer), [RecognizerIntent](https://developer.android.com/reference/android/speech/RecognizerIntent).

Keep device-supported basic dictation free where feasible. An optional paid enhanced provider must show its network use and allowance. Select it after consented Sinhala/English/mixed-speech evaluation; compare accuracy, latency, availability and cost per minute. Add privacy/Data safety changes when a speech provider is chosen.

AI cleanup is a separate optional step. It must preserve the raw transcript and show changes; a name or negative word that was misheard cannot reliably be recovered by polishing grammar. Test regional accents, quiet/noisy environments, names, money and foreign words.

### 5. Themes and paid plans

Provide attractive free choices, including accessible light/dark options. Use premium themes and bounded cloud features as paid benefits. Core Sinhala correctness, readable labels, correction undo and keyboard reliability belong to every plan.

The proposed launch is Free plus Pro. Theme names/counts and prices in the [theme plan](themes-and-entitlements.md) and [research](product-research-2026-10-24.md) are proposals, not approved commercial commitments. Do not conflate a theme unlock with extra cloud usage.

## Implementation order

| Milestone | Deliverable | Continue when |
| --- | --- | --- |
| M0: contracts | English baseline; Sinhala mapping/editing specification; initial corpus and component boundaries. | Agreed examples and regression expectations exist. |
| M1: Sinhala | Offline phonetic composition, complete required characters, candidates, mixed-word controls and undo. | Golden suite and real-app editing checks pass; English baseline still holds. |
| M2: understanding | Conservative correction, local language hints, slang-aware translation and full preview editing. | Held-out review shows improvement without unacceptable harmful corrections. |
| M3: voice and themes | Capability-tested dictation; static theme catalogue; gallery previews. | Voice and themes pass their own quality/privacy/accessibility checks. This can overlap M2 where independent. |
| M4: commercial service | Billing, verified entitlements, usage ledger, restore/cancellation/support and monitored HTTPS backend. | Purchase lifecycle and failure-recovery checks pass. |
| M5: beta and release | Signed bundle, disclosures, store assets, device study and staged release. | Product and current Play Console gates are satisfied. |

Cloud slang/context work should not delay deterministic Sinhala input. Theme work should not change English geometry. Voice must not be shown as available on unsupported devices merely to complete a checklist.

## Acceptance and limits

“Perfect” is a quality goal, not an honest universal accuracy promise. Release with no known critical text-loss or meaning-changing defects in the reviewed suite, report measured error rates, preserve undo/manual control and keep improving from consented feedback. Do not use an uncalibrated model score as a percentage guarantee.

A product beta should cover real messaging apps, a browser editor, mail, low-memory devices, multiple Android releases, offline/slow networks, rapid typing, focus changes and release-minified builds. Compare Sinhala input against the current alternatives with practice time and counterbalanced order. Measure default-keyboard retention after daily use, not only a demo score.

## Branch workflow

The active work branch is `udula`. The original research and follow-up plans belong here. Before subsequent changes, verify the active branch and working tree; do not silently move to `main`. Commits use Udula Harith's configured Git identity, with no assistant co-author attribution. Commit concrete work on this branch and push updates to its matching origin branch when publication is authorized. Do not force-push, rewrite shared history or merge into `main` as a side effect of ordinary work.

Repository identity was used to choose the branch name; personal contact details are not needed in these documents. Existing architecture/testing/privacy documentation describes the implementation today. These product plans describe future behavior and must not be represented as completed features.

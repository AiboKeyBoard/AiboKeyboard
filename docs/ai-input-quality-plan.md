# Language understanding, slang and correction quality

Updated: 24 October 2026. Branch: `udula`. Status: design and evaluation plan; no accuracy results or model implementation claimed.

## What automatic understanding means

Treat these as separate tasks with separate tests:

| Task | Proposed approach | Important boundary |
| --- | --- | --- |
| Script recognition | Local Unicode/script inspection. | Latin letters are not proof of English. |
| Input language hints | Local model/lexicon plus explicit input mode and recent composition context. | A single short token may be ambiguous. |
| Sinhala phonetic conversion | Deterministic, reversible local composer. | Must preserve an exact mapping regardless of predictor preference. |
| Candidate selection | Licensed Sinhala/English lexicon and contextual ranking, with user-approved vocabulary. | Show alternatives; never hide the user's original option. |
| Typo correction | Conservative local correction after calibration. | Correcting spelling must not change intended meaning. |
| Slang-aware translation | Provider-based semantic translation after explicit action. | Preserve register and uncertainty; do not invent context. |
| Voice recognition | Capability-tested recognizer with editable raw transcript. | Speech errors and language switching are separate from text translation. |

ML Kit lists Sinhala-script identification but does not list romanized Sinhala support. Its documented romanized languages are a different subset. It can be a baseline for evaluation, not an assumed Singlish solution. [Language identification](https://developers.google.com/ml-kit/language/identification), [supported scripts/languages](https://developers.google.com/ml-kit/language/identification/langid-support).

The current backend prompt recognizes Singlish and mixed Sinhala/Tamil/English, but that prompt is not evidence of comprehensive regional or international slang quality. The current language detector returns no calibrated confidence. Preserve that honesty.

## Language controls

Keep explicit English, raw Singlish and Sinhala phonetic modes. Local detection can choose relevant suggestions without moving the keys or converting deliberate English text. Provide a compact manual override and an optional language lock.

For a short ambiguous token such as `hari`, keep the explicit mode as the strongest signal. Do not assume the word is English, a particular regional language or a person's name. Wait for more input or show alternatives. For a mixed sentence, preserve English tokens where appropriate rather than assigning one script to every word.

When Translate is tapped, infer the source from the submitted message and user hint. A structured response may include detected language(s), translation, uncertainty reason and protected-token checks. Distinguish source language from romanization: Singlish is a way of writing Sinhala, not a separate destination language.

Do not read other apps' messages through hidden monitoring to supply context. The current text field/selected text is the default boundary. Any optional additional context must be user-selected, visible and covered by the cloud disclosure. Normal typing remains local.

## Regional expressions and contemporary slang

Build a reviewed expression dataset; a larger prompt alone is insufficient. Collect examples from consented volunteers, licensed datasets and language reviewers. Do not use private chats, clipboard contents or background keystrokes as a hidden training source.

Represent everyday Sinhala, romanized variants, mixed Sinhala/English, regional expressions, Sri Lankan Tamil/English usage where supported, diaspora language, and international online slang. Recruit across regions and communication styles without assigning language ability from a district or age. Tamil input/romanization support requires its own reviewed specification; do not claim it simply because a translation model accepts Tamil text.

Each entry should have an identifier, source/provenance and license/consent, language/script, accepted spellings, context, intended meaning(s), tone, ambiguity, protected spans, example target rendering, reviewer/date and evaluation split. Version entries, retire stale meanings and track conflicts. New slang should be evaluated before release; do not push an unreviewed remote dictionary straight into automatic correction.

Illustrative evaluation prompts, **not a definitive glossary**:

- `machan, meeting eka cancel da?`: preserve the question and casual mixed style.
- `maru`: meaning depends on context; test multiple contexts rather than assigning one universal translation.
- `I'm dead 😂`: evaluate idiomatic versus literal meaning using surrounding text and emoji.
- `that exam cooked me`: test informal international usage and a plain alternative.
- Repeated letters, abbreviations and emoji: distinguish expressive spelling from an accidental typo.
- A phrase with `enna ba`, a date, a price and a person's name: protect negation and factual details.

Review examples with native speakers of both source and target language. For distant target cultures, preserve intent in natural target phrasing rather than copying slang literally or inventing an equivalent with different intensity. Allow Natural and Direct modes; make formality a user choice.

## Correction contract

1. Default to suggestions while the engine is being validated; expose Off / Suggestions / Gentle correction.
2. Preserve exact phonetic conversion as a candidate. Fuzzy predictions can offer alternatives.
3. Commit corrections at a predictable boundary. Show what changed and support one-action undo.
4. After undo or explicit candidate selection, suppress the rejected replacement for the current occurrence. Do not repeatedly correct the user's correction.
5. Protect names, URLs, emails, handles, numbers, dates, amounts, code and mixed-language words. User-approved personal forms outrank generic preferences.
6. During composition, backspace reverses input steps. After commit, use a Sinhala-reviewed deletion policy. Test selection, cursor moves and partially edited conjuncts.
7. Provide a local “learn this spelling” and “forget this word” flow. Sensitive fields disable capture, prediction learning, cloud actions and dictation.
8. Optional sentence polishing is an explicit preview action and keeps the original recoverable. It must not run silently on each keystroke.

“Perfect autocorrection” cannot be guaranteed across names, new slang and ambiguous text. The product should make unwanted correction rare, visible and cheap to undo. Do not label an expression wrong merely because it is casual or non-standard.

## Data and evaluation programme

Start with a reviewed deterministic suite of 1,000+ composition/edit sequences and a separate corpus of at least 2,000 realistic input variants. For slang/mixed-language understanding, add a versioned initial set of roughly 500 expressions in multiple contexts. Counts are planning targets; coverage and provenance matter more than volume.

Create a held-out evaluation set split by contributor, phrase family and time where possible. Keep personal dictionary entries out of claims about general accuracy. Do not tune prompts on the same cases used to report performance.

Evaluate at least these groups separately: formal Sinhala, conversational Sinhala, Singlish variants, English/Sinhala switching, local names/places, slang/idioms, negation/facts, difficult Unicode sequences and noisy voice transcripts. Evaluate international slang only for the languages/directions actually claimed at launch.

Metrics:

- Phonetic conversion correctness, top-one/top-three candidate accuracy and correction acceptance/undo rate.
- Harmful correction rate: replacements that change intended meaning or a protected fact. A lower total typo count is not sufficient.
- Corrected typing speed, final-text error rate and recovery effort on real devices.
- Language identification errors, unnecessary overrides and unstable language changes within a sentence.
- Human-rated translation meaning, tone and factual preservation; critical errors tracked separately from stylistic preferences.
- Voice word/character error rate, name/number/negation accuracy, performance by consented speaker group, and usable transcript latency.
- Local processing/frame latency and cloud p50/p95 latency, failure rate and cost by language pair/model.

Use reviewed acceptability labels, multiple valid target renderings and blinded comparisons where practical. Have a second reviewer resolve disagreements and record ambiguous cases. Do not equate a model's self-reported certainty with correctness, or use back-translation as the sole judge.

## Release and improvement loop

Keep a small stable release corpus and a growing discovery corpus. Convert confirmed user reports into regression examples only after explicit permission to retain the text. Otherwise retain a redacted/minimal reproducer or a reviewer-authored synthetic example.

Ship model/prompt/dictionary changes behind versions and feature flags. Compare against the previous release, stage rollout, and keep a rollback path. Monitor aggregate rejection/undo and performance metrics only with disclosed collection; raw messages and audio are not routine telemetry.

Initial release gates: all deterministic golden tests pass; no unresolved critical corruption/meaning-changing cases in the reviewed release suite; measured improvement in the target group's real typing tasks; published device/language scope; and working language override, original recovery and correction undo. Broaden language/slang claims only as evidence grows.

Implementation stages, voice caveats and commercial boundaries are in the [product plan](product-plan.md). Themes and accessibility are in the [theme plan](themes-and-entitlements.md).

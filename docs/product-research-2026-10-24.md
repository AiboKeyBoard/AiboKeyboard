# LinguaFlow: Sinhala keyboard research and product plan

Research date: 24 October 2026, Asia/Colombo. Status: discussion proposal, not an implementation commitment or release certification.

Follow-up direction: the user confirms that the existing English keyboard works well and should be preserved. The current [product plan](product-plan.md), [theme plan](themes-and-entitlements.md), and [AI/input quality plan](ai-input-quality-plan.md) develop Sinhala input, themes, voice and language understanding around that baseline. Their clarified scope takes precedence over earlier implementation suggestions in this research note. Prices and catalogue sizes remain proposals.

## 1. Decision

Build an excellent everyday Sinhala keyboard, with translation as the reason to choose it for conversations across languages. The promise should be: **Type comfortably in Sinhala or Singlish; understand and reply in another language from the conversation.**

The user's clarified requirement is familiar Helakuru-style phonetic typing with better accuracy, suggestions, autocorrection, and overall usability. Preserve familiar typing habits. Improve the engine and the ability to recover from mistakes.

Translation inside a keyboard already exists in Gboard, SwiftKey, Yandex Keyboard, and iTranslate. Our opportunity is a demonstrably better Sinhala/Singlish experience, reliable meaning and tone, and a simpler incoming/outgoing workflow. This is a product hypothesis to validate, not a claim of novelty or superiority. [Gboard instructions](https://support.google.com/gboard/answer/7421372?hl=en-GB), [SwiftKey instructions](https://support.microsoft.com/en-US/swiftkey-keyboard/how-to-use-microsoft-translator-with-your-microsoft-swiftkey-keyboard), [Yandex instructions](https://yandex.com/support/keyboard-android/en/translate), [iTranslate](https://itranslate.com/keyboard/index.html).

## 2. Method and evidence limits

- Reviewed official Play listings for six established Android keyboards, official developer documentation, two smaller Sinhala input projects, adjacent translation products, Unicode documentation, and current Google Play requirements.
- The review ledger below contains 18 individually visible Play reviews, three per established product. These are store-selected examples spanning 2022–2026, not a random sample or a comprehensive review export. They cannot establish defect prevalence, current bugs on every device, or a representative satisfaction ranking.
- Ratings and counts below use the listing headline observed during this research. Play sometimes displays different counts/scores in its device-specific review section. These are approximate snapshots; locale, device, and crawl time affect them. Install bands are cumulative thresholds, not active users, paying users, or market share.
- Feature descriptions are developer claims unless identified as local source observations. Competitor apps were not installed or benchmarked. No current live-provider LinguaFlow quality/cost benchmark was run.
- Two Sri Lankan community discussions were useful for discovery, not a basis for security allegations or technical capability guarantees: [September 2026 discussion](https://www.reddit.com/r/srilanka/comments/1wpmf6r/simple_english_to_sinhalese_keyboard_for_android/) and [March 2026 discussion](https://www.reddit.com/r/SinhalaMemes/comments/1s43o74/meme/).

## 3. Products worth benchmarking

| Product | Observed Play headline | What to learn / verify |
| --- | --- | --- |
| [Helakuru Superapp](https://play.google.com/store/apps/details?id=lk.bhasha.helakuru) | 3.9; about 147K ratings/reviews; 10M+ installs | Familiar Sinhala input; predictions; voice; paid spelling/personal-word features. Benchmark its typing separately from its news/payments services. |
| [Helakuru Lite](https://play.google.com/store/apps/details?id=lk.bhasha.helakuru.lite) | 4.0; about 8.97K; 1M+ | Keyboard-focused alternative from the same maker: phonetic, Wijesekara, predictions, voice and emoji. A focused app alone is already available. |
| [Sinhala Keyboard — Desh Global](https://play.google.com/store/apps/details?id=com.sinhala.keyboard.for.android) | 4.6; about 28.6K; 1M+ | Phonetic conversion and candidate suggestions. Highest headline rating among these dedicated Sinhala products, but not proof of superior accuracy. Its description still says offline support is forthcoming: verify in airplane mode. |
| [Flashboard](https://play.google.com/store/apps/details?id=com.savinduplus.keyboard) | 4.5; about 10K; 1M+ | Phonetic/Wijesekara, customization, clipboard and shortcuts. Strong local comparison for touch comfort and familiar input. |
| [Gboard](https://play.google.com/store/apps/details?id=com.google.android.inputmethod.latin) | 4.5; about 18.9M; 10B+ | Daily typing ergonomics, suggestions, gestures, Sinhala support and built-in translation. Major free alternative. |
| [Microsoft SwiftKey](https://play.google.com/store/apps/details?id=com.touchtype.swiftkey) | 4.4; about 4.6M; 1B+ | Personalization, mixed-language input, correction, tone tools and translator. Major free alternative. |

Helakuru's own [phonetic guide](https://facts.helakuru.lk/sinhala-typing/phonetic) describes QWERTY sound-based input, Sinhala hints on keys, and explicit mappings. Its [Wijesekara guide](https://facts.helakuru.lk/sinhala-typing/wijesekara) is a reference for users who prefer that layout. Learn the interaction expectations while implementing and branding our product independently.

There is a documentation ambiguity for SwiftKey: its [language list](https://support.microsoft.com/en-us/swiftkey-keyboard/what-languages-are-currently-supported-for-microsoft-swiftkey-keyboard) includes Sinhala and Sinhala (English), but its [transliteration guide](https://support.microsoft.com/en-us/swiftkey-keyboard/which-languages-support-transliteration-and-how-does-it-work-in-microsoft-swiftkey-for-android) omits Sinhala. Do not conclude either complete Sinhala transliteration support or its absence without a current device test. Its translator guide's language list also does not establish Sinhala translation support.

Smaller projects worth examining:

- [Sithakuru on F-Droid](https://f-droid.org/packages/sithakuru.sinhala.keyboard/): English, Wijesekara and Singlish; adjustable size; cursor/delete gestures. Version 2.0.0 is listed in September 2026. GPL-3.0-only: assess obligations before any reuse; source availability is not permission to incorporate it into an incompatible distribution.
- [Akshara](https://akshara.org.lk/): local composition, phonetic/Wijesekara/smart phonetic, privacy-focused design. Android is advertised as closed beta, not an established mass-market Android release. The [macOS repository](https://github.com/AksharaOrg/akshara-mac) declares MIT licensing and includes parser/lexicon components; assess exact files, provenance, notices and platform suitability before considering reuse. We have not audited its engine or Android licensing.
- [AI Translator Keyboard](https://getaikeyboard.app/support): developer describes local models, user-supplied API keys, and monthly/yearly hosted Pro. These choices already exist in the category; its Sinhala quality and Android local-model usefulness are unmeasured here.
- [iTranslate's keyboard](https://support.itranslate.com/hc/en-us/articles/16880687088788-iTranslate-Translator) is documented for iOS and uses copying for incoming messages. Treat it as a workflow comparison, not verified Android feature parity.

The practical shortlist for hands-on comparison is Helakuru, Helakuru Lite, Desh, Flashboard, Gboard and LinguaFlow; add SwiftKey where its current Sinhala layouts apply. None can honestly be named the most accurate without that comparison.

## 4. Dated review evidence

All entries are paraphrases. Product links lead to the listing containing the sampled review. Reports are individual experiences, not independently reproduced defects.

| Product/source | Reviewer and date | Reported experience | Product lesson (our inference) |
| --- | --- | --- | --- |
| [Helakuru](https://play.google.com/store/apps/details?id=lk.bhasha.helakuru) | Lasitha Kodikara, 2022-07-02 | Paid upgrade did not activate; support delay. Historical. | Purchase recovery and support are core product features. |
| Same | Jayantha D Nandaraj, 2026-08-01 | Sinhala/English keyboard disappearing. | Test lifecycle reliability across real apps/devices. |
| Same | Sachintha Nirmal, 2022-08-04 | Symbols/number-row sizing issue. Historical. | Test every layout and number-row combination. |
| [Helakuru Lite](https://play.google.com/store/apps/details?id=lk.bhasha.helakuru.lite) | Duwindu Tharinda, 2026-05-30 | Wants globe to switch keyboard apps. | Distinguish language switch from system keyboard switch. |
| Same | Nilanthi Rupika, 2024-03-20 | Missing bilingual key hints makes mode unclear. | Show active script and helpful key labels. |
| Same | Sayuri Pathirana, 2024-02-09 | Familiar QWERTY phonetics makes Sinhala approachable. | Preserve learned motor habits. |
| [Desh](https://play.google.com/store/apps/details?id=com.sinhala.keyboard.for.android) | Himavi Nihiinsa, 2026-07-09 | Likes sound-based input and customization. | Easy entry matters before advanced AI. |
| Same | Thubedura Rasika Dharmapriya Thubedura, 2026-08-03 | Likes customization and clearer Sinhala communication. | Preserve optional personalization. |
| Same | Sepalika Siriwardhana, 2026-05-17 | Likes candidate accuracy and English/Sinhala switching. | Measure ranking quality and switching effort. |
| [Flashboard](https://play.google.com/store/apps/details?id=com.savinduplus.keyboard) | Dilina Hiru, 2026-09-09 | Intrusive settings ads despite liking app. | Keep typing and essential settings free of disruptive ads. |
| Same | Gehan Gunathilaka, 2024-01-26 | Unexpected full stops while using spacebar. Developer suggests disabling double-space period. | Test touch geometry and punctuation settings; diagnosis remains unproven. |
| Same | Minthula Sasviru, 2026-05-12 | Likes Sinhala typing and additional features. | Focus is a segment choice; some people value extras. |
| [Gboard](https://play.google.com/store/apps/details?id=com.google.android.inputmethod.latin) | MDP, 2026-03-07 | Dictation accuracy/capitalization regression. | Voice needs its own quality tests if introduced. |
| Same | Doug Osgood, 2025-10-07 | Dictated names difficult to correct. | Protect names and let users teach preferred forms. |
| Same | Windraptor, 2025-05-25 | Likes customization, reports keyboard remaining visible. | Lifecycle defects can outweigh feature breadth. |
| [SwiftKey](https://play.google.com/store/apps/details?id=com.touchtype.swiftkey) | kaspermord, 2026-07-13 | Likes keyboard; custom theme restoration incomplete. | Make restoration scope explicit. |
| Same | Bassam Alkodmani, 2026-06-05 | Clipboard retention/verification-code expectations unmet. | Explain retention; do not silently retain sensitive clips. |
| Same | Micah Dravland, 2026-05-21 | Dislikes sign-in interruption and unwanted AI. | Ordinary typing should remain usable without an AI account. |

The user's own autocorrection/accuracy experience is an important problem statement. This limited public sample does not quantify how common that exact problem is. Validate it with participants and typing tasks before advertising superiority.

## 5. What the current LinguaFlow source explains

These are source observations, not runtime reproductions:

- `KeyboardLayouts.kt:45–55` defines two compact alphabetic Sinhala pages. There is no phonetic or Wijesekara layout. Several letters, including ඌ, ඡ, ඥ, ඵ and ෆ, have no dedicated key in these pages; no explicit conjunct shortcuts or ZWJ key appears in this layout.
- `TranslationKeyboardService.kt:246–279` commits individual key outputs immediately. No Sinhala composing buffer or `setComposingText` flow is present. The LLM's ability to interpret Singlish does not provide Sinhala typing conversion.
- `deleteSurroundingTextInCodePoints(1, 0)` avoids splitting surrogate pairs but does not define intuitive deletion for Sinhala combining sequences or multi-code-point emoji. The desired deletion behavior needs a composition-aware specification and device tests.
- No local candidate ranking, Sinhala/English spelling engine, personal dictionary, correction undo, long-press character variants, emoji panel, or spacebar cursor control is implemented in the inspected keyboard flow.
- Preview editing appends and deletes at the end of a separate buffer. It is not full cursor-based editing of the translation.
- Useful foundations already exist: multi-touch handling, key repeat, haptics, accessibility nodes, editor policies, stale-response protection, preview/insert separation, and checks before replacement.
- The backend has provider adapters and rate limits, but no user authentication, subscription entitlements, persistent usage ledger, or account recovery layer. An IP-based in-memory limiter cannot enforce a paid allowance.
- `app/build.gradle.kts` already targets API 36, but still has `com.example.linguaflow`, version 0.1.0 and a placeholder release API hostname. Release signing and a commercial identity need preparation.

Keep the existing translation architecture where practical. Add a dedicated input engine rather than attempting to fix Sinhala typing by changing only key positions.

## 6. Proposed Sinhala typing design

### A. Three clear input modes

1. **English / raw Singlish:** preserve Latin text. Users may translate Singlish directly; conversion to Sinhala is optional.
2. **Sinhala phonetic:** familiar QWERTY typing with live Sinhala composition, bilingual hints, and suggestions. Make this the default Sinhala option.
3. **Wijesekara:** complete alternative for experienced typists; validate the exact chosen standard/mapping.

Typing mode and translation target are different controls. Changing the destination language must not unexpectedly replace the typing layout. Make the active input mode obvious.

### B. Local composition first

Use a deterministic, offline parser/state machine for consonants, vowels, පිලි, hal kirima and joiner sequences. Maintain the original keystrokes while a word is being composed. Use Android's composing-text mechanism, commit on a defined boundary, and safely finish/cancel composition when focus or selection changes. [Android IME guidance](https://developer.android.com/develop/ui/views/touch-and-input/creating-input-method?authuser=1).

Separate exact phonetic input from fuzzy whole-word suggestions. An exact mapping must stay available even if a predictor prefers a more frequent word. Offer familiar spelling variants where a reviewed lexicon supports them; ambiguity should produce choices, not a silent guess.

Handle names, loanwords, dialect, repeated chat letters and mixed English/Sinhala explicitly. Provide one-tap “keep English” and “keep original” candidates. Preserve URLs, addresses, numbers, handles and code. Let users save a preferred romanized spelling → Sinhala word locally, remove a learned entry, or disable learning.

Unicode output is more than drawing the right-looking letter. Support rakaransaya, yansaya and repaya with correct sequences, normalize consistently, and preserve required joiners. The [Unicode Sinhala specification](https://www.unicode.org/versions/Unicode17.0.0/core-spec/chapter-13/) documents these forms. Define tests for ශ්‍රී, ක්‍ර, ක්‍ය, ප්‍ර and සත්‍ය, vowels, unusual letters, selection, cursor moves, deletion and replacement. Review the resulting strings and rendering with Sinhala experts.

### C. Suggestions and autocorrection the user can trust

- Begin with **suggestions only**. Offer Off / Suggestions / Gentle correction; make aggressive correction opt-in only if research justifies it.
- Start ranking with a licensed lexicon, local frequency/context scores, and user-approved vocabulary. Add a small on-device model only if it improves held-out results within memory/latency limits.
- A correction happens at a predictable boundary, is visibly indicated, and is reversible with one action. After undo, suppress that correction for the current word/session.
- Protect names, numbers, URLs, mixed-language tokens and manually chosen candidates. Never keep fighting the user's correction.
- While composing, backspace should reverse input steps. After commit, use a reviewed orthographic deletion policy; a generic grapheme algorithm alone is not a substitute for Sinhala editing tests.
- Test “I cannot come” versus “I can come,” amounts, dates, people and place names. A spelling change that changes meaning is a serious defect even when the result is grammatical.

### D. Touch comfort and everyday essentials

Prioritize spacebar/full-stop geometry, configurable key size, long-press variants, optional number row, cursor movement on spacebar, clear keyboard switching, emoji/recent emoji, optional shortcut phrases and a clipboard opened by the user. Provide adjustable haptics and accessibility labels for all states.

Offer text-size and contrast options. Verify large fonts, landscape, gesture navigation, three-button navigation, and low-memory devices. Run suggestions away from the UI thread; discard stale predictions when composition changes.

Ordinary input and suggestions should work offline with no account and no per-keystroke server calls. AI should be an explicit action, with visibly different behavior from local typing.

## 7. Improve the conversation experience

For outgoing messages, preserve the current review/insert model and add full editable preview, original/translated comparison, undo after insertion, protected-token checks, and optional explanation of ambiguous phrases. Evaluate tone controls with actual users; “casual / neutral / polite” is a useful starting point.

An optional “meaning in Sinhala” view can help review an unfamiliar destination language. Back-translation can repeat the same mistake, so never display it as proof or a calibrated confidence score. The current model's `uncertain` flag is also not a measured probability.

For incoming messages, make text-selection translation the fastest available route. Keep screen translation for text that cannot be selected. A single focused incoming result should offer **Reply**, returning the user to their chosen outgoing language pair where Android allows it. A user-selected recent language pair can reduce repetition. Do not promise automatic contact/chat detection: the IME does not reliably know the recipient.

Let users crop/select OCR blocks before upload, edit recognised text, and see which text will be translated. The current screen flow uploads recognised text automatically after capture consent. More control is valuable when an unrelated notification or message appears in the frame.

Do not promise silent continuous reading of other apps. Android requires consent for each new MediaProjection session, and the existing one-shot design starts a new session per capture. [Android media projection](https://developer.android.com/media/grow/media-projection). Improving transitions and selection reduces friction within that constraint.

Current OCR scripts are narrower than the translation language list. Market “English/Japanese/etc. screen text → Sinhala” only for scripts tested successfully. Sinhala/Tamil screenshots need a separately evaluated OCR route; any cloud-image route would change privacy, cost, disclosure and consent.

Keep voice input for a later measured release unless early users need it to adopt. Swipe typing, decorative themes, and a general AI chatbot should not delay trustworthy basic typing.

## 8. How to prove “better”

### Comparative study

Recruit approximately 20–30 Sinhala users for the initial usability study: existing Helakuru phonetic users, casual Singlish users, Wijesekara typists, and users who regularly communicate across languages. This is an initial study, not a population estimate. Include low-cost Samsung, Xiaomi/Redmi, Oppo/Vivo/Realme and another Android device as available; cover the supported Android versions and both navigation styles.

Use the same devices and counterbalanced keyboard order so familiarity and practice do not automatically favor one product. Allow practice and separate transcription from free composition. Have participants type common messages, names, mixed-language phrases, negation, dates/amounts, difficult combinations, corrections, and replies to foreign-language messages. Measure corrected words/minute, final text errors, backspaces, unwanted corrections, candidate acceptance, recovery time, and preference.

Build a reviewed golden suite of at least 1,000 input/edit sequences for deterministic composition. Build a separate consented/licensed corpus of 2,000+ realistic Singlish variants and mixed-language examples for prediction, keeping a held-out set. Split users and templates between tuning and evaluation so memorizing examples cannot inflate scores.

Proposed engineering gates, to validate on representative hardware:

| Area | Initial proposed release gate |
| --- | --- |
| Deterministic composition | All reviewed golden sequences pass; complete agreed character coverage. |
| Editing integrity | No known text-loss, wrong-field insertion, or broken cursor/selection cases in the release suite. |
| Suggestion quality | Top-three accuracy and unwanted-correction rates improve against the chosen baselines on held-out tasks; publish actual sample sizes. |
| User comfort | A majority of the target pilot group prefers it after real daily use, with reasons recorded. |
| Local responsiveness | Aim for p95 key processing under 16 ms and suggestions under 50 ms on an agreed low/mid-range phone; measure UI frame timing separately. |
| Translation speed | Aim for typical short-message median under 2 s, p95 under 5 s on declared networks; select provider only after measurements. |
| Translation quality | Bilingual review of meaning/tone, with zero unresolved critical errors in the release corpus; this is a corpus gate, not a universal guarantee. |
| Reliability | Test process death, rotation, app switching, offline/slow network, cancellation, release minification, and billing recovery. |

Expand the current 34 translation cases to at least 300 reviewed cases for the initial launch language pairs, including names, negation, money, idioms, politeness, OCR mistakes and prompt-like text. Compare LinguaFlow's configured models with Gboard and one dedicated translation service on the same inputs. Review both directions with native speakers. Do not advertise 22 equally strong languages merely because the backend lists them.

## 9. Paid product and costs

### Competitor price anchors

Helakuru's [official fees page](https://facts.helakuru.lk/about/fees) currently publishes free Basic; local PRO at Rs.99/month or Rs.999/year through specified local methods; and store billing at US$0.49/month or US$3.99/year. These are published channel prices, not a verified checkout quote for every country/tax setting. Its Mac one-time price is a different product and should not be used as the Android anchor.

[Mobitel's Flashboard service page](https://www.mobitel.lk/starfriends-wap-portal) publishes a Rs.30 + taxes monthly/postpaid or Rs.1 + taxes daily/prepaid service. That is a carrier-channel offer, not proof of the current Google Play price. Desh and Flashboard Play prices were not verified in a purchase flow. Do not invent them.

### Recommended launch offer — hypotheses

Start with Free and one Pro plan. Keep the full reliable local Sinhala/English keyboard, basic suggestions, local personal vocabulary, editing, and emoji available free. This builds daily trust. Offer a small cloud translation allowance and a transparent upgrade when it is exhausted.

One testable starting hypothesis:

| Plan | Proposed allowance and features | Proposed test price |
| --- | --- | --- |
| Free | Complete offline keyboard; 30 cloud translation credits/month. | Free |
| Pro | Same keyboard; 1,000 credits/month; translation/tone options and supported screen translation. | Test willingness to pay around Rs.499/month; compare Rs.299 and Rs.799 in research. No price is approved. |
| Annual Pro | Same monthly allowance reset; no huge annual usage pool. | Consider around Rs.3,990/year only after monthly renewal/cost data. |

Define a credit plainly: one per started 500 source Unicode code points for a successful translation. A 2,000-character message uses up to four; an 8,000-character screen up to sixteen. Count only successful unique text for partial screen results; do not charge for internal retries, failed requests, or session-cache redisplay. Show the estimate before long requests. Switching modes performs new work and must disclose its credit charge. Decide whether unused credits roll over and state that before sale; initial proposal is no rollover.

These allowances/prices are experiments, not final requirements. If users strongly prefer “messages per month,” simplify the product language without hiding length limits. Avoid unlimited cloud usage and lifetime AI promises until costs are measured.

### Transparent cost model

Use: contribution per payer = proceeds after store fee/taxes/refunds − provider cost including retries/fallback − infrastructure − support − allocated free-tier cost.

[DeepSeek's current official table](https://api-docs.deepseek.com/quick_start/pricing/) lists Flash peak cache-miss input at $0.30/million tokens and output at $1.20/million; off-peak is half. For a deliberately simple example, assume **600 total input tokens including instructions and 120 output tokens per successful short request**, no caching, peak pricing, and 25% retry/fallback allowance charged at the same rate:

`(600 × 0.30 + 120 × 1.20) / 1,000,000 × 1.25 = $0.000405 per short request.`

| Successful short requests/month | Illustrative model cost |
| --- | --- |
| 300 | $0.1215 |
| 1,000 | $0.405 |
| 5,000 | $2.025 |

This is not measured Sinhala tokenization, a cost per 500-character credit, or an all-in forecast. Longer Sinhala text, bigger prompts, back-translation, screen text and pricier fallback models change it. Log actual token usage, provider/model and attempt count without message text; the existing adapter does not expose an operational billing ledger. Evaluate quality before choosing the cheapest model.

[Google Cloud Translation NMT](https://cloud.google.com/products/translate/pricing) publishes $20/million input characters beyond its monthly shared credit. At 200 source characters/request, 1,000 requests would cost about $4 before retries and before the shared credit. Token-priced LLM and character-priced NMT examples use different assumptions and are not an accuracy comparison.

The subsidy can dominate: 10,000 free users consuming 30 such illustrative short requests each would cost $121.50/month in model calls alone, excluding infrastructure and support. Measure free-to-paid conversion, paid usage distribution, churn, cost per retained user, and contribution before increasing allowances. Keep exchange rates as an explicit input; no fixed LKR/USD conversion is assumed here.

Google's [service-fee page](https://support.google.com/googleplay/android-developer/answer/112622?hl=en) currently lists 15% for auto-renewing subscriptions in remaining markets including Sri Lanka. Updated regional fee structures are rolling out elsewhere. Use the actual buyer-region terms and billing fee in forecasts; do not assume a single global headline rate.

## 10. Billing and backend required for paid release

For a standard Sri Lankan Play-distributed app selling digital translation features, plan on **Google Play Billing**. Local business status does not automatically permit an embedded card/PayHere checkout or a payment link. Alternative billing/external offers depend on country, program enrollment and current rules. [Payments policy](https://support.google.com/googleplay/android-developer/answer/9858738?hl=en), [policy explanation](https://support.google.com/googleplay/android-developer/answer/10281818?hl=en-en).

Sri Lanka currently supports both developer and merchant registration; Google's [country table](https://support.google.com/googleplay/android-developer/answer/9306917?hl=en) gives USD as the developer default currency. This does not establish the customer's checkout currency or a particular local payout arrangement.

Keep typing usable without sign-in. For cloud usage, choose either an anonymous install identity with a recovery/linking flow, or an optional account that becomes necessary for cross-device restoration. Finalize the identity design before implementation; reinstall should not silently create unlimited free allowance or lose a paid entitlement.

Add:

1. A database for identities, verified purchases, entitlement state and usage transactions; no message history is needed.
2. Backend verification through the Play Developer API; bind each token to the intended identity and never trust a client `isPro` flag.
3. Idempotent entitlement updates, purchase acknowledgement, real-time developer notifications, and reconciliation with Google. Handle duplicates and out-of-order events.
4. Pending purchase, renewal, cancellation, grace period, account hold, expiry, refund/revocation, upgrade/downgrade and restore-purchase flows.
5. Atomic quota reservation/settlement, idempotency keys and refunds for failed processing. Handle partial screen success accurately and cap retry cost.
6. Shared rate limits plus per-user quotas, global daily provider budgets, alarms, fallback cost ceilings and a feature kill switch. IP alone is insufficient, particularly on shared mobile networks.
7. Minimal operational metrics: success/error rate, latency, token usage/cost and purchase-activation lag. Do not include typed content in analytics, crash reports or support logs by default.

Google recommends [server-side purchase verification](https://developer.android.com/google/play/billing/security) and [acknowledgement](https://developer.android.com/google/play/billing/integrate). Initial completed purchases need acknowledgement within three days; pending purchases must not unlock benefits prematurely. Verify current library support when implementing: Google's [deprecation table](https://developer.android.com/google/play/billing/deprecation-faq) places the normal version-7 new/update deadline at 31 August 2026, so choose a currently supported version rather than starting on 7.

Test on Play's internal track with license testers: purchase succeeds but network fails, app closes, duplicate webhook, restore after reinstall, cancellation, refund, expiry and delayed/pending transaction. A paid user must see a clear recovery path and get a reliable entitlement.

## 11. Play Store release plan

### Account and identity

- Choose the actual legal owner, developer account type, support contact and business identity. [Play registration](https://support.google.com/googleplay/android-developer/answer/6112435?hl=en) currently has a US$25 one-time fee. Organization verification generally requires a D-U-N-S number; [Google's verification guidance](https://support.google.com/googleplay/android-developer/answer/16260648?hl=en) explains it. Do not create a fictitious foreign merchant profile.
- Select a permanent application ID under an owned namespace, secure the upload key, enable Play App Signing, and establish versioning and release ownership.
- Configure a real HTTPS backend and monitored support channel. Prepare recovery/rollback procedures.

### Technical release

- Google's current [target API requirement](https://support.google.com/googleplay/android-developer/answer/11926878?hl=en) requires API 36 for standard new apps/updates from 31 August 2026. Source already targets 36; that does not prove compatible runtime behavior.
- Publish a signed Android App Bundle. Test release/minified builds, Android 8+ support if retained, current Android versions, navigation insets, accessibility and low-memory conditions.
- Audit native OCR libraries for 16 KB page compatibility and test the shipped bundle on a suitable device/emulator. Current [Android compatibility guidance](https://developer.android.com/guide/practices/page-sizes) names 1 February 2027 for blocking incompatible updates; an [older announcement](https://android-developers.googleblog.com/2025/05/prepare-play-apps-for-devices-with-16kb-page-size.html) used 1 November 2025. Follow current Play Console status for this app; treat compatibility as a release gate rather than relying on either old deadline.
- Complete foreground-service declarations for user-initiated screen capture; provide reviewer access/instructions for activating the keyboard and using the translation service.

### Privacy and listing

- Publish an accessible privacy policy and accurate Data safety form. Explain local typing, on-demand text upload, external translation providers, screenshot/OCR behavior, retained billing metadata and support data.
- Use a clear in-app disclosure before the first cloud feature. Android's keyboard warning is not our complete explanation. [User data policy](https://support.google.com/googleplay/android-developer/answer/10144311?hl=en-gb), [disclosure guidance](https://support.google.com/googleplay/android-developer/answer/11150561?hl=en-en).
- Audit third-party SDK behavior. [ML Kit disclosure documentation](https://developers.google.com/ml-kit/android-data-disclosure) lists diagnostics/usage metadata, including installation identifiers. Local OCR does not justify an absolute “no data collected” claim.
- If accounts can be created, provide deletion from the app and a functional web deletion route, with clear handling of retained purchase records and subscriptions. [Account deletion rules](https://support.google.com/googleplay/android-developer/answer/13327111?hl=en).
- Set content rating, target audience, ads status, pricing/renewal terms and support details accurately. Explain paid features in the listing. Use our own brand, assets and screenshots.
- Determine applicability of the [AI-generated content policy](https://support.google.com/googleplay/android-developer/answer/14094294?hl=en): Google's guidance includes productivity exceptions, so do not automatically classify a limited translation keyboard as an open-ended chatbot. A user-controlled “report bad translation” function is useful regardless; submit message content only with explicit consent.
- Translate onboarding, privacy explanations, payment/recovery messages and help into Sinhala and English. Treat Tamil UX and Tamil keyboard input as separately scoped/tested features if added.

### Testing and rollout

For personal accounts created after 13 November 2023, Google currently requires at least 12 opted-in closed testers continuously for 14 days before applying for production access. Approval also considers the testing information; merely waiting 14 days is not a guarantee. This rule is conditional on account type/date. [Official testing requirements](https://support.google.com/googleplay/android-developer/answer/14151465?hl=en-CA-3).

Use internal testing first, then a real closed beta with approximately 30–50 engaged users if recruitment allows. After meeting product and policy gates, roll production out gradually with crash, latency, cost, entitlement and support monitoring. Prepare to halt rollout quickly if text loss or billing activation fails.

## 12. Sequence and ownership

| Stage | Deliverable | Evidence needed to continue |
| --- | --- | --- |
| A. Baseline | Device comparison, specific failure inventory, chosen phonetic contract, licensed data/source register. | Agreed examples of what “correct” and “easy” mean. |
| B. Local typing | Composition engine, complete required characters, phonetic hints, candidates, undo and mixed-language controls. | Golden suite and comparative typing results; no unresolved text-loss defects. |
| C. Conversations | Full preview editing, incoming/reply transition, measured launch language pairs and OCR handling. | Bilingual quality review, latency and real-app insertion checks. |
| D. Commercial service | Identity/quotas, verified Play billing, restore/support, monitored production backend. | Purchase lifecycle tests, measured cost distribution, trial pricing feedback. |
| E. Store beta | Signed bundle, disclosures, listing, reviewer instructions, engaged testers. | Current Console requirements satisfied and beta retention/support results reviewed. |
| F. Release | Gradual launch, incident owner, spend caps, rollback procedure. | Stable usage, costs and entitlement activation; continued corrections from real feedback. |

Indicative planning range: roughly 8–12+ weeks for a small experienced team, depending on engine/data reuse, device testing and billing experience. This is an unestimated planning hypothesis, not a delivery promise. Re-estimate after Stage A. Verification and the closed-test period can overlap independent work, but cannot be skipped.

Assign explicit owners for Android/input, Sinhala linguistic review, backend/billing/operations, and product/support. One person may cover multiple roles, but each gate needs an accountable reviewer.

Initial audience hypothesis: Sri Lankans who repeatedly message people abroad—overseas workers, students, freelancers and tourism/service staff. Start with users who already encounter this problem regularly. Determine priority language pairs from interviews rather than assuming all listed languages are equally valuable. Demonstrate the real loop: read a received message, type a familiar reply, translate, review and send. Measure successful two-way conversations, week-one retention, continued default-keyboard use and willingness to renew.

## 13. Decisions still open

1. Exact familiar phonetic mappings and variant behavior; whether Wijesekara is required for the first public release.
2. Best-performing launch language pairs/providers from blinded human review.
3. Optional-account and purchase recovery design.
4. Allowances, local checkout price, annual offer and treatment of unused credits after actual usage measurements.
5. Legal owner/developer account status, support capacity and release budget.
6. Whether voice or additional OCR scripts are necessary for the initial audience.

The immediate next planning artifact should be a Sinhala typing behavior specification and benchmark corpus. The first implementation milestone should make the keyboard comfortable enough to keep enabled even on days when the user never translates a message.

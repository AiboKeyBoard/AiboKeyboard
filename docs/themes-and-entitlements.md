# Theme catalogue and paid entitlements

Updated: 24 October 2026. Branch: `udula`. Status: product proposal; no theme assets, purchase products or catalogue implementation created yet.

## Principle

Offer a good-looking, usable free keyboard. Sell optional visual variety and bounded cloud features. A paid theme must not type more accurately than a free theme, and accessibility must never depend on payment.

Keep existing English key positions/hit areas intact. Match the Sinhala and English visual treatment. Use static themes first to keep performance predictable.

## Proposed launch catalogue

These are working names and directions. Exact colours require rendered contrast and device checks before approval.

| Access | Theme | Visual direction |
| --- | --- | --- |
| Free | Classic Light | Current light appearance, preserved as default. |
| Free | Classic Dark | Current dark appearance. |
| Free | System | Automatically selects the user's free light/dark preference; a mode, not a separate paid asset. |
| Free | Paper | Warm neutral keys, clear dark text. |
| Free | Midnight | Dark background with restrained blue accent. |
| Free | High Contrast Light / Dark | Readability-focused pair with clear pressed/selected/error states. |
| Pro | Graphite | Charcoal surfaces and subtle metallic accents. |
| Pro | Ocean | Deep blue/teal palette with solid readable key surfaces. |
| Pro | Forest | Deep green with a restrained warm accent. |
| Pro | Rose | Muted rose accents and neutral key faces. |
| Pro | Cobalt | Strong blue action keys with quiet surroundings. |
| Pro | Violet | Violet accent palette with clearly separated labels. |

After the static system is stable, consider a user photo background with adjustable dim/blur and opaque label surfaces. Never silently upload the selected photo. Use Android's appropriate picker and app-private storage rather than requesting broad media access just to choose one image. Animated/video themes and a marketplace are deferred.

## Rendering contract

Introduce shared theme tokens for keyboard background, key surface, modifier surface, pressed state, primary/secondary labels, accent/on-accent, toolbar, candidate selection, translation panel, warning/error and focus indication. Keep layout dimensions in a separate configuration.

Font settings must keep Sinhala පිලි and conjuncts legible and unclipped. Never substitute decorative Unicode characters for normal typed output. A theme changes how keys look; it does not alter the message text or font in another app.

All themes must retain keyboard-switch controls, language badges, microphone/listening indicators and readable translation errors. Validate label contrast, large text, focus/pressed states, dark mode, small screens and low-end device frame timing. Where animation is later offered, respect reduced-motion preferences and provide static fallbacks.

Switch at a safe UI boundary. Do not finish, reset or discard a draft/composing word because a palette changes. Restore the selected theme after process restart. Missing/corrupt assets fall back to a built-in theme.

## Free and paid boundaries

| Capability | Free | Pro proposal |
| --- | --- | --- |
| English and Sinhala typing correctness | Full | Same |
| Basic suggestions, gentle correction and undo | Full | Same |
| Local personal words | Included | Same |
| Accessibility and contrast themes | Included | Same |
| Built-in normal themes | Included | Same |
| Premium static catalogue | Preview | Unlocked while entitlement is active |
| Device-supported basic voice | Included where verified | Same |
| Hosted translation/enhanced voice | Small explicit allowance, if offered | Larger bounded allowances; separately metered |

Launch with the premium catalogue included in Pro rather than many small transactions. A future one-time theme pack is possible, but needs a distinct permanent entitlement. A subscription catalogue unlock expires with the subscription; a one-time pack would remain owned. Do not use the same product name for both.

Display the offer terms before purchase: what is unlocked, price and renewal cadence, allowance reset, cancellation behavior and restore route. Never open a purchase flow from a normal key press.

## Gallery and purchase flow

Settings → Themes shows Free and Pro filters. Every preview uses the same sample keys and includes Sinhala labels, the candidate strip and translation controls. Users can test a preview in a contained sample field before applying it.

Owned/free themes have Apply. A locked theme shows Preview and the Pro offer. Only verified entitlement unlocks it. Cancelling purchase returns to the gallery with the previous applied theme intact. A delayed/pending purchase shows its state and a retry/restore path without charging twice.

Store a signed or otherwise tamper-checked entitlement snapshot for a defined offline grace period; determine its duration during billing design. Reconcile when connected. When access expires, warn in settings and apply a free fallback after the active input session, preserving all text. Do not block typing because entitlement verification is unavailable.

Downloadable theme assets must come from a controlled, versioned catalogue with integrity checks and licensed artwork. They must not contain executable code. Allow removal of optional assets without resetting keyboard preferences or dictionaries.

## Quality gates

- The same input sequence generates identical text on every theme.
- No theme changes key geometry or English behavior.
- Sinhala marks, long labels and large text remain visible.
- Error, loading, listening, incognito and selected states stay distinguishable.
- Offline launch, missing assets, cancellation, expiry and restore are tested.
- Premium previews do not misrepresent the purchased appearance.
- All shipped artwork/fonts have recorded provenance and redistribution rights.

These are proposed product acceptance rules. Price experiments and Google Play Billing requirements are in the [research note](product-research-2026-10-24.md); delivery sequence is in the [product plan](product-plan.md).

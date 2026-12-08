# Suggestions and autocorrect: how the best keyboards do it

This note covers how leading mobile keyboards suggest and correct words, what AIbokey already does, and what to
build next. It covers English and Sinhala, the two languages with suggestions today.

## How the leading keyboards work

Every serious keyboard decodes typing as a **noisy channel**. It looks for the word *w* that best explains the
taps, scored as P(taps | w) × P(w | context). The first factor is a **spatial (touch) model**: how likely these
touch points are if the user meant *w*. It allows for neighbouring keys and missing, extra or swapped letters. The
second factor is a **language model**: how likely *w* is, given the words before it.

| Keyboard | Spatial model | Language model | Autocorrect rule | Personalisation |
| --- | --- | --- | --- | --- |
| **AOSP LatinIME** (open source, basis of many Android keyboards) | Proximity info: per-key touch distributions plus edit operations (insert, delete, swap) | Unigram + bigram dictionaries (binary format), plus contacts | Corrects only when the best candidate's score beats the typed word by a threshold ("modest" / "aggressive" settings); never corrects a valid word on weak evidence | User history dictionary: learned words **and bigrams**, with decay; undo with Backspace, after which the word is not corrected again |
| **Gboard** | Per-key Gaussian touch model, also used for glide typing | Finite-state transducer (FST) decoder combining the spatial model with an n-gram language model (Ouyang et al., 2017); neural next-word models trained with federated learning (Hard et al., 2018) | Confidence threshold on the decoder's best hypothesis against the literal input | On-device learning; federated training never uploads raw text |
| **SwiftKey** | Touch model adapted per user | Neural language model ("SwiftKey Neural"); strong next-word prediction | Corrects when confident, shows the alternatives in the strip | Learns the user's style and phrases on the device |
| **Helakuru** (Sinhala) | n/a for phonetic input: the Latin keys are transliterated | Word suggestions for the transliterated Sinhala word | Suggests rather than forcing changes | Learns typed words |

Helakuru's internals are not public. That row describes only what the app visibly does.

Research findings that matter for design:

- **Combining touch and language models beats either alone.** Goodman et al. (2002), "Language Modeling for Soft
  Keyboards", showed large error reductions from combining the two. Later remulation studies of correction
  algorithms reached the same conclusion (Bi, Azenkot, Partridge & Zhai, CHI 2013).
- **Context (the previous word) is the biggest single gain after unigram frequency.** A bigram model resolves
  ambiguous corrections and enables next-word prediction.
- **Personalisation helps a lot.** Fowler et al. (CHI 2015), "Effects of language modeling and its personalization
  on touchscreen typing performance", found personalised language models cut errors further. Learning the user's
  own word pairs is cheap and private.
- **Unwanted corrections hurt more than missed ones.** Every keyboard is conservative with real words: it needs a
  clear margin, makes undo easy, and does not repeat a correction the user rejected.

## What AIbokey does today

| Technique | English | Sinhala (Singlish) |
| --- | --- | --- |
| Spatial model | `TouchDecoder`: where each key was touched + insert/delete/swap costs | Not needed: keys are exact; `SinhalaSkeleton` groups spellings that sound alike (`wada` → වඩා, වැඩ) |
| Word frequency (unigram) | SCOWL + subtitle frequencies (70k words) | Sinhala Wikipedia + everyday list (60k words) |
| **Context (previous word)** | **New:** `NextWords` gives a bonus to candidates the user often typed after the previous word | **New:** same, as a score multiplier |
| **Next-word prediction** | **New:** after Space, the strip shows the user's usual next words | **New:** same |
| Autocorrect rule | Best candidate must beat the typed word by a margin, a larger one for real words; safety rules for names, URLs and numbers | Only when the typed form is unknown and one spelling clearly wins (3× the next) |
| Undo | Backspace right after a correction; the word is never corrected again in that field | Same |
| Personalisation | Learned words (pick once, or type 3 times) and learned word pairs, all on the phone | Same |
| Mixed languages | n/a | English words typed in Singlish mode stay English when far more likely, judged by the previous word's language |

The new context model (`keyboard/suggest/NextWords.kt`) follows LatinIME's user history dictionary:
- It counts word pairs as the user types, picks or accepts a correction.
- It predicts a pair only after it has been typed twice.
- It halves all counts when the table is full (20,000 pairs), so old habits fade.
- It is stored only on the phone, never in password or private fields, and cleared by Settings → Clear learned
  words.

## What to build next (ranked by value per effort)

1. **Bundled bigrams** (done): 60,000 pairs each from Tatoeba (English) and Sinhala Wikipedia, Singlish made from the
   Sinhala ones. See [dictionary-sources.md](dictionary-sources.md).
2. **Sentence-start prediction.** After ". " predict common first words, capitalised.
3. **Better touch model.** Learn per-user key offsets: many people hit slightly below or beside the key centre.
   This is what LatinIME and Gboard adapt.
4. **Autocorrect strength setting** (Off / Gentle / Strong), mapped to the margins, as LatinIME exposes.
5. **Contacts and app-specific words** (names), with permission. This prevents "correcting" names.
6. **Small neural model.** Only once the n-gram system is tuned on real typing logs from testers. Gains over a good
   n-gram are real but smaller, and the model costs size and battery.

## Sources

- C. Ouyang et al., "Mobile Keyboard Input Decoding with Finite-State Transducers", 2017, arXiv:1704.03987.
- A. Hard et al., "Federated Learning for Mobile Keyboard Prediction", 2018, arXiv:1811.03604.
- J. Goodman, G. Venolia, K. Steury, C. Parker, "Language Modeling for Soft Keyboards", AAAI 2002.
- X. Bi, S. Azenkot, K. Partridge, S. Zhai, "Octopus: Evaluating Touchscreen Keyboard Correction and Recognition
  Algorithms via Remulation", CHI 2013.
- A. Fowler et al., "Effects of Language Modeling and its Personalization on Touchscreen Typing Performance",
  CHI 2015.
- AOSP LatinIME source (`packages/inputmethods/LatinIME`): proximity info, auto-correction threshold, user
  history dictionary.

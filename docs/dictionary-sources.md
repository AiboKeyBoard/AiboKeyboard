# Dictionary sources

LinguaFlow's offline word suggestions and spell check load two word lists
from `android/app/src/main/assets/dictionaries/`:

| File | Language | Format | Source | Licence |
|---|---|---|---|---|
| `si.tsv` | Sinhala | `word<TAB>count` | Sinhala Wikipedia + `tools/dictionary/si_everyday.tsv` | CC BY-SA 4.0 |
| `en.tsv` | English (US + GB) | `word<TAB>score` | SCOWL 2020.12.07 words, OpenSubtitles 2018 frequencies | SCOWL licence (MIT-like); frequencies CC BY-SA 4.0 |
| `pairs_en.tsv` | English word pairs | `previous<TAB>next<TAB>count` | Tatoeba English sentences | CC BY 2.0 FR |
| `pairs_si.tsv` | Sinhala word pairs (Singlish is made from these in the app) | `previous<TAB>next<TAB>count` | Sinhala Wikipedia | CC BY-SA 4.0 |

Both files are UTF-8, LF line endings, no header, sorted by the second column
descending (higher = more common). `NOTICE.md` in the same folder holds the
attribution that must ship with the app, and `SCOWL-Copyright.txt` is SCOWL's
copyright file copied verbatim.

## Sinhala (`si.tsv`)

**Source.** The Sinhala Wikipedia article dump
(`https://dumps.wikimedia.org/siwiki/latest/siwiki-latest-pages-articles.xml.bz2`),
main namespace only, redirects skipped.

**Method** (`tools/dictionary/build_sinhala.py`):

1. Stream-decompress the dump and parse it page by page.
2. Strip wiki markup: comments, `<ref>`, `<math>`/`<code>`-style blocks,
   templates (nested `{{...}}`), tables, file/category/interwiki links,
   external links, URLs and HTML tags. Link text `[[a|b]]` is kept as `b`.
3. Take every run of U+0D80–U+0DFF plus U+200D (ZWJ), normalise to NFC,
   strip leading/trailing ZWJ, and drop runs that have no Sinhala letter,
   start with a vowel sign or virama, contain a double ZWJ, or are longer
   than 40 characters.
4. Count, keep words seen at least 3 times, and keep the top 60,000.
5. Merge `si_everyday.tsv`: each everyday word gets
   `count of the 100th most common Wikipedia word × weight / 100`. A word
   already in the list keeps the larger of its two counts; a missing word is
   added. This lifts chat words such as ඔයා, මොකද and කොහොමද that formal
   encyclopedia text rarely uses.

**Licence.** The word list is derived from Wikipedia text, so it is credited to
"Wikipedia contributors" under CC BY-SA 4.0 and the derived `si.tsv` is
itself shared under CC BY-SA 4.0 (share-alike). This applies to the data file,
not to the keyboard's own code. `si_everyday.tsv` was written for LinguaFlow
and is released under the same licence so the merged file has one licence.

**Review needed.** `si_everyday.tsv` is a first draft and needs a native
speaker to check spelling (especially colloquial forms and English loanwords
written in Sinhala) and the relative weights.

**Not used.** The University of Moratuwa Sinhala word frequency list
(`github.com/nlpcuom/Word-Frequency-List-for-Sinhala`) has no licence, so it
is not used. The email draft below asks its authors for permission.

## English (`en.tsv`)

**Source.** SCOWL (Spell Checker Oriented Word Lists) 2020.12.07 by Kevin
Atkinson, `https://downloads.sourceforge.net/project/wordlist/SCOWL/2020.12.07/scowl-2020.12.07.tar.gz`
(project home: `http://wordlist.aspell.net/`, `https://github.com/en-wl/wordlist`).
The classic 2020 release is used because it ships plain size-tier files; the
2025+ releases moved to a database format.

**Method** (`tools/dictionary/build_english.py`):

1. Read these lists from the tarball's `final/` folder, sizes 10–50:
   `english-*`, `american-*` (en_US), `british-*` and `british_z-*` (en_GB,
   -ise and -ize), categories `words`, `upper` (always-capitalised words such
   as Monday, English) and `contractions` (don't).
2. Leave out `proper-names`, `abbreviations`, `variant_*` and the other
   regional lists. Drop possessives (words ending in `'s`).
3. Score: how often the word occurs in film and TV subtitles, from the
   OpenSubtitles 2018 English top-50k list by Hermit Dave
   (`https://raw.githubusercontent.com/hermitdave/FrequencyWords/master/content/2018/en/en_50k.txt`,
   CC BY-SA 4.0), passed with `--freq`. This is conversational English, which suits
   a chat keyboard, and gives real counts ("the" 22.7M, "tea" 59k) where SCOWL only
   has five size tiers. Contractions are split in that list (`don` + `'t`): n't forms
   take the count of their first part, pronoun forms (I'm, you're) 30% of it, and
   's contractions (it's, what's), which SCOWL does not list, are added. Informal
   words from SCOWL sizes 55-70 (gonna, okay, yeah) are added when they occur at
   least 500 times. Words the subtitles never use get a small tier-based score.
   Without `--freq` the builder falls back to size tiers (10 → 100 ... 50 → 60).

Note: SCOWL's `upper` lists include some common first names (for example
John) at low sizes.

**Licence.** SCOWL's licence allows use, modification, distribution and sale
for any purpose as long as the copyright notice and permission notice are
kept. `NOTICE.md` quotes the notice and `SCOWL-Copyright.txt` carries the full
text. The frequency column comes from a CC BY-SA 4.0 list, so it is shared
under CC BY-SA 4.0 with attribution (in `NOTICE.md` and the app's Dictionary
credits).

## Word pairs (`pairs_en.tsv`, `pairs_si.tsv`)

Next-word prediction and context work from the first day with these bundled pairs; the user's own pairs, learned
on the phone, count more (`BundledPairs`, `ContextPairs`).

**Sources.** English: Tatoeba's English sentences
(`https://downloads.tatoeba.org/exports/per_language/eng/eng_sentences.tsv.bz2`, about 25 MB, CC BY 2.0 FR,
https://tatoeba.org), short everyday sentences that suit a chat keyboard. Sinhala: the same Sinhala Wikipedia dump as
`si.tsv` (CC BY-SA 4.0); Tatoeba has almost no Sinhala. Singlish pairs are not shipped: the app writes the Sinhala
pairs in Singlish when it loads them (`SinhalaRomanizer`).

**Method** (`tools/dictionary/build_pairs.py`):

1. Split each sentence or article into tokens. Two words make a pair only when nothing but spaces is between them:
   punctuation, digits or another script breaks the chain, as the keyboard predicts only after `word `.
2. Keep only words in the language's dictionary (`en.tsv`, `si.tsv`). English is matched in lower case and written
   in the dictionary's spelling. Tatoeba's stock names (Tom, Mary and a few others) are left out, because they fill
   a large share of its sentences.
3. Count all pairs, keep pairs seen at least 3 times, the 8 strongest followers of each word, and the 60,000 most
   common of those. Each previous word also gets a `previous<TAB>*<TAB>total` line (how often it was followed by any
   word), so the app can turn counts into probabilities.

**Licence.** `pairs_en.tsv` is derived from Tatoeba sentences and credited to the Tatoeba contributors under
CC BY 2.0 FR. `pairs_si.tsv` is derived from Wikipedia text and shared under CC BY-SA 4.0. Both are credited in
`NOTICE.md` and Settings → Dictionary credits.

**Known limits.** Wikipedia is formal writing, so Sinhala predictions lean formal (ශ්‍රී → ලංකාවේ, මෙම → මැතිවරණ); chat
phrasing comes from what the user types. Tatoeba sentences are often written for language learners.

## Rebuilding

Downloads go to a scratch folder outside the repo. Run from the repo root
with Python 3.10+ (standard library only):

```bash
python -I tools/dictionary/build_sinhala.py --workdir /path/to/scratch/siwiki
```

```bash
python -I tools/dictionary/build_english.py --workdir /path/to/scratch/scowl
```

```bash
python -I tools/dictionary/build_pairs.py --tatoeba /path/to/eng_sentences.tsv.bz2 --siwiki /path/to/siwiki-latest-pages-articles.xml.bz2
```

`build_pairs.py` does not download: fetch the two files into a scratch folder first. Rebuild the pairs after the
word lists, since only dictionary words are kept.

Useful options: `build_sinhala.py --top 60000 --min-count 3 --ref-rank 100`,
`--dump <file>` / `--tarball <file>` to reuse a file you already have.
The Sinhala build takes a few minutes (the dump is about 84 MB). After
rebuilding, update the build date and word counts in `NOTICE.md`.

## Email draft: Moratuwa word frequency list

> **To:** the authors of "Word Frequency List for Sinhala" (Fernando & Dias, ICON 2021)
>
> **Subject:** Permission to use your Sinhala word frequency list in an Android keyboard
>
> Dear [names and titles of the authors],
>
> I am developing LinguaFlow, an Android keyboard with Sinhala phonetic typing,
> word suggestions and spell checking. Your ICON 2021 paper on a Sinhala word
> frequency list and the list published at
> github.com/nlpcuom/Word-Frequency-List-for-Sinhala would greatly improve the
> quality of our Sinhala suggestions.
>
> The repository does not include a licence, so I would like to ask for your
> permission to use the list (or a subset of the most frequent words) in
> LinguaFlow. The app is a commercial product, and the word list would be
> bundled inside it to work offline. We would credit you and the University of
> Moratuwa in the app's open-source notices and on our website, using whatever
> wording you prefer.
>
> If you would rather publish the list under an open licence (for example
> CC BY 4.0), that would also work for us and would help other Sinhala
> language projects.
>
> Thank you for your work on Sinhala language resources. I would be happy to
> answer any questions.
>
> Kind regards,
> Udula Harith
> LinguaFlow

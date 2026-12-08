# Dictionary notices

Built 2026-10-27 with `tools/dictionary/build_sinhala.py` and
`tools/dictionary/build_english.py`. See `docs/dictionary-sources.md` for how
the lists were made and how to rebuild them.

## si.tsv (Sinhala, 60,202 words)

Derived from the text of Sinhala Wikipedia (https://si.wikipedia.org/),
article dump `siwiki-latest-pages-articles.xml.bz2` published 2026-10-01,
by Wikipedia contributors, licensed under the Creative Commons
Attribution-ShareAlike 4.0 International licence (CC BY-SA 4.0,
https://creativecommons.org/licenses/by-sa/4.0/).

Changes made: the article text was reduced to a list of Sinhala words with
occurrence counts (markup removed, words seen fewer than 3 times dropped, top
60,000 kept), then merged with a hand-written list of everyday words written
for LinguaFlow, whose counts were adjusted.

`si.tsv` as a whole is distributed under CC BY-SA 4.0.

## en.tsv (English, 70,663 words)

Words: derived from SCOWL (Spell Checker Oriented Word Lists) version 2020.12.07,
http://wordlist.aspell.net/, sizes 10 to 50 (and 55 to 70 for informal words
that are common in conversation), en_US and en_GB.

Frequencies: from the OpenSubtitles 2018 English top-50,000 frequency list by
Hermit Dave (https://github.com/hermitdave/FrequencyWords, file
content/2018/en/en_50k.txt), built from the OpenSubtitles corpus
(http://www.opensubtitles.org/, via OPUS: http://opus.nlpl.eu/OpenSubtitles2018.php),
licensed under the Creative Commons Attribution-ShareAlike 4.0 International
licence (CC BY-SA 4.0). Changes made: counts were matched to the SCOWL word
list; contractions, which that list splits in two, were given estimated counts.
The frequency column of `en.tsv` is therefore distributed under CC BY-SA 4.0.

The full SCOWL
copyright file, covering all the sources SCOWL is built from, is in
`SCOWL-Copyright.txt` in this folder. SCOWL's main notice:

```
Copyright 2000-2018 by Kevin Atkinson

Permission to use, copy, modify, distribute and sell these word
lists, the associated scripts, the output created from the scripts,
and its documentation for any purpose is hereby granted without fee,
provided that the above copyright notice appears in all copies and
that both that copyright notice and this permission notice appear in
supporting documentation. Kevin Atkinson makes no representations
about the suitability of this array for any purpose. It is provided
"as is" without express or implied warranty.
```

## pairs_en.tsv (English word pairs, 60,000 pairs)

Built 2026-12-06 with `tools/dictionary/build_pairs.py`. Derived from the
English sentences of Tatoeba (https://tatoeba.org/), export
`eng_sentences.tsv.bz2` published 2026-12-05, by the Tatoeba contributors,
licensed under the Creative Commons Attribution 2.0 France licence
(CC BY 2.0 FR, https://creativecommons.org/licenses/by/2.0/fr/).

Changes made: the sentences were reduced to counts of adjacent word pairs
(only words in `en.tsv`, a few recurring example names left out, pairs seen
fewer than 3 times dropped, at most 8 followers per word, top 60,000 kept).

## pairs_si.tsv (Sinhala word pairs, 60,000 pairs)

Built 2026-12-06 with `tools/dictionary/build_pairs.py`. Derived from the text
of Sinhala Wikipedia (https://si.wikipedia.org/), article dump
`siwiki-latest-pages-articles.xml.bz2` published 2026-12-01, by Wikipedia
contributors, licensed under CC BY-SA 4.0
(https://creativecommons.org/licenses/by-sa/4.0/).

Changes made: the article text was reduced to counts of adjacent word pairs
(markup removed, only words in `si.tsv`, pairs seen fewer than 3 times
dropped, at most 8 followers per word, top 60,000 kept). The app also writes
these pairs in Singlish (English letters) when it loads them.

`pairs_si.tsv` as a whole is distributed under CC BY-SA 4.0.

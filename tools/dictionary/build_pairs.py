#!/usr/bin/env python3
"""Build the bundled word pairs (next-word prediction from the first day).

English: Tatoeba English sentences (CC BY 2.0 FR), eng_sentences.tsv.bz2 from
https://downloads.tatoeba.org/exports/per_language/eng/eng_sentences.tsv.bz2
Sinhala: the Sinhala Wikipedia article dump (CC BY-SA 4.0), the same one build_sinhala.py reads.

Usage (from the repo root; the downloaded files must be OUTSIDE the repo):
    python -I tools/dictionary/build_pairs.py --tatoeba <eng_sentences.tsv.bz2> --siwiki <siwiki-...xml.bz2>

Output: android/app/src/main/assets/dictionaries/pairs_en.tsv and pairs_si.tsv, one pair per line:
    previous<TAB>next<TAB>count
plus, for each previous word, one line `previous<TAB>*<TAB>total` with how often it was followed by any word, so
the app can turn counts into probabilities. Only pairs of words in the language's dictionary (en.tsv, si.tsv) are
kept, and only across plain spaces: punctuation, digits or another script between two words breaks the pair (the
keyboard predicts only after "word ", never after "word, "). Only the standard library is used.
"""

import argparse
import bz2
import collections
import os
import re
import sys
import xml.etree.ElementTree as ET

HERE = os.path.dirname(os.path.abspath(__file__))
REPO = os.path.dirname(os.path.dirname(HERE))
ASSETS = os.path.join(REPO, "android", "app", "src", "main", "assets", "dictionaries")

# Our own builder, for its wiki markup stripping and word cleaning (-I leaves the script dir off sys.path).
sys.path.insert(0, HERE)
import build_sinhala  # noqa: E402

EN_TOKEN_RE = re.compile(r"[A-Za-z]+(?:['’][A-Za-z]+)?|\S")
SI_TOKEN_RE = re.compile("[඀-෿‍]+|\\S")


# Tatoeba's sentences are full of the same few names ("Tom and Mary"); they would crowd out real predictions.
TATOEBA_NAMES = {
    "tom", "mary", "john", "alice", "bob", "jack", "ken", "mike", "jim", "dan", "linda", "sami", "layla",
    "tony", "lucy", "jane", "bill", "meg", "maria", "muiriel", "yanni", "skura", "fadil", "dania", "ziri",
}


def read_vocabulary(path, lower):
    """word -> the dictionary's own spelling: lower case when the dictionary has it, else its capitals (I, Monday)."""
    vocab = {}
    with open(path, encoding="utf-8") as f:
        for line in f:
            word = line.split("\t", 1)[0].strip()
            if not word:
                continue
            key = word.lower() if lower else word
            if key not in vocab or word == key:
                vocab[key] = word
    if lower:
        for name in TATOEBA_NAMES:
            vocab.pop(name, None)
    return vocab


def count_pairs(token_lists, is_word):
    """Counts consecutive words; any other token in between breaks the chain."""
    pairs = collections.Counter()
    for tokens in token_lists:
        previous = None
        for token in tokens:
            word = is_word(token)
            if word is None:
                previous = None
                continue
            if previous is not None:
                pairs[(previous, word)] += 1
            previous = word
    return pairs


def english_tokens(path, vocab):
    with bz2.open(path, "rt", encoding="utf-8") as f:
        for n, line in enumerate(f, 1):
            parts = line.rstrip("\n").split("\t")
            if len(parts) < 3:
                continue
            if n % 500000 == 0:
                print(f"  {n} English sentences", file=sys.stderr)
            yield EN_TOKEN_RE.findall(parts[2].replace("’", "'"))


def english_word(vocab):
    def is_word(token):
        lower = token.lower()
        return lower if lower in vocab else None
    return is_word


def sinhala_texts(path):
    pages = 0
    with bz2.open(path, "rb") as fh:
        ns = None
        is_redirect = False
        for _, elem in ET.iterparse(fh, events=("end",)):
            tag = elem.tag.rsplit("}", 1)[-1]
            if tag == "ns":
                ns = elem.text
            elif tag == "redirect":
                is_redirect = True
            elif tag == "text":
                if ns == "0" and not is_redirect and elem.text:
                    yield SI_TOKEN_RE.findall(build_sinhala.strip_markup(elem.text))
            elif tag == "page":
                pages += 1
                if pages % 20000 == 0:
                    print(f"  {pages} Sinhala pages", file=sys.stderr)
                ns = None
                is_redirect = False
                elem.clear()


def sinhala_word(vocab):
    def is_word(token):
        w = build_sinhala.clean_word(token)
        return w if w is not None and w in vocab else None
    return is_word


def select(pairs, min_count, per_word, max_pairs):
    """The strongest followers of each word, then the most common pairs overall."""
    followers = collections.defaultdict(list)
    totals = collections.Counter()
    for (previous, nxt), count in pairs.items():
        totals[previous] += count
        if count >= min_count:
            followers[previous].append((count, nxt))
    kept = []
    for previous, items in followers.items():
        items.sort(key=lambda x: (-x[0], x[1]))
        kept.extend((count, previous, nxt) for count, nxt in items[:per_word])
    kept.sort(key=lambda x: (-x[0], x[1], x[2]))
    kept = kept[:max_pairs]
    return kept, totals


def write(path, kept, totals, spelling):
    by_previous = collections.defaultdict(list)
    for count, previous, nxt in kept:
        by_previous[previous].append((count, nxt))
    order = sorted(by_previous, key=lambda p: (-totals[p], p))
    with open(path, "wb") as f:
        for previous in order:
            f.write(f"{previous}\t*\t{totals[previous]}\n".encode("utf-8"))
            for count, nxt in by_previous[previous]:
                f.write(f"{previous}\t{spelling(nxt)}\t{count}\n".encode("utf-8"))
    print(f"wrote {len(kept)} pairs after {len(order)} words to {path}", file=sys.stderr)


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--tatoeba", help="eng_sentences.tsv.bz2")
    ap.add_argument("--siwiki", help="siwiki-latest-pages-articles.xml.bz2")
    ap.add_argument("--out-dir", default=ASSETS)
    ap.add_argument("--min-count", type=int, default=3)
    ap.add_argument("--per-word", type=int, default=8)
    ap.add_argument("--max-pairs", type=int, default=60000)
    args = ap.parse_args()

    if args.tatoeba:
        vocab = read_vocabulary(os.path.join(ASSETS, "en.tsv"), lower=True)
        pairs = count_pairs(english_tokens(args.tatoeba, vocab), english_word(vocab))
        print(f"English: {len(pairs)} distinct pairs", file=sys.stderr)
        kept, totals = select(pairs, args.min_count, args.per_word, args.max_pairs)
        write(os.path.join(args.out_dir, "pairs_en.tsv"), kept, totals, lambda w: vocab[w])

    if args.siwiki:
        vocab = read_vocabulary(os.path.join(ASSETS, "si.tsv"), lower=False)
        pairs = count_pairs(sinhala_texts(args.siwiki), sinhala_word(vocab))
        print(f"Sinhala: {len(pairs)} distinct pairs", file=sys.stderr)
        kept, totals = select(pairs, args.min_count, args.per_word, args.max_pairs)
        write(os.path.join(args.out_dir, "pairs_si.tsv"), kept, totals, lambda w: w)


if __name__ == "__main__":
    main()

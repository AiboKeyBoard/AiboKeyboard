#!/usr/bin/env python3
"""Build LinguaFlow's Sinhala word-frequency list (si.tsv).

Source: Sinhala Wikipedia article dump (CC BY-SA 4.0, Wikipedia contributors)
plus the hand-written everyday list in si_everyday.tsv.

Usage (from the repo root; the work dir must be OUTSIDE the repo):
    python -I tools/dictionary/build_sinhala.py --workdir <scratch dir>

The dump (about 84 MB) is downloaded into --workdir once and reused.
Output: android/app/src/main/assets/dictionaries/si.tsv as word<TAB>count,
sorted by count descending. Only the standard library is used.
"""

import argparse
import bz2
import collections
import os
import re
import sys
import unicodedata
import urllib.request
import xml.etree.ElementTree as ET

DUMP_URL = "https://dumps.wikimedia.org/siwiki/latest/siwiki-latest-pages-articles.xml.bz2"
HERE = os.path.dirname(os.path.abspath(__file__))
REPO = os.path.dirname(os.path.dirname(HERE))
DEFAULT_OUT = os.path.join(REPO, "android", "app", "src", "main", "assets", "dictionaries", "si.tsv")
DEFAULT_EVERYDAY = os.path.join(HERE, "si_everyday.tsv")

ZWJ = "‍"
WORD_RE = re.compile("[඀-෿‍]+")
# Independent vowels U+0D85-U+0D96 and consonants U+0D9A-U+0DC6.
LETTER_RE = re.compile("[අ-ඖක-ෆ]")
# A word may not start with a vowel sign, virama or anusvara/visarga.
BAD_START_RE = re.compile("^[ඁ-඄්-෿]")

# --- wiki markup stripping (good enough for word counting) ---
COMMENT_RE = re.compile(r"<!--.*?-->", re.S)
REF_RE = re.compile(r"<ref[^>/]*/>|<ref[^>]*>.*?</ref>", re.S | re.I)
NOWIKI_RE = re.compile(r"<(math|code|pre|syntaxhighlight|score|gallery|timeline)[^>]*>.*?</\1>", re.S | re.I)
TAG_RE = re.compile(r"<[^>\n]+>")
TEMPLATE_RE = re.compile(r"\{\{[^{}]*\}\}")
TABLE_RE = re.compile(r"\{\|[^{}]*?\|\}", re.S)
FILE_LINK_RE = re.compile(r"\[\[(?:[^\[\]:|]+):[^\[\]]*(?:\[\[[^\[\]]*\]\][^\[\]]*)*\]\]")
LINK_RE = re.compile(r"\[\[(?:[^\[\]|]*\|)?([^\[\]]*)\]\]")
EXT_LINK_RE = re.compile(r"\[(?:https?:)?//[^\s\]]+\s*([^\]]*)\]")
URL_RE = re.compile(r"https?://\S+")


def strip_markup(text):
    text = COMMENT_RE.sub(" ", text)
    text = NOWIKI_RE.sub(" ", text)
    text = REF_RE.sub(" ", text)
    # Templates nest; peel innermost first until none are left.
    for _ in range(10):
        new = TEMPLATE_RE.sub(" ", text)
        if new == text:
            break
        text = new
    for _ in range(5):
        new = TABLE_RE.sub(" ", text)
        if new == text:
            break
        text = new
    text = FILE_LINK_RE.sub(" ", text)  # [[File:..]], [[Category:..]], interwiki
    text = LINK_RE.sub(r" \1 ", text)
    text = EXT_LINK_RE.sub(r" \1 ", text)
    text = URL_RE.sub(" ", text)
    text = TAG_RE.sub(" ", text)
    return text


def clean_word(raw):
    w = unicodedata.normalize("NFC", raw).strip(ZWJ)
    if not w or len(w) > 40:
        return None
    if not LETTER_RE.search(w) or BAD_START_RE.match(w):
        return None
    if ZWJ + ZWJ in w:
        return None
    return w


def download(url, dest):
    if os.path.exists(dest) and os.path.getsize(dest) > 0:
        print(f"using cached {dest}", file=sys.stderr)
        return
    print(f"downloading {url} -> {dest}", file=sys.stderr)
    tmp = dest + ".part"
    req = urllib.request.Request(url, headers={"User-Agent": "LinguaFlow-dictionary-builder/1.0"})
    with urllib.request.urlopen(req) as r, open(tmp, "wb") as f:
        while True:
            chunk = r.read(1 << 20)
            if not chunk:
                break
            f.write(chunk)
    os.replace(tmp, dest)


def count_words(dump_path):
    counts = collections.Counter()
    pages = 0
    with bz2.open(dump_path, "rb") as fh:
        ns = None
        is_redirect = False
        for event, elem in ET.iterparse(fh, events=("end",)):
            tag = elem.tag.rsplit("}", 1)[-1]
            if tag == "ns":
                ns = elem.text
            elif tag == "redirect":
                is_redirect = True
            elif tag == "text":
                if ns == "0" and not is_redirect and elem.text:
                    for m in WORD_RE.findall(strip_markup(elem.text)):
                        w = clean_word(m)
                        if w:
                            counts[w] += 1
            elif tag == "page":
                pages += 1
                if pages % 20000 == 0:
                    print(f"  {pages} pages, {len(counts)} distinct words", file=sys.stderr)
                ns = None
                is_redirect = False
                elem.clear()
    print(f"parsed {pages} pages, {len(counts)} distinct words", file=sys.stderr)
    return counts


def read_everyday(path):
    words = {}
    with open(path, encoding="utf-8") as f:
        for n, line in enumerate(f, 1):
            line = line.rstrip("\r\n")
            if not line.strip() or line.startswith("#"):
                continue
            parts = line.split("\t")
            w = clean_word(parts[0].strip())
            if not w or w != unicodedata.normalize("NFC", parts[0].strip()):
                print(f"warning: {path}:{n}: skipping bad word {parts[0]!r}", file=sys.stderr)
                continue
            weight = int(parts[1]) if len(parts) > 1 and parts[1].strip() else 50
            words[w] = max(words.get(w, 0), max(1, min(100, weight)))
    return words


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--workdir", required=True, help="scratch dir for the dump (outside the repo)")
    ap.add_argument("--dump", help="use this dump file instead of downloading")
    ap.add_argument("--everyday", default=DEFAULT_EVERYDAY)
    ap.add_argument("--out", default=DEFAULT_OUT)
    ap.add_argument("--top", type=int, default=60000)
    ap.add_argument("--min-count", type=int, default=3)
    ap.add_argument("--ref-rank", type=int, default=100,
                    help="an everyday word of weight 100 gets the count of the wiki word at this rank")
    args = ap.parse_args()

    dump = args.dump
    if not dump:
        os.makedirs(args.workdir, exist_ok=True)
        dump = os.path.join(args.workdir, "siwiki-latest-pages-articles.xml.bz2")
        download(DUMP_URL, dump)

    counts = count_words(dump)
    ranked = [(w, c) for w, c in counts.most_common() if c >= args.min_count][: args.top]
    final = dict(ranked)

    everyday = read_everyday(args.everyday)
    ref = ranked[min(args.ref_rank, len(ranked)) - 1][1] if ranked else 1000
    added = boosted = 0
    for w, weight in everyday.items():
        boost = max(args.min_count, round(ref * weight / 100))
        old = final.get(w, counts.get(w, 0))
        if w not in final:
            added += 1
        elif boost > old:
            boosted += 1
        final[w] = max(old, boost)
    print(f"everyday: {len(everyday)} words, {added} added, {boosted} boosted (ref count {ref})", file=sys.stderr)

    rows = sorted(final.items(), key=lambda kv: (-kv[1], kv[0]))
    os.makedirs(os.path.dirname(args.out), exist_ok=True)
    with open(args.out, "wb") as f:
        for w, c in rows:
            f.write(f"{w}\t{c}\n".encode("utf-8"))
    print(f"wrote {len(rows)} words to {args.out}", file=sys.stderr)


if __name__ == "__main__":
    main()

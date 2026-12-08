#!/usr/bin/env python3
"""Build LinguaFlow's English word list (en.tsv) from SCOWL.

Source: SCOWL 2020.12.07 by Kevin Atkinson (permissive MIT-like licence,
copyright notice must be kept; see SCOWL-Copyright.txt next to en.tsv).

Usage (from the repo root; the work dir must be OUTSIDE the repo):
    python -I tools/dictionary/build_english.py --workdir <scratch dir>

Takes en_US and en_GB words up to SCOWL size 50: the english, american,
british and british_z lists, categories "words", "upper" (always-capitalised
words such as Monday) and "contractions" (don't). Proper-name, abbreviation
and variant-spelling lists are left out, and possessives ('s) are dropped (contractions such as it's are kept).

Score: with --freq (recommended), how often the word occurs in film and TV
subtitles (OpenSubtitles 2018 top-50k list by Hermit Dave, CC BY-SA 4.0:
https://github.com/hermitdave/FrequencyWords, file content/2018/en/en_50k.txt).
That is conversational English, which suits a chat keyboard, and it gives real
counts instead of five SCOWL tiers ("the" 22.7M vs "tea" 59k). Contractions are
split in that list ("don" + "'t"), so a contraction gets the count of its first
part (n't forms) or 30% of it (pronoun forms such as I'm, you're). Words SCOWL
lists but the subtitles never use get a small tier-based score. With --freq,
informal words from SCOWL sizes 55-70 (gonna, okay, yeah) are added when they
occur at least 500 times in the subtitles.

Without --freq the score is the size tier (size 10 -> 100 ... 50 -> 60).
Output is word<TAB>score sorted by score descending, then alphabetically.
Only the standard library is used.
"""

import argparse
import os
import re
import sys
import tarfile
import urllib.request

VERSION = "2020.12.07"
URL = f"https://downloads.sourceforge.net/project/wordlist/SCOWL/{VERSION}/scowl-{VERSION}.tar.gz"
HERE = os.path.dirname(os.path.abspath(__file__))
REPO = os.path.dirname(os.path.dirname(HERE))
DICT_DIR = os.path.join(REPO, "android", "app", "src", "main", "assets", "dictionaries")

SPELLINGS = ("english", "american", "british", "british_z")
CATEGORIES = ("words", "upper", "contractions")
SIZES = (10, 20, 35, 40, 50)
EXTRA_SIZES = (55, 60, 70)
# SCOWL has no 's contractions (it treats 's as possessive), but chat needs them.
S_CONTRACTIONS = ("it's", "that's", "what's", "he's", "she's", "there's", "here's", "where's", "who's", "let's",
                  "how's", "when's", "why's", "everything's", "nothing's", "something's", "everyone's", "someone's")
EXTRA_MIN_COUNT = 500
NOT_PREFIXES = {"don", "can", "won", "isn", "aren", "wasn", "weren", "didn", "doesn", "hasn", "haven", "hadn",
                "couldn", "shouldn", "wouldn", "mustn", "needn", "ain", "shan"}
NAME_RE = re.compile(r"^scowl-[\d.]+/final/([a-z_]+)-([a-z]+)\.(\d+)$")
WORD_RE = re.compile(r"^[A-Za-zÀ-ɏ][A-Za-zÀ-ɏ'\-]*$")


def score_for(size):
    return 110 - size


def frequency_score(word, size, counts):
    """Subtitle count for a word; contractions use their first part; unseen words get a small tier score."""
    lower = word.lower()
    if lower in counts:
        return counts[lower]
    if "'" in lower:
        prefix = lower.split("'", 1)[0]
        if prefix in counts:
            return counts[prefix] if prefix in NOT_PREFIXES else max(1, int(counts[prefix] * 0.3))
    return max(1, (110 - size) // 20)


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


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--workdir", required=True, help="scratch dir for the tarball (outside the repo)")
    ap.add_argument("--tarball", help="use this SCOWL tarball instead of downloading")
    ap.add_argument("--out-dir", default=DICT_DIR)
    ap.add_argument("--freq", help="subtitle frequency list (word<space>count per line), e.g. en_50k.txt")
    args = ap.parse_args()

    counts = {}
    if args.freq:
        with open(args.freq, encoding="utf-8") as f:
            for line in f:
                parts = line.split()
                if len(parts) == 2 and parts[1].isdigit():
                    counts[parts[0]] = int(parts[1])
        print(f"read {len(counts)} subtitle frequencies", file=sys.stderr)

    tarball = args.tarball
    if not tarball:
        os.makedirs(args.workdir, exist_ok=True)
        tarball = os.path.join(args.workdir, f"scowl-{VERSION}.tar.gz")
        download(URL, tarball)

    scores = {}
    copyright_text = None
    used = []
    # Read members straight from the archive; nothing is extracted to disk.
    with tarfile.open(tarball, "r:gz") as tar:
        for m in tar:
            if not m.isfile():
                continue
            if m.name.endswith("/Copyright") and m.name.count("/") == 1:
                copyright_text = tar.extractfile(m).read().decode("utf-8", "replace")
                continue
            hit = NAME_RE.match(m.name)
            if not hit:
                continue
            spelling, category, size = hit.group(1), hit.group(2), int(hit.group(3))
            extra = counts and size in EXTRA_SIZES
            if spelling not in SPELLINGS or category not in CATEGORIES or (size not in SIZES and not extra):
                continue
            used.append(m.name.rsplit("/", 1)[1])
            s = score_for(size)
            # SCOWL "final" files are ISO-8859-1.
            for line in tar.extractfile(m).read().decode("latin-1").splitlines():
                w = line.strip()
                # Drop possessives (John's) but keep 's contractions (it's, what's) from the contractions lists.
                if not w or (w.endswith("'s") and category != "contractions") or not WORD_RE.match(w):
                    continue
                if counts:
                    s = frequency_score(w, size, counts)
                    if extra and s < EXTRA_MIN_COUNT:
                        continue
                if s > scores.get(w, 0):
                    scores[w] = s

    if counts:
        for w in S_CONTRACTIONS:
            scores.setdefault(w, frequency_score(w, 10, counts))

    if copyright_text is None:
        sys.exit("SCOWL Copyright file not found in tarball")
    print(f"read {len(used)} lists: {' '.join(sorted(used))}", file=sys.stderr)

    os.makedirs(args.out_dir, exist_ok=True)
    rows = sorted(scores.items(), key=lambda kv: (-kv[1], kv[0].lower(), kv[0]))
    out = os.path.join(args.out_dir, "en.tsv")
    with open(out, "wb") as f:
        for w, s in rows:
            f.write(f"{w}\t{s}\n".encode("utf-8"))
    with open(os.path.join(args.out_dir, "SCOWL-Copyright.txt"), "wb") as f:
        f.write(copyright_text.replace("\r\n", "\n").encode("utf-8"))
    print(f"wrote {len(rows)} words to {out}", file=sys.stderr)


if __name__ == "__main__":
    main()

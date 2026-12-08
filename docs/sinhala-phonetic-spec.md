# Sinhala phonetic typing scheme (v2)

Status: implemented on `udula`. Engine: `android/app/src/main/java/com/example/linguaflow/keyboard/sinhala/SinhalaPhonetic.kt`.
Golden tests: `android/app/src/test/java/com/example/linguaflow/keyboard/sinhala/SinhalaPhoneticTest.kt`.
Why each choice was made (Helakuru comparison and measured letter frequencies): [sinhala-typing-research.md](sinhala-typing-research.md).
Letter-by-letter guide with example words: [sinhala-keyboard-alphabet.md](sinhala-keyboard-alphabet.md).

## How typing works

1. Tap **සිං/EN** to switch to Sinhala. The keys stay exactly where they are on the English keyboard; each one shows its
   Sinhala letter in the corner (turn this off in Settings → Keyboard → "Show Sinhala letters on keys").
2. Type the way the word sounds. The word stays underlined while you type it.
3. **Backspace** removes the last key you pressed (`kaa` → `ka` → `k`), not part of a Sinhala letter.
4. **Space, Enter, punctuation, numbers, symbols** finish the word. So do moving the cursor, switching script,
   Translate and hiding the keyboard.
5. There is no alphabetic Sinhala layout: the script key switches between English and this scheme.

Rules:

- A consonant with no vowel after it is shown with hal kirima: `k` → ක්.
- `a` is the inherent vowel: `ka` → ක. Other vowels become pili: `kaa` → කා, `ki` → කි.
- A vowel that does not follow a consonant is an independent vowel: `a` → අ, `api` → අපි.
- Matching is longest-first: `kh` is ඛ, not ක් + හ.
- Capitals that have their own letter (below) are different letters. Other capitals (`M`, `Y`, `W`, `F`, `V`, `Q`, `Z`)
  mean the same as lowercase.

## Design in one paragraph

Helakuru users keep their habits: `th` ත, `dh` ද, `dhh` ධ, `thh` ථ, `S` ෂ, `B` ඹ, `X` ඞ, `x` ං, and `z` + letter for
the sannaka letters. Where the data disagrees with Helakuru, the more common letter gets the easier key:
**`d` is ද** (5.7× more common than ඩ, which is `D`) and **`nd` is ඳ** (4× more common than න්ද). `ng` and `mb` stay
natural clusters (න්ග as in ඔවුන්ගේ, ම්බ as in සම්බන්ධ) because those are more common than ඟ and ඹ.

## Vowels

| Letter | Keys | Sign after a consonant | Example |
| --- | --- | --- | --- |
| අ | a | (inherent) | ka → ක |
| ආ | aa | ා | kaa → කා |
| ඇ | A, ae | ැ | kA / kae → කැ |
| ඈ | Aa, AA, aae | ෑ | kAa → කෑ |
| ඉ | i | ි | ki → කි |
| ඊ | ii, I | ී | kii → කී |
| උ | u | ු | ku → කු |
| ඌ | uu, U | ූ | kuu → කූ |
| එ | e | ෙ | ke → කෙ |
| ඒ | ee, E | ේ | kee → කේ |
| ඓ | ai | ෛ | kai → කෛ |
| ඔ | o | ො | ko → කො |
| ඕ | oo, O | ෝ | koo → කෝ |
| ඖ | au, ou | ෞ | kau → කෞ |
| ඍ | R | ෘ: `ru` or `R` after a consonant | kru / kR → කෘ |
| ඎ | Ru, RR | ෲ: `ruu` or `RR` after a consonant | kruu → කෲ |

`ru` means ෘ only right after a consonant. Elsewhere it is ර + u: `guru` → ගුරු, `ruupaya` → රූපය.
(Rakaransaya + u, ්‍රු, does not occur in real text; ෘ does: කෘත්‍රිම, ආකෘතිය.)

## Consonants

| Row | Letters and keys |
| --- | --- |
| ක | ක `k` · ඛ `kh`, `K` · ග `g` · ඝ `gh`, `G` · ඞ `X` · ඟ `zg` |
| ච | ච `c`, `ch` · ඡ `chh`, `C` · ජ `j` · ඣ `jh`, `J` · ඤ `zn`, `zk` · ඥ `zh`, `jn` · ඦ `zj` |
| ට | ට `t` · ඨ `T` · ඩ `D` · ඪ `Dh` · ණ `N` · ඬ `zD` |
| ත | ත `th` · ථ `thh`, `Th` · ද `d`, `dh`, `q` · ධ `dhh` · න `n` · ඳ `nd`, `zd`, `zdh`, `zq` |
| ප | ප `p` · ඵ `ph`, `P` · බ `b` · භ `bh` · ම `m` · ඹ `B`, `zb` |
| Others | ය `y` · ර `r` · ල `l` · ළ `L` · ව `v`, `w` · ශ `sh` · ෂ `S`, `Sh` · ස `s` · හ `h` · ෆ `f` |

## Signs, clusters and joined letters

| Keys | Result | Example |
| --- | --- | --- |
| x | ං anusvara | sixhala → සිංහල, laxkaa → ලංකා |
| H | ඃ visarga | duHkha → දුඃඛ |
| consonant + r | rakaransaya (C + ් + ZWJ + ර) | kra → ක්‍ර, shrii → ශ්‍රී, prashnaya → ප්‍රශ්නය |
| consonant + y | yansaya (C + ් + ZWJ + ය) | kya → ක්‍ය, sathya → සත්‍ය, vidyaava → විද්‍යාව |
| r + y, r + r, y + y | plain cluster (ර්ය is repaya + ය) | kaaryaya → කාර්යය |
| r + consonant | plain ර් (repaya drawn by the font, as in real text) | dhharmaya → ධර්මය |
| nd | ඳ | handa → හඳ, sandahaa → සඳහා |
| nnd, ndh | න්ද | kannda → කන්ද, aanandha → ආනන්ද |
| ndhh | න්ධ | sambandhha → සම්බන්ධ |
| ng | න්ග | ovungee → ඔවුන්ගේ |
| mb | ම්බ | saepthaembar → සැප්තැම්බර් |

ද්ධ, ක්ෂ, ක්ව and similar clusters are written plainly (`buddhha` → බුද්ධ): real text never adds a joiner to them.

## Changes from v1 (Phase 1)

`dh` ධ → ද · `dhh`, `thh`, `q` added · `S` ශ → ෂ · `B` භ → ඹ · `ng` ඟ → න්ග (ඟ is `zg`) · `mb` ඹ → ම්බ (ඹ is `B`)
· `ndh` න්ධ → න්ද (න්ධ is `ndhh`) · `X` ං → ඞ (`x` stays ං) · `Kn`, `nng`, `mmb` removed · `z` + letter for ඟ ඦ ඳ ඬ ඹ ඤ ඥ
· `jn` ඥ · `Aa`, `AA`, `ou`, `Ru` added · `ru` / `ruu` after a consonant give ෘ / ෲ.

## Known limits

- Spelling is exact, not guessed: `sinhala` gives සින්හල; සිංහල needs `sixhala`. Chat-style spelling (dropped long
  vowels, `n` for ං, `d` for ඩ, `hoda` for හොඳ) needs the suggestion strip (Phase 2).
- ඏ, ඐ, ෟ, ෳ (obsolete) have no keys yet; planned on long-press of `l`.
- In a few editors that do not report their composing text, a word may finish early if the editor changes the text
  while you type.

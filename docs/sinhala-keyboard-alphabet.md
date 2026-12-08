# Sinhala alphabet on the LinguaFlow keyboard (scheme v2)

A complete letter-by-letter guide to typing Sinhala with the phonetic keyboard: which keys to press for every
letter, with an example word for each. Every example below is checked by an automated test
(`SinhalaPhoneticTest` → "alphabet reference examples"), so what you read here is what the keyboard types.

How to start: tap **සිං/EN**, then type the way the word sounds. The word stays underlined until you press Space.
Backspace undoes one key at a time. Rules: [sinhala-phonetic-spec.md](sinhala-phonetic-spec.md). Why the keys
were chosen: [sinhala-typing-research.md](sinhala-typing-research.md).

Status legend: ✅ can be typed today · ❌ not typeable yet (planned)

## 1. Keyboard map

The keys are in the same places as the English keyboard. Each key shows its Sinhala letter in the corner.

**Without Shift**

| q | w | e | r | t | y | u | i | o | p |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| ද | ව | එ | ර | ට | ය | උ | ඉ | ඔ | ප |

| a | s | d | f | g | h | j | k | l |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
| අ | ස | ද | ෆ | ග | හ | ජ | ක | ල |

| z | x | c | v | b | n | m |
| --- | --- | --- | --- | --- | --- | --- |
| — | ං | ච | ව | බ | න | ම |

**With Shift**

| Q | W | E | R | T | Y | U | I | O | P |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| ද | ව | ඒ | ඍ | ඨ | ය | ඌ | ඊ | ඕ | ඵ |

| A | S | D | F | G | H | J | K | L |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
| ඇ | ෂ | ඩ | ෆ | ඝ | ඃ | ඣ | ඛ | ළ |

| Z | X | C | V | B | N | M |
| --- | --- | --- | --- | --- | --- | --- |
| — | ඞ | ඡ | ව | ඹ | ණ | ම |

`z` has no letter of its own. It starts the keys for rare and sannaka letters: `zg` ඟ, `zj` ඦ, `zd` ඳ, `zD` ඬ, `zb` ඹ,
`zn` ඤ, `zh` ඥ.

## 2. Vowels (ස්වර)

The left column is the letter on its own (start of a word, or after another vowel). The sign column is the
pilla it becomes after a consonant.

| Letter | Keys | As a sign (with ක) | Example: keys → result | Meaning | Status |
| --- | --- | --- | --- | --- | --- |
| අ | `a` | ක (no sign) | `amma` → අම්ම | mother | ✅ |
| ආ | `aa` | `kaa` → කා | `aava` → ආව | came | ✅ |
| ඇ | `A` or `ae` | `kA` → කැ | `aeya` → ඇය | she | ✅ |
| ඈ | `Aa`, `AA` or `aae` | `kAa` → කෑ | `aaetha` → ඈත | far | ✅ |
| ඉ | `i` | `ki` → කි | `iskoolee` → ඉස්කෝලේ | school | ✅ |
| ඊ | `ii` or `I` | `kii` → කී | `iiyee` → ඊයේ | yesterday | ✅ |
| උ | `u` | `ku` → කු | `uyanna` → උයන්න | to cook | ✅ |
| ඌ | `uu` or `U` | `kuu` → කූ | `uura` → ඌර | pig | ✅ |
| ඍ | `R` | `kru` or `kR` → කෘ | `RShi` → ඍෂි, `kruthrima` → කෘත්‍රිම | sage, artificial | ✅ |
| ඎ | `Ru` or `RR` | `kruu` → කෲ | (rare) | | ✅ |
| එ | `e` | `ke` → කෙ | `eka` → එක | one | ✅ |
| ඒ | `ee` or `E` | `kee` → කේ | `eeka` → ඒක | that | ✅ |
| ඓ | `ai` | `kai` → කෛ | `aithihaasika` → ඓතිහාසික | historical | ✅ |
| ඔ | `o` | `ko` → කො | `oyaa` → ඔයා | you | ✅ |
| ඕ | `oo` or `O` | `koo` → කෝ | `oona` → ඕන | need | ✅ |
| ඖ | `au` or `ou` | `kau` → කෞ | `auShadhha` → ඖෂධ | medicine | ✅ |
| ඏ, ඐ | — | — | (obsolete) | | ❌ planned on long-press `l` |

## 3. Consonants (ව්‍යඤ්ජන)

On its own a consonant shows hal kirima (`k` → ක්). Add `a` for the plain letter (`ka` → ක), or any vowel above.

| Letter | Keys | Example: keys → result | Meaning | Status |
| --- | --- | --- | --- | --- |
| ක | `k` | `kanna` → කන්න | to eat | ✅ |
| ඛ | `kh` or `K` | `sukha` → සුඛ | comfort | ✅ |
| ග | `g` | `gaha` → ගහ | tree | ✅ |
| ඝ | `gh` or `G` | `meegha` → මේඝ | cloud | ✅ |
| ඞ | `X` | (rare) | | ✅ |
| ඟ | `zg` | `gazga` → ගඟ | river | ✅ |
| ච | `c` or `ch` | `chithraya` → චිත්‍රය | picture | ✅ |
| ඡ | `chh` or `C` | `chhaayaava` → ඡායාව | shadow, photo | ✅ |
| ජ | `j` | `jalaya` → ජලය | water | ✅ |
| ඣ | `jh` or `J` | (rare) | | ✅ |
| ඤ | `zn` or `zk` | `znaathiyaa` → ඤාතියා | relative | ✅ |
| ඥ | `zh` or `jn` | `jnaanaya` → ඥානය, `vidyaazhayaa` → විද්‍යාඥයා | knowledge, scientist | ✅ |
| ඦ | `zj` | (not used in practice) | | ✅ |
| ට | `t` | `mata` → මට | to me | ✅ |
| ඨ | `T` | `paaTaya` → පාඨය | text | ✅ |
| ඩ | `D` | `waeDa` → වැඩ, `Doktar` → ඩොක්ටර් | work, doctor | ✅ |
| ඪ | `Dh` | (rare) | | ✅ |
| ණ | `N` | `guNaya` → ගුණය | quality | ✅ |
| ඬ | `zD` | `dazDuwama` → දඬුවම | punishment | ✅ |
| ත | `th` | `thaaththaa` → තාත්තා | father | ✅ |
| ථ | `thh` or `Th` | `kathhaava` → කථාව | speech, story | ✅ |
| ද | `d`, `dh` or `q` | `gedara` → ගෙදර, `kohomadha` → කොහොමද | home, how | ✅ |
| ධ | `dhh` | `dhhanaya` → ධනය | wealth | ✅ |
| න | `n` | `nuwara` → නුවර | city | ✅ |
| ඳ | `nd` (or `zd`) | `handa` → හඳ, `sandahaa` → සඳහා | moon, for | ✅ |
| ප | `p` | `paan` → පාන් | bread | ✅ |
| ඵ | `ph` or `P` | `phalaya` → ඵලය | fruit, result | ✅ |
| බ | `b` | `bath` → බත් | rice | ✅ |
| භ | `bh` | `bhaaShaava` → භාෂාව | language | ✅ |
| ම | `m` | `mama` → මම | I | ✅ |
| ඹ | `B` or `zb` | `koLaBa` → කොළඹ | Colombo | ✅ |
| ය | `y` | `yaaluwaa` → යාලුවා | friend | ✅ |
| ර | `r` | `rata` → රට | country | ✅ |
| ල | `l` | `lassana` → ලස්සන | beautiful | ✅ |
| ව | `v` or `w` | `wathura` → වතුර | water | ✅ |
| ශ | `sh` | `shabdaya` → ශබ්දය | sound | ✅ |
| ෂ | `S` or `Sh` | `bhaaSaava` → භාෂාව | language | ✅ |
| ස | `s` | `salli` → සල්ලි | money | ✅ |
| හ | `h` | `heta` → හෙට | tomorrow | ✅ |
| ළ | `L` | `Lamayaa` → ළමයා | child | ✅ |
| ෆ | `f` | `fon` → ෆොන් | phone | ✅ |

## 4. Signs and joined letters

| What | Keys | Example: keys → result | Meaning | Status |
| --- | --- | --- | --- | --- |
| ං anusvara (binduva) | `x` | `sixhala` → සිංහල | Sinhala | ✅ |
| ඃ visarga | `H` | `duHkha` → දුඃඛ | sorrow | ✅ |
| ් hal kirima | consonant with no vowel | `paan` → පාන් | bread | ✅ |
| ්‍ර rakaransaya | consonant + `r` | `prashnaya` → ප්‍රශ්නය | question | ✅ |
| ශ්‍රී | `shrii` | `shrii` → ශ්‍රී | Sri | ✅ |
| ්‍ය yansaya | consonant + `y` | `vidyaava` → විද්‍යාව | science | ✅ |
| ෘ (vocalic r sign) | consonant + `ru` | `kruthrima` → කෘත්‍රිම | artificial | ✅ |
| repaya | `r` + consonant | `dhharmaya` → ධර්මය | doctrine | ✅ (plain ර්, drawn by the font) |
| ෟ, ෳ, ඁ | — | (obsolete) | | ❌ |

## 5. Sannaka letters and plain clusters

| You want | Keys | Example: keys → result |
| --- | --- | --- |
| ඳ | `nd` | `handa` → හඳ |
| න්ද | `nnd` or `ndh` | `kannda` → කන්ද (hill), `aanandha` → ආනන්ද |
| න්ධ | `ndhh` | `sambandhha` → සම්බන්ධ |
| ඟ | `zg` | `gazga` → ගඟ |
| න්ග | `ng` | `ovungee` → ඔවුන්ගේ |
| ඹ | `B` | `koLaBa` → කොළඹ |
| ම්බ | `mb` | `saepthaembar` → සැප්තැම්බර් |
| ඬ | `zD` | `dazDuwama` → දඬුවම |

Planned (Phase 2): the keyboard will offer the other spelling as a suggestion, for example **කඳ** when you type
`kannda`, or **ගඟ** for `ganga`, ranked by a Sinhala word list and your own past choices.

## 6. Not typeable yet

| Letter | Plan |
| --- | --- |
| ඏ, ඐ | long-press `l` (obsolete letters) |
| ෟ, ෳ, ඁ | long-press or a symbols page (obsolete signs) |

## 7. Long-press for related letters

Hold a key for a moment to see the letters that belong with it, slide to one and let go. You don't need to remember
the rarer key combinations.

| Key | Letters offered |
| --- | --- |
| `a` | අ ආ ඇ ඈ |
| `b` | බ භ ඹ |
| `c` | ච ඡ |
| `d` | ද ඩ ධ ඪ ඳ ඬ |
| `e` | එ ඒ |
| `g` | ග ඝ ඟ |
| `h` | හ ඃ |
| `i` | ඉ ඊ |
| `j` | ජ ඣ ඦ |
| `k` | ක ඛ |
| `l` | ල ළ |
| `m` | ම ඹ |
| `n` | න ණ ඤ ඥ ඞ ං |
| `o` | ඔ ඕ ඖ |
| `p` | ප ඵ |
| `r` | ර ඍ |
| `s` | ස ශ ෂ |
| `t` | ට ත ඨ ථ |
| `u` | උ ඌ |

A picked letter joins the word like a typed one (a picked vowel after a consonant becomes its pilla), but it never
merges with the keys before it: `n` then a picked ද gives න්ද, not ඳ. One Backspace removes it.

## 8. Suggestions

While you type, the strip above the keys shows what you typed first and the words you probably meant next, from a
Sinhala word list: `wada` offers **වැඩ**, `lanka` offers **ලංකා**, `sinhala` offers **සිංහල**, `hoda` offers **හොඳ**.
Tap one to use it. With "Correct spelling automatically" on, Space picks the suggestion for clear misspellings, and
Backspace right after puts back what you typed.

# Sinhala typing: research and proposed scheme v2

Date: 26 October 2026. Branch: `udula`. Status: **scheme v2 implemented** on 27 October 2026 with `d` = ද as
proposed ([sinhala-phonetic-spec.md](sinhala-phonetic-spec.md)). The suggestion strip and long-press (section 3) are
still planned.

Goal: the most convenient way to type every Sinhala letter: familiar to Helakuru users, natural for people who
already write Singlish in chats, and predictable enough to trust.

## 1. What the research found

### 1.1 The alphabet

Sinhala has 18 vowels and 41 consonants in the full (miśra) alphabet ([Wikipedia: Sinhala script](https://en.wikipedia.org/wiki/Sinhala_script)).

- **Vowels:** අ ආ ඇ ඈ ඉ ඊ උ ඌ එ ඒ ඔ ඕ (everyday), ඓ ඖ ඍ ඎ ඏ ඐ (mostly Sanskrit and Pali loans; ඏ and ඐ are obsolete).
- **Everyday (śuddha) consonants:** ක ග හ · ච ජ ය · ට ඩ ණ ර ළ · ත ද න ල ස · ප බ ම ව.
- **Loan (miśra) consonants:** ඛ ඝ ඞ · ඡ ඣ ඤ ශ ඥ · ඨ ඪ ෂ · ථ ධ · ඵ භ ෆ.
- **Sannaka (prenasalised):** ඟ ඬ ඳ ඹ, plus ඦ, which is in the alphabet but not used in practice.
- **Signs:** ං (anusvara), ඃ (visarga), ් (hal kirima), and the vowel signs (pili).
- **Joined forms:** rakaransaya, yansaya and repaya have no letters of their own. Unicode writes them as sequences:
  - rakaransaya: consonant + ් + ZWJ + ර
  - yansaya: consonant + ් + ZWJ + ය
  - repaya: ර + ් + ZWJ + consonant

  SLS 1134 treats ර + yansaya as incorrect: ර්ය is read as repaya + ය ([Unicode list discussion](http://www.unicode.org/mail-arch/unicode-ml/y2016-m10/0217.html),
  [SLS 1134 draft](https://www.unicode.org/L2/L2004/04131-sls1134.pdf)). Some apps strip ZWJ, which breaks these forms
  ([helpcentre.lk](https://helpcentre.lk/knowledgebase/unicode-implementation-and-rakaransaya-yasaya-rendering-issue/)).

### 1.2 How existing keyboards map keys

| Letter | Helakuru phonetic ([guide](https://facts.helakuru.lk/sinhala-typing/phonetic)) | GNU Sinhala scheme ([table](https://www.nongnu.org/sinhala/doc/transliteration/sinhala-transliteration_5.html)) | LinguaFlow Phase 1 |
| --- | --- | --- | --- |
| ට / ත | t / th | T / t | t / th |
| ඩ / ද | **d / dh** (or q) | D / d | **D / d** |
| ධ | dhh | dH | dh |
| ථ | thh | tH | Th |
| ණ / ළ | N / L | N / L | N / L |
| ශ / ෂ | sh / S or Sh | sH / SH | sh or S / Sh |
| ඇ / ඈ | A / Aa or AA | ae / aee | ae or A / aae |
| කෘ | kru | krU | kR |
| ඳ ඟ ඬ ඦ | zdha ඳ, zga ඟ, zda ඬ, zja ඦ | Mda, Mga, MDa, Mja | nd ඳ, ng ඟ, none, none |
| ඹ | B | Mba | mb |
| ඤ / ඥ | zka / zha | Mya / jqMya | zn / Kn |
| ඞ | X | NG | none |
| ං / ඃ | x / H | nG / H | x / H |
| Rakaransaya, yansaya | not supported in phonetic mode | kRa, kYa | automatic: kra, kya |

Helakuru has over 10 million installs, so its habits matter: `dh` for ද, `th` for ත, `z` before a letter for sannaka,
`x` for ං. Its own guide says phonetic mode cannot type joined letters; ours can.

### 1.3 How people write Singlish in chats

Research on romanised Sinhala shows chat spelling is inconsistent: the same word appears in many spellings, and
words are ambiguous without context ([Swa Bhasha](https://arxiv.org/abs/2404.13350),
[transliteration ambiguity dataset, RANLP 2025](https://aclanthology.org/2025.ranlp-1.107/),
[BERT-based reverse transliteration, IndoNLP 2025](https://github.com/Sameera2001Perera/Singlish-Transliterator)).
Typical patterns:

- `d` is used for both ද and ඩ (`kohomada` ද, `wada` වැඩ ඩ); `n`, `l`, `s` stand for ණ, ළ, ශ/ෂ too.
- Long vowels and aspirates are dropped: `oya` for ඔයා, `budda` for බුද්ධ.
- `n` or `ng` stands for ං (`lanka`, `sinhala`), and the nasal of a sannaka letter is often dropped (`hoda` for හොඳ).

No fixed rule can resolve these: the same letters mean different words. That job belongs to a dictionary-ranked
suggestion strip (section 3).

### 1.4 Letter frequency (measured)

We counted 290 random Sinhala Wikipedia articles (33,229 Sinhala characters, formal written style), downloaded via
the Wikipedia API on 26 October 2026. This is a small, formal sample, enough to choose defaults but not a
definitive frequency table. Chat text will differ.

| Question | Count | What it means |
| --- | --- | --- |
| ද vs ඩ | 930 vs 162 | ද is 5.7× more common, so plain `d` should give ද |
| ත vs ට | 1,394 vs 561 | both common; `th` / `t` split works |
| න vs ණ, ල vs ළ | 1,983 vs 307, 900 vs 282 | lowercase for the common letter, capital for the other |
| ශ vs ෂ | 216 vs 207 | equally common; both need easy keys |
| ඳ vs න්ද | 146 vs 36 | `nd` should give ඳ (සඳහා, පිළිබඳ) |
| ඟ vs න්ග vs ංග | 37 vs 45 vs 29 | `ng` should stay plain: න්ග is mostly the ending -න්ගේ (ඔවුන්ගේ) |
| ඹ vs ම්බ | 17 vs 23 | `mb` should stay plain (සම්බන්ධ, සැප්තැම්බර්); ඹ (කොළඹ) gets its own key |
| ඬ vs ණ්ඩ/න්ඩ | 18 vs 18 | ඬ appears only in දඬුවම; give it an explicit key |
| ඦ, ඞ | 0, 0 | explicit keys only |
| Rakaransaya with ZWJ vs without | 360 vs 8 | automatic rakaransaya with ZWJ matches real text |
| Yansaya with ZWJ vs without | 170 vs 53 | all 53 without a joiner are ර්ය (කාර්යය), as SLS 1134 says |
| Repaya with ZWJ vs without | **0 vs 255** | real text writes repaya as plain ර් + consonant; do **not** add ZWJ |
| ද්ධ, ක්ෂ, ක්ව with ZWJ | 0 (of 90, 110, 24) | no automatic ligatures |
| ෘ vs ්‍රු (rakaransaya + u) | 72 vs **0** | after a consonant, `ru` should give ෘ (`kru` → කෘ), as in Helakuru |

## 2. Proposed scheme v2

Principles:

1. **Familiar to Helakuru users.** Keep Helakuru's keys wherever they don't clash with the data.
2. **Common letters on easy keys.** The measured frequencies choose the defaults.
3. **Every letter has a way in.** Use explicit keys for rare letters, and long-press for the obsolete ones.
4. **Never guess silently.** The keys are exact. Ambiguity is handled by suggestions you choose from.

### 2.1 Vowels

| Letter | Keys | Sign after a consonant |
| --- | --- | --- |
| අ | a | (inherent): ka → ක |
| ආ | aa | kaa → කා |
| ඇ | A or ae | kA / kae → කැ |
| ඈ | Aa, AA or aae | kAa → කෑ |
| ඉ | i | ki → කි |
| ඊ | ii or I | kii → කී |
| උ | u | ku → කු |
| ඌ | uu or U | kuu → කූ |
| එ | e | ke → කෙ |
| ඒ | ee or E | kee → කේ |
| ඓ | ai | kai → කෛ |
| ඔ | o | ko → කො |
| ඕ | oo or O | koo → කෝ |
| ඖ | au or ou | kau → කෞ |
| ඍ | R | **kru** or kR → කෘ |
| ඎ | Ru or RR | **kruu** or kRR → කෲ |
| ඏ ඐ ෟ ෳ | long-press `l` | (obsolete) |

### 2.2 Consonants

| Group | Letters and keys |
| --- | --- |
| ක row | ක k · ඛ kh, K · ග g · ඝ gh, G · ඞ X · ඟ zg |
| ච row | ච c, ch · ඡ chh, C · ජ j · ඣ jh, J · ඤ zn, zk · ඥ zh, jn · ඦ zj |
| ට row | ට t · ඨ T · ඩ **D** · ඪ Dh · ණ N · ඬ zD |
| ත row | ත th · ථ thh, Th · ද **d, dh, q** · ධ **dhh** · න n · ඳ nd, zd, zdh, zq |
| ප row | ප p · ඵ ph, P · බ b · භ bh · ම m · ඹ **B**, zb |
| Others | ය y · ර r · ල l · ළ L · ව v, w · ශ sh · ෂ **S**, Sh · ස s · හ h · ෆ f |
| Signs | ං x · ඃ H |

### 2.3 Clusters and joined letters

| Keys | Result | Example |
| --- | --- | --- |
| consonant + r | rakaransaya, with ZWJ | `prashnaya` → ප්‍රශ්නය |
| consonant + y | yansaya, with ZWJ (not after ර or ය) | `vidyaava` → විද්‍යාව, `kaaryaya` → කාර්යය |
| consonant + ru | ෘ (no rakaransaya) | `kRthrima` / `kruthrima` → කෘත්‍රිම |
| r + consonant | plain ර් (repaya drawn by the font) | `dhharmaya` → ධර්මය |
| nd | ඳ | `sandahaa` → සඳහා |
| nnd or ndh | න්ද | `aanannda` → ආනන්ද |
| ndhh | න්ධ | `sambandhha` → සම්බන්ධ |
| ng | න්ග (natural) | `ovungee` → ඔවුන්ගේ |
| mb | ම්බ (natural) | `saepthaembar` → සැප්තැම්බර් |

### 2.4 Changes from Phase 1

| Keys | Phase 1 | v2 | Why |
| --- | --- | --- | --- |
| dh | ධ | **ද** | Helakuru users type `dh` for ද in nearly every sentence |
| dhh | — | ධ | Helakuru |
| thh | — | ථ | Helakuru (`Th` kept too) |
| q | q | ද | Helakuru alias |
| S | ශ | **ෂ** | Helakuru (`sh` stays ශ) |
| B | භ | **ඹ** | Helakuru (`bh` stays භ) |
| ng | ඟ | **න්ග** | -න්ගේ is very common; ඟ moves to `zg` |
| mb | ඹ | **ම්බ** | ම්බ is more common; ඹ moves to `B` / `zb` |
| ndh | න්ධ | **න්ද** | Helakuru; න්ධ moves to `ndhh` |
| X | ං | **ඞ** | Helakuru; `x` stays ං |
| Kn | ඥ | removed | replaced by Helakuru's `zh` (or `jn`) |
| nng, mmb | න්ග, ම්බ | removed | no longer needed |
| C + ru / ruu | rakaransaya + u | **ෘ / ෲ** | ්‍රු never appears; ෘ does |
| Aa, AA, ou, Ru | — | ඈ, ඈ, ඖ, ඎ | Helakuru aliases |
| zg zj zd zD zdh zq zb zk | — | ඟ ඦ ඳ ඬ ඳ ඳ ඹ ඤ | Helakuru-style sannaka |

Kept on purpose, unlike Helakuru: **`d` = ද and `D` = ඩ** (5.7× frequency difference, and chat habit), and
**`nd` = ඳ** (4× more common than න්ද). Helakuru users who type `d` for ඩ get ද; the suggestion strip will offer ඩ.

## 3. What makes it convenient beyond the key table

1. **Smart suggestion strip (Phase 2).** As you type, the keyboard shows the exact result first, then dictionary
   words for the same keys. It covers the ambiguities measured above:
   - ද/ඩ, න/ණ, ල/ළ, ස/ශ/ෂ: `wada` → **වැඩ**, `guna` → **ගුණ**
   - short and long vowels: `oya` → **ඔයා**
   - ං from n/ng: `lanka` → **ලංකා**, `sinhala` → **සිංහල**
   - sannaka, including the dropped nasal: `hoda` → **හොඳ**, `kanda` → **කන්ද / කඳ**
   - dropped aspirates: `budda` → **බුද්ධ**

   One tap picks a suggestion. Your choices are remembered on the phone.
2. **Long-press for every variant.** Holding a key shows all letters related to it:
   - `d`: ද ඩ ධ ඪ ඳ ඬ
   - `n`: න ණ ඤ ඥ ඞ ං
   - `l`: ල ළ ඏ ඐ
   - `s`: ස ශ ෂ
   - `t`: ට ත ඨ ථ
   - `a`: අ ආ ඇ ඈ

   Picking one types its keys for you, so you never have to memorise rare combinations.
3. **Key hints** (done). Each key shows its Sinhala letter.
4. **In-app guide.** Help and [sinhala-keyboard-alphabet.md](sinhala-keyboard-alphabet.md) are updated with the final scheme.

## 4. Decision (resolved 27 October 2026: `d` = ද)

The one real choice: **what plain `d` types.**

- **Proposed: `d` = ද**, which matches the data and chat habit; `dh` also gives ද for Helakuru users.
- **Alternative: `d` = ඩ**, fully Helakuru-identical. People who type chat-style would get ඩ in most words with ද
  until suggestions arrive.

Once agreed: implement v2 in `SinhalaPhonetic.kt`, update the golden tests and both docs, then start Phase 2 (the
dictionary and suggestion strip, which delivers most of the convenience).

## 5. Sources

- [Sinhala script (Wikipedia)](https://en.wikipedia.org/wiki/Sinhala_script)
- [Sinhala input methods (Wikipedia)](https://en.wikipedia.org/wiki/Sinhala_input_methods)
- [Helakuru phonetic typing guide](https://facts.helakuru.lk/sinhala-typing/phonetic)
- [GNU Sinhala keyboard transliteration scheme](https://www.nongnu.org/sinhala/doc/transliteration/sinhala-transliteration_5.html)
- [SLS 1134 draft (Unicode L2/04-131)](https://www.unicode.org/L2/L2004/04131-sls1134.pdf)
- [Unicode mailing list: Sinhala named sequences](http://www.unicode.org/mail-arch/unicode-ml/y2016-m10/0217.html)
- [helpcentre.lk: rakaransaya/yansaya rendering](https://helpcentre.lk/knowledgebase/unicode-implementation-and-rakaransaya-yasaya-rendering-issue/)
- [helpcentre.lk: input methods for Android](https://helpcentre.lk/knowledgebase/11280/)
- [Swa Bhasha: message-based Singlish to Sinhala transliteration](https://arxiv.org/abs/2404.13350)
- [Transliteration ambiguity in ad hoc romanised Sinhala (RANLP 2025)](https://aclanthology.org/2025.ranlp-1.107/)
- [Singlish reverse transliteration with BERT (IndoNLP 2025)](https://github.com/Sameera2001Perera/Singlish-Transliterator)
- [A word frequency list for Sinhala (ICON 2021)](https://aclanthology.org/2021.icon-main.74.pdf)
- Measured counts: 290 random articles from [si.wikipedia.org](https://si.wikipedia.org), 26 October 2026.

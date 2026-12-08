package com.aibokey.keyboard.keyboard.sinhala

import com.aibokey.keyboard.keyboard.sinhala.SinhalaPhonetic.HAL
import com.aibokey.keyboard.keyboard.sinhala.SinhalaPhonetic.ZWJ
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Golden table for phonetic scheme v2 (docs/sinhala-phonetic-spec.md). Rakaransaya/yansaya strings are built
 * from named constants because their zero-width joiner is invisible in source code.
 */
class SinhalaPhoneticTest {

    private val rakar = HAL + ZWJ + "ර"
    private val yansa = HAL + ZWJ + "ය"

    private fun check(cases: List<Pair<String, String>>) {
        val failures = cases.filter { (raw, expected) -> SinhalaPhonetic.transliterate(raw) != expected }
            .map { (raw, expected) -> "'$raw' → '${SinhalaPhonetic.transliterate(raw)}' (expected '$expected')" }
        assertTrue(failures.joinToString("\n"), failures.isEmpty())
    }

    @Test
    fun `independent vowels`() = check(
        listOf(
            "a" to "අ", "aa" to "ආ", "ae" to "ඇ", "A" to "ඇ", "aae" to "ඈ", "Aa" to "ඈ", "AA" to "ඈ",
            "i" to "ඉ", "ii" to "ඊ", "I" to "ඊ", "u" to "උ", "uu" to "ඌ", "U" to "ඌ",
            "e" to "එ", "ee" to "ඒ", "E" to "ඒ", "ai" to "ඓ", "o" to "ඔ", "oo" to "ඕ", "O" to "ඕ",
            "au" to "ඖ", "ou" to "ඖ", "R" to "ඍ", "RR" to "ඎ", "Ru" to "ඎ",
        ),
    )

    @Test
    fun `every consonant on its own gets hal kirima`() = check(
        listOf(
            // ක row
            "k" to "ක්", "kh" to "ඛ්", "K" to "ඛ්", "g" to "ග්", "gh" to "ඝ්", "G" to "ඝ්", "X" to "ඞ්", "zg" to "ඟ්",
            // ච row
            "c" to "ච්", "ch" to "ච්", "chh" to "ඡ්", "C" to "ඡ්", "j" to "ජ්", "jh" to "ඣ්", "J" to "ඣ්",
            "zn" to "ඤ්", "zk" to "ඤ්", "zh" to "ඥ්", "jn" to "ඥ්", "zj" to "ඦ්",
            // ට row
            "t" to "ට්", "T" to "ඨ්", "D" to "ඩ්", "Dh" to "ඪ්", "N" to "ණ්", "zD" to "ඬ්",
            // ත row
            "th" to "ත්", "thh" to "ථ්", "Th" to "ථ්", "d" to "ද්", "dh" to "ද්", "q" to "ද්", "dhh" to "ධ්",
            "n" to "න්", "nd" to "ඳ්", "zd" to "ඳ්", "zdh" to "ඳ්", "zq" to "ඳ්",
            // ප row
            "p" to "ප්", "ph" to "ඵ්", "P" to "ඵ්", "b" to "බ්", "bh" to "භ්", "m" to "ම්", "B" to "ඹ්", "zb" to "ඹ්",
            // Others
            "y" to "ය්", "r" to "ර්", "l" to "ල්", "L" to "ළ්", "v" to "ව්", "w" to "ව්",
            "sh" to "ශ්", "S" to "ෂ්", "Sh" to "ෂ්", "s" to "ස්", "h" to "හ්", "f" to "ෆ්",
        ),
    )

    @Test
    fun `vowel signs (pili) after a consonant`() = check(
        listOf(
            "ka" to "ක", "kaa" to "කා", "kae" to "කැ", "kA" to "කැ", "kaae" to "කෑ", "kAa" to "කෑ",
            "ki" to "කි", "kii" to "කී", "kI" to "කී", "ku" to "කු", "kuu" to "කූ", "kU" to "කූ",
            "ke" to "කෙ", "kee" to "කේ", "kE" to "කේ", "kai" to "කෛ",
            "ko" to "කො", "koo" to "කෝ", "kO" to "කෝ", "kau" to "කෞ", "kou" to "කෞ",
            "kR" to "කෘ", "kRR" to "කෲ",
            "gaa" to "ගා", "thi" to "ති", "Lu" to "ළු", "shee" to "ශේ",
        ),
    )

    @Test
    fun `ru after a consonant is the vowel sign, elsewhere it is ra`() = check(
        listOf(
            "kru" to "කෘ", "kruu" to "කෲ", "kruthrima" to "කෘත${rakar}ිම", "aakruthiya" to "ආකෘතිය",
            "guru" to "ගුරු", "karu" to "කරු", "ruupaya" to "රූපය", "rru" to "ර්රු",
            // Rakaransaya with other vowels is unaffected.
            "kriyaa" to "ක${rakar}ියා", "kraa" to "ක${rakar}ා",
        ),
    )

    @Test
    fun `anusvara and visarga`() = check(
        listOf(
            "kx" to "කං", "kax" to "කං", "ax" to "අං", "sixhala" to "සිංහල", "laxkaa" to "ලංකා", "duHkha" to "දුඃඛ",
        ),
    )

    @Test
    fun `consonant clusters, rakaransaya and yansaya`() = check(
        listOf(
            "amma" to "අම්ම",
            "kra" to "ක${rakar}",
            "praa" to "ප${rakar}ා",
            "shrii" to "ශ${rakar}ී",
            "kya" to "ක${yansa}",
            "sathya" to "සත${yansa}",
            "vidyaava" to "විද${yansa}ාව",
            "prashnaya" to "ප${rakar}ශ්නය",
            // ර/ය after ර/ය are plain clusters (ර්ය is read as repaya + ය, SLS 1134).
            "kaaryaya" to "කාර්යය",
            "rra" to "ර්ර",
            "yya" to "ය්ය",
            // Repaya stays plain ර් + consonant, as in real text.
            "dhharmaya" to "ධර්මය",
            "buddhha" to "බුද්ධ",
            "sthuthiyi" to "ස්තුතියි",
            "vishvaasaya" to "විශ්වාසය",
        ),
    )

    @Test
    fun `sannaka letters and plain clusters`() = check(
        listOf(
            // ඳ from nd (4× more common than න්ද), or z + d.
            "handa" to "හඳ", "sandahaa" to "සඳහා", "hazda" to "හඳ", "hazdha" to "හඳ",
            // Plain clusters: nnd / ndh for න්ද, ndhh for න්ධ.
            "kannda" to "කන්ද", "aanandha" to "ආනන්ද", "sambandhha" to "සම්බන්ධ",
            // ng and mb stay natural clusters; ඟ and ඹ have their own keys.
            "ovungee" to "ඔවුන්ගේ", "saepthaembar" to "සැප්තැම්බර්", "ganga" to "ගන්ග", "amba" to "අම්බ",
            "gazga" to "ගඟ", "aBa" to "අඹ", "koLaBa" to "කොළඹ", "azba" to "අඹ",
            "dazDuwama" to "දඬුවම", "zja" to "ඦ",
        ),
    )

    @Test
    fun `everyday words`() = check(
        listOf(
            "mama" to "මම", "api" to "අපි", "oyaa" to "ඔයා", "mata" to "මට", "heta" to "හෙට",
            "enawaa" to "එනවා", "kohomada" to "කොහොමද", "kohomadha" to "කොහොමද", "gedara" to "ගෙදර",
            "ammaa" to "අම්මා", "thaaththaa" to "තාත්තා", "Lamayaa" to "ළමයා", "karuNaakara" to "කරුණාකර",
            "kaaema" to "කෑම", "fon" to "ෆොන්", "eka" to "එක", "mee" to "මේ", "waeDa" to "වැඩ",
            "mama heta enawaa" to "මම හෙට එනවා",
        ),
    )

    /** Every example in docs/sinhala-keyboard-alphabet.md. Keep the two in sync. */
    @Test
    fun `alphabet reference examples`() = check(
        listOf(
            // Vowels
            "amma" to "අම්ම", "aava" to "ආව", "aeya" to "ඇය", "aaetha" to "ඈත", "iskoolee" to "ඉස්කෝලේ",
            "iiyee" to "ඊයේ", "uyanna" to "උයන්න", "uura" to "ඌර", "RShi" to "ඍෂි", "eka" to "එක", "eeka" to "ඒක",
            "aithihaasika" to "ඓතිහාසික", "oyaa" to "ඔයා", "oona" to "ඕන", "auShadhha" to "ඖෂධ",
            // Consonants
            "kanna" to "කන්න", "sukha" to "සුඛ", "gaha" to "ගහ", "meegha" to "මේඝ", "gazga" to "ගඟ",
            "chithraya" to "චිත${rakar}ය", "chhaayaava" to "ඡායාව", "jalaya" to "ජලය", "znaathiyaa" to "ඤාතියා",
            "jnaanaya" to "ඥානය", "vidyaazhayaa" to "විද${yansa}ාඥයා", "mata" to "මට", "paaTaya" to "පාඨය",
            "Doktar" to "ඩොක්ටර්", "waeDa" to "වැඩ", "guNaya" to "ගුණය", "dazDuwama" to "දඬුවම",
            "thaaththaa" to "තාත්තා", "kaThaava" to "කථාව", "kathhaava" to "කථාව", "gedara" to "ගෙදර",
            "kohomadha" to "කොහොමද", "dhhanaya" to "ධනය", "nuwara" to "නුවර", "handa" to "හඳ",
            "sandahaa" to "සඳහා", "paan" to "පාන්", "phalaya" to "ඵලය", "bath" to "බත්", "bhaaShaava" to "භාෂාව",
            "bhaaSaava" to "භාෂාව", "mama" to "මම", "koLaBa" to "කොළඹ", "yaaluwaa" to "යාලුවා", "rata" to "රට",
            "lassana" to "ලස්සන", "wathura" to "වතුර", "shabdaya" to "ශබ්දය", "salli" to "සල්ලි", "heta" to "හෙට",
            "Lamayaa" to "ළමයා", "fon" to "ෆොන්",
            // Signs and joined letters
            "sixhala" to "සිංහල", "duHkha" to "දුඃඛ", "prashnaya" to "ප${rakar}ශ්නය", "shrii" to "ශ${rakar}ී",
            "vidyaava" to "විද${yansa}ාව", "kruthrima" to "කෘත${rakar}ිම", "dhharmaya" to "ධර්මය",
            // Sannaka and plain clusters
            "kannda" to "කන්ද", "aanandha" to "ආනන්ද", "sambandhha" to "සම්බන්ධ", "ovungee" to "ඔවුන්ගේ",
            "saepthaembar" to "සැප්තැම්බර්",
        ),
    )

    @Test
    fun `capitals without their own letter behave like lowercase`() = check(
        listOf("Mama" to "මම", "Yanna" to "යන්න", "Wathura" to "වතුර", "Fon" to "ෆොන්", "Qa" to "ද"),
    )

    @Test
    fun `other characters are copied and end the consonant`() = check(
        listOf("z" to "z", "kz" to "ක්z", "ka1" to "ක1", "k?" to "ක්?", "" to ""),
    )

    @Test
    fun `key hints show the plain letter`() {
        assertEquals("ක", SinhalaPhonetic.keyHint("k"))
        assertEquals("ඛ", SinhalaPhonetic.keyHint("K"))
        assertEquals("ට", SinhalaPhonetic.keyHint("t"))
        assertEquals("ඨ", SinhalaPhonetic.keyHint("T"))
        assertEquals("ද", SinhalaPhonetic.keyHint("d"))
        assertEquals("ඩ", SinhalaPhonetic.keyHint("D"))
        assertEquals("ද", SinhalaPhonetic.keyHint("q"))
        assertEquals("ෂ", SinhalaPhonetic.keyHint("S"))
        assertEquals("ඹ", SinhalaPhonetic.keyHint("B"))
        assertEquals("ඞ", SinhalaPhonetic.keyHint("X"))
        assertEquals("අ", SinhalaPhonetic.keyHint("a"))
        assertEquals("ඇ", SinhalaPhonetic.keyHint("A"))
        assertEquals("ං", SinhalaPhonetic.keyHint("x"))
        assertEquals("ඃ", SinhalaPhonetic.keyHint("H"))
        assertEquals("ම", SinhalaPhonetic.keyHint("M"))
        assertNull(SinhalaPhonetic.keyHint("z"))
        assertNull(SinhalaPhonetic.keyHint("Z"))
    }

    @Test
    fun `long-press variants come from the scheme`() {
        fun shown(letter: String) = SinhalaPhonetic.variants(letter).map(SinhalaPhonetic::display)
        assertEquals(listOf("ද", "ඩ", "ධ", "ඪ", "ඳ", "ඬ"), shown("d"))
        assertEquals(shown("d"), shown("D"))
        assertEquals(listOf("න", "ණ", "ඤ", "ඥ", "ඞ", "ං"), shown("n"))
        assertEquals(listOf("ස", "ශ", "ෂ"), shown("s"))
        assertEquals(listOf("ට", "ත", "ඨ", "ථ"), shown("t"))
        assertEquals(listOf("අ", "ආ", "ඇ", "ඈ"), shown("a"))
        assertEquals(emptyList<String>(), shown("q"))
        // Every variant is one Sinhala letter: no Latin left over and no hal.
        for (c in 'a'..'z') for (label in shown(c.toString())) {
            assertTrue("$c → '$label'", label.isNotEmpty() && label.none { it in 'a'..'z' || it in 'A'..'Z' })
            assertFalse("$c → '$label'", label.endsWith(HAL))
        }
    }

    @Test
    fun `separator keeps a picked letter from merging with earlier keys`() {
        val sep = SinhalaPhonetic.SEPARATOR
        assertEquals("ඳ", SinhalaPhonetic.transliterate("nd").removeSuffix(HAL))
        assertEquals("න්ද", SinhalaPhonetic.transliterate("n${sep}da"))
        assertEquals("හඳ", SinhalaPhonetic.transliterate("ha${sep}nda"))
        // A picked vowel still attaches to the consonant before it.
        assertEquals("කා", SinhalaPhonetic.transliterate("k${sep}aa"))
        assertEquals("ක${rakar}", SinhalaPhonetic.transliterate("k${sep}ra"))
    }

    @Test
    fun `only ascii letters are composable`() {
        assertTrue(SinhalaPhonetic.isComposable('k'))
        assertTrue(SinhalaPhonetic.isComposable('T'))
        assertFalse(SinhalaPhonetic.isComposable('1'))
        assertFalse(SinhalaPhonetic.isComposable(','))
        assertFalse(SinhalaPhonetic.isComposable('ක'))
    }
}

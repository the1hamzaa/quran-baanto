package com.example.data.quran

/**
 * Finds a surah from one or two letters (4.2): "ka" gives Al-Kahf, Al-Kafirun, Al-Kawthar.
 * Ignores "Al-"/"An-"/"Ash-" and the like, apostrophes, hyphens and spaces, forgives common
 * spellings (Yasin, Ya-Sin, Yaseen; Mulk, Al-Mulk), matches numbers, English meanings and Arabic
 * with or without its vowel marks. Best matches first. Shared by the Quran list, Go to and plans.
 */
object SurahSearch {

    private val PREFIXES = listOf(
        "al", "an", "ar", "as", "ash", "at", "ad", "adh", "az", "aal", "ali"
    )

    /** Extra names people type. */
    private val ALIASES: Map<String, Int> = mapOf(
        "yaseen" to 36, "yasin" to 36, "yasien" to 36, "yaasin" to 36,
        "kursi" to 2, "baqara" to 2, "imran" to 3, "nisa" to 4,
        "rahman" to 55, "waqia" to 56, "waqiah" to 56, "waqiyah" to 56,
        "mulk" to 67, "tabarak" to 67, "kahaf" to 18, "kahf" to 18,
        "sajda" to 32, "dukhan" to 44, "jumua" to 62, "juma" to 62, "jumma" to 62,
        "ikhlas" to 112, "falaq" to 113, "nas" to 114, "fatiha" to 1, "fatihah" to 1
    )

    fun search(query: String, all: List<SurahInfo> = SurahCatalog.ALL_SURAHS): List<SurahInfo> {
        val raw = query.trim()
        if (raw.isEmpty()) return all
        raw.toIntOrNull()?.let { n ->
            // A number: that surah first, then others whose number starts with it ("1" → 1, 10–19, 100–114).
            return all.filter { it.number.toString().startsWith(raw) }
                .sortedBy { if (it.number == n) -1 else it.number }
        }
        if (raw.any { it in '\u0600'..'\u06FF' }) {
            val q = arabic(raw)
            return all.filter { arabic(it.arabicName).contains(q) }
                .sortedBy { if (arabic(it.arabicName).startsWith(q)) 0 else 1 }
        }
        val q = latin(raw)
        if (q.isEmpty()) return all
        val alias = ALIASES.entries.filter { it.key.startsWith(q) || q.startsWith(it.key) }.map { it.value }.toSet()
        return all.mapNotNull { s ->
            val name = latin(s.transliteration)
            val full = latin(s.transliteration, stripPrefix = false)
            val meaning = s.englishMeaning.lowercase()
            val score = when {
                name.startsWith(q) -> 1000 - name.length
                s.number in alias -> 950
                full.startsWith(q) -> 900 - full.length
                meaning.split(' ').any { it.startsWith(raw.lowercase()) } -> 700
                name.contains(q) -> 600
                meaning.contains(raw.lowercase()) -> 400
                q.length >= 3 && isSubsequence(q, name) -> 200
                else -> 0
            }
            if (score > 0) s to score else null
        }.sortedWith(compareByDescending<Pair<SurahInfo, Int>> { it.second }.thenBy { it.first.number })
            .map { it.first }
    }

    /** Lowercase letters only, without a leading article and with common spelling variants folded. */
    internal fun latin(s: String, stripPrefix: Boolean = true): String {
        var t = s.lowercase()
            .replace("'", "").replace("’", "").replace("`", "")
        if (stripPrefix) {
            val parts = t.split('-', ' ').filter { it.isNotBlank() }
            if (parts.size > 1 && parts.first() in PREFIXES) t = parts.drop(1).joinToString("")
        }
        t = t.filter { it.isLetter() }
        return t.replace("ee", "i").replace("oo", "u").replace("aa", "a").replace("ii", "i").replace("uu", "u")
    }

    /** Arabic without vowel marks, tatweel or alef variants. */
    internal fun arabic(s: String): String = buildString {
        for (c in s) {
            when {
                c in '\u064B'..'\u065F' || c == '\u0670' || c == '\u0640' || c in '\u06D6'..'\u06ED' -> Unit
                c == 'أ' || c == 'إ' || c == 'آ' || c == 'ٱ' -> append('ا')
                c == 'ة' -> append('ه')
                c == 'ى' -> append('ي')
                c == ' ' -> Unit
                else -> append(c)
            }
        }
    }

    private fun isSubsequence(q: String, s: String): Boolean {
        var i = 0
        for (c in s) if (i < q.length && c == q[i]) i++
        return i == q.length
    }
}

package at.wortgitter.core

import java.text.Normalizer

/** Finds words by their German forms or their translation. Umlauts, accents and capital letters do not matter. */
object Search {
    const val LIMIT = 50
    private val MARKS = Regex("\\p{Mn}+")
    private val SPLIT = Regex("[^\\p{L}\\p{Nd}]+")

    internal fun fold(s: String): String = MARKS.replace(Normalizer.normalize(s.lowercase().replace("ß", "ss"), Normalizer.Form.NFD), "")

    fun find(words: Collection<Word>, query: String, lang: ClueLanguage): List<Word> {
        val q = fold(query.trim())
        if (q.isEmpty()) return emptyList()
        // Without a German keyboard people write "muede" for "müde".
        val queries = setOf(q, q.replace("ae", "a").replace("oe", "o").replace("ue", "u"))
        return words.mapNotNull { w -> queries.mapNotNull { rank(w, it, lang) }.minOrNull()?.let { w to it } }
            .sortedWith(compareBy({ it.second }, { it.first.text.length }, { it.first.text })).map { it.first }.take(LIMIT)
    }

    /** 0 is the best match; null is none. */
    private fun rank(w: Word, q: String, lang: ClueLanguage): Int? {
        val text = fold(w.text)
        val meanings = listOf(fold(w.translation(lang)), fold(w.en))
        return when {
            text == q -> 0
            meanings.any { m -> m.split(",", ";", "،").any { it.trim().removePrefix("to ") == q } } -> 1
            text.startsWith(q) -> 2
            SPLIT.split(fold(w.form)).any { it.startsWith(q) && it !in ARTICLES } -> 3
            meanings.any { m -> m.startsWith(q) || SPLIT.split(m).any { it.startsWith(q) } } -> 4
            q.length >= 3 && q in text -> 5
            else -> null
        }
    }

    private val ARTICLES = setOf("die", "er", "sie", "am", "hat", "ist")
}

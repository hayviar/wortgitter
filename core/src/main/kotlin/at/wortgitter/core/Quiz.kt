package at.wortgitter.core

import kotlin.random.Random

enum class QuestionKind { MEANING, GAP, LISTEN }

/** [options] holds the word and three wrong ones; empty for LISTEN, where the word is typed. */
data class Question(val kind: QuestionKind, val word: Word, val options: List<Word> = emptyList())

/** The quick round: a few short questions that share their progress with the grids. */
object Quiz {
    const val SIZE = 10
    private const val OPTIONS = 4

    /** The least known words get the easiest kind of question. Without a German voice there is no listening. */
    fun build(words: List<Word>, lexicon: List<Word>, progress: Map<String, Progress>, lang: ClueLanguage, listening: Boolean, rnd: Random): List<Question> {
        val byBox = words.shuffled(rnd).sortedBy { progress[it.text]?.box ?: -1 }
        val listen = if (listening) words.size * 3 / 10 else 0
        val gap = (words.size - listen) * 3 / 7
        return byBox.mapIndexed { i, w ->
            when {
                i < words.size - listen - gap -> meaning(w, lexicon, lang, rnd)
                i < words.size - listen -> gap(w, lexicon, lang, rnd)
                else -> Question(QuestionKind.LISTEN, w)
            }
        }.shuffled(rnd)
    }

    fun meaning(w: Word, lexicon: List<Word>, lang: ClueLanguage, rnd: Random) = Question(QuestionKind.MEANING, w, options(w, lexicon, QuestionKind.MEANING, lang, rnd))
    fun gap(w: Word, lexicon: List<Word>, lang: ClueLanguage, rnd: Random) = Question(QuestionKind.GAP, w, options(w, lexicon, QuestionKind.GAP, lang, rnd))

    /** Wrong options are the same kind of word, but never mean the same. In a gap they come from another theme, so that only one fits. */
    private fun options(w: Word, lexicon: List<Word>, kind: QuestionKind, lang: ClueLanguage, rnd: Random): List<Word> {
        val best = lexicon.shuffled(rnd).sortedBy { (if (it.kind != w.kind) 2 else 0) + (if (kind == QuestionKind.GAP && it.theme == w.theme) 1 else 0) }
        // Comparing meanings is slow, so it stops as soon as there are enough options.
        val wrong = mutableListOf<Word>()
        for (x in best) {
            if (wrong.size == OPTIONS - 1) break
            if (!alike(x, w, lang) && wrong.none { alike(it, x, lang) }) wrong += x
        }
        return (wrong + w).shuffled(rnd)
    }

    /** True if two words are synonyms or share a translation. */
    internal fun alike(a: Word, b: Word, lang: ClueLanguage): Boolean =
        a.answer == b.answer || a.synonyms.any { names(it, b) } || b.synonyms.any { names(it, a) } ||
            meanings(a.en).any { it in meanings(b.en) } || meanings(a.translation(lang)).any { it in meanings(b.translation(lang)) }

    private fun names(synonym: String, w: Word) = synonym.split(" ").any { Word.gridForm(it) == w.answer }
    private val SEPARATOR = Regex("[,،;/()]")
    private fun meanings(s: String) = s.lowercase().split(SEPARATOR).map { it.trim().removePrefix("to ") }.filter { it.isNotEmpty() }.toSet()

    /** Choosing from four is easier than writing, so it cannot lift a word beyond the second box. */
    fun review(old: Progress?, kind: QuestionKind, right: Boolean, today: Long): Progress =
        Scheduler.review(old, if (kind == QuestionKind.LISTEN || (old?.box ?: 0) < 2) 0 else 1, !right, today)
}

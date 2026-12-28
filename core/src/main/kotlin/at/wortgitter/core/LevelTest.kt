package at.wortgitter.core

import kotlin.random.Random

/** One question of the level test: about a word or about grammar. */
data class LevelQuestion(val level: Level, val word: Question? = null, val grammar: GrammarQuestion? = null)

/**
 * A short test that recommends a level. Five questions for each level, easy ones first. Whoever does not know a level well enough stops there,
 * so a beginner gets few questions. Answers do not count as learning progress.
 */
data class LevelTest(val questions: List<LevelQuestion>, val results: List<Boolean> = emptyList()) {
    /** The next question, or null when the level is clear. */
    val question: LevelQuestion? get() = if (over) null else questions.getOrNull(results.size)
    fun answer(right: Boolean) = copy(results = results + right)

    fun results(level: Level) = questions.zip(results).filter { it.first.level == level }.map { it.second }
    private fun right(level: Level) = results(level).count { it }

    private val over: Boolean get() = listOf(Level.A1, Level.A2).any { l ->
        val r = results(l)
        r.count { !it } >= STOP || (r.size == PER_LEVEL && r.count { it } < PASS)
    }

    /** B1 only if A2 is known well and at least a little of B1 too, so that chance or one good moment is not enough. */
    val recommended: Level get() = when {
        right(Level.A1) < PASS -> Level.A1
        right(Level.A2) < PASS || right(Level.A2) + right(Level.B1) < PASS + 2 -> Level.A2
        else -> Level.B1
    }

    companion object {
        const val PER_LEVEL = 5
        const val PASS = 4
        private const val STOP = 3
        /** Articles and plurals are learned word by word and say little about the level. */
        private val GRAMMAR = GrammarTopic.entries - GrammarTopic.ARTICLE - GrammarTopic.PLURAL

        /** For each level two word meanings, one word in a sentence, one preposition and one other grammar question. */
        fun build(words: List<Word>, grammar: List<GrammarItem>, lang: ClueLanguage, rnd: Random) = LevelTest(Level.entries.flatMap { level ->
            val pool = words.filter { it.level == level && it.kind != "other" }.shuffled(rnd)
            val meanings = pool.filter { !looksLike(it, lang) }.take(2)
            val gap = pool.first { it !in meanings }
            val items = grammar.filter { it.level == level && it.topic in GRAMMAR }.shuffled(rnd)
            val grammarItems = listOf(items.first { it.topic == GrammarTopic.PREPOSITION }, items.first { it.topic != GrammarTopic.PREPOSITION })
            (meanings.map { LevelQuestion(level, Quiz.meaning(it, words, lang, rnd)) } + LevelQuestion(level, Quiz.gap(gap, words, lang, rnd)) +
                grammarItems.map { LevelQuestion(level, grammar = GrammarQuestion(it, (it.wrong + it.right).shuffled(rnd))) }).shuffled(rnd)
        })

        /** "Hotel" or "Respekt" can be understood without knowing German. */
        internal fun looksLike(w: Word, lang: ClueLanguage) = listOf(w.en, w.translation(lang)).any { t ->
            t.lowercase().split(Regex("[^\\p{L}]+")).any { it.length >= 3 && it.take(4) == w.text.lowercase().take(4) }
        }
    }
}

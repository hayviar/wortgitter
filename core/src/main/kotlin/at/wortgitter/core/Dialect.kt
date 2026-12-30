package at.wortgitter.core

import kotlin.random.Random

/** The nine Bundesländer. [code] is used in content/dialect.txt; the names are the same in every app language. */
enum class Region(val code: String, val title: String) {
    BURGENLAND("B", "Burgenland"), KAERNTEN("K", "Kärnten"), NIEDEROESTERREICH("N", "Niederösterreich"), OBEROESTERREICH("O", "Oberösterreich"), SALZBURG("S", "Salzburg"),
    STEIERMARK("ST", "Steiermark"), TIROL("T", "Tirol"), VORARLBERG("V", "Vorarlberg"), WIEN("W", "Wien"),
}

enum class Tone { FRIENDLY, NEUTRAL, RUDE }

/** A word used in Austria. [official] ones are standard German there, the others are dialect or everyday speech. Used in the whole country if [regions] is empty. */
data class DialectWord(
    val word: String, val official: Boolean, val regions: Set<Region>, val tone: Tone, val checked: Boolean, val standard: String, val meanings: List<String>,
    val sentence: String, val standardSentence: String, val sentences: List<String>,
)

object Dialect {
    /** Rows that cannot be read are left out, because the file can be newer than the app. The first row of a word counts. */
    fun parse(text: String): List<DialectWord> = text.lineSequence().filter { "|" in it && !it.startsWith("#") }
        .mapNotNull { runCatching { row(it.split("|")) }.getOrNull() }.distinctBy { it.word }.toList()

    private fun row(c: List<String>): DialectWord {
        require(c.size >= 16 && c.take(16).none { it.isBlank() } && c[1] in setOf("S", "D"))
        val regions = if (c[2] == "AT") emptySet() else c[2].split(",").map { x -> Region.entries.first { it.code == x } }.toSet()
        return DialectWord(c[0], c[1] == "S", regions, Tone.entries.first { it.name[0].toString() == c[3] }, c[4] == "1", c[5], c.subList(6, 10), c[10], c[11], c.subList(12, 16))
    }

    /** What is practised: with a [region] its words and those of the whole country, otherwise everything. */
    fun of(words: List<DialectWord>, region: Region?) = words.filter { region == null || it.regions.isEmpty() || region in it.regions }

    /** Things with several names, by the standard German word. */
    fun names(words: List<DialectWord>): Map<String, List<DialectWord>> = words.groupBy { it.standard }.filterValues { it.size > 1 }

    /** Two questions for each word: its meaning in [language], and the standard German word. This runs while the learner waits, so the work for a word must not grow with the list. */
    fun questions(words: List<DialectWord>, language: ClueLanguage): List<GrammarItem> {
        val terms = words.associateWith(::terms)
        fun near(a: DialectWord, b: DialectWord) = a.standard == b.standard || terms.getValue(b).let { t -> terms.getValue(a).any { it in t } }
        // Words of the same kind are the best wrong answers. They are mixed once, and each word starts at another place.
        val pools = words.shuffled(Random(words.size)).groupBy(::kind)
        fun others(w: DialectWord) = (listOf(kind(w)) + pools.keys).distinct().asSequence().flatMap { pools.getValue(it).rotated(w.word.hashCode()) }.filter { it != w && !near(it, w) }
        return words.flatMap { w ->
            val meaning = w.meanings[language.ordinal]
            fun item(topic: GrammarTopic, mark: String, right: String, wrong: Sequence<String>) = GrammarItem(
                Level.A1, topic, w.word + mark, "${w.sentence}\n${w.word} = ___", right, wrong.filter { it != right }.distinct().take(3).toList(), if (w.official) "DIA_OFFICIAL" else "DIA_${w.tone}",
                "${w.word} = ${w.standard}\n$meaning\n${w.standardSentence}", emptyList())
            listOf(
                item(GrammarTopic.DIALECT_MEANING, "-m", meaning, others(w).map { it.meanings[language.ordinal] }),
                item(if (w.official) GrammarTopic.DIALECT_GERMANY else GrammarTopic.DIALECT_STANDARD, "-s", w.standard, others(w).map { it.standard }),
            )
        }
    }

    /** One question for each word: the standard German word is asked once the meaning is known. */
    fun next(items: List<GrammarItem>, progress: Map<String, Progress>) = items.chunked(2).map { (meaning, standard) ->
        if (standard.key in progress || (progress[meaning.key]?.box ?: 0) > 0) standard else meaning
    }

    private fun kind(w: DialectWord) = when { w.standard.substringBefore(" ") in setOf("der", "die", "das") -> 0; w.standard.endsWith("n") -> 1; else -> 2 }
    private val WORD = Regex("[a-z]{3,}")
    private fun terms(w: DialectWord) = WORD.findAll(w.meanings[0].lowercase()).map { it.value }.toSet() - setOf("the", "and", "with", "for", "from", "small", "little", "also", "person", "man", "one", "you", "know")
}

/** All elements, starting at a place that depends on [seed]. */
internal fun <T> List<T>.rotated(seed: Int): Sequence<T> = indices.asSequence().map { this[(it + seed.mod(size)) % size] }

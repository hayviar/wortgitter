package at.wortgitter.core

enum class Level { A1, A2, B1 }
enum class ClueLanguage { EN, AR, UK, ID }

/** One vocabulary entry. [sentence] marks the answer in square brackets, in exactly the form of [text]. */
data class Word(
    val text: String,
    val level: Level,
    val kind: String,
    val article: String?,
    val form: String,
    val theme: String,
    val en: String,
    val ar: String,
    val definition: String,
    val sentence: String,
    val sentenceEn: String,
    val sentenceAr: String,
    val synonyms: List<String>,
    val trendTopic: String? = null,
    val trendUrl: String? = null,
    /** These are empty in rows saved before the language was added; English is shown instead. */
    val uk: String = "",
    val sentenceUk: String = "",
    val id: String = "",
    val sentenceId: String = "",
) {
    /** Computed once: choosing words compares it for the whole word list. */
    val answer: String = gridForm(text)
    val gapSentence: String get() = sentence.replace(GAP, "_____")
    val fullSentence: String get() = sentence.replace("[", "").replace("]", "")
    fun translation(l: ClueLanguage) = when (l) { ClueLanguage.EN -> en; ClueLanguage.AR -> ar; ClueLanguage.UK -> uk.ifEmpty { en }; ClueLanguage.ID -> id.ifEmpty { en } }
    fun sentenceIn(l: ClueLanguage) = when (l) { ClueLanguage.EN -> sentenceEn; ClueLanguage.AR -> sentenceAr; ClueLanguage.UK -> sentenceUk.ifEmpty { sentenceEn }; ClueLanguage.ID -> sentenceId.ifEmpty { sentenceEn } }

    companion object {
        private val GAP = Regex("\\[[^\\]]*]")

        /** Kotlin's uppercase() turns ß into SS, which would teach the wrong spelling. */
        fun gridForm(s: String): String = s.replace('ß', 'ẞ').uppercase()
    }
}

/**
 * Pipe-separated format shared by the bundled words and the daily trend feed:
 * word|level|kind|article|form|theme|en|ar|definition|sentence|sentenceEn|sentenceAr|synonyms|topic|url|uk|sentenceUk|id|sentenceId
 * Topic and url are empty for bundled words. Older rows end after synonyms, url or sentenceUk. Newer ones may have more
 * columns, which are ignored, so that a new language does not stop this version from getting news words.
 */
object WordFile {
    private const val LETTERS = "ABCDEFGHIJKLMNOPQRSTUVWXYZÄÖÜẞ"

    fun parse(text: String): List<Word> = text.lineSequence()
        .map { it.trim() }
        .filter { it.isNotEmpty() && !it.startsWith("#") }
        .map(::parseLine)
        .toList()

    /** Skips broken rows. For the downloaded feed, where one bad row must not lose the rest. */
    fun parseLenient(text: String): List<Word> = text.lineSequence()
        .map { it.trim() }
        .filter { it.isNotEmpty() && !it.startsWith("#") }
        .mapNotNull { runCatching { parseLine(it) }.getOrNull() }
        .toList()

    /** Inverse of [parseLine]; used to keep learned trend words after the feed moves on. */
    fun encode(w: Word): String = listOf(
        w.text, w.level.name, w.kind, w.article.orEmpty(), w.form, w.theme, w.en, w.ar, w.definition, w.sentence,
        w.sentenceEn, w.sentenceAr, w.synonyms.joinToString(", "), w.trendTopic.orEmpty(), w.trendUrl.orEmpty(), w.uk, w.sentenceUk, w.id, w.sentenceId,
    ).joinToString("|")

    fun parseLine(line: String): Word {
        val c = line.split("|").map { it.trim() }
        require(c.size in setOf(13, 15, 17) || c.size >= 19) { "Expected 13, 15, 17 or at least 19 columns, got ${c.size}: $line" }
        val w = Word(
            text = c[0], level = Level.valueOf(c[1]), kind = c[2], article = c[3].ifEmpty { null },
            form = c[4], theme = c[5], en = c[6], ar = c[7], definition = c[8], sentence = c[9],
            sentenceEn = c[10], sentenceAr = c[11],
            synonyms = c[12].split(",").map { it.trim() }.filter { it.isNotEmpty() },
            trendTopic = c.getOrNull(13)?.ifEmpty { null },
            trendUrl = c.getOrNull(14)?.takeIf { it.startsWith("https://") },
            uk = c.getOrElse(15) { "" }, sentenceUk = c.getOrElse(16) { "" },
            id = c.getOrElse(17) { "" }, sentenceId = c.getOrElse(18) { "" },
        )
        // Without regular expressions: they are slow on Android, and this runs for every word at each start.
        require(w.answer.length in 2..10 && w.answer.all { it in LETTERS }) { "Not usable in a grid: ${w.text}" }
        require(w.kind in setOf("noun", "verb", "adj", "other")) { "Unknown kind: $line" }
        require((w.kind == "noun") == (w.article in setOf("der", "die", "das"))) { "Bad article: $line" }
        val from = w.sentence.indexOf('['); val to = w.sentence.indexOf(']', from + 1)
        require(from >= 0 && to > from && w.sentence.indexOf('[', to) < 0 && Word.gridForm(w.sentence.substring(from + 1, to)) == w.answer) { "Gap must equal the word: $line" }
        require(listOf(w.en, w.ar, w.definition, w.sentenceEn, w.sentenceAr).none { it.isEmpty() }) { "Empty field: $line" }
        return w
    }
}

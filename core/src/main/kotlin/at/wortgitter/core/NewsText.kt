package at.wortgitter.core

import kotlinx.serialization.Serializable

/** The short text of the day in easy German, written by the pipeline (content/news-text.json). */
@Serializable
data class NewsText(
    val date: String, val title: String, val url: String, val sentences: List<Sentence>,
    val question: String, val options: List<String>, val answer: Int,
) {
    @Serializable
    data class Sentence(val de: String, val en: String, val ar: String, val uk: String = "", val id: String = "") {
        fun translation(l: ClueLanguage) = when (l) { ClueLanguage.EN -> en; ClueLanguage.AR -> ar; ClueLanguage.UK -> uk.ifEmpty { en }; ClueLanguage.ID -> id.ifEmpty { en } }
    }

    /** Words of the app that occur in the text in their dictionary form, without the easiest ones, in reading order. */
    fun words(lexicon: List<Word>, max: Int = 8): List<Word> {
        val tokens = sentences.flatMap { TOKEN.findAll(it.de).map { m -> m.value } }.distinct()
        val byText = lexicon.filter { it.level != Level.A1 }.associateBy { it.text }
        return tokens.mapNotNull(byText::get).take(max)
    }

    companion object {
        private val TOKEN = Regex("\\p{L}+")
        /** Null for anything unusable: the file is downloaded, so it may be broken or from a newer version. */
        fun parse(json: String): NewsText? = runCatching { SaveJson.decodeFromString<NewsText>(json) }.getOrNull()?.takeIf {
            it.sentences.isNotEmpty() && it.title.isNotBlank() && it.url.startsWith("https://") && it.options.size > 1 && it.answer in it.options.indices
        }
    }
}

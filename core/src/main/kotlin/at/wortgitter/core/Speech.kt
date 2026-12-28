package at.wortgitter.core

/** Compares what the phone's speech recognition understood with a word. */
object Speech {
    private val SPLIT = Regex("[^\\p{L}]+")
    private val ENDINGS = mapOf('d' to 't', 'b' to 'p', 'g' to 'k')

    /** Spellings that sound the same become equal: Rad and Rat, Stadt and statt, dass and das. Staat and Stadt, or Ofen and offen, do not. */
    private fun sound(s: String): String {
        val t = Search.fold(s.replace("ä", "ae").replace("Ä", "ae").replace("ö", "oe").replace("Ö", "oe").replace("ü", "ue").replace("Ü", "ue"))
            .replace("dt", "tt").replace("ph", "f").replace(Regex("ss$"), "s")
        return t.dropLast(1) + (t.lastOrNull()?.let { ENDINGS[it] ?: it } ?: "")
    }

    /** The first guess that holds the word, or null. The word can be alone or in a phrase, and "Spiel Platz" counts as Spielplatz. */
    fun match(w: Word, guesses: List<String>): String? {
        val goal = sound(w.text)
        return guesses.firstOrNull { g ->
            val parts = g.split(SPLIT).filter { it.isNotEmpty() }
            parts.indices.any { i -> (i..minOf(i + 2, parts.lastIndex)).any { j -> sound(parts.subList(i, j + 1).joinToString("")) == goal } }
        }
    }
}

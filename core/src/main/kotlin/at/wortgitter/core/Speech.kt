package at.wortgitter.core

/** Compares what the phone's speech recognition understood with a word. */
object Speech {
    private val SPLIT = Regex("[^\\p{L}]+")
    private val ENDINGS = mapOf('d' to 't', 'b' to 'p', 'g' to 'k')

    /** Spellings that sound the same become equal: Rad and Rat, dass and das. */
    private fun sound(s: String): String {
        val t = Search.fold(s.replace("ä", "ae").replace("Ä", "ae").replace("ö", "oe").replace("Ö", "oe").replace("ü", "ue").replace("Ü", "ue"))
            .replace("dt", "t").replace("ph", "f").replace(Regex("(.)\\1"), "$1")
        return t.dropLast(1) + (t.lastOrNull()?.let { ENDINGS[it] ?: it } ?: "")
    }

    /** True if one of the guesses holds the word, alone or in a phrase. "Spiel Platz" counts as Spielplatz. */
    fun matches(w: Word, guesses: List<String>): Boolean {
        val goal = sound(w.text)
        return guesses.any { g ->
            val parts = g.split(SPLIT).filter { it.isNotEmpty() }
            parts.indices.any { i -> (i..minOf(i + 2, parts.lastIndex)).any { j -> sound(parts.subList(i, j + 1).joinToString("")) == goal } }
        }
    }
}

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

    /** What was understood of a sentence: its words in order with whether each was heard, and the guess itself. */
    data class Heard(val words: List<Pair<String, Boolean>>, val guess: String) {
        /** One word in five may be missed; speech recognition often gets names wrong. */
        val good get() = words.isNotEmpty() && words.count { it.second } * 5 >= words.size * 4
    }

    private val NUMBERS = listOf("null", "eins", "zwei", "drei", "vier", "fünf", "sechs", "sieben", "acht", "neun", "zehn", "elf", "zwölf")
    private val TOKEN = Regex("[^\\p{L}\\d]+")
    private fun sounds(s: String) = s.replace("-", "").split(TOKEN).filter { it.isNotEmpty() }.map { w -> sound(w.toIntOrNull()?.let(NUMBERS::getOrNull) ?: w) }

    /** Compares the best of the [guesses] with a [sentence], word by word and in order. */
    fun compare(sentence: String, guesses: List<String>): Heard {
        val said = sentence.split(' ').filter { t -> t.any(Char::isLetterOrDigit) }
        val parts = said.flatMapIndexed { k, t -> sounds(t).map { k to it } }; val goal = parts.map { it.second }  // "8:15" is two parts
        return guesses.map { g ->
            val heard = sounds(g)
            // Longest common row of words.
            val n = Array(goal.size + 1) { IntArray(heard.size + 1) }
            for (i in goal.indices.reversed()) for (j in heard.indices.reversed()) n[i][j] = if (goal[i] == heard[j]) n[i + 1][j + 1] + 1 else maxOf(n[i + 1][j], n[i][j + 1])
            val found = BooleanArray(goal.size); var i = 0; var j = 0
            while (i < goal.size && j < heard.size) if (goal[i] == heard[j]) { found[i] = true; i++; j++ } else if (n[i + 1][j] >= n[i][j + 1]) i++ else j++
            Heard(said.mapIndexed { k, t -> t to parts.indices.all { parts[it].first != k || found[it] } }, g)
        }.maxByOrNull { h -> h.words.count { it.second } } ?: Heard(said.map { it to false }, "")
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

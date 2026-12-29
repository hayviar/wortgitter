package at.wortgitter.core

/** Singular and plural of a noun. [singular] is null for words such as "Eltern", [plural] for words such as "Milch". */
data class NounForms(val singular: String?, val plural: String?, val note: String) {
    val same get() = singular != null && plural != null && singular.substringAfter(" ") == plural.substringAfter(" ")
}

/** All persons of a verb in three tenses. Each list has the six forms for [PERSONS]; null where the person makes no sense (es regnet). */
data class VerbForms(val present: List<String?>, val past: List<String?>, val perfect: List<String?>, val note: String) {
    companion object { val PERSONS = listOf("ich", "du", "er/sie/es", "wir", "ihr", "sie/Sie") }
}

/** Reads the "form" column of a word, and works out the forms that are not written there. */
object Forms {
    private val NOTE = Regex(" ?\\((.*?)\\)")

    fun noun(w: Word): NounForms? {
        if (w.article == null || w.form.isBlank()) return null
        val name = "${w.article} ${w.text}"; val note = NOTE.find(w.form)?.groupValues?.get(1).orEmpty(); val form = w.form.replace(NOTE, "").trim()
        return when {
            "kein Plural" in w.form -> NounForms(name, null, "")
            note.endsWith("Plural") || form.endsWith("Plural") -> NounForms(null, "die ${w.text}", "")
            form.startsWith("die ") -> NounForms(name, form, note)
            else -> null
        }
    }

    /** "groß", "größer", "am größten", or null if there is no comparison. */
    fun adjective(w: Word): List<String>? = w.form.takeIf { w.kind == "adj" }?.split(", ")
        ?.let { if (it.size == 3) it else listOf(w.text) + it }?.takeIf { it.size == 3 && it[2].startsWith("am ") }

    private val SEIN = listOf("bin", "bist", "ist", "sind", "seid", "sind")
    private val HABEN = listOf("habe", "hast", "hat", "haben", "habt", "haben")
    private val WERDEN = listOf("werde", "wirst", "wird", "werden", "werdet", "werden")
    /** Verbs in which "ich" and "er" are the same in the present. */
    private val SAME = setOf("können", "müssen", "wollen", "dürfen", "sollen", "mögen", "wissen")
    private val THINGS = setOf("passieren", "geschehen", "gelingen", "stattfinden")
    private val WEATHER = setOf("regnen", "schneien", "hageln", "donnern", "blitzen")

    fun verb(w: Word): VerbForms? {
        if (w.kind != "verb") return null
        val parts = w.form.replace(NOTE, "").removePrefix("er/sie ").removePrefix("er ").removePrefix("es ").trim().split(", ")
        if (parts.size != 3) return null
        val (present, past, perfect) = parts
        val prefix = present.substringAfter(" ", ""); val aux = perfect.substringBefore(" "); val participle = perfect.substringAfter(" ", "")
        if (aux !in setOf("hat", "ist") || participle.isEmpty() || " " in participle || !w.text.startsWith(prefix) || !w.text.endsWith("n")) return null
        if (past.substringAfter(" ", "") != prefix) return null
        fun List<String>.whole() = map { if (prefix.isEmpty()) it else "$it $prefix" }
        fun List<String>.possible(): List<String?> = mapIndexed { i, f -> f.takeIf { when (w.text) { in WEATHER -> i == 2; in THINGS -> i == 2 || i == 5; else -> true } } }
        return VerbForms(
            present(w.text.removePrefix(prefix), present.substringBefore(" ")).whole().possible(), past(past.substringBefore(" ")).whole().possible(),
            (if (aux == "ist") SEIN else HABEN).map { "$it $participle" }.possible(), NOTE.find(w.form)?.groupValues?.get(1).orEmpty())
    }

    private fun hiss(s: String) = s.last() in "sßxz"

    /** [er] is the third person, which shows a changed vowel: fährt, nimmt. */
    private fun present(infinitive: String, er: String): List<String> {
        when (infinitive) { "sein" -> return SEIN; "haben" -> return HABEN; "werden" -> return WERDEN }
        val stem = infinitive.removeSuffix("n").removeSuffix("e")
        val ihr = when { er == stem + "et" -> er; stem.last() in "dt" -> stem + "et"; else -> stem + "t" }
        if (infinitive in SAME) return listOf(er, if (hiss(er)) er + "t" else er + "st", er, infinitive, ihr, infinitive)
        val ich = if (infinitive.endsWith("eln")) stem.dropLast(2) + "le" else stem + "e"
        val short = er.removeSuffix("t")
        val du = when {
            er == stem + "et" -> stem + "est"
            hiss(short) -> er  // du liest, du heißt
            stem.endsWith("t") -> er + "st"  // du brätst, du hältst
            else -> short + "st"
        }
        return listOf(ich, du, er, infinitive, ihr, infinitive)
    }

    private fun past(er: String): List<String> = when {
        er.endsWith("e") -> listOf(er, er + "st", er, er + "n", er + "t", er + "n")
        hiss(er) -> listOf(er, er + "t", er, er + "en", er + "t", er + "en")  // du last, du aßt
        er == "lud" -> listOf(er, "ludst", er, "luden", "ludet", "luden")
        er.last() in "dt" -> listOf(er, er + "est", er, er + "en", er + "et", er + "en")
        else -> listOf(er, er + "st", er, er + "en", er + "t", er + "en")
    }
}

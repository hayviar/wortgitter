package at.wortgitter.core

import kotlin.random.Random

/** One verb of a family, for example "aufmachen". [marked] is a sentence with the prefix in [brackets]; it can stand apart from its verb. */
data class Member(
    val prefix: String, val base: String, val level: Level, val splits: Boolean, val forms: String, val meanings: List<String>,
    val marked: String, val wrong: List<String>, val sentences: List<String>,
) {
    val verb get() = prefix + base
    val sentence get() = marked.replace("[", "").replace("]", "")
}

/** [present] is the er form of the basic verb. */
data class Family(val base: String, val present: String, val members: List<Member>)
data class Prefix(val text: String, val meanings: List<String>)

/** Basic verbs that get other meanings with a prefix, from content/families.txt. */
class Families(val all: List<Family>, val prefixes: List<Prefix>) {
    /** The family of a basic verb or of one of its members. */
    fun of(verb: String): Family? = all.firstOrNull { it.base == verb } ?: all.firstOrNull { f -> f.members.any { it.verb == verb } }

    /** Three kinds of questions about every verb: which prefix, what it means in [language], and whether it splits. */
    fun questions(language: ClueLanguage): List<GrammarItem> = all.flatMap { f -> f.members.flatMap { m ->
        val meaning = m.meanings[language.ordinal]
        fun item(topic: GrammarTopic, name: String, question: String, right: String, wrong: List<String>, translations: List<String>) =
            GrammarItem(m.level, topic, name, question, right, wrong, when { m.prefix in BOTH -> "FAM_BOTH"; m.splits -> "FAM_SPLIT"; else -> "FAM_FIXED" }, "${m.verb} = $meaning\n${m.forms}", translations)
        val near = SIMILAR.firstOrNull { m.verb in it }.orEmpty()
        val others = f.members.filter { it.verb !in near }.shuffled(Random(m.verb.hashCode())) + all.filter { it != f }.flatMap { it.members }.filter { it.level == m.level }.shuffled(Random(m.verb.hashCode()))
        listOfNotNull(
            item(GrammarTopic.FAMILY_PREFIX, m.verb, m.marked.replace("[${m.prefix}]", "___"), m.prefix, m.wrong, m.sentences),
            item(GrammarTopic.FAMILY_MEANING, m.verb + "-m", "${m.sentence}\n${m.verb} = ___", meaning, others.map { it.meanings[language.ordinal] }.distinct().filter { it != meaning }.take(3), emptyList()),
            item(GrammarTopic.FAMILY_SPLIT, m.verb + "-s", "${m.verb} → er ___", "${m.prefix}${f.present}", listOf("${f.present} ${m.prefix}"), emptyList())
                .let { if (m.splits) it.copy(right = it.wrong[0], wrong = listOf(it.right)) else it }.takeIf { m.prefix != "ge" },
        )
    } }

    companion object {
        /** These prefixes split from some verbs only. */
        private val BOTH = setOf("über", "unter", "wieder", "um")

        /** Verbs of one family whose meanings are too close to be options of the same question. */
        private val SIMILAR = listOf(setOf("abfahren", "losfahren"), setOf("ansehen", "zusehen", "fernsehen"), setOf("umziehen", "einziehen"), setOf("zuhören", "anhören"), setOf("hinlegen", "weglegen"),
            setOf("besprechen", "ansprechen", "absprechen"))

        fun parse(text: String): Families {
            val families = mutableListOf<Family>(); val prefixes = mutableListOf<Prefix>(); var head = emptyList<String>()
            for (line in text.lineSequence().filter { "|" in it && !it.startsWith("#") }) {
                val c = line.split("|")
                when (line[0]) {
                    '~' -> prefixes += Prefix(c[0].drop(1), c.drop(1))
                    '=' -> { head = c; families += Family(c[0].drop(1), c[1], emptyList()) }
                    else -> {
                        val f = families.removeLast(); val splits = c[2] == "t"
                        val forms = if (splits) "${head[1]} ${c[0]}, ${head[2]} ${c[0]}, ${c[3]} ${c[0]}${head[3]}" else "${c[0]}${head[1]}, ${c[0]}${head[2]}, ${c[3]} ${c[0]}${head[3].removePrefix("ge")}"
                        families += f.copy(members = f.members + Member(c[0], f.base, Level.valueOf(c[1]), splits, forms, c.subList(4, 8), c[8], c[9].split(";"), c.subList(10, 14)))
                    }
                }
            }
            return Families(families, prefixes)
        }
    }
}

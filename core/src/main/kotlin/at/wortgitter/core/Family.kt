package at.wortgitter.core

import kotlin.random.Random

/** One meaning of a verb of a family, for example "aufmachen". A verb with several meanings has several of them. [marked] is a sentence with the prefix in [brackets]; it can stand apart from its verb. */
data class Member(
    val prefix: String, val base: String, val level: Level, val splits: Boolean, val forms: String, val meanings: List<String>,
    val marked: String, val wrong: List<String>, val sentences: List<String>,
    /** Verbs of the family that mean nearly the same. */
    val similar: List<String> = emptyList(),
    /** How the verb is used in this meaning, for example "mit jemandem umgehen"; can be empty. */
    val use: String = "",
    /** Part of the saved progress: the verb, and for its further meanings also a mark made from the sentence. */
    val key: String = prefix + base,
) {
    val verb = prefix + base
    val sentence get() = marked.replace("[", "").replace("]", "")
}

/** [present] is the er form of the basic verb. */
data class Family(val base: String, val present: String, val members: List<Member>) {
    /** Each verb with all its meanings. */
    val verbs: Map<String, List<Member>> get() = members.groupBy { it.verb }
}
data class Prefix(val text: String, val meanings: List<String>)

/** Basic verbs that get other meanings with a prefix, from content/families.txt. */
class Families(val all: List<Family>, val prefixes: List<Prefix>) {
    val verbs by lazy { all.flatMap { it.verbs.keys } }

    /** The family of a basic verb or of one of its members. */
    fun of(verb: String): Family? = all.firstOrNull { it.base == verb } ?: all.firstOrNull { f -> f.members.any { it.verb == verb } }

    /** Three kinds of questions about every verb: which prefix, what it means in [language], and whether it splits. */
    fun questions(language: ClueLanguage): List<GrammarItem> { val pools = all.flatMap { it.members }.shuffled(Random(1)).groupBy { it.level }; return all.flatMap { f -> f.members.flatMap { m ->
        val meaning = m.meanings[language.ordinal]
        fun item(topic: GrammarTopic, name: String, question: String, right: String, wrong: List<String>, translations: List<String>) =
            GrammarItem(m.level, topic, name, question, right, wrong, when { m.prefix in BOTH -> "FAM_BOTH"; m.splits -> "FAM_SPLIT"; else -> "FAM_FIXED" }, "${m.use.ifEmpty { m.verb }} = $meaning\n${m.forms}", translations)
        // Another meaning of the same verb is the best wrong answer, because the sentence decides.
        val same = f.members.filter { it.verb == m.verb && it != m }; val twoWays = same.any { it.splits != m.splits }
        val near = SIMILAR.firstOrNull { m.verb in it }.orEmpty() + m.similar + f.members.filter { m.verb in it.similar }.map { it.verb }
        val others = same.asSequence() + f.members.filter { it.verb !in near && it.verb != m.verb }.shuffled(Random(m.verb.hashCode())) + pools.getValue(m.level).rotated(m.verb.hashCode()).filter { it.base != f.base }
        listOfNotNull(
            item(GrammarTopic.FAMILY_PREFIX, m.key, m.marked.replace("[${m.prefix}]", "___"), m.prefix, m.wrong, m.sentences),
            item(GrammarTopic.FAMILY_MEANING, m.key + "-m", "${m.sentence}\n${m.verb} = ___", meaning, others.map { it.meanings[language.ordinal] }.distinct().filter { it != meaning }.take(3).toList(), emptyList()),
            item(GrammarTopic.FAMILY_SPLIT, m.key + "-s", "${m.verb} → er ___" + if (twoWays) " ($meaning)" else "", "${m.prefix}${f.present}", listOf("${f.present} ${m.prefix}"), emptyList())
                .let { if (m.splits) it.copy(right = it.wrong[0], wrong = listOf(it.right)) else it }.takeIf { m.prefix != "ge" && (twoWays || m.key == m.verb) },
        )
    } } }

    companion object {
        /** These prefixes split from some verbs only. */
        private val BOTH = setOf("über", "unter", "wieder", "um")

        /** Verbs of one family whose meanings are too close to be options of the same question. */
        private val SIMILAR = listOf(setOf("abfahren", "losfahren"), setOf("ansehen", "zusehen", "fernsehen"), setOf("umziehen", "einziehen"), setOf("zuhören", "anhören"), setOf("hinlegen", "weglegen"),
            setOf("besprechen", "ansprechen", "absprechen"))

        /** Several files can follow each other: families with the same basic verb are joined. Rows that cannot be read are left out. */
        fun parse(text: String): Families {
            val families = LinkedHashMap<String, Family>(); val prefixes = mutableListOf<Prefix>(); var head: List<String>? = null; val seen = mutableSetOf<String>()
            for (line in text.lineSequence().filter { "|" in it && !it.startsWith("#") }) {
                val c = line.split("|")
                when (line[0]) {
                    '~' -> if (c.size == 5) prefixes += Prefix(c[0].drop(1), c.drop(1))
                    '=' -> head = c.takeIf { it.size == 4 }?.also { families.getOrPut(c[0].drop(1)) { Family(c[0].drop(1), c[1], emptyList()) } }
                    else -> head?.let { h -> runCatching { member(c, h) }.getOrNull() }?.takeIf { seen.add(it.verb + it.marked) }?.let { if (seen.add(it.verb)) it else it.copy(key = it.verb + "~" + it.marked.hashCode().toUInt().toString(36)) }?.let { m -> families[m.base] = families.getValue(m.base).let { it.copy(members = it.members + m) } }
                }
            }
            return Families(families.values.filter { it.members.isNotEmpty() }, prefixes)
        }

        private fun member(c: List<String>, head: List<String>): Member {
            val base = head[0].drop(1); val wrong = c[9].split(";")
            require("[${c[0]}]" in c[8] && c[2] in setOf("t", "u") && wrong.toSet().size == 3 && c[0] !in wrong && c.take(14).none { it.isBlank() })
            val forms = if (c[2] == "t") "${head[1]} ${c[0]}, ${head[2]} ${c[0]}, ${c[3]} ${c[0]}${head[3]}" else "${c[0]}${head[1]}, ${c[0]}${head[2]}, ${c[3]} ${c[0]}${head[3].removePrefix("ge")}"
            return Member(c[0], base, Level.valueOf(c[1]), c[2] == "t", forms, c.subList(4, 8), c[8], wrong, c.subList(10, 14), c.getOrElse(14) { "" }.split(";").filter { it.isNotEmpty() }, c.getOrElse(15) { "" })
        }
    }
}

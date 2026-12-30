package at.wortgitter.core

import kotlin.random.Random

enum class GrammarTopic { ARTICLE, PLURAL, PRESENT, PERFECT, PAST, COMPARISON, CASES, PREPOSITION, FAMILY_PREFIX, FAMILY_MEANING, FAMILY_SPLIT, DIALECT_MEANING, DIALECT_STANDARD, DIALECT_GERMANY }

/** One row of grammar.txt, made by pipeline/grammar.py. [question] has the gap as ___. */
data class GrammarItem(
    val level: Level, val topic: GrammarTopic, val word: String, val question: String, val right: String, val wrong: List<String>,
    val rule: String, val detail: String, val translations: List<String>,
) {
    /** Key of the saved progress. */
    val key: String get() = "$level-${topic.name.take(3)}-$word"
    val answered: String get() = question.replace("___", right).substringBefore(" (")
}

data class GrammarQuestion(val item: GrammarItem, val options: List<String>)

object Grammar {
    const val SIZE = 10

    fun parse(text: String): List<GrammarItem> = text.lineSequence().filter { "|" in it && !it.startsWith("#") }.map { line ->
        val c = line.split("|")
        GrammarItem(Level.valueOf(c[0]), GrammarTopic.valueOf(c[1]), c[2], c[3], c[4], c[5].split(";"), c[6], c[7], c.drop(8).filter { it.isNotEmpty() })
    }.toList()

    /** Like [parse] for questions that are added daily: rows this version cannot show are left out, for example with an unknown rule. */
    fun parseLenient(text: String, rules: Set<String>): List<GrammarItem> = text.lineSequence().flatMap { runCatching { parse(it) }.getOrDefault(emptyList()) }
        .filter { it.rule in rules && "___" in it.question && it.right !in it.wrong && it.wrong.toSet().size >= 2 }.toList()

    /** Answered correctly the last time, on this or an earlier day. */
    fun known(items: List<GrammarItem>, progress: Map<String, Progress>) = items.count { (progress[it.key]?.box ?: 0) > 0 }

    /**
     * One round for one level and, if given, one topic. Up to 6 due questions come first, wrong ones before the others. New ones follow,
     * from the topics with the least progress, and with words the learner already [knows]. After that, known ones are repeated.
     */
    fun pick(items: List<GrammarItem>, level: Level, topic: GrammarTopic?, progress: Map<String, Progress>, knows: Set<String>, today: Long, rnd: Random): List<GrammarQuestion> {
        val all = items.filter { it.level == level && (topic == null || it.topic == topic) }.shuffled(rnd)
        val due = all.filter { i -> progress[i.key]?.let { it.dueDay <= today } == true }.sortedWith(compareBy({ progress.getValue(it.key).box }, { progress.getValue(it.key).dueDay }))
        val fresh = all.filter { it.key !in progress }.sortedBy { it.word !in knows }.groupBy { it.topic }.mapValues { it.value.toMutableList() }
        val chosen = due.take(6).toMutableList()
        // Topics take turns, starting with the one that is least known.
        val order = all.groupBy { it.topic }.entries.sortedBy { (_, list) -> known(list, progress).toDouble() / list.size }.map { it.key }
        while (chosen.size < SIZE && fresh.values.any { it.isNotEmpty() })
            for (t in order) if (chosen.size < SIZE) fresh[t]?.removeFirstOrNull()?.let { chosen += it }
        chosen += due.drop(6).take(SIZE - chosen.size)
        chosen += all.filter { it !in chosen }.sortedBy { progress[it.key]?.dueDay ?: 0 }.take(SIZE - chosen.size)
        return chosen.shuffled(rnd).map { i -> GrammarQuestion(i, if (i.topic == GrammarTopic.ARTICLE) listOf("der", "die", "das") else (i.wrong + i.right).shuffled(rnd)) }
    }
}

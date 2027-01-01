package at.wortgitter.core

import kotlinx.serialization.Serializable
import kotlin.random.Random

/** Spaced-repetition state. Days are counted since 1970-01-01. */
@Serializable
data class Progress(
    val box: Int, val dueDay: Long, val seen: Int,
    /** How often the word was not known, since it was last mastered; at least 1 after a hint. As long as this is not 0, it comes back more often. */
    val misses: Int = 0,
) {
    val difficult: Boolean get() = misses >= 2
    /** Not known the last time. Such a word comes back on the same day already, until it is solved without help. */
    val unknown: Boolean get() = box == 0
}

object Scheduler {
    /** Days until the next review for each box. */
    val INTERVALS = listOf(1, 2, 4, 8, 16, 35, 90)
    /** The same for a word that was not known: five right answers on different days until it is mastered, soon after one another. */
    val MISSED_INTERVALS = listOf(1, 1, 2, 4, 8, 35, 90)
    const val MASTERED_BOX = 5

    /** A hint means that the word is not completely known: it does not move on, is no longer mastered and comes back like a missed one.
     *  [easy]: answered right, but in a way that proves too little to move on. */
    fun review(old: Progress?, hintsUsed: Int, revealed: Boolean, today: Long, easy: Boolean = false): Progress {
        // Solved now, after it was not known earlier today: the next review stays tomorrow.
        if (old != null && today < old.dueDay && old.unknown && !revealed && hintsUsed == 0) return old.copy(box = 1, seen = old.seen + 1)
        // Extra practice before the due day must not push a word further away; only a failure or a hint counts.
        if (old != null && today < old.dueDay && !revealed && hintsUsed == 0) return old.copy(seen = old.seen + 1)
        val box = old?.box ?: 0
        val next = when {
            revealed -> 0
            hintsUsed == 0 -> if (easy) box else box + 1
            hintsUsed == 1 -> minOf(box, MASTERED_BOX - 1)
            else -> minOf(box, MASTERED_BOX) - 1
        }.coerceIn(0, INTERVALS.lastIndex)
        val misses = when {
            revealed || hintsUsed > 1 -> (old?.misses ?: 0) + 1
            hintsUsed == 1 -> maxOf(old?.misses ?: 0, 1)
            next >= MASTERED_BOX -> 0
            else -> old?.misses ?: 0
        }
        val due = today + (if (misses > 0) MISSED_INTERVALS else INTERVALS)[next]
        return Progress(next, if (old != null && today < old.dueDay) minOf(due, old.dueDay) else due, (old?.seen ?: 0) + 1, misses)
    }

    /** Reads the format of app version 0.1. */
    fun decode(s: String): Map<String, Progress> = s.lineSequence().mapNotNull { line ->
        val c = line.split("|")
        if (c.size != 4) null
        else c[0] to Progress(c[1].toIntOrNull() ?: return@mapNotNull null,
            c[2].toLongOrNull() ?: return@mapNotNull null, c[3].toIntOrNull() ?: return@mapNotNull null)
    }.toMap()
}

/** What a grid is about. A topic is a preference: missing words are filled up from the others. */
enum class Topic(val themes: Set<String>) {
    MIXED(emptySet()),
    NEWS(setOf("news", "politics", "media")),
    LAW(setOf("law")),
    EVERYDAY(setOf("food", "home", "people", "time")),
    WORK(setOf("work", "economy", "education")),
    TRAVEL(setOf("travel")),
    HEALTH(setOf("health")),
    NATURE(setOf("nature", "weather")),
    TECH(setOf("tech", "science")),
    SPORT(setOf("sport")),
    CULTURE(setOf("culture"));

    fun fits(w: Word) = this == MIXED || w.theme in themes || (this == NEWS && w.trendTopic != null)
}

/** Areas of the words for the B1 exam. The words themselves are in exam-b1.txt. */
enum class ExamArea { ALL, OFFICE, WORK, HEALTH, HOME, SOCIETY }

/** Jobs with their own word list in jobs.txt. */
enum class JobArea { CARE, HOSPITALITY, CLEANING, CONSTRUCTION, RETAIL, CHILDCARE }

/** Lists that come from the learner. */
enum class OwnList { DIFFICULT, SAVED }

/** Words that are added daily to exam areas and jobs (more-lists.txt): "JOB_CARE|word, word". */
object MoreWords {
    fun parse(text: String): Map<String, Set<String>> = text.lineSequence().filter { "|" in it && !it.startsWith("#") }
        .associate { it.substringBefore("|") to it.substringAfter("|").split(",").map(String::trim).filter(String::isNotEmpty).toSet() }
}

object JobWords {
    fun parse(text: String): Map<JobArea, Set<String>> = text.lineSequence().filter { "|" in it && !it.startsWith("#") }
        .associate { JobArea.valueOf(it.substringBefore("|")) to it.substringAfter("|").split(",").map(String::trim).toSet() }
}

object ExamWords {
    /** One area per line: "OFFICE|word, word". ALL holds every word. */
    fun parse(text: String): Map<ExamArea, Set<String>> {
        val areas = text.lineSequence().filter { "|" in it && !it.startsWith("#") }
            .associate { ExamArea.valueOf(it.substringBefore("|")) to it.substringAfter("|").split(",").map(String::trim).toSet() }
        return areas + (ExamArea.ALL to areas.values.flatten().toSet())
    }
}

object Planner {
    /**
     * Every word that may be in a big puzzle, with how much it is wanted: not known the last time, then due for review (missed ones first), then in the
     * news, then other words already met, then new ones. Words of the last big puzzles ([avoid]) count against a layout.
     */
    fun wanted(lexicon: List<Word>, trending: List<Word>, progress: Map<String, Progress>, level: Level, today: Long, avoid: Set<String> = emptySet()): Map<String, Int> =
        (trending + lexicon).distinctBy { it.answer }.filter { it.level <= level || it.text in progress || (it.trendTopic != null && it.level.ordinal == level.ordinal + 1) }.associate { w ->
            w.answer to when {
                progress[w.text]?.let { it.unknown && (it.dueDay <= today || w.text !in avoid) } == true -> 12
                w.text in avoid -> -8
                (progress[w.text]?.dueDay ?: Long.MAX_VALUE) <= today -> if (progress.getValue(w.text).misses > 0) 11 else 9
                w.trendTopic != null -> 3
                w.text in progress -> 2
                else -> 1
            }
        }

    /** Only words of one list (exam, job or own). New words up to the learner's level come first, then harder ones step by step. */
    fun pickFrom(
        lexicon: List<Word>, words: Set<String>, progress: Map<String, Progress>, level: Level, today: Long,
        round: Int = 0, avoid: Set<String> = emptySet(), count: Int = 9,
    ): List<Word> = choose(lexicon.filter { it.text in words }, emptyList(), progress, level, today, round, avoid, count, 0, harder = true)

    /**
     * Words for one grid: first those not known the last time (except from the previous grid), then due ones that were missed
     * and are not mastered yet, then other due reviews. One place in nine
     * stays for a new word; the rest is only filled with new ones if there is nothing to repeat. News grids keep 30 % for new words.
     * When neither is left, already known words are practised again. [round] varies the choice between grids of one day;
     * [avoid] holds the words of the previous grid.
     */
    fun pick(
        lexicon: List<Word>, trending: List<Word>, progress: Map<String, Progress>, level: Level, today: Long,
        round: Int = 0, topic: Topic = Topic.MIXED, avoid: Set<String> = emptySet(), count: Int = 9,
    ): List<Word> {
        val themed = choose(lexicon.filter(topic::fits), trending.filter(topic::fits), progress, level, today, round, avoid, count,
            if (topic == Topic.NEWS) count else 3, repeats = if (topic == Topic.NEWS) count * 7 / 10 else count * 8 / 9)
        if (themed.size == count || topic == Topic.MIXED) return themed
        val used = themed.map { it.answer }.toSet()
        return themed + choose(lexicon.filter { it.answer !in used }, emptyList(), progress, level, today, round, avoid, count - themed.size, 0)
    }

    private fun choose(
        lexicon: List<Word>, trending: List<Word>, progress: Map<String, Progress>, level: Level, today: Long,
        round: Int, avoid: Set<String>, count: Int, maxTrending: Int, harder: Boolean = false, repeats: Int = count * 8 / 9,
    ): List<Word> {
        val rnd = Random((today * 31 + round) * 31 + level.ordinal)
        val trendTexts = trending.map { it.answer }.toSet()
        val all = (trending + lexicon.filter { it.answer !in trendTexts }).distinctBy { it.answer }
        // A trend word one level above the learner's is still fine; more than that is not.
        fun allowed(w: Word) = harder || w.level.ordinal <= level.ordinal + (if (w.trendTopic != null) 1 else 0)
        val due = all.filter { w -> progress[w.text]?.let { it.dueDay <= today || (it.unknown && w.text !in avoid) } == true }
            .sortedWith(compareBy({ !progress.getValue(it.text).unknown }, { -progress.getValue(it.text).misses }, { progress.getValue(it.text).dueDay }))
        val (newTrend, newBase) = all.filter { it.text !in progress && allowed(it) }.partition { it.answer in trendTexts }
        val fresh = newTrend.take(maxTrending) + newBase.shuffled(rnd).sortedBy { if (it.level <= level) level.ordinal - it.level.ordinal else 10 + it.level.ordinal }
        val dueShare = minOf(due.size, maxOf(repeats, count - fresh.size))
        val chosen = due.take(dueShare) + fresh.take(count - dueShare)
        val again = all.filter { it.text in progress && it !in chosen }.shuffled(rnd).sortedBy { it.text in avoid }
        return chosen + again.take(count - chosen.size)
    }
}

enum class ClueStage { TRANSLATION, GAP, DEFINITION }
enum class HintKind { TRANSLATION, GAP, DEFINITION, SYNONYM, FIRST_LETTER }

object Clues {
    /** The clue gets harder as the word gets better known. */
    fun stage(p: Progress?): ClueStage = when (p?.box ?: 0) {
        0, 1 -> ClueStage.TRANSLATION
        2, 3 -> ClueStage.GAP
        else -> ClueStage.DEFINITION
    }

    fun clue(w: Word, stage: ClueStage, lang: ClueLanguage): String = when (stage) {
        ClueStage.TRANSLATION -> w.translation(lang)
        ClueStage.GAP -> w.gapSentence
        ClueStage.DEFINITION -> w.definition
    }

    /** Shown below a translation, so that learners also meet the word in German, above all when both languages share it. */
    fun description(w: Word, stage: ClueStage): String? = w.definition.takeIf { stage == ClueStage.TRANSLATION }

    /** Hints for a word that is only heard. */
    val LISTEN_LADDER = listOf(HintKind.TRANSLATION, HintKind.DEFINITION, HintKind.GAP, HintKind.FIRST_LETTER)

    /** Hints in the order they are offered. Never repeats what the clue already shows. */
    fun ladder(w: Word, stage: ClueStage): List<HintKind> = buildList {
        if (stage == ClueStage.GAP) add(HintKind.DEFINITION)  // the other two already show it
        if (w.synonyms.isNotEmpty()) add(HintKind.SYNONYM)
        if (stage != ClueStage.GAP) add(HintKind.GAP)
        if (stage != ClueStage.TRANSLATION) add(HintKind.TRANSLATION)
        add(HintKind.FIRST_LETTER)
    }

    fun text(w: Word, h: HintKind, lang: ClueLanguage): String = when (h) {
        HintKind.TRANSLATION -> w.translation(lang)
        HintKind.GAP -> w.gapSentence
        HintKind.DEFINITION -> w.definition
        HintKind.SYNONYM -> w.synonyms.joinToString(", ")
        HintKind.FIRST_LETTER -> w.answer.take(1) + " …"
    }
}

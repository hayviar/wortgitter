package at.wortgitter.core

import kotlinx.serialization.Serializable
import java.text.Normalizer
import kotlin.random.Random

/** Spaced-repetition state. Days are counted since 1970-01-01. */
@Serializable
data class Progress(val box: Int, val dueDay: Long, val seen: Int)

object Scheduler {
    /** Days until the next review for each box. */
    val INTERVALS = listOf(1, 2, 4, 8, 16, 35, 90)
    const val MASTERED_BOX = 5

    fun review(old: Progress?, hintsUsed: Int, revealed: Boolean, today: Long): Progress {
        // Extra practice before the due day must not push a word further away; only a failure counts.
        if (old != null && today < old.dueDay && !revealed && hintsUsed <= 1) return old.copy(seen = old.seen + 1)
        val box = old?.box ?: 0
        val next = when {
            revealed -> 0
            hintsUsed == 0 -> box + 1
            hintsUsed == 1 -> box
            else -> box - 1
        }.coerceIn(0, INTERVALS.lastIndex)
        return Progress(next, today + INTERVALS[next], (old?.seen ?: 0) + 1)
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
    EVERYDAY(setOf("food", "home", "people", "time")),
    WORK(setOf("work", "economy", "education")),
    TRAVEL(setOf("travel")),
    HEALTH(setOf("health")),
    NATURE(setOf("nature", "weather", "science")),
    CULTURE(setOf("culture", "sport"));

    fun fits(w: Word) = this == MIXED || w.theme in themes || (this == NEWS && w.trendTopic != null)
}

/** Areas of the words for the B1 exam. The words themselves are in exam-b1.txt. */
enum class ExamArea { ALL, OFFICE, WORK, HEALTH, HOME, SOCIETY }

object ExamWords {
    /** One area per line: "OFFICE|word, word". ALL holds every word. */
    fun parse(text: String): Map<ExamArea, Set<String>> {
        val areas = text.lineSequence().filter { "|" in it && !it.startsWith("#") }
            .associate { ExamArea.valueOf(it.substringBefore("|")) to it.substringAfter("|").split(",").map(String::trim).toSet() }
        return areas + (ExamArea.ALL to areas.values.flatten().toSet())
    }
}

object Planner {
    /** Only words of the exam list, whatever the learner's own level is. */
    fun pickExam(
        lexicon: List<Word>, words: Set<String>, progress: Map<String, Progress>, today: Long,
        round: Int = 0, avoid: Set<String> = emptySet(), count: Int = 9,
    ): List<Word> = choose(lexicon.filter { it.text in words }, emptyList(), progress, Level.B1, today, round, avoid, count, 0)

    /**
     * Words for one grid: about 70 % due reviews (most overdue first) and 30 % new ones, gaps filled from either side.
     * When neither is left, already known words are practised again. [round] varies the choice between grids of one day;
     * [avoid] holds the words of the previous grid.
     */
    fun pick(
        lexicon: List<Word>, trending: List<Word>, progress: Map<String, Progress>, level: Level, today: Long,
        round: Int = 0, topic: Topic = Topic.MIXED, avoid: Set<String> = emptySet(), count: Int = 9,
    ): List<Word> {
        val themed = choose(lexicon.filter(topic::fits), trending.filter(topic::fits), progress, level, today, round, avoid, count,
            if (topic == Topic.NEWS) count else 3)
        if (themed.size == count || topic == Topic.MIXED) return themed
        val used = themed.map { it.answer }.toSet()
        return themed + choose(lexicon.filter { it.answer !in used }, emptyList(), progress, level, today, round, avoid, count - themed.size, 0)
    }

    private fun choose(
        lexicon: List<Word>, trending: List<Word>, progress: Map<String, Progress>, level: Level, today: Long,
        round: Int, avoid: Set<String>, count: Int, maxTrending: Int,
    ): List<Word> {
        val rnd = Random((today * 31 + round) * 31 + level.ordinal)
        val trendTexts = trending.map { it.answer }.toSet()
        val all = (trending + lexicon.filter { it.answer !in trendTexts }).distinctBy { it.answer }
        // A trend word one level above the learner's is still fine; more than that is not.
        fun allowed(w: Word) = w.level.ordinal <= level.ordinal + (if (w.trendTopic != null) 1 else 0)
        val due = all.filter { w -> progress[w.text]?.let { it.dueDay <= today } == true }
            .sortedBy { progress.getValue(it.text).dueDay }
        val (newTrend, newBase) = all.filter { it.text !in progress && allowed(it) }.partition { it.answer in trendTexts }
        val fresh = newTrend.take(maxTrending) + newBase.shuffled(rnd).sortedByDescending { it.level }
        val dueShare = minOf(due.size, maxOf(count * 7 / 10, count - fresh.size))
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

    /** Same, but a translation spelled (almost) like the German word, e.g. "regional" or "respect", is no clue: the gap sentence replaces it. */
    fun stage(planned: ClueStage, w: Word, lang: ClueLanguage): ClueStage =
        if (planned == ClueStage.TRANSLATION && givesAway(w, lang)) ClueStage.GAP else planned

    /** True if a word of the translation differs from the answer in at most one letter out of five. */
    fun givesAway(w: Word, lang: ClueLanguage): Boolean {
        val answer = plain(w.text)
        return LETTERS.findAll(w.translation(lang)).any { distance(answer, plain(it.value)) * 5 <= answer.length }
    }

    private val LETTERS = Regex("\\p{L}+")
    private val ACCENTS = Regex("\\p{M}+")

    /** Ignores accents and spellings that differ only by language: Musik/music, Foto/photo, Hobby/hobi. */
    private fun plain(s: String) = Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD).replace(ACCENTS, "")
        .replace("ß", "ss").replace("ph", "f").replace('c', 'k').replace('y', 'i')

    /** Number of letters to change, add or remove. */
    private fun distance(a: String, b: String): Int {
        var row = IntArray(b.length + 1) { it }
        for (i in a.indices) {
            val next = IntArray(b.length + 1); next[0] = i + 1
            for (j in b.indices) next[j + 1] = minOf(row[j + 1] + 1, next[j] + 1, row[j] + if (a[i] == b[j]) 0 else 1)
            row = next
        }
        return row[b.length]
    }

    fun clue(w: Word, stage: ClueStage, lang: ClueLanguage): String = when (stage) {
        ClueStage.TRANSLATION -> w.translation(lang)
        ClueStage.GAP -> w.gapSentence
        ClueStage.DEFINITION -> w.definition
    }

    /** Hints in the order they are offered. Never repeats what the clue already shows; a translation that gives the word away comes last. */
    fun ladder(w: Word, stage: ClueStage, lang: ClueLanguage): List<HintKind> = buildList {
        if (stage != ClueStage.DEFINITION) add(HintKind.DEFINITION)
        if (w.synonyms.isNotEmpty()) add(HintKind.SYNONYM)
        if (stage != ClueStage.GAP) add(HintKind.GAP)
        val last = givesAway(w, lang)
        if (stage != ClueStage.TRANSLATION && !last) add(HintKind.TRANSLATION)
        add(HintKind.FIRST_LETTER)
        if (stage != ClueStage.TRANSLATION && last) add(HintKind.TRANSLATION)
    }

    fun text(w: Word, h: HintKind, lang: ClueLanguage): String = when (h) {
        HintKind.TRANSLATION -> w.translation(lang)
        HintKind.GAP -> w.gapSentence
        HintKind.DEFINITION -> w.definition
        HintKind.SYNONYM -> w.synonyms.joinToString(", ")
        HintKind.FIRST_LETTER -> w.answer.take(1) + " …"
    }
}

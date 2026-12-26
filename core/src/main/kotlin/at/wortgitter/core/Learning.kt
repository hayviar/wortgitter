package at.wortgitter.core

import kotlin.random.Random

/** Spaced-repetition state. Days are counted since 1970-01-01. */
data class Progress(val box: Int, val dueDay: Long, val seen: Int)

object Scheduler {
    /** Days until the next review for each box. */
    val INTERVALS = listOf(1, 2, 4, 8, 16, 35, 90)
    const val MASTERED_BOX = 5

    fun review(old: Progress?, hintsUsed: Int, revealed: Boolean, today: Long): Progress {
        val box = old?.box ?: 0
        val next = when {
            revealed -> 0
            hintsUsed == 0 -> box + 1
            hintsUsed == 1 -> box
            else -> box - 1
        }.coerceIn(0, INTERVALS.lastIndex)
        return Progress(next, today + INTERVALS[next], (old?.seen ?: 0) + 1)
    }

    fun encode(p: Map<String, Progress>): String =
        p.entries.joinToString("\n") { (w, v) -> "$w|${v.box}|${v.dueDay}|${v.seen}" }

    fun decode(s: String): Map<String, Progress> = s.lineSequence().mapNotNull { line ->
        val c = line.split("|")
        if (c.size != 4) null
        else c[0] to Progress(c[1].toIntOrNull() ?: return@mapNotNull null,
            c[2].toLongOrNull() ?: return@mapNotNull null, c[3].toIntOrNull() ?: return@mapNotNull null)
    }.toMap()
}

object DailyPlanner {
    /**
     * Words for one day: about 70 % due reviews (most overdue first) and 30 % new ones.
     * Up to [maxTrending] new words come from the news feed. Gaps on either side are filled from the other.
     */
    fun pick(
        lexicon: List<Word>, trending: List<Word>, progress: Map<String, Progress>,
        level: Level, today: Long, count: Int = 9, maxTrending: Int = 3,
    ): List<Word> {
        val rnd = Random(today * 31 + level.ordinal)
        val trendTexts = trending.map { it.text }.toSet()
        val all = trending + lexicon.filter { it.text !in trendTexts }
        val due = all.filter { w -> progress[w.text]?.let { it.dueDay <= today } == true }
            .sortedBy { progress.getValue(it.text).dueDay }
        // A trend word one level above the learner's is still fine; more than that is not.
        val newTrend = trending.filter { it.text !in progress && it.level.ordinal <= level.ordinal + 1 }.take(maxTrending)
        val newBase = lexicon.filter { it.text !in progress && it.text !in trendTexts && it.level <= level }
            .shuffled(rnd).sortedByDescending { it.level }
        val fresh = newTrend + newBase
        val dueShare = minOf(due.size, maxOf(count * 7 / 10, count - fresh.size))
        val chosen = due.take(dueShare) + fresh.take(count - dueShare)
        val early = all.filter { it.text in progress && it !in chosen }.sortedBy { progress.getValue(it.text).dueDay }
        return (chosen + early.take(count - chosen.size)).distinctBy { it.answer }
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

    /** Hints in the order they are offered. Never repeats what the clue already shows. */
    fun ladder(w: Word, stage: ClueStage): List<HintKind> = buildList {
        if (stage != ClueStage.DEFINITION) add(HintKind.DEFINITION)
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

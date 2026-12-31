package at.wortgitter.core

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.IsoFields

/** Unknown fields and languages from a newer app version on another device are ignored instead of failing. */
val SaveJson = Json { ignoreUnknownKeys = true; coerceInputValues = true; encodeDefaults = true }

@Serializable
data class GameSlot(
    val word: String, val row: Int, val col: Int, val across: Boolean, val number: Int,
    val stage: ClueStage, val hints: Int = 0, val revealed: Boolean = false, val solved: Boolean = false,
)

/** One grid, open or finished. It stores the layout, so later versions of the generator cannot change it. */
@Serializable
data class Game(
    val id: String, val startedAt: Long, val updatedAt: Long, val level: Level, val topic: Topic, val slots: List<GameSlot>,
    val finishedAt: Long? = null,
    /** Typed letters of an open grid as "row,col,letter" joined by ";". */
    val letters: String = "",
    /** Full rows of the news words in this grid, because tomorrow's feed no longer has them. */
    val newsWords: List<String> = emptyList(),
    /** Set for a grid of exam words. Its topic is MIXED, so versions before 0.11 can still read it. */
    val exam: ExamArea? = null,
    /** Set for a grid of job words, in the same way. */
    val job: JobArea? = null,
    /** Set for a black-and-white puzzle from [BigGrid]. It can also be about a topic, exam or job. */
    val big: Boolean = false,
    /** Set for a grid of the learner's own words. */
    val own: OwnList? = null,
    /** The clues are heard, not read. */
    val listen: Boolean = false,
) {
    val solvedCount: Int get() = slots.count { it.solved }
    /** 10 per word, 2 less per hint, nothing for a revealed word. */
    val points: Int get() = slots.sumOf { if (!it.solved || it.revealed) 0 else (10 - 2 * it.hints).coerceAtLeast(2) }

    companion object {
        /** The better copy of the same grid. The result does not depend on the order of the arguments. */
        fun merge(a: Game, b: Game): Game = maxOf(a, b, compareBy({ it.finishedAt != null }, { it.updatedAt }, { it.toString() }))
    }
}

/** Language of buttons and texts. [ClueLanguage] is separate: it is the language words are explained in. */
enum class AppLanguage { DE, EN, AR, UK, ID }

/** Everything about a learner except the grids. */
@Serializable
data class Profile(
    val app: AppLanguage = AppLanguage.DE, val language: ClueLanguage = ClueLanguage.EN, val level: Level = Level.A1,
    /** Name in the weekly ranking; empty = not taking part. */
    val nickname: String = "",
    val settingsAt: Long = 0,
    val progress: Map<String, Progress> = emptyMap(),
    /** Days since 1970-01-01 with a finished quick or grammar round. They count for the streak like days with a finished grid. */
    val roundDays: Set<Long> = emptySet(),
    /** Grammar questions by [GrammarItem.key]. */
    val grammar: Map<String, Progress> = emptyMap(),
    /** Words with a star and when it was set. A negative time means that the star was taken away then. */
    val saved: Map<String, Long> = emptyMap(),
    /** The Bundesland whose words come first in the dialect section. */
    val region: Region? = null,
    /** Every finished round since 0.44: when it ended, and "KIND right/all", for example "QUICK 7/10". Not shown yet; it is for a calendar with points.
     *  One entry per round, so that rounds on two devices on the same day add up. */
    val rounds: Map<Long, String> = emptyMap(),
) {
    fun withRound(kind: String, results: List<Boolean>, now: Long, today: Long) =
        copy(roundDays = roundDays + today, rounds = rounds + (now to "$kind ${results.count { it }}/${results.size}"))

    companion object {
        fun merge(a: Profile, b: Profile): Profile {
            val settings = maxOf(a, b, compareBy({ it.settingsAt }, { "${it.app}${it.language}${it.level}${it.nickname}${it.region}" }))
            val best = compareBy<Progress>({ it.seen }, { it.dueDay }, { it.box }, { it.misses })
            fun join(x: Map<String, Progress>, y: Map<String, Progress>) = (x.keys + y.keys).sorted().associateWith { listOfNotNull(x[it], y[it]).maxWith(best) }
            return settings.copy(progress = join(a.progress, b.progress), grammar = join(a.grammar, b.grammar), roundDays = (a.roundDays + b.roundDays).toSortedSet(),
                rounds = (a.rounds.keys + b.rounds.keys).sorted().associateWith { listOfNotNull(a.rounds[it], b.rounds[it]).max() },
                saved = (a.saved.keys + b.saved.keys).sorted().associateWith { listOfNotNull(a.saved[it], b.saved[it]).maxWith(compareBy({ kotlin.math.abs(it) }, { it })) })
        }
    }
}

object Stats {
    private fun day(ms: Long, zone: ZoneId): LocalDate = Instant.ofEpochMilli(ms).atZone(zone).toLocalDate()

    fun activeDays(games: Collection<Game>, zone: ZoneId): Set<LocalDate> =
        games.mapNotNull { g -> g.finishedAt?.let { day(it, zone) } }.toSet()

    /** Days with a finished grid or quick round in a row. Missing a single day does not break the streak. */
    fun streak(days: Set<LocalDate>, today: LocalDate): Int {
        var n = 0
        var last = today
        for (d in days.filter { it <= today }.sortedDescending()) {
            if (d < last.minusDays(2)) break
            n++; last = d
        }
        return n
    }

    fun week(ms: Long): String = Instant.ofEpochMilli(ms).atZone(ZoneId.of("UTC")).let {
        "%d-W%02d".format(java.util.Locale.ROOT, it.get(IsoFields.WEEK_BASED_YEAR), it.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR))
    }

    /** Every week in which a ranking entry can exist: from the first version with accounts until now. */
    fun allWeeks(now: Long): List<String> =
        generateSequence(1797811200000L) { it + 7 * 86_400_000L }.takeWhile { it <= now }.map(::week).toList()

    fun weekPoints(games: Collection<Game>, now: Long): Int = games.filter { week(it.startedAt) == week(now) }.sumOf { it.points }
}

object Nickname {
    private val OK = Regex("[\\p{L}0-9][\\p{L}0-9 ._-]{1,18}[\\p{L}0-9]")
    /** Same rule as in firebase/firestore.rules. */
    fun isValid(s: String) = OK.matches(s)
}

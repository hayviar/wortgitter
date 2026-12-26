package at.wortgitter.core

import java.io.File
import kotlin.test.*

class CoreTest {
    private val words = WordFile.parse(File(System.getProperty("contentDir"), "words.txt").readText())

    @Test fun bundledWordsAreValidAndUnique() {
        assertEquals(words.size, words.map { it.answer }.toSet().size)
        Level.entries.forEach { l -> assertTrue(words.count { it.level == l } >= 30, "$l") }
        // A definition must not give the answer away, and Arabic fields must contain Arabic.
        words.forEach { w ->
            assertFalse(Regex("\\b${w.text}\\b", RegexOption.IGNORE_CASE).containsMatchIn(w.definition), w.text)
            assertTrue(w.ar.any { it in '\u0600'..'\u06FF' } && w.sentenceAr.any { it in '\u0600'..'\u06FF' }, w.text)
        }
    }

    @Test fun currentTrendFileIsFullyReadable() {
        val feed = WordFile.parse(File(System.getProperty("contentDir"), "trends.txt").readText())
        println("trend words accepted: ${feed.size}")
        assertTrue(feed.isNotEmpty() && feed.all { it.trendTopic != null && it.trendUrl != null })
    }

    @Test fun sharpSStaysOneLetter() = assertEquals("STRAẞE", Word.gridForm("Straße"))

    /** Every run of 2+ letters on the finished board must be one of the placed words. */
    private fun assertLegal(g: Grid) {
        val placed = g.placements.map { it.word }.toSet()
        fun runs(lines: Int, len: Int, at: (Int, Int) -> Char?) = (0 until lines).flatMap { l ->
            (0 until len).map { at(l, it) ?: ' ' }.joinToString("").split(" ").filter { it.length > 1 }
        }
        val found = runs(g.rows, g.cols) { r, c -> g.solution[r to c] } + runs(g.cols, g.rows) { c, r -> g.solution[r to c] }
        assertEquals(placed.sorted(), found.sorted())
        assertTrue(g.rows <= 10 && g.cols <= 10)
        val seen = mutableSetOf(g.solution.keys.first()); val todo = ArrayDeque(seen)
        while (todo.isNotEmpty()) { val (r, c) = todo.removeFirst()
            listOf(r + 1 to c, r - 1 to c, r to c + 1, r to c - 1).filter { it in g.solution && seen.add(it) }.forEach(todo::add) }
        assertEquals(g.solution.size, seen.size, "grid is connected")
    }

    @Test fun wordInsideAnotherIsNotHidden() = repeat(50) {
        assertLegal(GridGenerator.generate(listOf("APFEL", "ERDAPFEL", "SUPPE", "REGEN"), it.toLong(), attempts = 20))
    }

    @Test fun ninetyDaysOfLearning() {
        for (level in Level.entries) {
            var progress = mapOf<String, Progress>()
            val sizes = mutableListOf<Int>(); var worst = 0L
            for (day in 20000L until 20090L) {
                val pick = DailyPlanner.pick(words, emptyList(), progress, level, day)
                assertEquals(9, pick.size)
                assertTrue(pick.all { it.level <= level })
                val t = System.nanoTime()
                val g = GridGenerator.generate(pick.map { it.answer }, day)
                worst = maxOf(worst, System.nanoTime() - t)
                assertLegal(g); sizes += g.placements.size
                assertEquals(g.placements, GridGenerator.generate(pick.map { it.answer }, day).placements)
                g.placements.forEach { p ->
                    val w = pick.first { it.answer == p.word }
                    progress = progress + (w.text to Scheduler.review(progress[w.text], (day % 3).toInt(), day % 7 == 0L, day))
                }
            }
            println("$level: avg ${sizes.average()} min ${sizes.min()} words/grid, slowest ${worst / 1_000_000} ms, seen ${progress.size}")
            assertTrue(sizes.min() >= 6)
        }
    }

    @Test fun reviewsTakeSeventyPercentAndTrendsComeFirst() {
        val a1 = words.filter { it.level == Level.A1 }
        val progress = a1.take(20).associate { it.text to Progress(1, 100, 1) }
        val trend = words.filter { it.level == Level.A2 }.take(2).map { it.copy(trendTopic = "x") }
        val pick = DailyPlanner.pick(words, trend, progress, Level.A1, 101)
        assertEquals(6, pick.count { it.text in progress })
        assertEquals(2, pick.count { it.trendTopic != null })
        assertTrue(DailyPlanner.pick(words, words.filter { it.level == Level.B1 }, emptyMap(), Level.A1, 1).none { it.level == Level.B1 })
    }

    @Test fun schedulerAndPersistence() {
        val a = Scheduler.review(null, 0, false, 100)
        assertEquals(Progress(1, 102, 1), a)
        assertEquals(0, Scheduler.review(a.copy(box = 5), 0, true, 100).box)
        assertEquals(6, Scheduler.review(a.copy(box = 6), 0, false, 100).box)
        val m = mapOf("Straße" to a)
        assertEquals(m, Scheduler.decode(Scheduler.encode(m) + "\ngarbage\na|b|c|d"))
    }

    @Test fun hintsNeverRepeatTheClue() = words.forEach { w ->
        ClueStage.entries.forEach { s -> assertFalse(s.name in Clues.ladder(w, s).map { it.name }) }
        assertFalse(w.gapSentence.contains("[")); assertEquals(w.sentence.length - 2, w.fullSentence.length)
    }

    @Test fun badFeedRowsAreSkipped() {
        val good = File(System.getProperty("contentDir"), "words.txt").readLines()[1] + "|Thema|https://example.at/x"
        val got = WordFile.parseLenient("# date\n$good\nbroken|row\n" + good.replace("https", "javascript"))
        assertEquals(listOf("https://example.at/x", null), got.map { it.trendUrl })
        assertEquals(got, got.map { WordFile.parseLine(WordFile.encode(it)) })
    }
}

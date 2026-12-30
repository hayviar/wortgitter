package at.wortgitter.core

import java.io.File
import kotlin.test.*

class DialectTest {
    private val text = File(System.getProperty("contentDir"), "dialect.txt").readText()
    private val words = Dialect.parse(text)

    @Test fun everyRowIsRead() {
        assertEquals(text.lines().count { "|" in it && !it.startsWith("#") }, words.size)
        assertTrue(words.count { it.official } >= 60 && words.count { it.regions.isEmpty() } >= 150)
        Region.entries.forEach { r -> assertTrue(words.count { r in it.regions } >= 9, r.title) }
        assertTrue(words.none { it.official && it.tone != Tone.NEUTRAL })
    }

    @Test fun brokenRowsAreLeftOut() = assertEquals(listOf("a"), Dialect.parse("# x|y\na|S|AT|N|1|b|c|d|e|f|g|h|i|j|k|l\nb|S|XX|N|1|b|c|d|e|f|g|h|i|j|k|l\nc|S\na|D|W|N|1|b|c|d|e|f|g|h|i|j|k|l").map { it.word })

    /** Every question has one right answer: no option is another name for the same thing. */
    @Test fun questions() = ClueLanguage.entries.forEach { l ->
        for ((mine, region) in (listOf(null) + Region.entries).map { Dialect.of(words, it) to it }) {
            val items = Dialect.questions(mine, l); assertEquals(mine.size * 2, items.size, "$region")
            assertEquals(items.size, items.map { it.key }.toSet().size)
            items.forEach { i -> assertEquals(3, i.wrong.toSet().size, i.key); assertFalse(i.right in i.wrong, i.key) }
        }
        val q = Dialect.questions(words, l).associateBy { it.key }
        assertTrue("das Mädchen" !in q.getValue("A1-DIA-die Gitsch-s").wrong); assertTrue(q.getValue("A1-DIA-die Bim-m").wrong.none { it == words.first { w -> w.word == "die Tramway" }.meanings[l.ordinal] })
    }

    @Test fun standardGermanIsAskedLater() {
        val items = Dialect.questions(words, ClueLanguage.EN); val first = items[0]
        assertTrue(Dialect.next(items, emptyMap()).all { it.word.endsWith("-m") })
        assertTrue(Dialect.next(items, mapOf(first.key to Progress(box = 0, dueDay = 0, seen = 1)))[0].word.endsWith("-m"))
        assertTrue(Dialect.next(items, mapOf(first.key to Progress(box = 1, dueDay = 1, seen = 1)))[0].word.endsWith("-s"))
    }

    /** Questions are made while the learner waits. Four times the words may take about four times as long, not sixteen times. */
    @Test fun manyWordsStayFast() {
        val many = (1..8).flatMap { n -> words.map { it.copy(word = it.word + n) } }
        fun time(list: List<DialectWord>) = (1..5).minOf { kotlin.time.measureTime { Dialect.questions(list, ClueLanguage.EN) } }
        time(many)  // warm up
        assertTrue(time(many) < time(many.take(many.size / 4)) * 10 + kotlin.time.Duration.parse("20ms"))
    }
}

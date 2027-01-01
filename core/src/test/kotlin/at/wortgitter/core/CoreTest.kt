package at.wortgitter.core

import java.io.File
import kotlin.random.Random
import kotlin.test.*

class CoreTest {
    private val words = WordFile.parse(File(System.getProperty("contentDir"), "words.txt").readText())

    @Test fun bundledWordsAreValidAndUnique() {
        assertEquals(words.size, words.map { it.answer }.toSet().size)
        Level.entries.forEach { l -> assertTrue(words.count { it.level == l } >= 300, "$l") }
        // A definition must not give the answer away, and Arabic fields must contain Arabic.
        words.forEach { w ->
            assertFalse(Regex("\\b${w.text}\\b", RegexOption.IGNORE_CASE).containsMatchIn(w.definition), w.text)
            assertTrue(w.ar.any { it in '\u0600'..'\u06FF' } && w.sentenceAr.any { it in '\u0600'..'\u06FF' }, w.text)
        }
    }

    @Test fun currentTrendFileIsFullyReadable() {
        val feed = WordFile.parse(File(System.getProperty("contentDir"), "trends.txt").readText())
        println("trend words accepted: ${feed.size}")  // a trend from X may have no article to link to
        assertTrue(feed.isNotEmpty() && feed.all { it.trendTopic != null } && feed.count { it.trendUrl == null } <= feed.size / 4)
    }

    @Test fun newsCollectionIsReadable() {
        val news = WordFile.parse(File(System.getProperty("contentDir"), "news-words.txt").readText())
        assertTrue(news.isNotEmpty() && news.all { it.trendTopic == null && it.trendUrl == null })
    }

    @Test fun sharpSStaysOneLetter() = assertEquals("STRAẞE", Word.gridForm("Straße"))

    /** Every run of 2+ letters on the finished board must be one of the placed words. */
    private fun assertLegal(g: Grid, maxRows: Int = GridGenerator.MAX_ROWS) {
        val placed = g.placements.map { it.word }.toSet()
        fun runs(lines: Int, len: Int, at: (Int, Int) -> Char?) = (0 until lines).flatMap { l ->
            (0 until len).map { at(l, it) ?: ' ' }.joinToString("").split(" ").filter { it.length > 1 }
        }
        val found = runs(g.rows, g.cols) { r, c -> g.solution[r to c] } + runs(g.cols, g.rows) { c, r -> g.solution[r to c] }
        assertEquals(placed.sorted(), found.sorted())
        assertTrue(g.rows <= maxRows && g.cols <= GridGenerator.MAX_COLS)
        val seen = mutableSetOf(g.solution.keys.first()); val todo = ArrayDeque(seen)
        while (todo.isNotEmpty()) { val (r, c) = todo.removeFirst()
            listOf(r + 1 to c, r - 1 to c, r to c + 1, r to c - 1).filter { it in g.solution && seen.add(it) }.forEach(todo::add) }
        assertEquals(g.solution.size, seen.size, "grid is connected")
    }

    @Test fun difficultWords() {
        var p = Scheduler.review(null, 0, true, 1); assertFalse(p.difficult)
        p = Scheduler.review(p, 0, true, 1); assertTrue(p.difficult)
        for (i in 1..4) { p = Scheduler.review(p, 0, false, p.dueDay); assertTrue(p.difficult) }
        p = Scheduler.review(p, 0, false, p.dueDay); assertEquals(Scheduler.MASTERED_BOX, p.box); assertFalse(p.difficult)
        assertEquals(1, Scheduler.review(p, 0, true, p.dueDay).misses)
        assertEquals(Progress(2, 5, 7), SaveJson.decodeFromString<Progress>("""{"box":2,"dueDay":5,"seen":7}"""))  // saved before 0.21
    }

    @Test fun speechRecognition() {
        fun ok(word: String, vararg heard: String) = Speech.match(words[0].copy(text = word), heard.toList()) != null
        assertTrue(ok("Haus", "haus")); assertTrue(ok("Haus", "Maus", "das Haus")); assertTrue(ok("Spielplatz", "der Spiel Platz")); assertTrue(ok("müde", "Müde."))
        assertFalse(ok("Haus", "Maus")); assertFalse(ok("Haus")); assertFalse(ok("Haus", "")); assertFalse(ok("schön", "schon")); assertFalse(ok("Haus", "Hausaufgabe"))
        assertTrue(ok("Rad", "Rat")); assertTrue(ok("Stadt", "statt")); assertTrue(ok("dass", "das"))  // sounds the same
        assertFalse(ok("Stadt", "Staat")); assertFalse(ok("Staat", "Stadt")); assertFalse(ok("offen", "Ofen")); assertFalse(ok("Ofen", "offen")); assertFalse(ok("beten", "Betten"))
        assertEquals("das Haus", Speech.match(words[0].copy(text = "Haus"), listOf("Maus", "das Haus", "Haus")))
        for (w in words) assertEquals(emptyList(), words.filter { it.text != w.text && setOf(it.text, w.text) != setOf("Rad", "Rat") && Speech.match(w, listOf(it.text)) != null }.map { it.text }, w.text)
        for (w in words) assertNotNull(Speech.match(w, listOf(listOfNotNull(w.article, w.text).joinToString(" "))), w.text)
    }

    @Test fun spokenSentences() {
        val said = "Der Film beginnt um acht."
        assertTrue(Speech.compare(said, listOf("der film beginnt um 8")).good)
        val h = Speech.compare(said, listOf("ganz anders", "der Film um acht"))
        assertEquals(listOf("beginnt"), h.words.filter { !it.second }.map { it.first }); assertTrue(h.good); assertEquals("der Film um acht", h.guess)
        assertFalse(Speech.compare(said, listOf("acht um beginnt Film der")).good)
        assertFalse(Speech.compare(said, emptyList()).good); assertFalse(Speech.compare(said, listOf("")).good)
        for (w in words) assertTrue(Speech.compare(w.fullSentence, listOf(w.fullSentence)).words.all { it.second }, w.text)
    }

    @Test fun search() {
        fun first(q: String, l: ClueLanguage = ClueLanguage.EN) = Search.find(words, q, l).firstOrNull()?.text
        val muede = words.first { it.text == "müde" }
        listOf("müde", "MUDE", "muede", "tired").forEach { assertEquals("müde", first(it), it) }
        assertEquals("müde", first(muede.uk, ClueLanguage.UK)); assertEquals("müde", first(muede.id, ClueLanguage.ID))
        assertTrue(muede in Search.find(words, muede.ar, ClueLanguage.AR))
        assertEquals("Haus", first("Häuser")); assertTrue(Search.find(words, "ging", ClueLanguage.EN).any { it.text == "gehen" })
        assertEquals(emptyList(), Search.find(words, "  ", ClueLanguage.EN)); assertEquals(emptyList(), Search.find(words, "xyzq", ClueLanguage.EN))
        assertTrue(Search.find(words, "e", ClueLanguage.EN).size <= Search.LIMIT)
        for (w in words) assertTrue(w in Search.find(words, w.text, ClueLanguage.EN), w.text)
    }

    @Test fun bigPuzzles() {
        for (level in listOf(Level.A2, Level.B1)) {
            val rows = BigGrid.rows(level); var last = listOf<Set<String>>(); var used = 0; var repeated = 0; var blacks = 0.0
            for (seed in 0L until 40L) {
                val due = words.filter { it.level <= level }.shuffled(Random(seed)).take(40).map { it.text }.toSet()
                val wanted = Planner.wanted(words, emptyList(), due.associateWith { Progress(1, 5, 1) }, level, 10, last.flatten().toSet())
                assertTrue(words.filter { it.answer in wanted }.all { it.level <= level })
                val g = assertNotNull(BigGrid.generate(wanted, rows, seed), "$level $seed")
                assertLegal(g, rows)
                assertEquals(rows, g.rows); assertEquals(BigGrid.COLS, g.cols)
                assertTrue(g.placements.size >= 12); assertEquals(g.placements.size, g.placements.map { it.word }.toSet().size)
                val black = 1 - g.solution.size / (g.rows * g.cols).toDouble()
                assertTrue(black < 0.40, "$level $seed: $black"); blacks += black
                if (seed < 5) assertEquals(g, BigGrid.generate(wanted, rows, seed))
                val now = words.filter { w -> g.placements.any { it.word == w.answer } }.map { it.text }.toSet()
                used += now.count { it in due }; repeated += now.count { it in last.flatten() }; last = (last + listOf(now)).takeLast(5)
            }
            println("big $level: due words per puzzle ${used / 40.0}, repeated from the last five ${repeated / 40.0}")
            println("big $level: ${blacks / 40} black"); assertTrue(blacks / 40 < 0.32)
            assertTrue(used >= 40 * 4 && repeated <= 40 * 5)
        }
        assertNull(BigGrid.generate(mapOf("APFEL" to 1, "SUPPE" to 1), 11, 1))
    }

    @Test fun bigPuzzlesOfOneList() {
        val lists = ExamArea.entries.map { File(System.getProperty("contentDir"), "exam-b1.txt").readText().let(ExamWords::parse).getValue(it) } + JobArea.entries.map { File(System.getProperty("contentDir"), "jobs.txt").readText().let(JobWords::parse).getValue(it) }
        val shares = mutableListOf<Int>(); val blacks = mutableListOf<Double>()
        val sizes = lists.flatMap { list -> (0 until 5).map { i ->
            val pick = Planner.pickFrom(words, list, emptyMap(), Level.entries[i % 3], 10, i, count = BigGrid.LIST_CHOICE)
            assertTrue(pick.all { it.text in list })
            BigGrid.ofList(pick.map { it.answer }, words.map { it.answer }, 13, i.toLong())!!.also { g ->
                assertLegal(g, 13); val own = g.placements.count { p -> pick.any { it.answer == p.word } }
                assertTrue(own >= 7, "$own"); shares += own; blacks += 1 - g.solution.size / 143.0
            }.placements.size
        } }
        println("big list puzzles: ${sizes.min()}..${sizes.max()} words, average ${sizes.average()}, from the list ${shares.min()}..${shares.max()}, average ${shares.average()}, black ${blacks.average()}")
        assertTrue(sizes.min() >= 9)
    }

    @Test fun wordInsideAnotherIsNotHidden() = repeat(50) {
        assertLegal(GridGenerator.generate(listOf("APFEL", "ERDAPFEL", "SUPPE", "REGEN"), it.toLong(), attempts = 20))
    }

    @Test fun ninetyDaysOfLearning() {
        for (level in Level.entries) {
            var progress = mapOf<String, Progress>()
            val sizes = mutableListOf<Int>(); var worst = 0L
            for (day in 20000L until 20090L) {
                val pick = Planner.pick(words, emptyList(), progress, level, day)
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

    @Test fun reviewsComeBeforeNewWordsAndTrendsComeFirst() {
        val a1 = words.filter { it.level == Level.A1 }
        val progress = a1.take(20).associate { it.text to Progress(1, 100, 1) }
        val trend = words.filter { it.level == Level.A2 }.take(2).map { it.copy(trendTopic = "x") }
        val pick = Planner.pick(words, trend, progress, Level.A1, 101)
        assertEquals(8, pick.count { it.text in progress }); assertEquals(1, pick.count { it.trendTopic != null })
        val few = Planner.pick(words, trend, progress.entries.take(4).associate { it.toPair() }, Level.A1, 101); assertEquals(4, few.count { it.text in progress }); assertEquals(2, few.count { it.trendTopic != null })
        val b1 = words.filter { it.level == Level.B1 }.map { it.copy(trendTopic = "x") }
        assertTrue(Planner.pick(words, b1, emptyMap(), Level.A1, 1).none { it.level == Level.B1 })
    }

    @Test fun missedWordsComeBackUntilTheyAreMastered() {
        fun days(first: Progress): List<Long> { var p = first; return List(7) { p.dueDay.also { d -> p = Scheduler.review(p, 0, false, d) } } }
        assertEquals(listOf(1L, 2, 4, 8, 16, 51, 141), days(Scheduler.review(null, 0, true, 0)))  // not known on day 0
        assertEquals(listOf(2L, 6, 14, 30, 65, 155, 245), days(Scheduler.review(null, 0, false, 0)))  // known at once
        // A mistake on the way starts again
        var p = Scheduler.review(null, 0, true, 0); repeat(3) { p = Scheduler.review(p, 0, false, p.dueDay) }
        assertEquals(Progress(0, p.dueDay + 1, 5, 2), Scheduler.review(p, 0, true, p.dueDay))
        // Solved once, it still comes before words that were never a problem, even if those have waited longer
        val a1 = words.filter { it.level == Level.A1 }; val missed = a1.take(4).map { it.text }.toSet()
        val progress = a1.drop(4).take(30).associate { it.text to Progress(2, 50, 3) } + missed.associateWith { Progress(1, 100, 2, 1) }
        assertTrue(Planner.pick(words, emptyList(), progress, Level.A1, 100).map { it.text }.containsAll(missed))
        val wanted = Planner.wanted(words, emptyList(), progress, Level.A1, 100); assertEquals(listOf(11, 9), listOf(a1[0], a1[10]).map { wanted.getValue(it.answer) })
    }

    @Test fun aHintMeansNotCompletelyKnown() {
        fun hint(p: Progress?, day: Long, n: Int = 1) = Scheduler.review(p, n, false, day)
        assertEquals(Progress(0, 101, 1, 1), hint(null, 100)); assertTrue(hint(null, 100).unknown)  // a new word comes back on the same day
        assertEquals(Progress(3, 104, 4, 1), hint(Progress(3, 100, 3), 100))  // stays where it was, but comes back sooner than after 8 days
        assertEquals(Progress(4, 108, 8, 1), hint(Progress(6, 100, 7), 100))  // no longer mastered
        assertEquals(Progress(4, 108, 8, 1), hint(Progress(5, 130, 7), 100))  // also if it was not due yet
        assertEquals(Progress(4, 108, 8, 1), hint(Progress(6, 100, 7), 100, 2))
        assertEquals(Progress(3, 101, 4, 1), hint(Progress(3, 101, 3), 100))  // never later than planned
        assertEquals(1, hint(hint(hint(null, 100), 101), 102).misses)  // hints alone do not make a word difficult ...
        assertEquals(2, hint(hint(null, 100, 2), 101, 2).misses)  // ... two or more at once do, like not knowing it
        // Choosing the right answer is no hint
        assertEquals(Progress(3, 108, 4), Quiz.review(Progress(3, 100, 3), QuestionKind.MEANING, true, 100))
        assertEquals(Progress(6, 190, 4), Quiz.review(Progress(6, 100, 3), QuestionKind.GAP, true, 100))
    }

    @Test fun unknownWordsComeBackFirst() {
        val a1 = words.filter { it.level == Level.A1 }; val day = 20000L
        // Five words were not known in the previous grid, three in an earlier one of the same day; many others are due
        val last = a1.take(5).map { it.text }.toSet(); val earlier = a1.drop(5).take(3).map { it.text }.toSet()
        var progress = (last + earlier).associateWith { Scheduler.review(null, 0, true, day) } + a1.drop(20).take(30).associate { it.text to Progress(2, day - 9, 3) }
        fun pick(d: Long, avoid: Set<String>) = Planner.pick(words, emptyList(), progress, Level.A1, d, avoid = avoid).map { it.text }.toSet()
        pick(day, last).let { assertTrue(it.containsAll(earlier)); assertTrue(it.none { w -> w in last }); assertEquals(1, it.count { w -> w !in progress }) }
        pick(day, earlier).let { assertTrue(it.containsAll(last)) }
        // Solved without help on the same day: known for today, asked again tomorrow
        val w = earlier.first(); val solved = Scheduler.review(progress[w], 0, false, day); assertEquals(Progress(1, day + 1, 2, 1), solved)
        assertEquals(1, Scheduler.review(solved, 0, false, day).box); assertEquals(0, Scheduler.review(progress[w], 1, false, day).box)
        progress = progress + (w to solved); assertFalse(w in pick(day, last))
        assertTrue(pick(day + 1, emptySet()).containsAll(last + earlier - w))  // the next day before all other due words
        val wanted = Planner.wanted(words, emptyList(), progress, Level.A1, day, last)
        fun weight(t: String) = wanted.getValue(words.first { it.text == t }.answer)
        assertEquals(listOf(12, -8, 9), listOf(weight((earlier - w).first()), weight(last.first()), weight(a1[20].text)))
    }

    @Test fun anyNumberOfGridsPerDay() {
        for (level in Level.entries) {
            var progress = mapOf<String, Progress>(); var last = emptySet<String>()
            repeat(80) { round ->  // far more than there are new words
                val pick = Planner.pick(words, emptyList(), progress, level, 20000, round, avoid = last)
                val texts = pick.map { it.text }.toSet()
                assertEquals(9, texts.size)
                assertTrue(texts.none { it in last }, "the same word twice in a row: $level $round")
                assertTrue(pick.all { it.level <= level })
                pick.forEach { progress = progress + (it.text to Scheduler.review(progress[it.text], 0, false, 20000)) }
                last = texts
            }
            assertTrue(progress.values.all { it.box == 1 }, "playing a lot on one day does not fake long-term knowledge")
        }
    }

    @Test fun everyWordIsExplainedInEveryLanguage() {
        val cyrillic = Regex("[а-щьюяєіїґ’]+", RegexOption.IGNORE_CASE)
        words.forEach { assertTrue(cyrillic.containsMatchIn(it.uk) && cyrillic.containsMatchIn(it.sentenceUk), it.text) }
        words.forEach { assertTrue(it.id.isNotEmpty() && it.sentenceId !in setOf("", it.sentenceEn) && !cyrillic.containsMatchIn(it.id + it.sentenceId), it.text) }
        // Rows saved by older versions lack the newer languages; English is shown instead. Rows from newer versions still work.
        val w = words[0]; val old = WordFile.parseLine(WordFile.encode(w).split("|").take(15).joinToString("|"))
        assertEquals(w.en, old.translation(ClueLanguage.UK)); assertEquals(w.sentenceEn, old.sentenceIn(ClueLanguage.UK))
        val from06 = WordFile.parseLine(WordFile.encode(w).split("|").take(17).joinToString("|"))
        assertEquals(w.uk, from06.uk); assertEquals(w.en, from06.translation(ClueLanguage.ID)); assertEquals(w.sentenceEn, from06.sentenceIn(ClueLanguage.ID))
        assertEquals("roti", w.translation(ClueLanguage.ID)); assertEquals(w, WordFile.parseLine(WordFile.encode(w) + "|neu|Neu."))
        assertEquals(w, WordFile.parseLine(WordFile.encode(w)))
    }

    @Test fun topics() = Topic.entries.forEach { t ->
        Level.entries.forEach { l ->
            val pick = Planner.pick(words, emptyList(), emptyMap(), l, 20000, topic = t)
            val fitting = words.count { t.fits(it) && it.level <= l }
            assertEquals(9, pick.map { it.answer }.toSet().size)
            assertEquals(minOf(9, fitting), pick.count(t::fits).coerceAtMost(9), "$t $l")
        }
    }

    @Test fun wordForms() {
        val all = words + WordFile.parseLenient(File(System.getProperty("contentDir"), "news-words.txt").readText())
        fun forms(w: String) = Forms.verb(all.first { it.text == w })!!
        val verbs = all.filter { it.kind == "verb" }
        for (v in verbs) {
            val f = assertNotNull(Forms.verb(v), v.text)
            val (now, past, perfect) = v.form.substringBefore(" (").removePrefix("er/sie ").split(", ")
            assertEquals(listOf(now, past, perfect), listOf(f.present[2], f.past[2], f.perfect[2]), v.text)
        }
        fun line(l: List<String?>) = l.joinToString(" ")
        for ((v, now, past) in listOf(
            Triple("sein", "bin bist ist sind seid sind", "war warst war waren wart waren"), Triple("haben", "habe hast hat haben habt haben", "hatte hattest hatte hatten hattet hatten"),
            Triple("werden", "werde wirst wird werden werdet werden", "wurde wurdest wurde wurden wurdet wurden"), Triple("müssen", "muss musst muss müssen müsst müssen", "musste musstest musste mussten musstet mussten"),
            Triple("können", "kann kannst kann können könnt können", "konnte konntest konnte konnten konntet konnten"), Triple("essen", "esse isst isst essen esst essen", "aß aßt aß aßen aßt aßen"),
            Triple("warten", "warte wartest wartet warten wartet warten", "wartete wartetest wartete warteten wartetet warteten"), Triple("fahren", "fahre fährst fährt fahren fahrt fahren", "fuhr fuhrst fuhr fuhren fuhrt fuhren"),
            Triple("braten", "brate brätst brät braten bratet braten", "briet brietest briet brieten brietet brieten"), Triple("laden", "lade lädst lädt laden ladet laden", "lud ludst lud luden ludet luden"),
            Triple("handeln", "handle handelst handelt handeln handelt handeln", "handelte handeltest handelte handelten handeltet handelten"), Triple("feiern", "feiere feierst feiert feiern feiert feiern", "feierte feiertest feierte feierten feiertet feierten"),
            Triple("spielen", "spiele spielst spielt spielen spielt spielen", "spielte spieltest spielte spielten spieltet spielten"),
            Triple("tun", "tue tust tut tun tut tun", "tat tatest tat taten tatet taten"), Triple("waschen", "wasche wäschst wäscht waschen wascht waschen", "wusch wuschst wusch wuschen wuscht wuschen"),
            Triple("wachsen", "wachse wächst wächst wachsen wachst wachsen", "wuchs wuchst wuchs wuchsen wuchst wuchsen"), Triple("öffnen", "öffne öffnest öffnet öffnen öffnet öffnen", "öffnete öffnetest öffnete öffneten öffnetet öffneten"),
            Triple("nehmen", "nehme nimmst nimmt nehmen nehmt nehmen", "nahm nahmst nahm nahmen nahmt nahmen"), Triple("heißen", "heiße heißt heißt heißen heißt heißen", "hieß hießt hieß hießen hießt hießen"),
        )) { assertEquals(now, line(forms(v).present), v); assertEquals(past, line(forms(v).past), v) }
        assertEquals(listOf("ziehe um", "ziehst um", "zieht um", "ziehen um", "zieht um", "ziehen um"), forms("umziehen").present); assertEquals("bin umgezogen", forms("umziehen").perfect[0])
        assertEquals(listOf(null, null, "passiert", null, null, "passieren"), forms("passieren").present); assertEquals("+ Dativ", forms("helfen").note)
        for (n in all.filter { it.article != null }) assertNotNull(Forms.noun(n), "${n.text}: ${n.form}")
        fun noun(w: String) = Forms.noun(all.first { it.text == w })!!
        assertTrue(noun("Esel").same); assertFalse(noun("Kind").same); assertEquals(NounForms("die Milch", null, ""), noun("Milch"))
        assertEquals(NounForms(null, "die Eltern", ""), noun("Eltern")); assertEquals(null, noun("Schulden").singular); assertEquals(NounForms("der Kunde", "die Kunden", "n-Deklination"), noun("Kunde"))
        assertEquals(listOf("groß", "größer", "am größten"), Forms.adjective(all.first { it.text == "groß" })); assertNull(Forms.adjective(all.first { it.text == "vegan" })); assertEquals(3, Forms.adjective(all.first { it.text == "nass" })!!.size)
    }

    @Test fun verbFamilies() {
        val f = Families.parse(File(System.getProperty("contentDir"), "families.txt").readText())
        val members = f.all.flatMap { it.members }
        assertEquals(25, f.all.size); assertTrue(members.size >= 200); assertEquals(members.size, members.map { it.key }.toSet().size); assertEquals(f.verbs.size, members.map { it.verb }.toSet().size); assertEquals(f.verbs.toSet(), members.map { it.key }.filter { "~" !in it }.toSet())
        for (p in f.prefixes) { assertEquals(4, p.meanings.size); assertTrue(members.any { it.prefix == p.text && it.splits }, p.text) }
        for (m in members) { assertTrue("[${m.prefix}]" in m.marked, m.verb); assertEquals(3, (m.wrong - m.prefix).toSet().size, m.verb); assertTrue((m.meanings + m.sentences).none { it.isBlank() }) }
        fun forms(v: String) = members.first { it.verb == v }.forms
        assertEquals("macht auf, machte auf, hat aufgemacht", forms("aufmachen")); assertEquals("versteht, verstand, hat verstanden", forms("verstehen")); assertEquals("gefällt, gefiel, hat gefallen", forms("gefallen"))
        val known = words.associateBy { it.text }
        for (m in members.filter { it.key == it.verb }) known[m.verb]?.let { if (m.verb != "ausziehen") assertEquals(it.form.removePrefix("er/sie "), m.forms); assertEquals(it.level, m.level, m.verb) }
        assertEquals("machen", f.of("machen")?.base); assertEquals("machen", f.of("zumachen")?.base); assertNull(f.of("lernen"))
        for (l in ClueLanguage.entries) {
            val q = f.questions(l); assertEquals(q.size, q.map { it.key }.toSet().size)
            for (i in q) { assertTrue("___" in i.question); assertEquals(if (i.topic == GrammarTopic.FAMILY_SPLIT) 1 else 3, (i.wrong.toSet() - i.right).size, i.key) }
            for (v in Level.entries) assertTrue(q.count { it.level == v } >= 60, "$v")
        }
        val row = "ab|A2|t|hat|to agree|a|b|c|Wir machen das [ab].|zu;auf;mit|x|a|b|c|"
        fun more(text: String) = Families.parse(File(System.getProperty("contentDir"), "families.txt").readText() + "\n" + text)
        for (bad in listOf("=heben|hebt\n$row", "=machen|macht|machte|gemacht\n" + row.replace("[ab]", "ab"), "=machen|macht|machte|gemacht\n" + row.replace("zu;", "ab;"), "=machen|macht|machte|gemacht\nbroken|row", "=neu|a|b|c")) more(bad).let { assertEquals(members.size, it.all.sumOf { f -> f.members.size }, bad); assertEquals(25, it.all.size) }
        val near = more("=machen|macht|machte|gemacht\n${row}zumachen;aufmachen").questions(ClueLanguage.EN).associateBy { it.word }
        assertFalse("to close" in near.getValue("abmachen-m").wrong || "to agree" in near.getValue("zumachen-m").wrong)
        val q = f.questions(ClueLanguage.EN).associateBy { it.word }
        assertEquals("steht auf" to listOf("aufsteht"), q.getValue("aufstehen-s").let { it.right to it.wrong }); assertEquals("versteht" to listOf("steht ver"), q.getValue("verstehen-s").let { it.right to it.wrong })
        // Several meanings: one entry in the list, and the sentence decides which of them is right
        val out = f.of("ausmachen")!!.verbs.getValue("ausmachen"); assertEquals(listOf("to switch off", "to arrange, to agree on", "to bother (somebody)"), out.map { it.meanings[0] })
        val arrange = f.questions(ClueLanguage.EN).first { it.word == out[1].key + "-m" }; assertTrue("Termin" in arrange.question); assertEquals("to arrange, to agree on", arrange.right); assertTrue(arrange.wrong.containsAll(listOf("to switch off", "to bother (somebody)")))
        assertEquals(1, f.questions(ClueLanguage.EN).count { it.word.startsWith("ausmachen") && it.word.endsWith("-s") })
        val around = f.of("umgehen")!!.verbs.getValue("umgehen"); assertEquals(listOf("geht um, ging um, ist umgegangen", "umgeht, umging, hat umgangen"), around.map { it.forms }); assertEquals("mit jemandem, mit etwas umgehen", around[0].use)
        val split = f.questions(ClueLanguage.EN).filter { it.word.startsWith("umgehen") && it.word.endsWith("-s") }; assertEquals(listOf("geht um", "umgeht"), split.map { it.right }); assertTrue(split.all { "(to " in it.question })
        val round = Grammar.pick(f.questions(ClueLanguage.EN), Level.A2, null, emptyMap(), emptySet(), 1, Random(1)); assertEquals(10, round.size); assertEquals(3, round.map { it.item.topic }.toSet().size)
    }

    @Test fun levelTest() {
        val items = Grammar.parse(File(System.getProperty("contentDir"), "grammar.txt").readText())
        for (lang in ClueLanguage.entries) repeat(100) { i ->
            val t = LevelTest.build(words, items, lang, Random(i))
            assertEquals(Level.entries.flatMap { l -> List(5) { l } }, t.questions.map { it.level })
            assertEquals(6, t.questions.count { it.word?.kind == QuestionKind.MEANING }); assertEquals(3, t.questions.count { it.word?.kind == QuestionKind.GAP })
            assertEquals(3, t.questions.count { it.grammar?.item?.topic == GrammarTopic.PREPOSITION }); assertEquals(6, t.questions.count { it.grammar != null })
            for (q in t.questions) {
                q.word?.let { w -> assertEquals(4, w.options.toSet().size); assertTrue(w.word in w.options && w.word.level == q.level) }
                q.grammar?.let { g -> assertEquals(4, g.options.toSet().size); assertTrue(g.item.right in g.options && g.item.level == q.level) }
            }
        }
        val hotel = words.first { it.text == "Respekt" }; assertTrue(LevelTest.looksLike(hotel, ClueLanguage.AR)); assertFalse(LevelTest.looksLike(words.first { it.text == "Tisch" }, ClueLanguage.EN))
        val test = LevelTest.build(words, items, ClueLanguage.EN, Random(1))
        /** Gives the answers (1 is right) until the test ends. */
        fun run(answers: String) = answers.fold(test) { t, c -> assertNotNull(t.question, answers); t.answer(c == '1') }.also { assertNull(it.question, answers) }.recommended
        assertEquals(Level.A1, run("000")); assertEquals(Level.A1, run("11001".take(5))); assertEquals(Level.A1, run("10100"))
        assertEquals(Level.A2, run("11110" + "000")); assertEquals(Level.A2, run("11111" + "11100")); assertEquals(Level.A2, run("11111" + "11110" + "10000"))
        assertEquals(Level.B1, run("11111" + "11110" + "11000")); assertEquals(Level.B1, run("11111" + "11111" + "10000")); assertEquals(Level.B1, run("1".repeat(15)))
        // How often each kind of learner gets the right level: knows easier levels well, half of their own, and guesses one in four of the rest
        for (own in Level.entries) {
            val rnd = Random(7); val got = (1..4000).map {
                var t = test
                while (true) { val q = t.question ?: break; t = t.answer(rnd.nextDouble() < when { q.level < own -> 0.93; q.level == own -> 0.5; else -> 0.25 }) }
                t.recommended
            }
            println("level test, $own learners: ${got.groupingBy { it }.eachCount().toSortedMap()}"); assertTrue(got.count { it == own } > 2600, "$own")
        }
    }

    @Test fun jobWords() {
        val jobs = JobWords.parse(File(System.getProperty("contentDir"), "jobs.txt").readText())
        assertEquals(JobArea.entries.toSet(), jobs.keys)
        for ((job, list) in jobs) {
            assertEquals(emptySet(), list - words.map { it.text }.toSet(), "$job"); assertTrue(list.size >= 50)
            repeat(20) { r -> val pick = Planner.pickFrom(words, list, emptyMap(), Level.B1, 20000, r); assertEquals(9, pick.size); assertLegal(GridGenerator.generate(pick.map { it.answer }, r.toLong())) }
        }
    }

    @Test fun jobWordsBeginAtTheLearnersLevel() {
        for ((job, list) in JobWords.parse(File(System.getProperty("contentDir"), "jobs.txt").readText())) for (level in Level.entries) {
            val all = words.filter { it.text in list }; val fitting = all.count { it.level <= level }
            var progress = mapOf<String, Progress>()
            val order = (0 until 12).flatMap { r -> Planner.pickFrom(words, list, progress, level, 20000, r).filter { it.text !in progress }.also { l -> progress = progress + l.associate { it.text to Progress(1, 20002, 1) } } }
            assertTrue(order.take(fitting).all { it.level <= level }, "$job $level")
            assertEquals(level, order.first().level, "$job"); assertEquals(list, order.map { it.text }.toSet())  // the harder ones follow
        }
    }

    @Test fun newsText() {
        fun s(de: String) = """{"de":"$de","en":"e","ar":"a"}"""
        fun json(url: String = "https://a.at/1", answer: Int = 1) = """{"date":"2026-12-27","title":"T","url":"$url","sentences":[${s("Der Verkehr ist heute stark.")},${s("Das Brot und der Verkehr, die Umwelt!")}],"question":"?","options":["x","y"],"answer":$answer,"future":1}"""
        val t = NewsText.parse(json())!!
        assertEquals(listOf("Umwelt"), t.words(words).map { it.text }.filter { it == "Umwelt" }); assertTrue(t.words(words).none { it.level == Level.A1 })
        assertEquals("e", t.sentences[0].translation(ClueLanguage.ID))
        assertEquals(mapOf(Region.WIEN to t), NewsText.parseRegions("""{"tried":{},"regions":{"X":1,"T":{},"W":${json()}}}""")); assertNull(NewsText.parseRegions("404"))
        assertNotNull(NewsText.parseRegions(java.io.File(System.getProperty("contentDir"), "region-news.json").readText()))
        listOf("", "404: Not Found", json(url = "javascript:x"), json(answer = 2), "{}").forEach { assertNull(NewsText.parse(it)) }
    }

    @Test fun grammar() {
        val items = Grammar.parse(File(System.getProperty("contentDir"), "grammar.txt").readText())
        assertEquals(items.size, items.map { it.key }.toSet().size)
        assertEquals(emptySet(), items.filter { it.topic != GrammarTopic.PREPOSITION }.map { it.word }.toSet() - words.map { it.text }.toSet())
        for (level in Level.entries) {
            val mine = items.filter { it.level == level }; val topics = mine.map { it.topic }.distinct()
            assertEquals(240, mine.size); assertEquals(6, topics.size)
            val first = Grammar.pick(items, level, null, emptyMap(), emptySet(), 20000, Random(1))
            assertEquals(topics.toSet(), first.map { it.item.topic }.toSet()); assertEquals(10, first.size)  // a mixed round has all topics
            for (q in first) { assertEquals(1, q.options.count { it == q.item.right }); assertEquals(q.options.size, q.options.toSet().size); assertTrue(q.item.level == level) }
            // Mistakes come first the next day.
            val wrong = first.take(3).associate { it.item.key to Scheduler.review(null, 0, true, 20000) }
            assertTrue(Grammar.pick(items, level, null, wrong, emptySet(), 20001, Random(2)).map { it.item.key }.containsAll(wrong.keys))
            for (t in listOf(null) + topics) {  // everything is asked in the end, and rounds never run out
                var p = emptyMap<String, Progress>(); val pool = mine.filter { t == null || it.topic == t }
                repeat(if (t == null) 26 else 6) { i ->
                    val qs = Grammar.pick(items, level, t, p, emptySet(), 20000, Random(i)); assertEquals(10, qs.map { it.item.key }.toSet().size)
                    assertTrue(qs.all { it.item in pool }); p = p + qs.associate { it.item.key to Scheduler.review(p[it.item.key], 0, false, 20000) }
                }
                assertEquals(pool.size, Grammar.known(pool, p), "$level $t")
            }
        }
        val known = items.filter { it.level == Level.A2 && it.topic == GrammarTopic.PLURAL }.take(4).map { it.word }.toSet()
        assertTrue(Grammar.pick(items, Level.A2, GrammarTopic.PLURAL, emptyMap(), known, 20000, Random(3)).map { it.item.word }.containsAll(known))
    }

    @Test fun quickRound() {
        val news = WordFile.parseLenient(File(System.getProperty("contentDir"), "news-words.txt").readText())
        val lexicon = (words + news).distinctBy { it.answer }
        for (lang in ClueLanguage.entries) lexicon.chunked(Quiz.SIZE).forEachIndexed { i, chunk ->
            val progress = chunk.drop(5).associate { it.text to Progress(4, 0, 4) }
            for (listening in listOf(true, false)) {
                val qs = Quiz.build(chunk, lexicon, progress, lang, listening, Random(i))
                assertEquals(chunk.toSet(), qs.map { it.word }.toSet()); assertEquals(chunk.size, qs.size)
                if (chunk.size == Quiz.SIZE) assertEquals(if (listening) listOf(4, 3, 3) else listOf(6, 4, 0), QuestionKind.entries.map { k -> qs.count { it.kind == k } })
                assertTrue(qs.filter { it.kind == QuestionKind.LISTEN }.all { it.word.text in progress || chunk.size < Quiz.SIZE })
                for (q in qs.filter { it.kind != QuestionKind.LISTEN }) {
                    assertEquals(4, q.options.map { it.answer }.toSet().size); assertEquals(1, q.options.count { it == q.word })
                    assertEquals(4, q.options.map { it.translation(lang) }.toSet().size, "$lang ${q.word.text}")
                    assertTrue(q.options.all { a -> q.options.all { b -> a == b || !Quiz.alike(a, b, lang) } })
                    assertTrue(q.options.all { it.kind == q.word.kind }, q.word.text)
                    if (q.kind == QuestionKind.GAP) assertTrue(q.options.none { it != q.word && it.theme == q.word.theme }, q.word.text)
                }
            }
        }
    }

    @Test fun quickRoundProgress() {
        assertEquals(Progress(1, 102, 1), Quiz.review(null, QuestionKind.MEANING, true, 100))
        assertEquals(Progress(0, 101, 1, 1), Quiz.review(null, QuestionKind.GAP, false, 100))
        assertEquals(Progress(4, 116, 3), Quiz.review(Progress(3, 100, 2), QuestionKind.LISTEN, true, 100))
        assertEquals(Progress(3, 108, 3), Quiz.review(Progress(3, 100, 2), QuestionKind.GAP, true, 100))  // choosing proves less than writing
        assertEquals(Progress(3, 105, 3), Quiz.review(Progress(3, 105, 2), QuestionKind.LISTEN, true, 100))  // not due yet
    }

    @Test fun examWords() {
        val exam = ExamWords.parse(File(System.getProperty("contentDir"), "exam-b1.txt").readText())
        assertEquals(ExamArea.entries.toSet(), exam.keys)
        assertEquals(emptySet(), exam.getValue(ExamArea.ALL) - words.map { it.text }.toSet())
        assertEquals(exam.getValue(ExamArea.ALL).size, (ExamArea.entries - ExamArea.ALL).sumOf { exam.getValue(it).size }, "each word is in one area")
        for ((area, list) in exam) {
            var progress = mapOf<String, Progress>(); var last = emptySet<String>()
            repeat(60) { round ->  // goes on after every word has been seen
                val pick = Planner.pickFrom(words, list, progress, Level.B1, 20000, round, last)
                assertEquals(9, pick.toSet().size); assertTrue(pick.all { it.text in list })
                val g = GridGenerator.generate(pick.map { it.answer }, round.toLong()); assertLegal(g)
                last = pick.map { it.text }.toSet()
                g.placements.forEach { p -> pick.first { it.answer == p.word }.let { progress = progress + (it.text to Scheduler.review(progress[it.text], 0, false, 20000)) } }
            }
            println("$area: ${progress.size} of ${list.size} practised after 60 grids")
            assertEquals(list, progress.keys)
        }
    }

    @Test fun everyThemeBelongsToATopic() {
        val known = Topic.entries.flatMap { it.themes }.toSet()
        assertEquals(emptySet(), words.map { it.theme }.toSet() - known)
    }

    @Test fun scheduler() {
        val a = Scheduler.review(null, 0, false, 100)
        assertEquals(Progress(1, 102, 1), a)
        assertEquals(a.copy(seen = 2), Scheduler.review(a, 0, false, 100))
        assertEquals(Progress(0, 101, 2, 1), Scheduler.review(a, 0, true, 100))
        assertEquals(Progress(2, 106, 2), Scheduler.review(a, 0, false, 102))
        assertEquals(6, Scheduler.review(a.copy(box = 6), 0, false, 102).box)
        assertEquals(mapOf("Straße" to a), Scheduler.decode("Straße|1|102|1\ngarbage\na|b|c|d"))
    }

    @Test fun hintsNeverRepeatTheClue() = words.forEach { w ->
        ClueStage.entries.forEach { s ->
            val hints = Clues.ladder(w, s)
            assertFalse(s.name in hints.map { it.name }); assertTrue(hints.size >= 2)
            // The German description is always there: as the clue, below the translation or as a hint.
            assertEquals(1, listOf(s == ClueStage.DEFINITION, Clues.description(w, s) != null, HintKind.DEFINITION in hints).count { it })
        }
        assertFalse(w.gapSentence.contains("[")); assertEquals(w.sentence.length - 2, w.fullSentence.length)
    }

    @Test fun badFeedRowsAreSkipped() {
        val good = WordFile.encode(words[0].copy(trendTopic = "Thema", trendUrl = "https://example.at/x"))
        val got = WordFile.parseLenient("# date\n$good\nbroken|row\n" + good.replace("https", "javascript"))
        assertEquals(listOf("https://example.at/x", null), got.map { it.trendUrl })
        assertEquals(got, got.map { WordFile.parseLine(WordFile.encode(it)) })
    }
}

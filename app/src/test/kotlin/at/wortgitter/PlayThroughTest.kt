package at.wortgitter

import androidx.activity.ComponentActivity
import androidx.test.core.app.ApplicationProvider
import java.io.File
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import at.wortgitter.core.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-420dpi")
class PlayThroughTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private fun shot(name: String) { rule.waitForIdle(); screenshot(name) }
    private fun tab(name: String) = rule.onNode(hasText(name) and hasClickAction() and isSelectable()).performClick()

    @Test fun ukrainianPlurals() = assertEquals(
        listOf("0 слів", "1 слово", "2 слова", "5 слів", "11 слів", "12 слів", "21 слово", "22 слова", "111 слів"),
        listOf(0, 1, 2, 5, 11, 12, 21, 22, 111).map { plural(it, "слово", "слова", "слів") })

    @Test fun german() = play("de", null, "English", "A2", German)
    @Test fun indonesian() = play("id", "Bahasa Indonesia", "Bahasa Indonesia", "A1", Indonesian)
    @Test fun ukrainian() = play("uk", "Українська", "Українська", "A1", Ukrainian)
    @Test fun english() = play("en", "English", "English", "A2", English)
    @Test fun arabic() = play("ar", "العربية", "العربية", "A1", Arabic)

    @Test @Config(qualifiers = "w360dp-h640dp-night-xhdpi") fun smallDarkPhone() {
        val vm = newModel(FakeBackend())
        vm.configure(language = ClueLanguage.AR, level = Level.B1)
        rule.setContent { WortgitterApp(vm) {} }
        shot("small-home")
        vm.newGame(Topic.MIXED); rule.waitForIdle()
        repeat(2) { rule.onNodeWithText(German.hint, substring = true).performClick() }
        shot("small-grid")
        // The first and last cell can both be brought on screen, at a tappable size.
        listOf(vm.entries.minBy { it.slot.row }.cells.first(), vm.entries.maxBy { it.cells.last().first }.cells.last()).forEach { c ->
            vm.tap(c); rule.waitForIdle()
            rule.onNodeWithContentDescription("${c.first + 1}/${c.second + 1} ").assertIsDisplayed().assertWidthIsAtLeast(29.dp)
        }
        rule.onNodeWithContentDescription("Taste ẞ").assertIsDisplayed()
        vm.solveAll(); shot("small-done")
        rule.onNodeWithText(German.another).assertIsDisplayed()
        vm.closeGame(); rule.waitForIdle()
        tab(German.profile); shot("small-profile")
        vm.configure(app = AppLanguage.UK); rule.waitForIdle()
        rule.onNodeWithText(Ukrainian.level).performScrollTo(); shot("small-settings-uk")
        tab(Ukrainian.home); shot("small-home-uk")
        vm.configure(app = AppLanguage.ID); shot("small-home-id")
        tab(Indonesian.profile); shot("small-profile-id")
    }

    private fun GameViewModel.answerCorrectly() {
        val q = round!!.question!!
        if (q.kind == QuestionKind.LISTEN) { q.word.answer.forEach(::typeLetter); checkTyped() } else pick(q.word)
    }

    @Test fun quickRound() {
        val said = mutableListOf<String>()
        val vm = newModel(); vm.configure(app = AppLanguage.DE, level = Level.A2); vm.canSpeak = true
        rule.setContent { WortgitterApp(vm) { said += it } }
        shot("quick-home")
        rule.onNodeWithText(German.quick).performClick()
        val seen = mutableSetOf<QuestionKind>(); var wrong: Word? = null
        repeat(Quiz.SIZE) { i ->
            rule.waitForIdle(); rule.onNodeWithText("${i + 1}/10").assertExists()
            val q = vm.round!!.question!!
            if (seen.add(q.kind)) {
                shot("quick-${q.kind}")
                when (q.kind) {
                    QuestionKind.LISTEN -> {
                        assertEquals("${q.word.text}. ${q.word.fullSentence}", said.last())
                        rule.onNodeWithText(German.check).assertIsNotEnabled()
                        q.word.answer.forEach { rule.onNodeWithContentDescription("Taste $it").performClick() }
                        rule.onNodeWithText(German.check).performClick()
                    }
                    QuestionKind.MEANING -> { wrong = q.word; rule.onNodeWithText(q.options.first { it != q.word }.en).performScrollTo().performClick() }
                    QuestionKind.GAP -> rule.onNodeWithText(q.word.text).performScrollTo().performClick()
                }
                shot("quick-${q.kind}-answered")
                rule.onNodeWithText(if (q.word == wrong) German.solution(listOfNotNull(q.word.article, q.word.text).joinToString(" ")) else German.correct).assertExists()
            } else vm.answerCorrectly()
            rule.waitForIdle(); rule.onNodeWithText(German.next).performClick()
        }
        assertEquals(QuestionKind.entries.toSet(), seen)
        rule.onNodeWithText("9 von 10 richtig").assertExists(); shot("quick-done")
        assertEquals(0, vm.profile.progress.getValue(wrong!!.text).box); assertEquals(10, vm.profile.progress.size)
        val saved = newModel(); assertEquals(vm.profile, saved.profile); assertEquals(1, saved.activeDays.size)  // counts for the streak, survives a restart
        val first = vm.round!!.questions.map { it.word.text }.toSet()
        rule.onNodeWithText(German.anotherRound).performClick(); rule.waitForIdle()
        assertTrue(vm.round!!.questions.none { it.word.text in first })
        while (vm.round!!.question!!.kind != QuestionKind.LISTEN) { vm.answerCorrectly(); vm.nextQuestion() }
        rule.waitForIdle(); val before = vm.round!!.question!!.word
        rule.onNodeWithText(German.noSound).performClick()
        assertEquals(before, vm.round!!.question!!.word); assertFalse(vm.round!!.answered)
        assertTrue(vm.round!!.let { it.questions.drop(it.index) }.none { it.kind == QuestionKind.LISTEN })
        rule.onNodeWithContentDescription(German.back).performClick(); rule.onNodeWithText(German.newGrid).assertExists()
    }

    @Test @Config(qualifiers = "w360dp-h640dp-night-xhdpi") fun quickRoundSmallPhone() {
        val vm = newModel(); vm.configure(app = AppLanguage.UK, language = ClueLanguage.UK, level = Level.B1); vm.canSpeak = true
        rule.setContent { WortgitterApp(vm) {} }
        shot("small-quick-home")
        val langs = mapOf(QuestionKind.LISTEN to (AppLanguage.ID to ClueLanguage.ID), QuestionKind.MEANING to (AppLanguage.UK to ClueLanguage.UK), QuestionKind.GAP to (AppLanguage.AR to ClueLanguage.AR))
        vm.newRound(); val seen = mutableSetOf<QuestionKind>()
        while (vm.round!!.question != null) {
            val q = vm.round!!.question!!
            if (seen.add(q.kind)) {
                langs.getValue(q.kind).let { (a, l) -> vm.configure(app = a, language = l) }
                shot("small-quick-${q.kind}")
                if (q.kind == QuestionKind.LISTEN) vm.giveUp() else vm.answerCorrectly()
                shot("small-quick-${q.kind}-answered"); rule.onNodeWithText(strings(vm.profile.app).next).assertIsDisplayed()
            } else vm.answerCorrectly()
            vm.nextQuestion()
        }
        vm.configure(app = AppLanguage.AR, language = ClueLanguage.AR); shot("small-quick-done")
        rule.onNodeWithText(Arabic.anotherRound).assertIsDisplayed()
        vm.canSpeak = false; vm.newRound()
        assertTrue(vm.round!!.questions.none { it.kind == QuestionKind.LISTEN })
    }

    @Test fun examSection() {
        val vm = newModel(); vm.configure(app = AppLanguage.DE, level = Level.A1)
        rule.setContent { WortgitterApp(vm) {} }
        rule.onNodeWithText(German.exam).performScrollTo(); shot("exam-home")
        rule.onNodeWithText("Ämter").performScrollTo().performClick(); rule.waitForIdle()
        assertEquals(ExamArea.OFFICE, vm.game!!.exam); assertEquals(Level.B1, vm.game!!.level)
        rule.onNodeWithText("Prüfungswörter B1: Ämter").assertExists(); shot("exam-grid")
        vm.solveAll(); rule.waitForIdle()
        assertEquals(vm.entries.size, vm.examPractised(ExamArea.OFFICE)); assertEquals(vm.entries.size, vm.examPractised(ExamArea.ALL))
        rule.onNodeWithText(German.another).performClick(); assertEquals(ExamArea.OFFICE, vm.game!!.exam); assertFalse(vm.finished)
        vm.closeGame(); rule.waitForIdle()
        for (l in listOf(AppLanguage.AR, AppLanguage.UK, AppLanguage.ID)) { vm.configure(app = l); rule.waitForIdle(); rule.onNodeWithText(strings(l).examNote).performScrollTo(); shot("exam-$l") }
    }

    /** Words from earlier days stay available, also on another phone that has not loaded them. */
    @Test fun earlierNewsWordsArePlayed() {
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val file = File(app.filesDir, "news-words.txt")
        val row = "Tennis|A1|noun|das|kein Plural üblich|sport|tennis|تنس|Man spielt es mit Schläger und kleinem Ball.|Wir spielen im Sommer oft [Tennis].|We often play tennis.|نلعب التنس كثيرًا.||||теніс|Ми часто граємо в теніс.|tenis|Kami sering bermain tenis."
        file.writeText("# x\n$row\n")
        val vm = newModel(); vm.configure(level = Level.A1)
        assertTrue((1..10).any { vm.newGame(Topic.CULTURE); vm.entries.any { it.word.text == "Tennis" } })
        val g = vm.game!!; assertEquals(1, g.newsWords.count { it.startsWith("Tennis|") })
        file.writeText("")
        newModel().let { it.open(it.games.getValue(g.id)); assertEquals(g.id, it.game?.id) }
        file.delete()
    }

    private fun play(name: String, app: String?, clues: String, level: String, s: Strings) {
        val vm = newModel()
        val spoken = mutableListOf<String>()
        rule.setContent { WortgitterApp(vm) { spoken += it } }
        app?.let { rule.onAllNodesWithText(it)[0].performClick() }  // German is preselected
        rule.onAllNodesWithText(clues).onLast().performClick()
        rule.onNodeWithText(level).performClick()
        shot("$name-1-welcome")
        rule.onNodeWithText(s.start).performScrollTo().performClick()
        shot("$name-2-home-empty")
        rule.onNodeWithText(s.newGrid).performClick()
        assertTrue("news words are used", vm.entries.any { it.word.trendTopic != null })

        // The feed changes daily, so take any noun (it has the article quiz), preferably a news word.
        val nouns = vm.entries.filter { it.word.article != null }
        vm.select(vm.entries.indexOf(nouns.firstOrNull { it.word.trendTopic != null } ?: nouns.first()))
        rule.waitForIdle()
        rule.onNodeWithText(vm.entries[vm.selected].word.definition).assertExists()  // German description below the translation
        repeat(2) { rule.onNodeWithText(s.hint, substring = true).performClick() }
        val target = vm.entries[vm.selected]
        assertEquals(2, target.slot.hints)
        val answer = target.word.answer
        (answer.dropLast(1) + if (answer.last() == 'X') 'Y' else 'X').forEach { rule.onNodeWithContentDescription("Taste $it").performClick() }
        assertTrue(vm.isWrong(vm.entries[vm.selected]))
        shot("$name-3-grid")
        rule.onNodeWithContentDescription("Löschen").performClick()
        rule.onNodeWithContentDescription("Taste ${answer.last()}").performClick()
        assertEquals(target.word, vm.card)
        shot("$name-4-quiz")
        rule.onNode(hasText(target.word.article!!) and hasClickAction()).performClick()
        rule.onNodeWithText(s.correct).assertExists()
        rule.onNodeWithText(s.listen).performClick()
        assertTrue(spoken.single().contains(target.word.text))
        shot("$name-5-card")
        rule.onNodeWithText(s.next).performScrollTo().performClick()

        // Leaving and even restarting the app loses nothing, and the grid can be continued.
        val saved = vm.game!!; val letters = vm.letters
        rule.onNodeWithContentDescription(s.back).performClick()
        newModel().let { again ->
            assertEquals(vm.games, again.games); assertEquals(vm.profile, again.profile)
            again.open(again.games.getValue(saved.id)); assertEquals(letters, again.letters)
        }
        rule.onNodeWithText(s.resume).performClick()
        assertEquals(saved, vm.game)
        vm.solveAll(reveal = 2)
        shot("$name-6-done")
        assertEquals(saved.slots.map { it.word }.toSet(), vm.profile.progress.keys)

        // The next grid follows at once and has other words. Then a topic, left open.
        rule.onNodeWithText(s.another).performClick()
        assertFalse(vm.finished)
        assertTrue(vm.game!!.slots.none { it.word in vm.profile.progress })
        vm.solveAll(); vm.closeGame(); rule.waitForIdle()
        rule.onNodeWithText(s.topics.getValue(Topic.NATURE)).performScrollTo().performClick()
        assertTrue(vm.entries.count { Topic.NATURE.fits(it.word) } >= vm.entries.size - 3)
        vm.reveal(); vm.closeCard(); vm.closeGame()
        shot("$name-7-home")

        tab(s.history); shot("$name-8-history")
        assertEquals(3, vm.history.size)
        vm.open(vm.games.getValue(saved.id)); rule.waitForIdle()
        assertTrue(vm.finished); assertEquals(vm.entries.flatMap { it.cells }.toSet(), vm.letters.keys)
        vm.closeGame(); rule.waitForIdle()
        tab(s.words); shot("$name-9-words")
        assertNotNull("met news words stay known", vm.word(target.word.text))
    }
}

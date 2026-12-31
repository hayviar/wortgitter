package at.wortgitter

import androidx.compose.ui.graphics.luminance
import androidx.activity.ComponentActivity
import androidx.test.core.app.ApplicationProvider
import java.io.File
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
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

    @Test @Config(qualifiers = "de-rAT-w411dp-h891dp-420dpi") fun german() = play("de", null, "English", "A2", German)
    @Test fun indonesian() = play("id", "Bahasa Indonesia", "Bahasa Indonesia", "A1", Indonesian)
    @Test fun ukrainian() = play("uk", "Українська", "Українська", "A1", Ukrainian)
    @Test fun english() = play("en", "English", "English", "A2", English)
    @Test fun arabic() = play("ar", "العربية", "العربية", "A1", Arabic)

    @Test @Config(qualifiers = "de-rAT-w360dp-h640dp-night-xhdpi") fun smallDarkPhone() {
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
            rule.onNodeWithContentDescription("${c.first + 1}/${c.second + 1} ").assertIsDisplayed().assertWidthIsAtLeast(23.dp)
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

    /** On its side the grid is next to the keyboard, and all of both is on screen. */
    @Test @Config(qualifiers = "w800dp-h360dp-land-xhdpi") fun landscape() {
        val vm = newModel(); vm.configure(app = AppLanguage.EN, level = Level.A2)
        rule.setContent { WortgitterApp(vm) {} }
        vm.newGame(Topic.MIXED); shot("land-grid")
        listOf(vm.entries.minBy { it.slot.row }.cells.first(), vm.entries.maxBy { it.cells.last().first }.cells.last()).forEach { c ->
            vm.tap(c); rule.waitForIdle()
            rule.onNodeWithContentDescription("${c.first + 1}/${c.second + 1} ").assertIsDisplayed().assertWidthIsAtLeast(23.dp)
        }
        listOf("Taste Q", "Taste ẞ").forEach { rule.onNodeWithContentDescription(it).assertIsDisplayed() }
        rule.onNodeWithText(English.reveal).assertIsDisplayed()
        vm.solveAll(); shot("land-done")
        rule.onNodeWithText(English.another).performScrollTo().assertIsDisplayed()
    }

    /** A sentence with a gap comes with its translation, and every German clue says what to do. */
    @Test @Config(qualifiers = "w360dp-h640dp-xhdpi") fun germanCluesAreExplained() {
        val vm = newModel(); vm.configure(app = AppLanguage.AR, language = ClueLanguage.AR, level = Level.A1)
        repeat(3) { vm.newRound(); while (vm.round!!.question != null) { val q = vm.round!!.question!!; if (q.kind == QuestionKind.LISTEN) vm.giveUp() else vm.pick(q.word); vm.nextQuestion() }; vm.closeRound() }
        rule.setContent { WortgitterApp(vm) {} }
        fun open(stage: ClueStage) { vm.newGame(Topic.MIXED); val g = vm.game!!; vm.closeGame(); vm.open(g.copy(slots = g.slots.map { it.copy(stage = stage) })); rule.waitForIdle() }
        for ((app, s) in listOf(AppLanguage.AR to Arabic, AppLanguage.ID to Indonesian)) {
            vm.configure(app = app, language = if (app == AppLanguage.AR) ClueLanguage.AR else ClueLanguage.ID)
            open(ClueStage.GAP); val w = vm.entries[vm.selected].word
            rule.onNodeWithText(w.gapSentence).assertIsDisplayed(); rule.onNodeWithText(w.sentenceIn(vm.language)).assertExists()
            rule.onNodeWithText(s.whichMissing, substring = true).assertIsDisplayed(); shot("clue-gap-$app")
            open(ClueStage.DEFINITION); rule.onNodeWithText(s.whichMeant, substring = true).assertIsDisplayed(); shot("clue-def-$app")
            open(ClueStage.TRANSLATION); rule.onNodeWithText(s.whichMeant, substring = true).assertDoesNotExist()
        }
    }

    @Test @Config(qualifiers = "w392dp-h1100dp-xhdpi") fun topicColors() {
        assertEquals(Topic.entries.size, Topic.entries.map { topicColor(it) }.toSet().size)
        Topic.entries.forEach { assertTrue("$it", 1.05f / (topicColor(it).luminance() + .05f) >= 4.5f) }  // white text stays readable
        val vm = newModel(); vm.configure(app = AppLanguage.EN, language = ClueLanguage.AR, level = Level.B1); rule.setContent { WortgitterApp(vm) {} }
        rule.onNodeWithText(English.topics.getValue(Topic.CULTURE)).performScrollTo(); rule.waitForIdle(); shot("topics")
    }

    @Test @Config(qualifiers = "w392dp-h1100dp-night-xhdpi") fun topicColorsInTheDark() {
        val vm = newModel(); vm.configure(app = AppLanguage.AR, language = ClueLanguage.AR, level = Level.B1); rule.setContent { WortgitterApp(vm) {} }
        rule.onNodeWithText(Arabic.topics.getValue(Topic.CULTURE)).performScrollTo(); rule.waitForIdle(); shot("topics-night")
    }

    /** Arabic explanations in an app that is not in Arabic: each meaning starts right below its German word. */
    @Test @Config(qualifiers = "w392dp-h1100dp-xhdpi") fun meaningsBelowTheirWords() {
        val vm = newModel(); vm.canSpeak = true; vm.configure(app = AppLanguage.EN, language = ClueLanguage.AR, level = Level.B1)
        rule.setContent { WortgitterApp(vm) {} }
        fun left(text: String): Float {
            val node = rule.onNodeWithText(text, useUnmergedTree = true).performScrollTo().fetchSemanticsNode()
            val lines = mutableListOf<androidx.compose.ui.text.TextLayoutResult>(); node.config[androidx.compose.ui.semantics.SemanticsActions.GetTextLayoutResult].action!!(lines)
            return node.boundsInRoot.left + lines[0].getLineLeft(0)
        }
        vm.openFamilies(); rule.waitForIdle(); rule.onNodeWithText("ziehen").performScrollTo().performClick(); rule.waitForIdle()
        val mit = vm.families.all.first { it.base == "ziehen" }.verbs.getValue("mitziehen")
        assertEquals(left("mitziehen"), left(mit[0].meanings[ClueLanguage.AR.ordinal]), 6f); shot("mean-families")
        rule.onNodeWithText("mitziehen").performClick(); rule.waitForIdle(); shot("mean-open"); vm.closeFamilies(); rule.waitForIdle()
        vm.openDialect(); rule.waitForIdle(); rule.onNodeWithText(English.dialectOfficial).performScrollTo().performClick(); rule.waitForIdle(); shot("mean-dialect"); vm.closeDialect()
        vm.newRound(); while (vm.round!!.question != null) { val q = vm.round!!.question!!; if (q.kind == QuestionKind.LISTEN) vm.giveUp() else vm.pick(q.word); vm.nextQuestion() }
        rule.waitForIdle(); shot("mean-round"); vm.closeRound(); rule.waitForIdle()
        rule.onNodeWithText(English.words).performClick(); rule.waitForIdle(); shot("mean-words")
        vm.openCard(vm.word("machen")!!); rule.waitForIdle(); shot("mean-card")
    }

    @Test fun grammarRound() {
        val said = mutableListOf<String>()
        val vm = newModel(); vm.configure(app = AppLanguage.DE, level = Level.A2); vm.canSpeak = true
        rule.setContent { WortgitterApp(vm) { said += it } }
        shot("grammar-home")
        rule.onNodeWithText(German.grammar).performClick(); rule.waitForIdle(); assertEquals(Level.A2, vm.grammarLevel); shot("grammar-topics")
        rule.onNodeWithText("Vergleichen").assertExists(); rule.onNodeWithText("Präteritum").assertDoesNotExist()
        rule.onNodeWithText("B1").performClick(); rule.onNodeWithText("Präteritum").assertExists(); rule.onNodeWithText("A2").performClick()
        rule.onNodeWithText(German.grammarMixed).performClick()
        val seen = mutableSetOf<GrammarTopic>()
        repeat(10) { n ->
            rule.waitForIdle(); val q = vm.grammarRound!!.question!!; val i = q.item
            rule.onNodeWithText(i.question).assertExists(); assertNotNull(vm.grammarMeaning(i))
            val answer = if (n == 0) q.options.first { it != i.right } else i.right
            rule.onNode(hasText(answer) and hasClickAction()).performScrollTo().performClick(); rule.waitForIdle()
            rule.onNodeWithText(if (n == 0) German.solution(i.right) else German.correct).assertExists()
            rule.onNodeWithText(GrammarRules.text(i.rule, ClueLanguage.EN)).assertExists()
            if (seen.add(i.topic)) shot("grammar-${i.topic}")
            rule.onNodeWithText(German.listen).performScrollTo().performClick(); assertTrue(said.last(), "/" !in said.last() && "→" !in said.last() && "_" !in said.last())
            rule.onNodeWithText(German.next).performClick()
        }
        assertEquals(6, seen.size)
        rule.onNodeWithText("9 von 10 richtig").assertExists(); shot("grammar-done")
        val saved = newModel(); assertEquals(10, saved.profile.grammar.size); assertEquals(1, saved.activeDays.size)
        assertEquals(9, vm.grammarTopics().sumOf(vm::grammarKnown))
        rule.onNodeWithText(German.toTopics).performClick(); rule.waitForIdle(); shot("grammar-topics-after")
        rule.onNodeWithText("Mehrzahl").performClick(); assertTrue(vm.grammarRound!!.questions.all { it.item.topic == GrammarTopic.PLURAL && it.item.level == Level.A2 })
        rule.onNodeWithContentDescription(German.back).performClick(); rule.onNodeWithContentDescription(German.back).performClick()
        rule.onNodeWithText(German.newGrid).assertExists()
    }

    @Test @Config(qualifiers = "w392dp-h871dp-xhdpi") fun prepositions() {
        val said = mutableListOf<String>()
        val vm = newModel(); vm.configure(app = AppLanguage.DE, language = ClueLanguage.EN, level = Level.A2); vm.canSpeak = true
        rule.setContent { WortgitterApp(vm) { said += it } }
        rule.onNodeWithText(German.prepositions).assertDoesNotExist(); rule.onNodeWithText(German.dialect).performScrollTo(); shot("prep-home")
        rule.onNodeWithText(German.grammar).performScrollTo().performClick(); rule.waitForIdle(); rule.onNodeWithText(German.grammarTopics.getValue(GrammarTopic.PREPOSITION)).performScrollTo().performClick(); rule.waitForIdle(); shot("prep-page")
        val all = vm.grammarTotal(GrammarTopic.PREPOSITION); assertTrue(all >= 40); rule.onNodeWithText("0/$all").assertExists(); rule.onNodeWithText(German.prepositionsShort).performScrollTo(); shot("prep-page-end")
        rule.onNodeWithText(German.prepositionsStart).performScrollTo().performClick(); rule.waitForIdle()
        repeat(10) { n ->
            val i = vm.grammarRound!!.question!!.item; assertEquals(GrammarTopic.PREPOSITION, i.topic); assertEquals(Level.A2, i.level)
            rule.onNodeWithText(vm.grammarMeaning(i)!!).assertExists()
            val answer = if (n == 0) i.wrong[0] else i.right
            rule.onNode(hasText(answer) and hasClickAction()).performScrollTo().performClick(); rule.waitForIdle(); if (n == 0) shot("prep-wrong")
            rule.onNodeWithText(German.listen).performScrollTo().performClick(); assertEquals(i.question.replace("___", i.right), said.last())
            rule.onNodeWithText(German.next).performClick(); rule.waitForIdle()
        }
        shot("prep-done"); rule.onNodeWithText(German.back).performClick(); rule.waitForIdle()
        rule.onNodeWithText("9/$all").assertExists(); rule.onNodeWithContentDescription(German.back).performClick(); rule.waitForIdle()
        rule.onNodeWithText(German.grammarMixed).assertExists(); rule.onNodeWithContentDescription(German.back).performClick(); rule.waitForIdle(); rule.onNodeWithText(German.newGrid).assertExists()
        vm.configure(app = AppLanguage.AR, language = ClueLanguage.AR); vm.openPrepositions(); rule.waitForIdle(); shot("prep-page-ar")
        vm.newGrammarRound(GrammarTopic.PREPOSITION); rule.waitForIdle(); vm.pickGrammar(vm.grammarRound!!.question!!.item.right); shot("prep-ar")
    }

    @Test @Config(qualifiers = "w392dp-h1100dp-xhdpi") fun dialect() {
        val vm = newModel(); vm.configure(app = AppLanguage.EN, language = ClueLanguage.EN, level = Level.A2); vm.canSpeak = true
        rule.setContent { WortgitterApp(vm) {} }
        fun line(text: String): SemanticsNodeInteraction { rule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(text)); rule.waitForIdle(); return rule.onNodeWithText(text) }
        rule.onNodeWithText(English.dialect).performScrollTo().performClick(); rule.waitForIdle(); shot("dia-page")
        val everything = vm.dialectProgress().second; assertEquals(vm.dialect.size * 2, everything)
        rule.onNodeWithText("${English.myRegion}: ${English.allRegions}").performClick(); rule.waitForIdle()
        rule.onAllNodesWithText("Kärnten").filterToOne(hasAnyAncestor(isPopup())).performClick(); rule.waitForIdle()
        assertEquals(Region.KAERNTEN, vm.profile.region); assertTrue(vm.dialectProgress().second < everything)
        line("das Strankerl").performClick(); rule.waitForIdle(); shot("dia-region")
        rule.onNodeWithText("Standard German: die grüne Bohne").assertExists(); rule.onNodeWithText(English.listen).assertDoesNotExist()
        line("lei").performClick(); rule.waitForIdle(); rule.onNodeWithText(English.unchecked, substring = true).assertExists()
        line(English.dialectNames).performClick(); rule.waitForIdle(); line("die Käsespätzle"); shot("dia-names")
        line(English.dialectEverywhere).performClick(); rule.waitForIdle(); line("deppert").performClick(); rule.waitForIdle(); shot("dia-rude")
        line(English.dialectOfficial).performClick(); rule.waitForIdle(); line("heuer").performClick(); rule.waitForIdle(); rule.onNodeWithText(English.listen).assertExists(); shot("dia-official")
        line(English.prepositionsStart).performClick(); rule.waitForIdle()
        val asked = mutableListOf<String>()
        repeat(10) { n ->
            val i = vm.grammarRound!!.question!!.item; asked += i.word; assertEquals(3, i.wrong.toSet().size)
            rule.onNode(hasText(if (n == 0) i.wrong[0] else i.right) and hasClickAction()).performScrollTo().performClick(); rule.waitForIdle(); if (n < 2) shot("dia-quiz-$n")
            rule.onNodeWithText(English.next).performClick(); rule.waitForIdle()
        }
        // Words of the chosen Bundesland come first, each only once.
        assertTrue(asked.all { a -> vm.dialect.first { it.word == a.removeSuffix("-m") }.regions.contains(Region.KAERNTEN) }); assertEquals(10, asked.toSet().size)
        shot("dia-done"); rule.onNodeWithText(English.back).performClick(); rule.waitForIdle(); assertEquals(9, vm.dialectProgress().first)
        repeat(3) { vm.newDialectRound(); if (vm.grammarRound!!.questions.none { it.item.word.endsWith("-s") }) vm.grammarRound!!.questions.forEach { q -> vm.pickGrammar(q.item.right); vm.nextGrammar() } }
        vm.closeGrammarRound(); vm.closeDialect(); rule.waitForIdle(); rule.onNodeWithText(English.newGrid).assertExists()
        vm.newGrammarRound(null); assertTrue(vm.grammarRound!!.questions.none { it.item.topic.name.startsWith("DIALECT") }); vm.closeGrammarRound()
        vm.configure(app = AppLanguage.AR, language = ClueLanguage.AR); vm.openDialect(); rule.waitForIdle(); line("das Strankerl").performClick(); shot("dia-ar")
        vm.newDialectRound(); rule.waitForIdle(); vm.pickGrammar(vm.grammarRound!!.question!!.item.right); shot("dia-ar-quiz"); vm.closeGrammarRound()
        // A newer file replaces the built-in words; a broken one does not.
        val size = vm.dialect.size; vm.useDialect("404"); assertEquals(size, vm.dialect.size)
        vm.openReport(DIALECT); rule.waitForIdle(); shot("dia-suggest-ar")
    }

    @Test @Config(qualifiers = "w392dp-h1100dp-xhdpi") fun verbFamilies() {
        val said = mutableListOf<String>()
        val vm = newModel(); vm.configure(app = AppLanguage.EN, language = ClueLanguage.EN, level = Level.A1); vm.canSpeak = true
        rule.setContent { WortgitterApp(vm) { said += it } }
        shot("fam-home"); rule.onNodeWithText(English.families).performScrollTo().performClick(); rule.waitForIdle(); shot("fam-page")
        rule.onNodeWithText("machen").performScrollTo().performClick(); rule.waitForIdle(); rule.onNodeWithText("aufmachen").performScrollTo().performClick(); rule.waitForIdle(); shot("fam-machen")
        rule.onNodeWithText("Mach bitte das Fenster auf!").assertExists(); rule.onNodeWithText(English.listen).performScrollTo().performClick(); assertEquals("aufmachen. Mach bitte das Fenster auf!", said.last())
        rule.onNodeWithText("ausmachen").performScrollTo().performClick(); rule.waitForIdle(); shot("fam-meanings"); rule.onNodeWithText("2. to arrange, to agree on").assertExists(); rule.onNodeWithText("Wir haben einen Termin für Montag ausgemacht.").assertExists()
        rule.onNodeWithText("gehen").performScrollTo().performClick(); rule.waitForIdle(); rule.onNodeWithText("umgehen").performScrollTo().performClick(); rule.waitForIdle(); rule.onNodeWithText("umgeht, umging, hat umgangen").performScrollTo(); shot("fam-umgehen")
        rule.onNodeWithText(English.familyPrefixes).performScrollTo().performClick(); rule.waitForIdle(); shot("fam-prefixes")
        val (none, all) = vm.familyProgress(); assertEquals(0, none)
        rule.onNodeWithText(English.prepositionsStart).performScrollTo().performClick(); rule.waitForIdle()
        val seen = mutableSetOf<GrammarTopic>()
        repeat(10) { n ->
            val i = vm.grammarRound!!.question!!.item; val answer = if (n == 0) i.wrong[0] else i.right
            rule.onNode(hasText(answer) and hasClickAction()).performScrollTo().performClick(); rule.waitForIdle(); if (seen.add(i.topic)) shot("fam-${i.topic}")
            rule.onNodeWithText(English.listen).performScrollTo().performClick(); assertFalse("___" in said.last() || "\n" in said.last())
            rule.onNodeWithText(English.next).performClick(); rule.waitForIdle()
        }
        assertEquals(3, seen.size); assertTrue(vm.profile.rounds.values.last().startsWith("FAMILY ")); shot("fam-done"); rule.onNodeWithText(English.back).performClick(); rule.waitForIdle()
        assertEquals(9 to all, vm.familyProgress()); rule.onNodeWithText("9/$all").assertExists()
        rule.onNodeWithContentDescription(English.back).performClick(); rule.waitForIdle(); rule.onNodeWithText(English.newGrid).assertExists()
        vm.newGrammarRound(null); assertTrue(vm.grammarRound!!.questions.none { it.item.topic.name.startsWith("FAMILY") }); vm.closeGrammarRound()  // not in the usual grammar rounds
        vm.openCard(vm.word("machen")!!); rule.waitForIdle(); rule.onNodeWithText("zumachen").performScrollTo().performClick(); rule.waitForIdle(); shot("fam-card"); rule.onNodeWithText("Ich mache die Tür zu.").assertExists(); vm.closeCard()
        vm.configure(app = AppLanguage.AR, language = ClueLanguage.AR); vm.openFamilies(); rule.waitForIdle(); rule.onNodeWithText("machen").performScrollTo().performClick(); rule.waitForIdle()
        rule.onNodeWithText("zumachen").performScrollTo().performClick(); rule.waitForIdle(); shot("fam-ar"); rule.onNodeWithText("ausmachen").performScrollTo().performClick(); rule.waitForIdle(); shot("fam-ar-meanings"); rule.onNodeWithText(strings(AppLanguage.AR).familyPrefixes).performScrollTo().performClick(); rule.waitForIdle(); shot("fam-ar-prefixes")
        do { vm.newGrammarRound(null); val i = vm.grammarRound!!.question!!.item } while (i.topic != GrammarTopic.FAMILY_MEANING); rule.waitForIdle(); vm.pickGrammar(vm.grammarRound!!.question!!.item.right); shot("fam-ar-meaning")
    }

    @Test @Config(qualifiers = "w360dp-h640dp-night-xhdpi") fun grammarSmallPhone() {
        val vm = newModel(); vm.canSpeak = true
        rule.setContent { WortgitterApp(vm) {} }
        for ((a, l, level) in listOf(Triple(AppLanguage.AR, ClueLanguage.AR, Level.B1), Triple(AppLanguage.UK, ClueLanguage.UK, Level.B1), Triple(AppLanguage.ID, ClueLanguage.ID, Level.A1))) {
            vm.configure(app = a, language = l, level = level); shot("small-grammar-home-$a")
            vm.openGrammar(); shot("small-grammar-topics-$a")
            vm.newGrammarRound(GrammarTopic.CASES); rule.waitForIdle(); vm.pickGrammar(vm.grammarRound!!.question!!.item.right); shot("small-grammar-$a")
            rule.onNodeWithText(strings(a).next).assertIsDisplayed()
            vm.closeGrammarRound(); vm.closeGrammar()
        }
    }

    @Test fun dailyAdditionsAreUsed() {
        val vm = newModel(); vm.configure(app = AppLanguage.DE, language = ClueLanguage.EN, level = Level.A2)
        vm.useAdded("", "", ""); vm.openGrammar(); val verbs = vm.families.verbs.size
        val care = vm.jobTotal(JobArea.CARE); val office = vm.examTotal(ExamArea.OFFICE); val exam = vm.examTotal(ExamArea.ALL); val n = vm.grammarTotal(GrammarTopic.PREPOSITION)
        val row = "A2|PREPOSITION|mit-1a2b3c4d|Sie fährt ___ dem Rad.|mit|für;um;ohne|PREP_DAT|mit + Dativ|She goes by bike.|a|b|c"
        vm.useAdded("# 2026-12-29\nJOB_CARE|Tisch, Gibtesnicht\nEXAM_OFFICE|Apfel\nJOB_NEW|Tisch",
            "# 2026-12-29\n$row\n$row\n${row.replace("PREP_DAT", "PREP_NEW").replace("1a2b", "2")}\nA2|NEWTOPIC|x|___|a|b;c;d|ART|\nbroken|row\n${row.replace("für;", "mit;").replace("1a2b", "3")}",
            "# 2026-12-30\n=machen|macht|machte|gemacht\nab|A2|t|hat|to agree|a|b|c|Wir machen einen Termin [ab].|zu;auf;mit|We agree on a date.|a|b|c|\nzu|A1|t|hat|x|a|b|c|Zu [zu].|ab;auf;mit|x|a|b|c|\n=heben|hebt|hob|gehoben\nauf|A2|t|hat|to pick up|a|b|c|Heb das Papier [auf]!|zu;mit;aus|Pick up the paper!|a|b|c|")
        assertEquals(verbs + 2, vm.families.verbs.size); vm.families.of("machen")!!.verbs.let { assertEquals(1, it.getValue("abmachen").size); assertEquals("x", it.getValue("zumachen").last().meanings[0]) }; assertEquals("heben", vm.families.all.last().base)
        assertEquals(care + 1, vm.jobTotal(JobArea.CARE)); assertEquals(office + 1, vm.examTotal(ExamArea.OFFICE)); assertEquals(exam + 1, vm.examTotal(ExamArea.ALL))
        assertEquals(n + 1, vm.grammarTotal(GrammarTopic.PREPOSITION))
    }

    /** Everything the daily run has written so far can be shown by this version. */
    @Test fun addedContentIsReadable() {
        val assets = ApplicationProvider.getApplicationContext<android.app.Application>().assets
        fun text(name: String) = assets.open(name).bufferedReader().readText()
        val added = text("more-grammar.txt"); val items = Grammar.parse(added)
        assertEquals(items, Grammar.parseLenient(added, GrammarRules.rules.keys))
        val all = Grammar.parse(text("grammar.txt")) + items; assertEquals(all.size, all.map { it.key }.toSet().size)
        val known = (WordFile.parse(text("words.txt")) + WordFile.parseLenient(text("news-words.txt"))).map { it.text }.toSet()
        assertEquals(emptySet<String>(), items.filter { it.topic != GrammarTopic.PREPOSITION }.map { it.word }.toSet() - known)
        fun meanings(text: String) = Families.parse(text).all.sumOf { it.members.size }
        val more = text("more-families.txt")
        assertEquals(meanings(text("families.txt")) + more.lines().count { "|" in it && it[0] !in "=#" }, meanings(text("families.txt") + "\n" + more))
        val lists = MoreWords.parse(text("more-lists.txt")); assertEquals(emptySet<String>(), lists.values.flatten().toSet() - known)
        assertEquals(emptySet<String>(), lists.keys - ExamArea.entries.map { "EXAM_$it" }.toSet() - JobArea.entries.map { "JOB_$it" }.toSet())
    }

    /** Answers the level test on screen; [knows] says which levels are known. */
    private fun takeTest(vm: GameViewModel, s: Strings, knows: Set<Level>) {
        while (vm.levelTest!!.question != null) {
            val q = vm.levelTest!!.question!!; val n = vm.levelTest!!.results.size
            val right = q.word?.let { if (it.kind == QuestionKind.MEANING) it.word.translation(vm.language) else it.word.text } ?: q.grammar!!.item.right
            val button = if (q.level in knows) hasText(right) and hasClickAction() else hasText(s.dontKnow)
            rule.onNode(button).also { if (q.level in knows) it.performScrollTo() }.performClick(); rule.waitForIdle()
            assertEquals(n + 1, vm.levelTest!!.results.size); assertEquals(q.level in knows, vm.levelTest!!.results.last())
        }
    }

    @Test @Config(qualifiers = "de-rAT-w392dp-h871dp-xhdpi") fun levelTestAtTheFirstStart() {
        val vm = newModel(); rule.setContent { WortgitterApp(vm) {} }
        shot("level-welcome"); rule.onAllNodesWithText("العربية")[1].performScrollTo().performClick()
        rule.onNodeWithText(German.levelTestOffer).performScrollTo(); shot("level-welcome-end"); rule.onNodeWithText(German.levelTestOffer).performClick(); rule.waitForIdle()
        assertFalse(vm.ready); assertEquals(ClueLanguage.AR, vm.language); shot("level-question")
        takeTest(vm, German, setOf(Level.A1)); assertEquals(8, vm.levelTest!!.results.size)
        rule.onNodeWithText(German.levelRecommended(Level.A2)).assertExists(); shot("level-result")
        rule.onNodeWithText(German.levelChoose).performClick(); rule.waitForIdle(); assertFalse(vm.ready); rule.onNodeWithText(German.welcome).assertExists()
        rule.onNodeWithText(German.levelTestOffer).performScrollTo().performClick(); rule.waitForIdle(); takeTest(vm, German, Level.entries.toSet()); assertEquals(15, vm.levelTest!!.results.size)
        rule.onNodeWithText(German.levelUse(Level.B1)).performClick(); rule.waitForIdle()
        assertTrue(vm.ready); assertEquals(Level.B1, newModel().profile.level); assertEquals(ClueLanguage.AR, newModel().language); rule.onNodeWithText(German.newGrid).assertExists()
        assertTrue(vm.profile.progress.isEmpty() && vm.profile.grammar.isEmpty())
    }

    @Test @Config(qualifiers = "w360dp-h640dp-night-xhdpi") fun levelTestFromTheProfile() {
        val vm = newModel(); vm.configure(app = AppLanguage.AR, language = ClueLanguage.UK, level = Level.B1)
        rule.setContent { WortgitterApp(vm) {} }
        rule.onNodeWithText(Arabic.profile).performClick(); rule.onNodeWithText(Arabic.levelTestOffer).performScrollTo(); shot("level-profile")
        rule.onNodeWithText(Arabic.levelTestOffer).performClick(); rule.waitForIdle(); shot("level-small")
        takeTest(vm, Arabic, emptySet()); assertEquals(3, vm.levelTest!!.results.size); shot("level-small-result")
        rule.onNodeWithContentDescription(Arabic.back).performClick(); rule.waitForIdle(); assertEquals(Level.B1, vm.profile.level)  // nothing changes without a decision
        rule.onNodeWithText(Arabic.levelTestOffer).performScrollTo().performClick(); rule.waitForIdle(); takeTest(vm, Arabic, emptySet())
        rule.onNodeWithText(Arabic.levelUse(Level.A1)).performClick(); rule.waitForIdle(); assertEquals(Level.A1, vm.profile.level)
    }

    @Test @Config(qualifiers = "w392dp-h1600dp-xhdpi") fun formsOnTheCard() {
        val vm = newModel(); vm.configure(app = AppLanguage.EN, language = ClueLanguage.AR, level = Level.B1); vm.canSpeak = true
        rule.setContent { WortgitterApp(vm) {} }
        fun show(w: String) { vm.openCard(vm.word(w)!!); rule.waitForIdle(); shot("forms-${w.replace("ß", "ss").replace("ü", "ue")}") }
        show("Esel"); rule.onNodeWithText(English.samePlural).assertExists(); rule.onNodeWithContentDescription(English.save).performClick(); rule.waitForIdle(); assertTrue(vm.isSaved(vm.word("Esel")!!)); shot("forms-saved")
        show("Kind"); rule.onNodeWithText("die Kinder").assertExists(); show("Milch"); rule.onNodeWithText(English.noPlural).assertExists(); show("Eltern"); rule.onNodeWithText(English.onlyPlural).assertExists()
        show("groß"); rule.onNodeWithText("am größten").assertExists()
        show("umziehen"); listOf("ziehst um", "zogst um", "seid umgezogen").forEach { rule.onNodeWithText(it).assertExists() }
        show("warten"); rule.onNodeWithText("warten auf + Akkusativ").assertExists()
        vm.configure(app = AppLanguage.AR); show("überweisen"); vm.closeCard()
    }

    @Test fun everyGrammarRuleIsTranslated() {
        val text = ApplicationProvider.getApplicationContext<android.app.Application>().assets.open("grammar.txt").bufferedReader().readText()
        val families = Families.parse(ApplicationProvider.getApplicationContext<android.app.Application>().assets.open("families.txt").bufferedReader().readText())
        assertEquals((Grammar.parse(text) + families.questions(ClueLanguage.EN) + Dialect.questions(newModel().dialect, ClueLanguage.EN)).map { it.rule }.toSet(), GrammarRules.rules.keys)
        assertTrue(GrammarRules.rules.values.all { it.size == ClueLanguage.entries.size && it.toSet().size == it.size })
    }

    /** The grid from a player's screenshot: DEMENZ goes down to row 10, which was hidden while the hints were open. */
    private fun tallGrid(vm: GameViewModel) {
        val now = System.currentTimeMillis()
        fun slot(w: String, r: Int, c: Int, across: Boolean, n: Int) = GameSlot(w, r, c, across, n, ClueStage.TRANSLATION)
        vm.open(Game("tall", now, now, Level.B1, Topic.MIXED, listOf(slot("trösten", 0, 2, true, 1), slot("heben", 2, 5, true, 4), slot("Atem", 4, 6, true, 6), slot("betreuen", 7, 0, true, 8),
            slot("Rollator", 0, 3, false, 2), slot("Therapie", 0, 6, false, 3), slot("Demenz", 4, 1, false, 5))))
        vm.select(6); repeat(9) { vm.hint() }
    }

    @Test @Config(qualifiers = "w392dp-h871dp-xhdpi") fun wholeGridIsVisible() {
        val vm = newModel(); vm.configure(app = AppLanguage.DE, language = ClueLanguage.EN, level = Level.B1)
        rule.setContent { WortgitterApp(vm) {} }
        tallGrid(vm); shot("tall-grid")
        rule.onNodeWithContentDescription("10/2 ").assertIsDisplayed(); rule.onNodeWithContentDescription("1/3 ").assertIsDisplayed()
        rule.onNodeWithContentDescription(German.gridDown).assertDoesNotExist()
    }

    @Test @Config(qualifiers = "w392dp-h871dp-xhdpi") fun movingBetweenWords() {
        val vm = newModel(); vm.configure(app = AppLanguage.DE, language = ClueLanguage.EN, level = Level.B1)
        rule.setContent { WortgitterApp(vm) {} }
        tallGrid(vm); fun word() = vm.entries[vm.selected].word.text
        fun solve() { vm.entries[vm.selected].let { e -> e.cells.zip(e.word.answer.toList()).forEach { (c, ch) -> if (!vm.entries[vm.selected].slot.solved && vm.cursor == c) vm.type(ch) } }; assertNotNull(vm.card); vm.closeCard() }
        // After a solved word comes the next open one; skipped words come after the last one
        vm.select(0); vm.step(1); vm.step(1); assertEquals("Atem", word()); solve(); assertEquals("betreuen", word())
        vm.select(6); solve(); assertEquals("trösten", word())
        // A number opens the word that starts there, also while a word across it is open; the same cell again goes back
        rule.onNodeWithContentDescription("1/4 ").performClick(); assertEquals("Rollator", word()); rule.onNodeWithContentDescription("1/4 ").performClick(); assertEquals("trösten", word())
        rule.onNodeWithContentDescription("1/7 ").performClick(); assertEquals("Therapie", word())
        vm.select(0); vm.type('T'); assertEquals(0 to 3, vm.cursor); vm.tap(0 to 3); assertEquals("Rollator", word())  // the app had put the cursor on the number
        vm.select(0); vm.tap(0 to 5); assertEquals("trösten", word())
        vm.select(5); vm.tap(2 to 6); assertEquals("Therapie", word()); vm.tap(2 to 6); assertEquals("heben", word())  // no number: stays, then switches
    }

    @Test @Config(qualifiers = "w392dp-h871dp-xhdpi") fun wordsFilledByCrossingsStayQuiet() {
        val vm = newModel(); vm.configure(app = AppLanguage.DE, language = ClueLanguage.EN, level = Level.B1)
        rule.setContent { WortgitterApp(vm) {} }
        rule.onNodeWithText(German.big).performClick(); rule.waitForIdle()
        fun open() = vm.entries.indices.filter { !vm.entries[it].slot.solved }
        // Solves the other words until one is filled by its crossings alone; typing goes on without a window
        val quiet = generateSequence { val before = open()
            if (before.isEmpty()) null else { vm.select(before[0]); val e = vm.entries[before[0]]
                e.cells.zip(e.word.answer.toList()).forEach { (c, ch) -> if (!vm.entries[before[0]].slot.solved && vm.letters[c] != ch) { assertNull(vm.card); vm.tap(c); if (vm.selected != before[0]) vm.tap(c); vm.type(ch) } }
                assertEquals(e.word, vm.card); vm.closeCard(); (before - before[0]).filter { it !in open() } } }.first { it.isNotEmpty() }[0]
        val w = vm.entries[quiet].word; assertNull(vm.profile.progress[w.text]); assertFalse(vm.finished); shot("big-crossing")
        repeat(vm.entries.size) { vm.step(1); assertFalse(vm.entries[vm.selected].slot.solved) }
        vm.select(quiet); rule.waitForIdle(); shot("big-solved"); rule.onNodeWithText(German.showWord).performClick(); assertEquals(w, vm.card)
        vm.closeCard(); assertFalse(vm.entries[vm.selected].slot.solved)
    }

    @Test @Config(qualifiers = "w392dp-h871dp-xhdpi") fun ownWordsAndSearch() {
        val vm = newModel(); vm.configure(app = AppLanguage.DE, language = ClueLanguage.EN, level = Level.A2)
        rule.setContent { WortgitterApp(vm) {} }
        tab(German.words); rule.waitForIdle()
        rule.onNodeWithText(German.search).performTextInput("tired"); shot("own-search")
        rule.onNodeWithText("müde").performClick(); rule.waitForIdle()
        rule.onNodeWithContentDescription(German.save).performClick(); shot("own-card"); assertTrue(rule.onAllNodesWithContentDescription(German.isSaved).fetchSemanticsNodes().isNotEmpty())
        assertEquals(listOf("müde"), vm.ownWords(OwnList.SAVED).map { it.text }); vm.toggleSaved(vm.word("müde")!!); assertEquals(emptyList<Word>(), vm.ownWords(OwnList.SAVED))
        vm.closeCard(); rule.onNode(hasSetTextAction()).performTextReplacement("qqq"); rule.waitForIdle(); rule.onNodeWithText(German.nothingFound).assertExists()
        rule.onNodeWithContentDescription(German.clear).performClick()
        rule.onNodeWithText(German.isSaved).performClick(); rule.waitForIdle(); rule.onNodeWithText(German.savedText).assertExists(); rule.onNodeWithText(German.practise).assertDoesNotExist()
        val mine = listOf("müde", "Haus", "Brot", "Lawine", "gehen", "Schule"); mine.forEach { vm.toggleSaved(vm.word(it)!!) }; shot("own-saved")
        rule.onNodeWithText(German.practise).performClick(); rule.waitForIdle()
        assertEquals(OwnList.SAVED, vm.game!!.own); assertTrue(vm.game!!.slots.size >= 4 && vm.game!!.slots.all { it.word in mine }); shot("own-grid")
        // Two failures make a word difficult.
        repeat(2) { vm.solveAll(reveal = 9); vm.newGame(Topic.MIXED, own = OwnList.SAVED) }
        vm.closeGame(); assertTrue(vm.ownWords(OwnList.DIFFICULT).size >= 4)
        rule.waitForIdle(); rule.onNodeWithText(German.difficultFilter).performClick(); shot("own-difficult")
        assertEquals(vm.profile.saved, newModel().profile.saved)
        vm.configure(app = AppLanguage.AR, language = ClueLanguage.AR); shot("own-ar")
    }

    @Test @Config(qualifiers = "w392dp-h871dp-xhdpi") fun listeningGrid() {
        val vm = newModel(); vm.configure(app = AppLanguage.DE, language = ClueLanguage.EN, level = Level.A2)
        val said = mutableListOf<String>()
        rule.setContent { WortgitterApp(vm) { said += it } }
        rule.onNodeWithText(German.noVoice).assertExists(); rule.onNodeWithText(German.listenGrid).performClick(); rule.waitForIdle(); assertNull(vm.game)
        vm.canSpeak = true; shot("listen-home")
        rule.onNodeWithText(German.listenGrid).performClick(); rule.waitForIdle()
        val w = vm.entries[vm.selected].word; assertTrue(vm.game!!.listen); assertEquals(spoken(w), said.single()); shot("listen-grid")
        rule.onAllNodesWithText(w.translation(ClueLanguage.EN)).assertCountEquals(0)  // the clue is only heard
        rule.onNodeWithText(German.listen).performClick(); assertEquals(2, said.size)
        repeat(9) { vm.hint() }; assertEquals(4, vm.entries[vm.selected].slot.hints); shot("listen-hints")
        vm.step(1); rule.waitForIdle(); assertEquals(spoken(vm.entries[vm.selected].word), said.last())
        rule.onNodeWithText(German.noSound).performClick(); rule.waitForIdle(); assertFalse(vm.game!!.listen); rule.onNodeWithText(German.noSound).assertDoesNotExist()
        assertTrue(vm.entries.all { it.slot.hints <= vm.ladder(it).size }); vm.solveAll(); assertTrue(vm.finished)
        vm.newGame(Topic.MIXED, listen = true); vm.solveAll(); rule.waitForIdle(); rule.onNodeWithText(German.another).performClick(); assertTrue(vm.game!!.listen && !vm.finished)
        vm.canSpeak = false; rule.waitForIdle(); rule.onNodeWithText(German.listen).assertDoesNotExist()  // written clues without a voice
    }

    private fun firstRun(app: AppLanguage, clues: ClueLanguage) {
        val vm = newModel(); assertFalse(vm.ready); assertEquals(app to clues, vm.profile.app to vm.language)
        rule.setContent { WortgitterApp(vm) {} }; rule.onNodeWithText(strings(app).welcome).assertExists(); shot("first-$app")
        rule.onNodeWithText(strings(app).start).performScrollTo().performClick(); rule.waitForIdle()
        rule.onNodeWithText(strings(app).newGrid).assertExists(); assertEquals(app, newModel().profile.app)
        vm.configure(app = AppLanguage.UK); assertEquals(AppLanguage.UK, newModel().profile.app)  // the choice stays
    }
    @Test @Config(qualifiers = "de-rAT-w392dp-h871dp-xhdpi") fun firstRunGerman() = firstRun(AppLanguage.DE, ClueLanguage.EN)
    @Test @Config(qualifiers = "ar-rEG-ldrtl-w392dp-h871dp-xhdpi") fun firstRunArabic() = firstRun(AppLanguage.AR, ClueLanguage.AR)
    @Test @Config(qualifiers = "uk-rUA-w392dp-h871dp-xhdpi") fun firstRunUkrainian() = firstRun(AppLanguage.UK, ClueLanguage.UK)
    @Test @Config(qualifiers = "in-rID-w392dp-h871dp-xhdpi") fun firstRunIndonesian() = firstRun(AppLanguage.ID, ClueLanguage.ID)
    @Test @Config(qualifiers = "tr-rTR-w392dp-h871dp-xhdpi") fun firstRunOther() = firstRun(AppLanguage.EN, ClueLanguage.EN)

    @Test @Config(qualifiers = "w392dp-h871dp-xhdpi") fun speaking() {
        val vm = newModel(); vm.configure(app = AppLanguage.DE, language = ClueLanguage.EN, level = Level.A2)
        rule.setContent { WortgitterApp(vm) {} }
        rule.onNodeWithText(German.noRecognition).assertExists()
        vm.canRecognise = true; vm.canSpeak = true; rule.waitForIdle()
        rule.onNodeWithText(German.speakingText).performClick(); rule.waitForIdle(); shot("speak-start")
        rule.onNode(hasText(German.speakNow) and hasClickAction()).performClick()
        val intent = org.robolectric.Shadows.shadowOf(rule.activity).nextStartedActivity
        assertEquals("android.speech.action.RECOGNIZE_SPEECH", intent.action); assertEquals("de-AT", intent.getStringExtra("android.speech.extra.LANGUAGE"))
        val before = vm.profile.progress
        vm.heard(listOf("ganz falsch")); shot("speak-wrong"); rule.onNodeWithText(German.phoneHeard("ganz falsch")).assertExists()
        vm.heard(listOf(vm.speakRound!!.word!!.text)); shot("speak-right"); rule.onNodeWithText(German.next).performClick()
        rule.onNodeWithText(German.skip).performClick()
        repeat(8) { val w = vm.speakRound!!.word!!.text; vm.heard(listOf("x", w)); assertEquals(w, vm.speakRound!!.heard); vm.nextSpeaking() }
        shot("speak-done"); rule.onNodeWithText(German.speakResult(9, 10)).assertExists()
        assertEquals(before, vm.profile.progress); assertTrue(vm.today in vm.profile.roundDays)
        assertEquals(listOf("SPEAKING 9/10"), vm.profile.rounds.values.toList())
        vm.newSpeaking(); rule.waitForIdle(); rule.onNodeWithText(German.speakSentences).performClick(); rule.waitForIdle(); shot("speak-sentence")
        val full = vm.speakRound!!.word!!.fullSentence; assertTrue(vm.speakRound!!.sentences)
        rule.onNodeWithText(German.listenSlowly).performClick(); assertFalse(vm.slow)
        vm.heard(listOf(full.substringBefore(' '))); rule.waitForIdle(); shot("speak-sentence-wrong")
        assertFalse(vm.speakRound!!.right); rule.onNodeWithText(German.missedWords).performScrollTo().assertExists()
        vm.heard(listOf("x", full)); assertTrue(vm.speakRound!!.right)
        while (vm.speakRound!!.word != null) vm.nextSpeaking()
        rule.waitForIdle(); shot("speak-sentence-end"); rule.onNodeWithText(German.sentenceResult(1, vm.speakRound!!.results.size)).assertExists()
        vm.closeSpeaking(); vm.configure(app = AppLanguage.AR, language = ClueLanguage.AR); shot("speak-home-ar"); vm.newSpeaking(); vm.heard(listOf("x")); shot("speak-ar")
    }

    @Test @Config(qualifiers = "w392dp-h871dp-xhdpi") fun widgetAndNewJobs() {
        val vm = newModel(); vm.configure(app = AppLanguage.DE, language = ClueLanguage.EN, level = Level.A2)
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val today = java.time.LocalDate.of(2026, 12, 28)
        val words = WordFile.parseLenient(app.assets.open("words.txt").bufferedReader().readText())
        val year = (0L until 300).map { WordWidget.wordOf(words, Level.A2, today.plusDays(it))!!.text }; assertEquals(300, year.toSet().size)
        WordWidget.remember(app, setOf(java.time.LocalDate.now(), java.time.LocalDate.now().minusDays(1)))
        fun text(day: java.time.LocalDate, id: Int) = WordWidget.views(app, day)!!.apply(app, null).findViewById<android.widget.TextView>(id).text.toString()
        assertEquals("2 Tage in Folge", text(java.time.LocalDate.now(), R.id.widget_streak)); assertEquals(German.newGrid, text(java.time.LocalDate.now().plusDays(5), R.id.widget_streak))
        assertTrue(text(today, R.id.widget_word).endsWith(year[0]))
        val manager = android.appwidget.AppWidgetManager.getInstance(app); val shadow = org.robolectric.Shadows.shadowOf(manager)
        val id = shadow.createWidget(WordWidget::class.java, R.layout.widget_word)
        assertEquals(German.wordOfDay, shadow.getViewFor(id).findViewById<android.widget.TextView>(R.id.widget_title).text)
        val views = AppLanguage.entries.map { l -> vm.configure(app = l, language = ClueLanguage.entries[(l.ordinal - 1).coerceAtLeast(0)]); WordWidget.views(app, java.time.LocalDate.now())!! }
        rule.setContent {
            AppTheme { androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.padding(30.dp), androidx.compose.foundation.layout.Arrangement.spacedBy(20.dp)) {
                views.forEach { androidx.compose.ui.viewinterop.AndroidView({ c -> it.apply(c, null) }, androidx.compose.ui.Modifier.size(180.dp, 100.dp)) }
            } }
        }
        shot("widget")
        // The last line fits at the smallest usual size.
        val px = { dp: Int -> android.view.View.MeasureSpec.makeMeasureSpec((dp * app.resources.displayMetrics.density).toInt(), android.view.View.MeasureSpec.AT_MOST) }
        views.forEach { val v = it.apply(app, null); v.measure(px(180), px(400)); assertTrue("${v.measuredHeight}", v.measuredHeight <= 100 * app.resources.displayMetrics.density) }
        for (j in JobArea.entries) { vm.newGame(Topic.MIXED, job = j); assertTrue(vm.entries.size >= 6); assertTrue(strings(AppLanguage.DE).title(vm.game!!).startsWith("Berufswörter: ")); vm.closeGame(); assertTrue(vm.jobTotal(j) >= 50) }
        AppLanguage.entries.forEach { assertEquals(JobArea.entries.toSet(), strings(it).jobNames.keys) }
    }

    @Test @Config(qualifiers = "w392dp-h871dp-xhdpi") fun newHome() {
        val vm = newModel(); vm.configure(app = AppLanguage.DE, language = ClueLanguage.EN, level = Level.A2); vm.canRecognise = true; vm.canSpeak = true
        rule.setContent { WortgitterApp(vm) {} }; shot("home-22")
        rule.onNodeWithText("Kinderbetreuung", substring = true).performScrollTo(); shot("home-22-jobs")
        rule.onNodeWithText("Reinigung", substring = true).performClick(); shot("home-22-type"); rule.onNodeWithText(German.small).performClick(); rule.waitForIdle(); assertEquals(JobArea.CLEANING, vm.game!!.job)
    }

    @Test @Config(qualifiers = "w392dp-h871dp-xhdpi") fun bigPuzzle() {
        val vm = newModel(); vm.configure(app = AppLanguage.DE, language = ClueLanguage.EN, level = Level.A1)
        rule.setContent { WortgitterApp(vm) {} }
        rule.onNodeWithText(German.bigLater).assertExists(); rule.onNodeWithText(German.big).performClick(); rule.waitForIdle(); assertNull(vm.game)
        vm.configure(level = Level.B1); shot("big-home")
        rule.onNodeWithText(German.big).performClick(); rule.waitForIdle()
        val g = vm.game!!
        assertTrue(g.big); assertFalse(vm.building); assertEquals(German.big, German.title(g)); assertEquals(g, SaveJson.decodeFromString<Game>(SaveJson.encodeToString(g)))
        shot("big-start")
        vm.reveal(); vm.closeCard(); vm.step(3); shot("big-play")
        vm.closeGame(); shot("big-resume"); vm.open(vm.history.first())
        vm.solveAll(); shot("big-done"); assertTrue(vm.finished)
        rule.onNodeWithText(German.another).performClick(); rule.waitForIdle()
        assertTrue(vm.game!!.big && vm.game!!.id != g.id && vm.history.size == 2)
        vm.closeGame(); vm.configure(app = AppLanguage.AR, language = ClueLanguage.AR); shot("big-home-ar")
        vm.configure(app = AppLanguage.UK, level = Level.A1); shot("big-home-uk")
    }

    @Test @Config(qualifiers = "w392dp-h871dp-xhdpi") fun bigPuzzleOfOneList() {
        val vm = newModel(); vm.configure(app = AppLanguage.DE, language = ClueLanguage.EN, level = Level.B1)
        rule.setContent { WortgitterApp(vm) {} }
        fun choose(what: String, option: String) { rule.onAllNodesWithText(what, substring = true).onFirst().performScrollTo().performClick(); rule.waitForIdle(); if (option == German.big) shot("type-$what"); rule.onAllNodesWithText(option).onLast().performClick(); rule.waitForIdle() }
        choose("Pflege", German.big)
        var g = vm.game!!; assertTrue(g.big); assertEquals(JobArea.CARE, g.job); assertEquals("Großes Rätsel: Pflege", German.title(g)); shot("big-care")
        vm.solveAll(); rule.onNodeWithText(German.another).performClick(); rule.waitForIdle()
        assertTrue(vm.game!!.big && vm.game!!.job == JobArea.CARE && vm.game!!.id != g.id); vm.closeGame(); rule.waitForIdle()
        choose("Gesundheit", German.small).also { g = vm.game!! }; assertFalse(g.big); assertEquals(ExamArea.HEALTH, g.exam); vm.closeGame(); rule.waitForIdle()
        val travel = German.topics.getValue(Topic.TRAVEL); choose(travel, German.big); g = vm.game!!
        assertTrue(g.big && g.topic == Topic.TRAVEL && vm.entries.count { it.word.theme == "travel" } >= 6); shot("big-travel"); vm.closeGame()
        vm.configure(level = Level.A1); rule.waitForIdle(); rule.onNodeWithText(travel).performScrollTo().performClick(); rule.waitForIdle()
        assertFalse(vm.game!!.big)  // no question at A1
        vm.closeGame(); vm.configure(app = AppLanguage.AR, level = Level.A2); rule.waitForIdle()
        rule.onNodeWithText(Arabic.topics.getValue(Topic.TRAVEL)).performScrollTo().performClick(); shot("type-ar")
    }

    @Test @Config(qualifiers = "w392dp-h871dp-xhdpi") fun nextPuzzleAlwaysComes() {
        val vm = newModel(); vm.configure(app = AppLanguage.DE, language = ClueLanguage.EN, level = Level.A2)
        rule.setContent { WortgitterApp(vm) {} }
        fun next(): Game { vm.solveAll(); val old = vm.game!!.id; rule.waitForIdle(); rule.onNodeWithText(German.another).performClick(); rule.waitForIdle(); return vm.game!!.also { assertNotEquals(old, it.id); assertFalse(vm.finished) } }
        vm.newBigGame(job = JobArea.CARE); rule.waitForIdle(); assertEquals(Level.A2, vm.game!!.level)
        vm.configure(level = Level.A1); next().let { assertFalse(it.big); assertEquals(JobArea.CARE, it.job); assertEquals(Level.A1, it.level) }
        vm.closeGame(); val saved = vm.metWords.ifEmpty { listOf(vm.word("Brot")!!) }.take(1) + listOf("Haus", "Auto", "Tisch", "Lampe").map { vm.word(it)!! }
        saved.distinct().forEach(vm::toggleSaved)
        vm.newGame(Topic.MIXED, own = OwnList.SAVED); assertEquals(OwnList.SAVED, vm.game!!.own); saved.distinct().forEach(vm::toggleSaved)
        assertNull(next().own)
        // On a phone without a voice there is no dead button.
        vm.solveAll(); vm.openCard(vm.word("Brot")!!); rule.waitForIdle(); rule.onNodeWithText(German.listen).assertDoesNotExist()
        vm.canSpeak = true; rule.waitForIdle(); rule.onNodeWithText(German.listen).assertExists()
    }

    @Test @Config(qualifiers = "w392dp-h871dp-xhdpi") fun bigPuzzleDoesNotInterrupt() {
        val io = kotlinx.coroutines.test.StandardTestDispatcher(); fun finish() { io.scheduler.advanceUntilIdle(); rule.waitForIdle() }
        val vm = GameViewModel(ApplicationProvider.getApplicationContext(), null, io, feedUrl = ""); vm.configure(app = AppLanguage.DE, language = ClueLanguage.EN, level = Level.A2)
        rule.setContent { WortgitterApp(vm) {} }
        vm.newBigGame(); assertTrue(vm.building); vm.newGame(Topic.MIXED); val small = vm.game!!; vm.type('X'); finish()
        assertFalse(vm.building); assertEquals(small.id, vm.game!!.id); assertEquals(2, vm.games.size)
        val big = vm.games.values.single { it.big }; assertEquals("", big.letters)
        vm.solveAll(); vm.closeGame(); rule.waitForIdle(); rule.onNodeWithText(German.resume).performScrollTo().performClick(); assertEquals(big.id, vm.game!!.id)  // it waits on the home page
        vm.solveAll(); rule.waitForIdle(); rule.onNodeWithText(German.another).performClick(); rule.mainClock.autoAdvance = false; rule.mainClock.advanceTimeBy(300)
        rule.onNodeWithText(German.another).assertDoesNotExist(); shot("next-waiting"); rule.mainClock.autoAdvance = true; finish()
        assertTrue(vm.game!!.big && vm.game!!.id != big.id); vm.closeGame(); rule.waitForIdle()
        vm.newBigGame(); tab(German.profile); finish(); assertNull(vm.game); tab(German.home)
        vm.newBigGame(); finish(); assertTrue(vm.game!!.big)  // nothing else opened
    }

    @Test @Config(qualifiers = "w360dp-h640dp-xhdpi") fun hiddenRowsHaveArrows() {
        val vm = newModel(); vm.configure(app = AppLanguage.DE, language = ClueLanguage.EN, level = Level.B1)
        rule.setContent { WortgitterApp(vm) {} }
        tallGrid(vm); shot("tall-grid-small")
        for (r in 5..10) rule.onNodeWithContentDescription("$r/2 ").assertIsDisplayed()  // all of the current word
        rule.onNodeWithContentDescription(German.gridUp).performClick(); rule.waitForIdle(); shot("tall-grid-small-top")
        rule.onNodeWithContentDescription("1/3 ").assertIsDisplayed(); rule.onNodeWithContentDescription(German.gridUp).assertDoesNotExist()
        rule.onNodeWithContentDescription(German.gridDown).performClick(); rule.waitForIdle(); rule.onNodeWithContentDescription("10/2 ").assertIsDisplayed()
    }

    private val sample = """{"date":"2026-12-27","title":"Viel Schnee in den Bergen","url":"https://example.at/1","sentences":[
        {"de":"In den Bergen liegt jetzt viel Schnee.","en":"There is a lot of snow in the mountains now.","ar":"يوجد الآن ثلج كثير في الجبال.","uk":"У горах зараз багато снігу.","id":"Sekarang ada banyak salju di pegunungan."},
        {"de":"Bei viel Schnee kann es eine Lawine geben.","en":"With a lot of snow there can be an avalanche.","ar":"مع الثلج الكثير قد يحدث انهيار ثلجي.","uk":"Коли багато снігу, може зійти лавина.","id":"Kalau salju banyak, bisa terjadi longsoran salju."},
        {"de":"Eine Lawine ist sehr viel Schnee, der schnell ins Tal rutscht.","en":"An avalanche is a lot of snow sliding quickly into the valley.","ar":"الانهيار الثلجي هو ثلج كثير ينزلق بسرعة إلى الوادي.","uk":"Лавина — це дуже багато снігу, який швидко сповзає в долину.","id":"Longsoran salju adalah salju sangat banyak yang meluncur cepat ke lembah."},
        {"de":"Vor einer Wanderung soll man den Wetterbericht lesen.","en":"Before a hike you should read the weather report.","ar":"قبل المشي في الجبال يجب قراءة النشرة الجوية.","uk":"Перед походом треба прочитати прогноз погоди.","id":"Sebelum mendaki sebaiknya membaca prakiraan cuaca."}],
        "question":"Was soll man vor einer Wanderung lesen?","options":["den Wetterbericht","ein Rezept","einen Roman"],"answer":0}"""

    @Test fun textOfTheDay() {
        ApplicationProvider.getApplicationContext<android.app.Application>().getSharedPreferences("wortgitter", 0).edit().putString("newsText", sample).commit()
        val said = mutableListOf<String>()
        val vm = newModel(); vm.configure(app = AppLanguage.DE, level = Level.A2); vm.canSpeak = true
        rule.setContent { WortgitterApp(vm) { said += it } }
        shot("text-home")
        rule.onNodeWithText("Viel Schnee in den Bergen").performScrollTo().performClick()
        rule.onNodeWithText("There is a lot of snow in the mountains now.").assertDoesNotExist()
        rule.onNodeWithText("In den Bergen liegt jetzt viel Schnee.").performClick()
        rule.onNodeWithText("There is a lot of snow in the mountains now.").assertExists()
        rule.onNodeWithText(German.listen).performClick(); assertTrue(said.last().startsWith("In den Bergen liegt jetzt viel Schnee. Bei viel"))
        assertTrue(vm.textWords(vm.newsText!!).any { it.text == "Lawine" }); shot("text")
        rule.onNodeWithText("ein Rezept").performScrollTo().performClick()
        rule.onNodeWithText(German.solution("den Wetterbericht")).assertExists()
        rule.onNodeWithText(German.aiNote).performScrollTo().assertIsDisplayed(); rule.onNodeWithText(German.readMore).performScrollTo(); shot("text-end")
        rule.onNodeWithText("die Lawine").performScrollTo().performClick(); assertEquals("Lawine", vm.card!!.text); vm.closeCard()
        vm.configure(app = AppLanguage.AR, language = ClueLanguage.AR); shot("text-ar")
        rule.onNodeWithContentDescription(Arabic.back).performClick(); rule.waitForIdle(); assertEquals("", said.last())
        rule.onNodeWithText(Arabic.newGrid).assertExists()
    }

    @Test @Config(qualifiers = "w392dp-h871dp-xhdpi") fun newsFromMyRegion() {
        ApplicationProvider.getApplicationContext<android.app.Application>().getSharedPreferences("wortgitter", 0).edit()
            .putString("regionNews", """{"tried":{"K":"2026-12-30"},"regions":{"K":$sample,"T":{"title":"broken"}}}""").commit()
        val said = mutableListOf<String>()
        val vm = newModel(); vm.configure(app = AppLanguage.EN, language = ClueLanguage.EN, level = Level.A2); vm.canSpeak = true
        rule.setContent { WortgitterApp(vm) { said += it } }
        fun choose(from: String, to: String) { rule.onNodeWithText("${English.myRegion}: $from").performScrollTo().performClick(); rule.waitForIdle(); rule.onAllNodesWithText(to).filterToOne(hasAnyAncestor(isPopup())).performClick(); rule.waitForIdle() }
        rule.onNodeWithText(English.regionNews).performScrollTo(); shot("region-home-new"); rule.onNodeWithText(English.regionNews).performClick(); rule.waitForIdle(); shot("region-choose")
        choose(English.chooseRegion, "Kärnten"); assertEquals(Region.KAERNTEN, vm.profile.region); shot("region-text")
        rule.onNodeWithText("In den Bergen liegt jetzt viel Schnee.").performClick(); rule.onNodeWithText("There is a lot of snow in the mountains now.").assertExists()
        rule.onNodeWithText(English.listen).performScrollTo().performClick(); assertTrue(said.last().startsWith("In den Bergen"))
        choose("Kärnten", "Tirol"); rule.onNodeWithText(English.noRegionNews).assertExists(); assertEquals("", said.last())
        choose("Tirol", "Kärnten"); rule.onNodeWithContentDescription(English.back).performClick(); rule.waitForIdle()
        rule.onNodeWithText("${English.regionNews} · Kärnten", substring = true).performScrollTo(); shot("region-home")
        vm.configure(app = AppLanguage.AR, language = ClueLanguage.AR); shot("region-home-ar"); vm.openRegionNews(); shot("region-ar"); vm.closeText()
        vm.openText(); rule.waitForIdle(); rule.onNodeWithText(strings(AppLanguage.AR).myRegion, substring = true).assertDoesNotExist()
    }

    @Test fun jobWordsAndSharing() {
        val vm = newModel(); vm.configure(app = AppLanguage.DE, level = Level.A1)
        rule.setContent { WortgitterApp(vm) {} }
        rule.onAllNodesWithText(German.newsText, substring = true).assertCountEquals(if (vm.newsText == null) 0 else 1)  // never an empty card
        rule.onNodeWithText("Pflege", substring = true).performScrollTo(); shot("job-home")
        rule.onNodeWithText("Pflege", substring = true).performClick(); rule.waitForIdle()
        rule.onNodeWithText("Berufswörter: Pflege").assertExists(); assertEquals(Level.A1, vm.game!!.level); assertTrue(vm.entries.any { it.word.level == Level.A1 } && vm.entries.none { it.word.level == Level.B1 })  // easy job words first
        vm.solveAll(reveal = 1); shot("job-done")
        assertEquals(vm.entries.size, vm.jobPractised(JobArea.CARE))
        rule.onNodeWithContentDescription(German.share).performClick()
        val chooser = org.robolectric.Shadows.shadowOf(rule.activity).nextStartedActivity
        val shared = chooser.getParcelableExtra(android.content.Intent.EXTRA_INTENT, android.content.Intent::class.java)!!.getStringExtra(android.content.Intent.EXTRA_TEXT)!!
        println(shared)
        assertTrue(shared.startsWith("Wortgitter A1 · Berufswörter: Pflege\n") && "🟥" in shared && "🟩" in shared && German.points(vm.game!!.points) in shared)
        rule.onNodeWithText(German.another).performClick(); assertEquals(JobArea.CARE, vm.game!!.job)
        assertEquals("Wortgitter · Schnelle Runde\n🟩🟥\n1 von 2 richtig", shareText(Round(emptyList(), results = listOf(true, false)), German))
        vm.closeGame()
        for (l in listOf(AppLanguage.AR, AppLanguage.UK, AppLanguage.ID)) { vm.configure(app = l); rule.waitForIdle(); rule.onNodeWithText(strings(l).jobs).performScrollTo(); shot("job-$l") }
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
        for (l in listOf(Level.A1, Level.A2)) {
            vm.configure(level = l); rule.waitForIdle()
            rule.onNodeWithText(German.exam).assertDoesNotExist(); rule.onNodeWithText("Ämter").assertDoesNotExist()
            rule.onNodeWithText(German.jobs).performScrollTo().assertIsDisplayed(); shot("exam-hidden-$l")
        }
        vm.configure(level = Level.B1); rule.waitForIdle()
        rule.onNodeWithText(German.exam).performScrollTo(); shot("exam-home")
        rule.onNodeWithText("Ämter").performScrollTo().performClick(); rule.waitForIdle(); rule.onNodeWithText(German.small).performClick(); rule.waitForIdle()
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
        assertTrue((1..10).any { vm.newGame(Topic.SPORT); vm.entries.any { it.word.text == "Tennis" } })
        val g = vm.game!!; assertEquals(1, g.newsWords.count { it.startsWith("Tennis|") })
        file.writeText("")
        newModel().let { it.open(it.games.getValue(g.id)); assertEquals(g.id, it.game?.id) }
        file.delete()
    }

    private fun play(name: String, app: String?, clues: String, level: String, s: Strings) {
        val vm = newModel(); vm.canSpeak = true
        val spoken = mutableListOf<String>()
        rule.setContent { WortgitterApp(vm) { spoken += it } }
        app?.let { rule.onAllNodesWithText(it)[0].performClick() }  // German is preselected
        rule.onAllNodesWithText(clues).onLast().performClick()
        rule.onNodeWithText(level).performScrollTo().performClick()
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
        rule.onNodeWithText(s.topics.getValue(Topic.NATURE)).performScrollTo().performClick(); rule.waitForIdle()
        if (vm.bigAllowed) rule.onNodeWithText(s.small).performClick()
        rule.waitForIdle(); assertEquals(Topic.NATURE, vm.game!!.topic)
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

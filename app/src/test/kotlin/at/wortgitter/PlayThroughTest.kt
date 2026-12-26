package at.wortgitter

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import at.wortgitter.core.*
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureScreenRoboImage
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@OptIn(ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-420dpi")
class PlayThroughTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private fun shot(name: String) { rule.waitForIdle(); captureScreenRoboImage("build/shots/$name.png") }
    private fun newModel() = GameViewModel(ApplicationProvider.getApplicationContext())

    @Test fun english() = play("en", "English", "A2", English)
    @Test fun arabic() = play("ar", "العربية", "A1", Arabic)
    @Test @Config(qualifiers = "w360dp-h640dp-night-xhdpi") fun smallDarkPhone() {
        val vm = newModel()
        vm.configure(ClueLanguage.EN, Level.B1)
        rule.setContent { WortgitterApp(vm) {} }
        repeat(2) { rule.onNodeWithText("Hint", substring = true).performClick() }
        shot("small-dark")
        // The first and last cell can both be brought on screen, at a tappable size.
        listOf(vm.slots.minBy { it.place.row }, vm.slots.maxBy { it.place.cells().last().first }).forEach { s ->
            vm.tap(s.place.cells().let { if (s.place.row == 0) it.first() else it.last() }); rule.waitForIdle()
            val c = vm.cursor
            rule.onNodeWithContentDescription("${c.first + 1}/${c.second + 1} ").assertIsDisplayed().assertWidthIsAtLeast(30.dp)
        }
        rule.onNodeWithContentDescription("Taste ẞ").assertIsDisplayed()
    }

    private fun play(name: String, language: String, level: String, s: Strings) {
        val vm = newModel()
        val spoken = mutableListOf<String>()
        rule.setContent { WortgitterApp(vm) { spoken += it } }
        rule.onNodeWithText(language).performClick()
        rule.onNodeWithText(level).performClick()
        shot("$name-1-setup")
        rule.onNodeWithText(s.start).performClick()
        assertTrue("news words are used", vm.slots.any { it.word.trendTopic != null })

        // Three real taps on "Hint", then a wrong and a right attempt on the on-screen keyboard.
        // The feed changes daily, so take any noun (it has the article quiz), preferably a news word.
        val nouns = vm.slots.filter { it.word.article != null }
        vm.select(vm.slots.indexOf(nouns.firstOrNull { it.word.trendTopic != null } ?: nouns.first()))
        rule.waitForIdle()
        repeat(3) { rule.onNodeWithText(s.hint, substring = true).performClick() }
        val target = vm.slots[vm.selected]
        assertEquals(3, target.hints)
        val wrongLetter = if (target.place.word.last() == 'X') 'Y' else 'X'
        (target.place.word.dropLast(1) + wrongLetter).forEach { rule.onNodeWithContentDescription("Taste $it").performClick() }
        assertTrue(vm.isWrong(vm.slots[vm.selected]))
        shot("$name-2-grid")
        rule.onNodeWithContentDescription("Löschen").performClick()
        rule.onNodeWithContentDescription("Taste ${target.place.word.last()}").performClick()
        assertEquals(target.word, vm.card)
        shot("$name-3-quiz")
        rule.onNode(hasText(target.word.article!!) and hasClickAction()).performClick()
        rule.onNodeWithText(s.correct).assertExists()
        rule.onNodeWithText(s.listen).performClick()
        assertTrue(spoken.single().contains(target.word.text))
        shot("$name-4-card")
        rule.onNodeWithText(s.next).performScrollTo().performClick()

        // Closing the app must lose nothing.
        newModel().let { again ->
            assertEquals(vm.letters, again.letters); assertEquals(vm.slots, again.slots); assertEquals(vm.progress, again.progress)
        }
        while (!vm.finished) {
            vm.select(vm.slots.indexOfFirst { !it.solved })
            vm.reveal(); rule.waitForIdle()
            if (vm.quiz) { val a = vm.card!!.article!!; vm.answerArticle(if (a == "der") "die" else "der") }
            vm.closeCard()
        }
        shot("$name-5-done")
        assertEquals(1, vm.streak)
        assertEquals(vm.slots.map { it.word.text }.toSet(), vm.progress.keys)
        rule.onNodeWithText(s.words).performClick()
        shot("$name-6-words")
        rule.onNodeWithText(s.today).performClick()
        rule.onNodeWithText(s.another).performClick()
        assertFalse(vm.finished)
        assertTrue("met trend words stay in the lexicon", vm.lexicon.any { it.text == target.word.text })
    }
}

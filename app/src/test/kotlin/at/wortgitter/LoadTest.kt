package at.wortgitter

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.core.app.ApplicationProvider
import at.wortgitter.core.*
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Runnable
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.coroutines.CoroutineContext

/** Learners with very many grids, and what each of them asks of the shared database. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-420dpi")
class LoadTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val files get() = File(app.filesDir, "games").listFiles()!!.filter { it.extension == "json" }

    /** Background work waits until the test lets it run. */
    private class Held : CoroutineDispatcher() {
        private val waiting = ArrayDeque<Runnable>()
        override fun dispatch(context: CoroutineContext, block: Runnable) { waiting += block }
        fun run() { do { while (waiting.isNotEmpty()) waiting.removeFirst().run(); shadowOf(android.os.Looper.getMainLooper()).idle() } while (waiting.isNotEmpty()) }
    }

    private fun played(n: Int) = newModel().let { vm ->
        vm.newGame(Topic.MIXED); vm.solveAll(); val g = vm.game!!; vm.closeGame()
        (1..n).map { g.copy(id = "old-$it", startedAt = g.startedAt - it * 8_640_000L, finishedAt = g.startedAt - it * 8_640_000L) }
    }

    @Test fun savedGridsDoNotHoldUpTheStart() {
        played(1500).forEach { File(app.filesDir, "games/${it.id}.json").writeText(SaveJson.encodeToString(it)) }
        val io = Held(); val backend = FakeBackend()
        val vm = GameViewModel(app, backend, io, feedUrl = "", legalUrl = "")
        assertFalse(vm.loaded); assertTrue(vm.games.isEmpty())
        // Playing and signing in work before the old grids are there, and nothing is lost.
        vm.newGame(Topic.MIXED); vm.type('Q'); val new = vm.game!!
        vm.signUp("viel@example.com", "geheim123")
        io.run()
        assertTrue(vm.loaded); assertFalse(vm.busy); assertNull(vm.cloudError)
        assertEquals(1502, vm.games.size); assertEquals(new, vm.games[new.id]); assertEquals(1502, backend.games("viel@example.com").size)
        // A second phone gets all of them, on screen and saved.
        wipeDevice(); val second = newModel(backend); second.signIn("viel@example.com", "geheim123")
        assertEquals(vm.games, second.games); assertEquals(1502, files.size)
        assertEquals(vm.games, newModel(backend).games)
    }

    @Test fun rankingIsOnlyReadWhileItIsShown() {
        val backend = FakeBackend(); val vm = newModel(backend); vm.configure(app = AppLanguage.EN)
        vm.signUp("a@example.com", "geheim123"); vm.configure(nickname = "Lena")
        rule.setContent { WortgitterApp(vm) {} }; rule.waitForIdle()
        fun tab(n: String) { rule.onNode(hasText(n) and hasClickAction() and isSelectable()).performClick(); rule.waitForIdle() }
        repeat(5) { vm.sync(); rule.waitForIdle() }
        assertEquals(0, backend.rankingReads)
        tab(English.profile); assertEquals(1, backend.rankingReads); assertEquals(listOf(0), vm.ranking!!.map { it.points })
        repeat(3) { tab(English.home); tab(English.profile); vm.sync(); rule.waitForIdle() }
        assertEquals(1, backend.rankingReads)
        tab(English.home); vm.newGame(Topic.MIXED); vm.solveAll(); vm.closeGame(); rule.waitForIdle()
        tab(English.profile); assertEquals(2, backend.rankingReads); assertTrue(vm.ranking!!.single().points > 0)
    }
}

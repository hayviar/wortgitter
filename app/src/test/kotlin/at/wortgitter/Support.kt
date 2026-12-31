package at.wortgitter

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import at.wortgitter.core.*
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureScreenRoboImage
import kotlinx.coroutines.Dispatchers

/** Firebase in memory; the real client is tested against the emulators in :core. */
class FakeBackend : Backend {
    private class User(val account: Account, val password: String) { var profile: Profile? = null; val games = HashMap<String, Game>() }
    private val users = HashMap<String, User>()
    var error: CloudError? = null
    /** Something that no part of the app expects, such as stored data that cannot be read. */
    var crash = false
    val emails get() = users.keys.toSet()
    fun games(email: String) = users.getValue(email).games

    private fun check() { if (crash) throw kotlinx.serialization.SerializationException("test"); error?.let { throw CloudException(it, "test") } }
    private fun of(a: Account) = users.values.firstOrNull { it.account.uid == a.uid } ?: throw CloudException(CloudError.SIGNED_OUT, "gone")
    override fun signUp(email: String, password: String): Account {
        check()
        if (email in users) throw CloudException(CloudError.EMAIL_TAKEN, "")
        return Account("uid-$email", email, "r").also { users[email] = User(it, password) }
    }
    override fun signIn(email: String, password: String): Account {
        check()
        return users[email]?.takeIf { it.password == password }?.account ?: throw CloudException(CloudError.WRONG_LOGIN, "")
    }
    val confirmations = mutableListOf<String>(); val confirmed = mutableSetOf<String>(); var mailError: CloudError? = null
    override fun sendConfirmation(a: Account, language: String) { check(); mailError?.let { throw CloudException(it, "") }; confirmations += "${a.email} $language" }
    override fun isConfirmed(a: Account): Boolean { check(); return a.email in confirmed }
    override fun sendPasswordReset(email: String, language: String) = check()
    override fun deleteAccount(account: Account, password: String, weeks: List<String>) { signIn(account.email, password); users.remove(account.email) }
    override fun sync(a: Account, profile: Profile, games: Map<String, Game>, changed: Set<String>, cursor: String, now: Long): SyncResult {
        check()
        val u = of(a)
        val p = u.profile?.let { Profile.merge(it, profile) } ?: profile
        u.profile = p
        changed.forEach { id -> games[id]?.let { g -> u.games[id] = u.games[id]?.let { Game.merge(it, g) } ?: g } }
        return SyncResult(p, games + u.games, "x")
    }
    val reports = mutableListOf<Report>()
    override fun report(r: Report) { check(); reports += r }
    var rankingReads = 0
    override fun ranking(a: Account, week: String) = users.values.filter { it.profile?.nickname?.isNotEmpty() == true }
        .map { Rank(it.account.uid, it.profile!!.nickname, Stats.weekPoints(it.games.values, System.currentTimeMillis())) }.sortedByDescending { it.points }.also { rankingReads++ }
}

fun newModel(backend: Backend? = null, legalUrl: String = "") = GameViewModel(ApplicationProvider.getApplicationContext<Application>(), backend, Dispatchers.Unconfined, feedUrl = "", legalUrl = legalUrl)

/** Like a second phone: nothing stored. */
fun wipeDevice() {
    val app = ApplicationProvider.getApplicationContext<Application>()
    listOf("wortgitter", "account").forEach { app.getSharedPreferences(it, 0).edit().clear().commit() }
    app.filesDir.listFiles()!!.forEach { it.deleteRecursively() }
}

fun GameViewModel.solveAll(reveal: Int = 0) {
    var n = 0
    while (!finished) {
        select(game!!.slots.indexOfFirst { !it.solved })
        if (n++ < reveal) reveal() else {
            val e = entries[selected]
            e.cells.zip(e.word.answer.toList()).forEach { (c, l) -> if (!entries[selected].slot.solved) { tapTo(c); type(l) } }
        }
        if (quiz) answerArticle(card!!.article!!)
        closeCard()
    }
}
private fun GameViewModel.tapTo(c: Cell) { val was = selected; if (cursor != c) tap(c); if (selected != was) tap(c) }

@OptIn(ExperimentalRoborazziApi::class)
fun screenshot(name: String) = captureScreenRoboImage("build/shots/$name.png")

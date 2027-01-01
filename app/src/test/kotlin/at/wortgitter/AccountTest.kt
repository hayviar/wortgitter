package at.wortgitter

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.core.app.ApplicationProvider
import at.wortgitter.core.*
import kotlinx.serialization.json.*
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
class AccountTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val s = English
    private val cloud = FakeBackend()
    private fun idle() = rule.waitForIdle()
    private fun played(level: Level = Level.A1) = newModel(cloud).apply { configure(AppLanguage.EN, ClueLanguage.EN, level); newGame(Topic.MIXED); solveAll(); closeGame() }

    @Test fun signUpAndRankingOnScreen() {
        cloud.signUp("b@example.com", "geheim123").let { cloud.sync(it, Profile(nickname = "Jörg"), emptyMap(), emptySet(), "", 0) }
        val vm = played()
        rule.setContent { WortgitterApp(vm) {} }
        rule.onNode(hasText(s.profile) and isSelectable()).performClick()
        idle(); screenshot("account-1-form")
        rule.onNodeWithText(s.email).performTextInput("b@example.com")
        rule.onNodeWithText(s.password).performTextInput("geheim123")
        rule.onNode(hasText(s.signUp) and hasClickAction()).assertIsNotEnabled()
        rule.onNodeWithText(s.ageCheck).performScrollTo().performClick(); idle(); screenshot("account-1-form-filled")
        rule.onNode(hasText(s.signUp) and hasClickAction()).performScrollTo().performClick()
        rule.onNodeWithText(s.errors.getValue(CloudError.EMAIL_TAKEN)).assertExists()
        rule.onNodeWithText(s.email).performTextReplacement("a@example.com")
        rule.onNode(hasText(s.signUp) and hasClickAction()).performScrollTo().performClick()
        rule.onNodeWithText("a@example.com").assertExists()
        rule.onNodeWithText(s.nickname).performScrollTo().performTextInput("Lena")
        rule.onNodeWithText(s.join).performScrollTo().performClick()
        assertEquals(listOf("a@example.com en"), cloud.confirmations)
        idle(); assertEquals(listOf("Lena", "Jörg"), vm.ranking!!.map { it.name })
        rule.onNodeWithText(s.leave).performScrollTo()
        rule.onNodeWithText(s.rankingRule).assertExists(); assertEquals(vm.history.sumOf { it.points }, vm.ranking!!.first().points)
        screenshot("account-2-ranking")
        assertEquals(1, cloud.games("a@example.com").size)
    }

    @Test fun feedback() {
        val vm = newModel(cloud); vm.configure(app = AppLanguage.DE, language = ClueLanguage.EN, level = Level.A2)
        rule.setContent { WortgitterApp(vm) {} }
        rule.onNode(hasText(German.profile) and isSelectable()).performClick(); idle()
        rule.onNodeWithText(German.feedbackOpen).performScrollTo(); idle(); screenshot("feedback-profile"); rule.onNodeWithText(German.feedbackOpen).performClick(); idle()
        rule.onNodeWithText(German.reportSend).assertIsNotEnabled()
        rule.onNodeWithContentDescription("4/5").performClick(); rule.onNodeWithText(German.reportSend).assertIsEnabled()
        rule.onNodeWithText(German.feedbackKinds.getValue(FeedbackKind.IDEA)).performClick()
        rule.onNodeWithText(German.feedbackNote).performTextInput("Mehr Berufe bitte"); idle(); screenshot("feedback-form")
        cloud.error = CloudError.OFFLINE; rule.onNodeWithText(German.reportSend).performScrollTo().performClick(); idle(); assertEquals(0, cloud.reports.size)
        rule.onNodeWithText("Mehr Berufe bitte").assertExists()  // nothing typed is lost
        cloud.error = null; rule.onNodeWithText(German.reportSend).performScrollTo().performClick(); idle(); screenshot("feedback-sent")
        cloud.reports.single().let { assertEquals("feedback: IDEA 4/5", it.about); assertEquals("Mehr Berufe bitte", it.note); assertEquals(ReportReason.OTHER, it.reason) }
        rule.onNodeWithText(German.reportClose).performClick(); idle(); rule.onNodeWithText(German.feedbackOpen).assertExists()  // back in the profile
        vm.configure(app = AppLanguage.AR); vm.openReport(FEEDBACK); idle(); screenshot("feedback-ar")
    }

    @Test fun reportingAndLegalLinks() {
        cloud.signUp("b@example.com", "geheim123").let { cloud.sync(it, Profile(nickname = "Jörg"), emptyMap(), emptySet(), "", 0) }
        val vm = newModel(cloud, "https://example.com/w/"); vm.configure(AppLanguage.DE, ClueLanguage.EN, Level.A1)
        val opened = mutableListOf<String>()
        rule.setContent { androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalUriHandler provides object : androidx.compose.ui.platform.UriHandler {
            override fun openUri(uri: String) { opened += uri } }) { WortgitterApp(vm) {} } }
        // A word, without an account
        vm.newGame(Topic.MIXED); val w = vm.entries[0].word; vm.closeGame(); vm.openCard(w); idle()
        rule.onNodeWithText(German.report).performScrollTo(); idle(); screenshot("report-word")
        rule.onNodeWithText(German.report).performClick()
        rule.onNodeWithText(German.reportSend).assertIsNotEnabled()
        rule.onNodeWithText(German.reportReasons.getValue(ReportReason.MISTAKE)).performClick()
        rule.onNodeWithText(German.reportNote).performTextInput("Tippfehler"); idle(); screenshot("report-form")
        cloud.error = CloudError.OFFLINE; rule.onNodeWithText(German.reportSend).performClick()
        rule.onNodeWithText(German.errors.getValue(CloudError.OFFLINE)).assertExists(); assertNull(vm.cloudError); cloud.error = null
        rule.onNodeWithText(German.reportSend).performClick(); rule.onNodeWithText(German.reportSent).assertExists(); idle(); screenshot("report-sent")
        rule.onNodeWithText(German.reportClose).performClick(); idle(); rule.onNodeWithText(German.reportSent).assertDoesNotExist()
        rule.onNodeWithText(w.definition).assertExists()  // back at the word
        cloud.reports.single().let { assertTrue(it.about, w.text in it.about); assertEquals("Tippfehler", it.note); assertEquals(ReportReason.MISTAKE, it.reason); assertTrue(it.app, it.app.length <= 60) }
        vm.closeCard(); idle()
        // Links, and a nickname in the ranking but never one's own
        rule.onNode(hasText(German.profile) and isSelectable()).performClick()
        rule.onAllNodesWithText(German.privacyPolicy).assertCountEquals(2)
        rule.onNodeWithText(German.imprint).performScrollTo().performClick(); idle(); screenshot("legal-links")
        rule.onAllNodesWithText(German.privacyPolicy)[1].performClick()
        assertEquals(listOf("https://example.com/w/impressum.html#de", "https://example.com/w/datenschutz.html#de"), opened)
        assertEquals("https://x/datenschutz.html#en", legalPage("https://x", "datenschutz", AppLanguage.UK))
        vm.signUp("a@example.com", "geheim123"); vm.configure(nickname = "Lena"); vm.sync(); idle()
        rule.onAllNodesWithContentDescription(German.reportName).assertCountEquals(1)
        rule.onNodeWithContentDescription(German.reportName).performScrollTo(); idle(); screenshot("report-ranking")
        rule.onNodeWithContentDescription(German.reportName).performClick()
        rule.onNodeWithText(German.reportReasons.getValue(ReportReason.OFFENSIVE)).performClick(); rule.onNodeWithText(German.reportSend).performClick()
        idle(); assertEquals("nickname: Jörg (uid-b@example.com)", cloud.reports.last().about)
        rule.onNodeWithText(German.reportClose).performClick(); idle()
        rule.onNodeWithContentDescription(German.reportName).assertExists()  // back at the ranking
        // A grammar question in Arabic
        vm.configure(app = AppLanguage.AR, language = ClueLanguage.AR); vm.openGrammar(); vm.newGrammarRound(GrammarTopic.PLURAL); idle()
        vm.pickGrammar(vm.grammarRound!!.question!!.item.right); idle()
        rule.onNodeWithText(Arabic.report).performScrollTo().performClick(); idle(); screenshot("report-ar")
        assertTrue(rule.onAllNodesWithText(vm.reportTitle(vm.reporting!!)).fetchSemanticsNodes().isNotEmpty())
        rule.onNodeWithContentDescription(Arabic.back).performClick(); idle(); assertNotNull(vm.grammarRound!!.picked)
    }

    @Test fun noLegalLinksWithoutAddress() {
        val vm = newModel(cloud); vm.configure(AppLanguage.DE, ClueLanguage.EN, Level.A1); rule.setContent { WortgitterApp(vm) {} }
        rule.onNode(hasText(German.profile) and isSelectable()).performClick(); rule.onNodeWithText(German.imprint).assertDoesNotExist()
        rule.onNodeWithText("Wortgitter ${BuildConfig.VERSION_NAME}").performScrollTo().assertIsDisplayed(); idle(); screenshot("profile-version")
    }

    @Test fun confirmationEmail() {
        val vm = played()
        cloud.mailError = CloudError.TOO_MANY_TRIES  // a failed email must not spoil the sign-up
        vm.signUp("a@example.com", "geheim123"); idle()
        assertNotNull(vm.account); assertNull(vm.cloudError); assertEquals(1, cloud.games("a@example.com").size)
        rule.setContent { WortgitterApp(vm) {} }
        rule.onNode(hasText(s.profile) and isSelectable()).performClick()
        rule.onNodeWithText(s.confirmAgain).performClick()
        rule.onNodeWithText(s.errors.getValue(CloudError.TOO_MANY_TRIES)).assertExists(); rule.onNodeWithText(s.confirmText).assertExists()
        cloud.mailError = null
        idle(); screenshot("account-3-confirm")
        rule.onNodeWithText(s.confirmAgain).performClick()
        rule.onNodeWithText(s.confirmSent).assertExists(); assertEquals(listOf("a@example.com en"), cloud.confirmations)
        vm.configure(app = AppLanguage.AR); idle(); screenshot("account-4-confirm-ar"); vm.configure(app = AppLanguage.EN)
        vm.checkConfirmation(); idle(); assertFalse(vm.account!!.confirmed)
        cloud.confirmed += "a@example.com"
        vm.checkConfirmation(); idle(); assertTrue(vm.account!!.confirmed)
        rule.onNodeWithText(s.confirmTitle).assertDoesNotExist()
        assertTrue(newModel(cloud).account!!.confirmed)
    }

    @Test fun secondDeviceGetsEverything() {
        val one = played(Level.B1); one.signUp("a@example.com", "geheim123"); idle()
        wipeDevice()
        val two = newModel(cloud); assertFalse(two.ready)
        two.signIn("a@example.com", "falsch"); idle(); assertEquals(CloudError.WRONG_LOGIN, two.cloudError); assertNull(two.account)
        two.signIn("a@example.com", "geheim123"); idle()
        assertTrue(two.ready); assertEquals(Level.B1, two.profile.level)
        assertEquals(one.games, two.games); assertEquals(one.profile.progress, two.profile.progress)
        two.open(two.history.first()); assertTrue(two.finished)  // news words of that grid came along
        assertNotNull(newModel(cloud).account)  // still signed in after a restart
    }

    @Test @Config(qualifiers = "de-rAT-w411dp-h891dp-420dpi") fun choicesOnTheWelcomeScreenSurviveSigningUp() {
        val vm = newModel(cloud)
        rule.setContent { WortgitterApp(vm) {} }
        rule.onAllNodesWithText("العربية")[1].performClick(); rule.onNodeWithText("B1").performScrollTo().performClick()
        rule.onNodeWithText(German.haveAccount).performScrollTo().performClick()
        assertFalse(vm.ready)
        vm.signUp("a@example.com", "geheim123"); idle()
        assertEquals(Profile(AppLanguage.DE, ClueLanguage.AR, Level.B1), vm.profile.copy(settingsAt = 0)); assertEquals(listOf("a@example.com de"), cloud.confirmations)
    }

    @Test fun twoPeopleOnOnePhoneStaySeparate() {
        val vm = played(); vm.signUp("a@example.com", "geheim123"); idle()
        val first = vm.games
        vm.signOut(); idle()
        assertNull(vm.account); assertTrue(vm.games.isEmpty()); assertTrue(vm.profile.progress.isEmpty())
        vm.signUp("b@example.com", "geheim123"); idle()
        assertTrue(vm.games.isEmpty()); assertTrue(cloud.games("b@example.com").isEmpty())
        vm.signOut(); idle(); vm.signIn("a@example.com", "geheim123"); idle()
        assertEquals(first, vm.games)
    }

    @Test fun offlineSignOutLosesNothing() {
        val vm = played(); vm.signUp("a@example.com", "geheim123"); idle()
        cloud.error = CloudError.OFFLINE
        vm.newGame(Topic.MIXED); vm.solveAll(); vm.closeGame(); idle()
        vm.signOut(); idle()
        assertNotNull(vm.account); assertEquals(2, vm.games.size); assertEquals(CloudError.OFFLINE, vm.cloudError)
        cloud.error = null
        vm.sync(); idle(); assertEquals(2, cloud.games("a@example.com").size)
    }

    @Test fun savingIsAutomatic() {
        val vm = played(); vm.signUp("a@example.com", "geheim123"); idle(); val saved = { cloud.games("a@example.com").size }
        vm.newGame(Topic.MIXED); vm.solveAll(); idle(); assertEquals(2, saved())  // when a grid is finished
        vm.closeGame(); idle(); cloud.error = CloudError.OFFLINE
        vm.newGame(Topic.MIXED); vm.solveAll(); vm.closeGame(); idle(); assertEquals(2, saved())
        cloud.error = null; newModel(cloud); idle(); assertEquals(3, saved())  // what was played offline follows when the app is opened again
    }

    @Test fun expiredLoginKeepsDataAndNeverLeaksIt() {
        val vm = played(); vm.signUp("a@example.com", "geheim123"); idle()
        cloud.error = CloudError.SIGNED_OUT; vm.sync(); idle(); cloud.error = null
        assertNull(vm.account); assertEquals(1, vm.games.size)
        vm.signUp("b@example.com", "geheim123"); idle()  // someone else signs in instead
        assertTrue(vm.games.isEmpty()); assertTrue(cloud.games("b@example.com").isEmpty()); assertEquals(1, cloud.games("a@example.com").size)
    }

    @Test fun downloadMyData() {
        val vm = played(); vm.signUp("a@example.com", "geheim123"); vm.configure(nickname = "Lena"); idle()
        val file = java.io.File.createTempFile("export", ".json")
        var target: android.net.Uri? = null; var suggested = ""
        val registry = object : androidx.activity.result.ActivityResultRegistry() {
            override fun <I, O> onLaunch(requestCode: Int, contract: androidx.activity.result.contract.ActivityResultContract<I, O>, input: I, options: androidx.core.app.ActivityOptionsCompat?) {
                suggested = input as String
                @Suppress("UNCHECKED_CAST") dispatchResult(requestCode, target as O)
            }
        }
        val owner = object : androidx.activity.result.ActivityResultRegistryOwner { override val activityResultRegistry = registry }
        rule.setContent { androidx.compose.runtime.CompositionLocalProvider(androidx.activity.compose.LocalActivityResultRegistryOwner provides owner) { WortgitterApp(vm) {} } }
        rule.onNode(hasText(s.profile) and isSelectable()).performClick()
        rule.onNodeWithText(s.export).performScrollTo().performClick(); idle()  // cancelled
        rule.onNodeWithText(s.exported).assertDoesNotExist(); assertEquals(0, file.length())
        target = android.net.Uri.parse("file:///no/such/folder/x.json")
        rule.onNodeWithText(s.export).performClick(); idle(); rule.onNodeWithText(s.errors.getValue(CloudError.OTHER)).assertExists()
        target = android.net.Uri.fromFile(file)
        rule.onNodeWithText(s.export).performClick(); idle()
        rule.onNodeWithText(s.exported).performScrollTo(); screenshot("account-5-export")
        assertTrue(suggested, suggested.matches(Regex("wortgitter-[0-9-]{10}\\.json")))
        val o = SaveJson.parseToJsonElement(file.readText()).jsonObject
        assertEquals("a@example.com", o.getValue("account").jsonObject.getValue("email").jsonPrimitive.content)
        assertEquals(setOf("email", "emailConfirmed", "userId"), o.getValue("account").jsonObject.keys)  // no sign-in token
        assertEquals(vm.profile, SaveJson.decodeFromJsonElement<Profile>(o.getValue("profile")))
        assertEquals(vm.history, SaveJson.decodeFromJsonElement<List<Game>>(o.getValue("grids")))
    }

    @Test fun unreadableCloudDataDoesNotCloseTheApp() {
        val vm = played(); vm.signUp("a@example.com", "geheim123"); idle(); assertNull(vm.cloudError)
        cloud.crash = true; vm.sync(); idle(); assertEquals(CloudError.OTHER, vm.cloudError); assertFalse(vm.busy); assertNotNull(vm.account)
        val again = newModel(cloud); idle(); assertEquals(CloudError.OTHER, again.cloudError); assertEquals(1, again.games.size)
        var e: CloudError? = null; vm.report("word: Brot", ReportReason.OTHER, "x") { e = it }; idle(); assertEquals(CloudError.OTHER, e)
        cloud.crash = false; vm.sync(); idle(); assertNull(vm.cloudError)
    }

    @Test fun deleteAccount() {
        val vm = played(); vm.signUp("a@example.com", "geheim123"); idle()
        vm.deleteAccount("falsch"); idle(); assertNotNull(vm.account); assertEquals(1, vm.games.size)
        vm.deleteAccount("geheim123"); idle()
        assertNull(vm.account); assertTrue(vm.games.isEmpty()); assertTrue(cloud.emails.isEmpty())
    }

    @Test fun progressOfVersion01IsKept() {
        ApplicationProvider.getApplicationContext<Application>().getSharedPreferences("wortgitter", 0).edit()
            .putString("language", "AR").putString("level", "A2").putString("progress", "Brot|2|20000|3").commit()
        val vm = newModel()
        assertTrue(vm.ready); assertEquals(AppLanguage.DE, vm.profile.app); assertEquals(ClueLanguage.AR, vm.language); assertEquals(Level.A2, vm.profile.level)
        assertEquals(mapOf("Brot" to Progress(2, 20000, 3)), vm.profile.progress); assertEquals(1, vm.dueCount)
    }
}

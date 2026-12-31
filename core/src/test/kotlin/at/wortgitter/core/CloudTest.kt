package at.wortgitter.core

import kotlinx.serialization.json.*
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.test.*

/** Runs against the Firebase emulators: `firebase emulators:exec` in firebase/ sets the variables. Skipped otherwise. */
class CloudTest {
    private val authHost = System.getenv("FIREBASE_AUTH_EMULATOR_HOST")
    private val storeHost = System.getenv("FIRESTORE_EMULATOR_HOST")
    private fun cloud() = Cloud("key", "demo-wortgitter", "http://$authHost/identitytoolkit.googleapis.com/v1",
        "http://$authHost/securetoken.googleapis.com/v1", "http://$storeHost/v1")
    private fun live() = org.junit.jupiter.api.Assumptions.assumeTrue(authHost != null && storeHost != null)
    private fun email() = "u${System.nanoTime()}@example.com"
    private fun fails(e: CloudError, block: () -> Unit) = assertEquals(e, assertFailsWith<CloudException> { block() }.error)

    private val now = System.currentTimeMillis()
    private fun game(id: String, at: Long = now, solved: Boolean = true) =
        Game(id, at, at, Level.A1, Topic.MIXED, listOf(GameSlot("Straße", 0, 0, true, 1, ClueStage.GAP, solved = solved)))

    @Test fun accounts() {
        live()
        val mail = email(); val c = cloud()
        val a = c.signUp(" $mail ", "geheim123")
        assertEquals(mail, a.email)
        fails(CloudError.EMAIL_TAKEN) { c.signUp(mail, "geheim123") }
        fails(CloudError.WRONG_LOGIN) { c.signIn(mail, "falsch123") }
        fails(CloudError.WRONG_LOGIN) { c.signIn(email(), "geheim123") }
        fails(CloudError.WEAK_PASSWORD) { c.signUp(email(), "abc") }
        fails(CloudError.BAD_EMAIL) { c.signUp("nix", "geheim123") }
        assertEquals(a.uid, c.signIn(mail, "geheim123").uid)
        c.sendPasswordReset(mail, "de")
        fails(CloudError.OFFLINE) { Cloud("k", "p", authUrl = "http://127.0.0.1:1").signIn(mail, "x") }
    }

    @Test fun confirmationEmail() {
        live()
        val c = cloud(); val mail = email(); val a = c.signUp(mail, "geheim123")
        assertFalse(c.isConfirmed(a))
        c.sendConfirmation(a, "ar")
        val codes = raw("GET", "http://$authHost/emulator/v1/projects/demo-wortgitter/oobCodes", null, null).second
        val sent = kotlinx.serialization.json.Json.parseToJsonElement(codes).jsonObject.getValue("oobCodes").jsonArray.map { it.jsonObject }
            .single { it.getValue("email").jsonPrimitive.content == mail }
        assertEquals("VERIFY_EMAIL", sent.getValue("requestType").jsonPrimitive.content)
        assertEquals(200, raw("GET", sent.getValue("oobLink").jsonPrimitive.content, null, null).first)
        assertTrue(c.isConfirmed(a)); assertTrue(cloud().isConfirmed(a))  // also with only the refresh token
        c.deleteAccount(a, "geheim123", emptyList())
        fails(CloudError.SIGNED_OUT) { c.isConfirmed(a) }
    }

    @Test fun devicesAtTheSameMoment() {
        live()
        val a = cloud().signUp(email(), "geheim123"); val pool = Executors.newFixedThreadPool(4)
        (1..4).map { d -> pool.submit { val c = cloud(); repeat(3) { r -> c.sync(a, Profile(progress = mapOf("W$d-$r" to Progress(1, 1, 1))), mapOf("$d-$r" to game("$d-$r")), setOf("$d-$r"), "", now) } } }.forEach { it.get(60, TimeUnit.SECONDS) }
        pool.shutdown()
        val end = cloud().sync(a, Profile(), emptyMap(), emptySet(), "", now)
        assertEquals(12, end.profile.progress.size); assertEquals(12, end.games.size)
    }

    @Test fun twoDevicesEndUpEqual() {
        live()
        val mail = email(); val phone = cloud(); val tablet = cloud()
        val a = phone.signUp(mail, "geheim123")
        val p1 = Profile(level = Level.B1, settingsAt = 5, progress = mapOf("Brot" to Progress(1, 10, 1), "Käse" to Progress(3, 20, 4)))
        val many = (1..450).associate { "g$it" to game("g$it", now - it) }  // more than one page and one commit
        val r1 = phone.sync(a, p1, many, many.keys, "", now)
        assertEquals(p1, r1.profile)

        val b = tablet.signIn(mail, "geheim123")
        val p2 = Profile(progress = mapOf("Brot" to Progress(2, 14, 2)))
        val r2 = tablet.sync(b, p2, mapOf("t" to game("t")), setOf("t"), "", now)
        assertEquals(451, r2.games.size)
        assertEquals(Level.B1, r2.profile.level)
        assertEquals(mapOf("Brot" to Progress(2, 14, 2), "Käse" to Progress(3, 20, 4)), r2.profile.progress)

        // The phone continues with only its refresh token, as after a restart.
        val r3 = cloud().sync(a, r1.profile, r1.games, emptySet(), r1.cursor, now)
        assertEquals(r2.profile, r3.profile); assertEquals(r2.games, r3.games)
        val r4 = phone.sync(a, r3.profile, r3.games, emptySet(), r3.cursor, now)
        assertEquals(r3.games, r4.games)
    }

    @Test fun simultaneousSyncsLoseNothing() {
        live()
        val mail = email(); val first = cloud().signUp(mail, "geheim123")
        val pool = Executors.newFixedThreadPool(3)
        repeat(3) { n ->
            pool.submit { runCatching { cloud().sync(first, Profile(progress = mapOf("w$n" to Progress(1, 1, 1))), mapOf("g$n" to game("g$n")), setOf("g$n"), "", now) }
                .onFailure { println("sync $n: $it") } }
        }
        pool.shutdown(); assertTrue(pool.awaitTermination(40, TimeUnit.SECONDS))
        val r = cloud().sync(first, Profile(), emptyMap(), emptySet(), "", now)
        assertEquals(setOf("w0", "w1", "w2"), r.profile.progress.keys); assertEquals(setOf("g0", "g1", "g2"), r.games.keys)
    }

    @Test fun rankingAndDeletion() {
        live()
        val week = Stats.week(now); val c1 = cloud(); val c2 = cloud()
        val m1 = email(); val a = c1.signUp(m1, "geheim123"); val b = c2.signUp(email(), "geheim123")
        c1.sync(a, Profile(nickname = "Jörg"), mapOf("g" to game("g")), setOf("g"), "", now)
        c2.sync(b, Profile(nickname = "ليلى"), mapOf("g" to game("g"), "h" to game("h")), setOf("g", "h"), "", now)
        fun mine(l: List<Rank>) = l.filter { it.uid in setOf(a.uid, b.uid) }.map { it.name to it.points }
        assertEquals(listOf("ليلى" to 20, "Jörg" to 10), mine(c1.ranking(a, week)))
        // A later week without any grid also gets an entry; leaving or deleting must remove both.
        val later = now + 8 * 86_400_000L; val laterWeek = Stats.week(later)
        c1.sync(a, Profile(nickname = "Jörg"), emptyMap(), emptySet(), "", later); c2.sync(b, Profile(nickname = "ليلى"), emptyMap(), emptySet(), "", later)
        assertEquals(2, mine(c1.ranking(a, laterWeek)).size)
        c2.sync(b, Profile(nickname = "", settingsAt = 9), emptyMap(), emptySet(), "", later)
        assertEquals(listOf("Jörg" to 10), mine(c1.ranking(a, week))); assertEquals(1, mine(c1.ranking(a, laterWeek)).size)
        fails(CloudError.WRONG_LOGIN) { c1.deleteAccount(a, "falsch123", listOf(week)) }
        c1.deleteAccount(a, "geheim123", Stats.allWeeks(later))
        assertEquals(emptyList(), mine(c2.ranking(b, week))); assertEquals(emptyList(), mine(c2.ranking(b, laterWeek)))
        fails(CloudError.WRONG_LOGIN) { c1.signIn(m1, "geheim123") }
        // The same address starts empty again.
        val again = c1.signUp(m1, "geheim123")
        assertEquals(0, c1.sync(again, Profile(), emptyMap(), emptySet(), "", now).games.size)
    }

    @Test fun otherDeviceDoesNotBringADeletedAccountBack() {
        live()
        val mail = email(); val a = cloud().signUp(mail, "geheim123"); val other = cloud(); val b = other.signIn(mail, "geheim123")
        val r = other.sync(b, Profile(nickname = "Lena"), emptyMap(), emptySet(), "", now)  // also without any grid
        assertEquals(r.cursor, other.sync(b, r.profile, r.games, emptySet(), r.cursor, now).cursor)
        cloud().deleteAccount(a, "geheim123", Stats.allWeeks(now))
        fails(CloudError.SIGNED_OUT) { other.sync(b, r.profile, mapOf("g" to game("g")), setOf("g"), r.cursor, now) }
        for (path in listOf("users/${a.uid}", "users/${a.uid}/games/g", "ranking/${Stats.week(now)}/players/${a.uid}"))
            assertEquals(404, raw("GET", "http://$storeHost/v1/projects/demo-wortgitter/databases/(default)/documents/$path", null, "owner").first, path)
    }

    @Test fun unreadableGridIsLeftOut() {
        live()
        val c = cloud(); val a = c.signUp(email(), "geheim123")
        val r = c.sync(a, Profile(), mapOf("g1" to game("g1")), setOf("g1"), "", now)
        val root = "projects/demo-wortgitter/databases/(default)/documents"
        fun put(data: String) = assertEquals(200, raw("POST", "http://$storeHost/v1/$root:commit", """{"writes":[{"update":{"name":"$root/users/${a.uid}/games/new",
            "fields":{"data":{"stringValue":${kotlinx.serialization.json.JsonPrimitive(data)}},"syncedAt":{"timestampValue":"2030-01-01T00:00:00Z"}}}}]}""", "owner").first)
        val good = SaveJson.encodeToString(game("new"))
        put(good.replace("\"MIXED\"", "\"SPACE\""))
        val r2 = c.sync(a, r.profile, r.games, emptySet(), r.cursor, now); assertEquals(setOf("g1"), r2.games.keys)
        put(good)  // as after an update of the app: nothing was skipped for good
        assertEquals(setOf("g1", "new"), c.sync(a, r2.profile, r2.games, emptySet(), r2.cursor, now).games.keys)
    }

    @Test fun strangersAreLockedOut() {
        live()
        val c = cloud(); val victim = c.signUp(email(), "geheim123")
        c.sync(victim, Profile(nickname = "Opfer"), mapOf("g" to game("g")), setOf("g"), "", now)
        val token = Regex("\"idToken\"\\s*:\\s*\"([^\"]+)").find(raw("POST",
            "http://$authHost/identitytoolkit.googleapis.com/v1/accounts:signUp?key=k", """{"email":"${email()}","password":"geheim123","returnSecureToken":true}""", null).second)!!.groupValues[1]
        val docs = "http://$storeHost/v1/projects/demo-wortgitter/databases/(default)/documents"
        val rank = "$docs/ranking/${Stats.week(now)}/players/${victim.uid}"
        for (t in listOf(token, null)) {
            assertEquals(403, raw("GET", "$docs/users/${victim.uid}", null, t).first)
            assertEquals(403, raw("GET", "$docs/users/${victim.uid}/games/g", null, t).first)
            assertEquals(403, raw("GET", "$docs/users", null, t).first)
            assertEquals(403, raw("DELETE", "$docs/users/${victim.uid}/games/g", null, t).first)
            assertEquals(403, raw("DELETE", rank, null, t).first)
        }
        assertEquals(200, raw("GET", rank, null, token).first); assertEquals(403, raw("GET", rank, null, null).first)
        // Own ranking row, but with values the rules do not accept.
        val uid = String(java.util.Base64.getUrlDecoder().decode(token.split(".")[1])).let { Regex("\"user_id\":\"([^\"]+)").find(it)!!.groupValues[1] }
        fun row(name: String, points: String, extra: String = "") = raw("POST", "$docs:commit",
            """{"writes":[{"update":{"name":"projects/demo-wortgitter/databases/(default)/documents/ranking/${Stats.week(now)}/players/$uid","fields":{"name":{"stringValue":"$name"},"points":{"integerValue":"$points"}$extra}}}]}""", token).first
        assertEquals(200, row("Gut", "10"))
        assertEquals(403, row("Gut", "999999")); assertEquals(403, row("Gut", "-1")); assertEquals(403, row("<b>x</b>", "1"))
        assertEquals(403, row("x".repeat(30), "1")); assertEquals(403, row("Gut", "1", ""","link":{"stringValue":"x"}"""))
    }

    @Test fun reports() {
        live()
        val about = "word: ${System.nanoTime()}"
        cloud().report(Report(about, ReportReason.OFFENSIVE, " so „nicht“ \n" + "ü".repeat(900), "0.17 DE EN A1"))  // no account, and too long a note is cut
        cloud().report(Report("x".repeat(999), ReportReason.OTHER, "", "0.17"))
        val docs = "http://$storeHost/v1/projects/demo-wortgitter/databases/(default)/documents"
        val seen = raw("GET", "$docs/reports?pageSize=300", null, "owner").second  // the emulator's administrator
        val mine = Json.parseToJsonElement(seen).jsonObject.getValue("documents").jsonArray.map { it.jsonObject }.single { about in it.toString() }
        val fields = mine.getValue("fields").jsonObject
        assertEquals(setOf("about", "reason", "note", "app", "at"), fields.keys)
        assertEquals(500, fields.getValue("note").jsonObject.getValue("stringValue").jsonPrimitive.content.length)
        val url = "$docs/reports/" + mine.getValue("name").jsonPrimitive.content.substringAfterLast('/')
        assertEquals(403, raw("GET", url, null, null).first); assertEquals(403, raw("GET", "$docs/reports", null, null).first); assertEquals(403, raw("DELETE", url, null, null).first)
        fun send(reason: String, note: String, extra: String = "", at: String = ""","updateTransforms":[{"fieldPath":"at","setToServerValue":"REQUEST_TIME"}]""") = raw("POST", "$docs:commit",
            """{"writes":[{"update":{"name":"projects/demo-wortgitter/databases/(default)/documents/reports/r${System.nanoTime()}","fields":{"about":{"stringValue":"a"},"reason":{"stringValue":"$reason"},"note":{"stringValue":"$note"},"app":{"stringValue":"1"}$extra}}$at}]}""", null).first
        assertEquals(200, send("OTHER", "")); assertEquals(403, send("NIX", "")); assertEquals(403, send("OTHER", "x".repeat(501)))
        assertEquals(403, send("OTHER", "", ""","file":{"stringValue":"x"}""")); assertEquals(403, send("OTHER", "", at = ""))
    }

    private fun raw(method: String, url: String, body: String?, token: String?): Pair<Int, String> {
        val c = URL(url).openConnection() as HttpURLConnection
        c.requestMethod = method; token?.let { c.setRequestProperty("Authorization", "Bearer $it") }
        if (body != null) { c.doOutput = true; c.setRequestProperty("Content-Type", "application/json"); c.outputStream.use { it.write(body.toByteArray()) } }
        return c.responseCode to ((if (c.responseCode < 400) c.inputStream else c.errorStream)?.bufferedReader()?.readText() ?: "")
    }
}

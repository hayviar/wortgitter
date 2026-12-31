package at.wortgitter.core

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.*
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

enum class CloudError { OFFLINE, WRONG_LOGIN, EMAIL_TAKEN, BAD_EMAIL, WEAK_PASSWORD, TOO_MANY_TRIES, SIGNED_OUT, CONFLICT, OTHER }
class CloudException(val error: CloudError, detail: String) : Exception("$error: $detail")

@Serializable
data class Account(val uid: String, val email: String, val refreshToken: String, val confirmed: Boolean = false)
data class Rank(val uid: String, val name: String, val points: Int)

class SyncResult(val profile: Profile, val games: Map<String, Game>, val cursor: String)

enum class ReportReason { MISTAKE, OFFENSIVE, OTHER }
/** A message from a learner about something in the app. It holds nothing about the sender. */
class Report(about: String, val reason: ReportReason, note: String, val app: String) {
    val about = about.take(ABOUT)
    val note = note.trim().take(NOTE)
    companion object { const val ABOUT = 200; const val NOTE = 500 }
}

interface Backend {
    fun signUp(email: String, password: String): Account
    fun signIn(email: String, password: String): Account
    fun sendPasswordReset(email: String, language: String)
    fun sendConfirmation(a: Account, language: String)
    /** Whether the learner has opened the link in the confirmation email. */
    fun isConfirmed(a: Account): Boolean
    fun deleteAccount(account: Account, password: String, weeks: List<String>)
    fun sync(a: Account, profile: Profile, games: Map<String, Game>, changed: Set<String>, cursor: String, now: Long): SyncResult
    fun ranking(a: Account, week: String): List<Rank>
    fun report(r: Report)
}

/** Accounts (Firebase Authentication) and storage (Cloud Firestore) over their REST interfaces. All calls block. */
class Cloud(
    private val apiKey: String, projectId: String,
    private val authUrl: String = "https://identitytoolkit.googleapis.com/v1",
    private val tokenUrl: String = "https://securetoken.googleapis.com/v1",
    storeHost: String = "https://firestore.googleapis.com/v1",
) : Backend {
    private val root = "projects/$projectId/databases/(default)/documents"
    private val store = "$storeHost/$root"
    private var idToken: Pair<String, String>? = null  // refresh token to ID token

    // --- Accounts ---

    override fun signUp(email: String, password: String) = session("signUp", email, password)
    override fun signIn(email: String, password: String) = session("signInWithPassword", email, password)

    private fun session(action: String, email: String, password: String): Account {
        val r = auth(action) { put("email", email.trim()); put("password", password); put("returnSecureToken", true) }
        return Account(r.text("localId"), r.text("email"), r.text("refreshToken")).also { idToken = it.refreshToken to r.text("idToken") }
    }

    override fun sendPasswordReset(email: String, language: String) {
        auth("sendOobCode", language) { put("requestType", "PASSWORD_RESET"); put("email", email.trim()) }
    }

    override fun sendConfirmation(a: Account, language: String) {
        withToken(a) { t -> auth("sendOobCode", language) { put("requestType", "VERIFY_EMAIL"); put("idToken", t) } }
    }

    override fun isConfirmed(a: Account): Boolean = withToken(a) { t -> auth("lookup") { put("idToken", t) } }
        .getValue("users").jsonArray[0].jsonObject["emailVerified"]?.jsonPrimitive?.booleanOrNull == true

    /** Deletes all stored data and then the account. The password is needed because Firebase wants a recent login. */
    override fun deleteAccount(account: Account, password: String, weeks: List<String>) {
        val fresh = signIn(account.email, password)
        // The profile goes first: without it, other devices that are still signed in stop uploading (see trySync).
        (listOf("users/${fresh.uid}") + weeks.map { "ranking/$it/players/${fresh.uid}" })
            .map { buildJsonObject { put("delete", "$root/$it") } }.chunked(BATCH).forEach { commit(fresh, it) }
        while (true) {
            val games = query(fresh, "users/${fresh.uid}", "games", null, "__name__", "ASCENDING", 300).map { it.first }
            if (games.isEmpty()) break
            commit(fresh, games.map { buildJsonObject { put("delete", it) } })
        }
        auth("delete") { put("idToken", token(fresh)) }
    }

    private fun auth(action: String, language: String? = null, body: JsonObjectBuilder.() -> Unit): JsonObject =
        http("POST", "$authUrl/accounts:$action?key=$apiKey", buildJsonObject(body).toString(), null, language).jsonObject

    private fun token(a: Account): String {
        idToken?.let { (refresh, id) -> if (refresh == a.refreshToken) return id }
        val form = "grant_type=refresh_token&refresh_token=" + URLEncoder.encode(a.refreshToken, "UTF-8")
        val r = http("POST", "$tokenUrl/token?key=$apiKey", form, null, type = "application/x-www-form-urlencoded").jsonObject
        return r.text("id_token").also { idToken = a.refreshToken to it }
    }

    // --- Syncing ---

    /**
     * Brings this device and the cloud to the same state. [changed] are the grids changed since the last sync and
     * [cursor] is the value the last sync returned (empty = fetch everything).
     */
    override fun sync(a: Account, profile: Profile, games: Map<String, Game>, changed: Set<String>, cursor: String, now: Long): SyncResult {
        repeat(TRIES) { attempt ->
            try {
                return trySync(a, profile, games, changed, cursor, now)
            } catch (e: CloudException) {
                if (e.error != CloudError.CONFLICT || attempt == TRIES - 1) throw e  // another device was faster: read again
                Thread.sleep(kotlin.random.Random.nextLong(100L shl attempt))  // not at the same moment as the other one
            }
        }
        error("unreachable")
    }

    private fun trySync(a: Account, profile: Profile, games: Map<String, Game>, changed: Set<String>, cursor: String, now: Long): SyncResult {
        val mine = "users/${a.uid}"
        val remoteDoc = get(a, mine)
        // This device has synced before, so the account was deleted on another one. The token still works for up to an hour.
        if (remoteDoc == null && cursor.isNotEmpty()) throw CloudException(CloudError.SIGNED_OUT, "profile is gone")
        val remote = remoteDoc?.let { SaveJson.decodeFromString<Profile>(it.field("data")) }
        val profileNow = if (remote == null) profile else Profile.merge(profile, remote)

        val merged = games.toMutableMap()
        val upload = changed.filter { it in games }.toMutableSet()
        var newest = cursor
        var unread: String? = null  // the first grid this version cannot read; later syncs begin there again, for after an update
        while (true) {
            // An overlap of the cursor is harmless because merging twice changes nothing.
            val page = query(a, mine, "games", newest.ifEmpty { null }, "syncedAt", "ASCENDING", PAGE)
            for ((name, doc) in page) {
                val g = runCatching { SaveJson.decodeFromString<Game>(doc.field("data")) }.getOrNull()
                if (g == null) {
                    upload -= name.substringAfterLast('/')
                    if (unread == null) unread = doc.time("syncedAt")
                    continue
                }
                val local = merged[g.id]
                val best = if (local == null) g else Game.merge(local, g)
                merged[g.id] = best
                if (best == g) upload -= g.id else upload += g.id
            }
            val last = page.lastOrNull()?.second?.time("syncedAt")
            if (last == null || last == newest) break
            newest = last
            if (page.size < PAGE) break
        }

        val profileWrite = if (profileNow == remote) null else buildJsonObject {
            putJsonObject("update") {
                put("name", "$root/$mine")
                putJsonObject("fields") { putJsonObject("data") { put("stringValue", SaveJson.encodeToString(profileNow)) } }
            }
            putJsonObject("currentDocument") {
                if (remoteDoc == null) put("exists", false) else put("updateTime", remoteDoc.text("updateTime"))
            }
        }
        val gameWrites = upload.map { id ->
            buildJsonObject {
                putJsonObject("update") {
                    put("name", "$root/$mine/games/$id")
                    putJsonObject("fields") { putJsonObject("data") { put("stringValue", SaveJson.encodeToString(merged.getValue(id))) } }
                }
                putJsonArray("updateTransforms") {
                    addJsonObject { put("fieldPath", "syncedAt"); put("setToServerValue", "REQUEST_TIME") }
                }
            }
        }
        // Leaving the ranking removes the entries of all weeks, not only the current one.
        val left = remote != null && remote.nickname.isNotEmpty() && profileNow.nickname.isEmpty()
        val rankDeletes = if (left) Stats.allWeeks(now).map { buildJsonObject { put("delete", "$root/ranking/$it/players/${a.uid}") } } else emptyList()
        (rankDeletes + listOfNotNull(profileWrite) + gameWrites).chunked(BATCH).forEach { commit(a, it) }
        updateRanking(a, profileNow, Stats.weekPoints(merged.values, now), Stats.week(now))
        return SyncResult(profileNow, merged, (unread ?: newest).ifEmpty { START })
    }

    private companion object {
        /** Grids written together share one server time, so a page must be larger than a batch or paging gets stuck. */
        const val BATCH = 100
        const val TRIES = 6
        const val PAGE = 250
        /** Cursor of an account without grids, so that it is not taken for a first sync. */
        const val START = "1970-01-01T00:00:00Z"
    }

    // --- Weekly ranking ---

    private var lastRank: Pair<String, Pair<String, Int>>? = null

    private fun updateRanking(a: Account, p: Profile, points: Int, week: String) {
        if (p.nickname.isEmpty()) { lastRank = null; return }
        val key = "$week/${a.uid}" to (p.nickname to points)
        if (lastRank == key) return
        val name = "$root/ranking/$week/players/${a.uid}"
        commit(a, listOf(buildJsonObject {
            putJsonObject("update") {
                put("name", name)
                putJsonObject("fields") {
                    putJsonObject("name") { put("stringValue", p.nickname) }
                    putJsonObject("points") { put("integerValue", points.toString()) }
                }
            }
        }))
        lastRank = key
    }

    override fun ranking(a: Account, week: String): List<Rank> =
        query(a, "ranking/$week", "players", null, "points", "DESCENDING", 50).map { (name, d) ->
            Rank(name.substringAfterLast('/'), d.field("name"),
                d.getValue("fields").jsonObject.getValue("points").jsonObject.getValue("integerValue").jsonPrimitive.content.toInt())
        }

    /** Works without an account. The rules let everybody write reports, and nobody read them in the app. */
    override fun report(r: Report) {
        val write = buildJsonObject {
            putJsonObject("update") {
                put("name", "$root/reports/${java.util.UUID.randomUUID()}")
                putJsonObject("fields") {
                    for ((k, v) in listOf("about" to r.about, "reason" to r.reason.name, "note" to r.note, "app" to r.app)) putJsonObject(k) { put("stringValue", v) }
                }
            }
            putJsonArray("updateTransforms") { addJsonObject { put("fieldPath", "at"); put("setToServerValue", "REQUEST_TIME") } }
            putJsonObject("currentDocument") { put("exists", false) }
        }
        http("POST", "$store:commit?key=$apiKey", buildJsonObject { putJsonArray("writes") { add(write) } }.toString(), null)
    }

    // --- Firestore ---

    private fun get(a: Account, path: String): JsonObject? = call(a, "GET", "$store/$path", null, missingOk = true)?.jsonObject

    private fun commit(a: Account, writes: List<JsonObject>) {
        if (writes.isEmpty()) return
        call(a, "POST", "$store:commit", buildJsonObject { put("writes", JsonArray(writes)) }.toString())
    }

    private fun query(a: Account, parent: String, collection: String, from: String?, order: String, direction: String, limit: Int): List<Pair<String, JsonObject>> {
        val body = buildJsonObject {
            putJsonObject("structuredQuery") {
                putJsonArray("from") { addJsonObject { put("collectionId", collection) } }
                if (from != null) putJsonObject("where") {
                    putJsonObject("fieldFilter") {
                        putJsonObject("field") { put("fieldPath", order) }
                        put("op", "GREATER_THAN_OR_EQUAL")
                        putJsonObject("value") { put("timestampValue", from) }
                    }
                }
                putJsonArray("orderBy") { addJsonObject { putJsonObject("field") { put("fieldPath", order) }; put("direction", direction) } }
                put("limit", limit)
            }
        }
        return call(a, "POST", "$store/$parent:runQuery", body.toString())!!.jsonArray
            .mapNotNull { it.jsonObject["document"]?.jsonObject }.map { it.text("name") to it }
    }

    private fun call(a: Account, method: String, url: String, body: String?, missingOk: Boolean = false): JsonElement? {
        return withToken(a) { http(method, url, body, it, missingOk = missingOk).takeIf { r -> r !is JsonNull } }
    }

    private fun <T> withToken(a: Account, block: (String) -> T): T =
        try { block(token(a)) } catch (e: CloudException) {
            if (e.error != CloudError.SIGNED_OUT) throw e
            idToken = null  // ID tokens expire after an hour; get a new one and try again
            block(token(a))
        }

    private fun http(
        method: String, url: String, body: String?, bearer: String?, language: String? = null,
        type: String = "application/json", missingOk: Boolean = false,
    ): JsonElement {
        val c = URL(url).openConnection() as HttpURLConnection
        val (code, text) = try {
            c.requestMethod = method
            c.connectTimeout = 15_000; c.readTimeout = 20_000
            bearer?.let { c.setRequestProperty("Authorization", "Bearer $it") }
            language?.let { c.setRequestProperty("X-Firebase-Locale", it) }
            if (body != null) {
                c.doOutput = true
                c.setRequestProperty("Content-Type", type)
                c.outputStream.use { it.write(body.toByteArray()) }
            }
            c.responseCode to ((if (c.responseCode < 400) c.inputStream else c.errorStream)?.bufferedReader()?.use { it.readText() } ?: "")
        } catch (e: java.io.IOException) {
            throw CloudException(CloudError.OFFLINE, e.toString())
        } finally { c.disconnect() }
        if (code < 400) return Json.parseToJsonElement(text)
        if (code == 404 && missingOk) return JsonNull
        throw CloudException(classify(code, text), "$code ${text.take(300)}")
    }

    private fun classify(code: Int, text: String) = when {
        "EMAIL_EXISTS" in text -> CloudError.EMAIL_TAKEN
        "INVALID_LOGIN_CREDENTIALS" in text || "EMAIL_NOT_FOUND" in text || "INVALID_PASSWORD" in text -> CloudError.WRONG_LOGIN
        "INVALID_EMAIL" in text || "MISSING_EMAIL" in text -> CloudError.BAD_EMAIL
        "WEAK_PASSWORD" in text || "MISSING_PASSWORD" in text || "PASSWORD_DOES_NOT_MEET" in text -> CloudError.WEAK_PASSWORD
        "TOO_MANY_ATTEMPTS" in text -> CloudError.TOO_MANY_TRIES
        code == 401 || "TOKEN_EXPIRED" in text || "INVALID_ID_TOKEN" in text || "INVALID_REFRESH_TOKEN" in text || "USER_NOT_FOUND" in text || "USER_DISABLED" in text -> CloudError.SIGNED_OUT
        code == 409 || "FAILED_PRECONDITION" in text || "ABORTED" in text -> CloudError.CONFLICT
        else -> CloudError.OTHER
    }
}

private fun JsonObject.text(key: String) = getValue(key).jsonPrimitive.content
private fun JsonObject.field(key: String) = getValue("fields").jsonObject.getValue(key).jsonObject.text("stringValue")
private fun JsonObject.time(key: String) = getValue("fields").jsonObject.getValue(key).jsonObject.text("timestampValue")

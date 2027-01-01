package at.wortgitter

import kotlin.random.Random
import java.time.Instant
import kotlinx.serialization.json.*
import android.net.Uri
import android.app.Application
import android.content.Context
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.*
import androidx.core.content.edit
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import at.wortgitter.core.*
import kotlinx.coroutines.*
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate
import java.time.ZoneId

typealias Cell = Pair<Int, Int>

/** A word in the open grid together with its cells. */
data class Entry(val slot: GameSlot, val word: Word) {
    val cells: List<Cell> = Placement(word.answer, slot.row, slot.col, slot.across).cells()
}

/** Most words of a sentence to repeat. */
private const val MAX_SPOKEN = 9

class GameViewModel(
    app: Application,
    private val backend: Backend? = defaultBackend(),
    private val io: CoroutineDispatcher = Dispatchers.IO,
    feedUrl: String = BuildConfig.TREND_FEED_URL,
    val legalUrl: String = BuildConfig.LEGAL_URL,
) : AndroidViewModel(app) {
    @Suppress("unused") constructor(app: Application) : this(app, defaultBackend())

    private val prefs = app.getSharedPreferences("wortgitter", Context.MODE_PRIVATE)
    private val accountPrefs = app.getSharedPreferences("account", Context.MODE_PRIVATE)
    private val gameDir = File(app.filesDir, "games").apply { mkdirs() }
    private val profileFile = File(app.filesDir, "profile.json")
    private fun asset(name: String) = getApplication<Application>().assets.open(name).bufferedReader().use { it.readText() }

    private val builtIn = WordFile.parse(asset("words.txt"))
    private val builtInAnswers = builtIn.map { it.answer }.toSet()
    /** Every news word so far; grows daily and is loaded together with a new feed. */
    private val collectionFile = File(app.filesDir, "news-words.txt")
    private var lexicon = builtIn
    private val builtInExam = ExamWords.parse(asset("exam-b1.txt"))
    private val builtInJobs = JobWords.parse(asset("jobs.txt"))
    private val builtInGrammar by lazy { Grammar.parse(asset("grammar.txt")) }
    /** Built-in lists and questions, and those that were added since. Loaded together with the collection. */
    private var examWords by mutableStateOf(builtInExam)
    private var jobWords by mutableStateOf(builtInJobs)
    private var addedGrammar by mutableStateOf("")
    // Grammar, verb families and dialect are only read when they are needed, so that they do not hold up the start.
    private val grammarItems by derivedStateOf { (builtInGrammar + Grammar.parseLenient(addedGrammar, GrammarRules.rules.keys)).distinctBy { it.key } }
    private val listsFile = File(app.filesDir, "more-lists.txt")
    private val grammarFile = File(app.filesDir, "more-grammar.txt")
    private val familyFile = File(app.filesDir, "more-families.txt")
    private val dialectFile = File(app.filesDir, "dialect.txt")
    private var newDialect by mutableStateOf<List<DialectWord>?>(null)
    val dialect: List<DialectWord> by derivedStateOf { newDialect ?: Dialect.parse(saved(dialectFile)).takeIf { it.size > 100 } ?: Dialect.parse(asset("dialect.txt")) }
    private var addedFamilies by mutableStateOf("")
    val families: Families by derivedStateOf { Families.parse(asset("families.txt") + "\n" + addedFamilies) }
    private var trending = emptyList<Word>()
    private val dictionary = HashMap<String, Word>()

    var ready by mutableStateOf(prefs.contains("level")); private set
    var profile by mutableStateOf(loadProfile()); private set
    var games by mutableStateOf<Map<String, Game>>(emptyMap()); private set
    /** The saved grids are read in the background, because after years there are thousands of them. */
    var loaded by mutableStateOf(false); private set
    private var loading: Job? = null
    var feedDate by mutableStateOf<String?>(null); private set

    var game by mutableStateOf<Game?>(null); private set
    var letters by mutableStateOf<Map<Cell, Char>>(emptyMap()); private set
    var selected by mutableIntStateOf(0); private set
    var cursor by mutableStateOf(0 to 0); private set
    /** The word whose card is shown. */
    var card by mutableStateOf<Word?>(null); private set
    var quiz by mutableStateOf(false); private set
    /** Today's text in easy German, if the pipeline has written one. */
    var newsText by mutableStateOf<NewsText?>(null); private set
    /** One text for each Bundesland that has had suitable news lately. */
    var regionNews by mutableStateOf<Map<Region, NewsText>>(emptyMap()); private set
    var reading by mutableStateOf(false); private set
    /** The page shows the news of the learner's Bundesland instead of the text of the day. */
    var readingRegion by mutableStateOf(false); private set
    val shownText get() = if (readingRegion) profile.region?.let(regionNews::get) else newsText
    var grammarOpen by mutableStateOf(false); private set
    var grammarLevel by mutableStateOf(Level.A1); private set
    var grammarRound by mutableStateOf<GrammarRound?>(null); private set
    /** The quick round on screen. It is not saved; each answer is, as soon as it is given. */
    var round by mutableStateOf<Round?>(null); private set
    /** Whether the device has a German voice. */
    var canSpeak by mutableStateOf(false)
    private var silent = false
    private var rounds = 0

    val accountsAvailable get() = backend != null
    var account by mutableStateOf(accountPrefs.getString("account", null)?.let { runCatching { SaveJson.decodeFromString<Account>(it) }.getOrNull() }); private set
    var busy by mutableStateOf(false); private set
    var cloudError by mutableStateOf<CloudError?>(null)
    var ranking by mutableStateOf<List<Rank>?>(null); private set

    val language get() = profile.language
    val today: Long get() = LocalDate.now().toEpochDay()
    val history: List<Game> get() = games.values.sortedByDescending { it.startedAt }
    val activeDays get() = Stats.activeDays(games.values, ZoneId.systemDefault()) + profile.roundDays.map(LocalDate::ofEpochDay)
    val dueCount get() = profile.progress.count { (w, p) -> p.dueDay <= today && w in dictionary }
    fun word(text: String): Word? = dictionary[text]
    val metWords: List<Word> get() = profile.progress.keys.mapNotNull(dictionary::get)
    fun examTotal(a: ExamArea) = examWords.getValue(a).size
    fun examPractised(a: ExamArea) = examWords.getValue(a).count { it in profile.progress }
    fun jobTotal(j: JobArea) = jobWords.getValue(j).size
    fun jobPractised(j: JobArea) = jobWords.getValue(j).count { it in profile.progress }
    /** Subjects with enough words at this level. */
    val topics get() = Topic.entries.filter { t -> t != Topic.MIXED && lexicon.count { t.fits(it) && it.level <= profile.level } >= 5 }
    fun newWords(t: Topic) = (trending + lexicon).distinctBy { it.answer }
        .count { t.fits(it) && it.text !in profile.progress && it.level.ordinal <= profile.level.ordinal + (if (it.trendTopic != null) 1 else 0) }

    init {
        WordFile.parseLenient(prefs.getString("kept", "")!!).forEach { dictionary[it.text] = it }  // news words from version 0.1
        useCollection(runCatching { collectionFile.readText() }.getOrNull() ?: runCatching { asset("news-words.txt") }.getOrDefault(""))
        useAdded(saved(listsFile), saved(grammarFile), saved(familyFile))
        useFeed(prefs.getString("feed", null) ?: runCatching { asset("trends.txt") }.getOrDefault(""))
        newsText = prefs.getString("newsText", null)?.let(NewsText::parse) ?: runCatching { asset("news-text.json") }.getOrNull()?.let(NewsText::parse)
        regionNews = prefs.getString("regionNews", null)?.let(NewsText::parseRegions) ?: runCatching { asset("region-news.json") }.getOrNull()?.let(NewsText::parseRegions).orEmpty()
        builtIn.forEach { dictionary[it.text] = it }
        loading = viewModelScope.launch {
            val (old, news) = withContext(io) {
                val all = gameDir.listFiles { f -> f.extension == "json" }.orEmpty().mapNotNull { f -> runCatching { SaveJson.decodeFromString<Game>(f.readText()) }.getOrNull() }
                all.associateBy { it.id } to newsWords(all)
            }
            learn(news)
            games = old + games  // a grid that was started or changed in the meantime is newer
            loaded = true
        }
        if (feedUrl.startsWith("https://")) viewModelScope.launch {
            val json = withContext(io) { runCatching { download(feedUrl.replaceAfterLast('/', "news-text.json")) }.getOrNull() }
            json?.let(NewsText::parse)?.let { if (!reading) newsText = it; prefs.edit { putString("newsText", json) } }
            val regions = withContext(io) { runCatching { download(feedUrl.replaceAfterLast('/', "region-news.json")) }.getOrNull() }
            regions?.let(NewsText::parseRegions)?.let { if (!reading) regionNews = it; prefs.edit { putString("regionNews", regions) } }
        }
        if (feedUrl.startsWith("https://")) viewModelScope.launch {
            val text = withContext(io) { runCatching { download(feedUrl) }.getOrNull() }
            if (text != null && WordFile.parseLenient(text).isNotEmpty()) {
                // The collection only changes together with the feed, so it is loaded once a day at most.
                if (text.hashCode() != prefs.getInt("collectedFor", 0)) {
                    val all = withContext(io) { runCatching { download(feedUrl.replaceAfterLast('/', "news-words.txt")) }.getOrNull() }
                    if (all != null && WordFile.parseLenient(all).isNotEmpty()) { 
                        withContext(io) { write(collectionFile, all) }; useCollection(all)
                        val (lists, questions, verbs, dialects) = withContext(io) {
                            listOf(listsFile, grammarFile, familyFile, dialectFile).map { f ->
                                // Any other answer than the file, such as an error page, keeps the saved one.
                                runCatching { download(feedUrl.replaceAfterLast('/', f.name)) }.getOrNull()?.takeIf { it.startsWith("# ") }?.also { write(f, it) } ?: saved(f)
                            }
                        }
                        useAdded(lists, questions, verbs); useDialect(dialects)
                        prefs.edit { putInt("collectedFor", text.hashCode()) }
                    }
                }
                prefs.edit { putString("feed", text) }; useFeed(text)
            }
        }
        sync()
    }

    private fun loadProfile(): Profile = runCatching { SaveJson.decodeFromString<Profile>(profileFile.readText()) }.getOrElse {
        // The first start follows the phone. Learners from version 0.1 have no profile either, but keep what they had.
        val (app, clues) = if (prefs.contains("level")) AppLanguage.DE to ClueLanguage.EN
            else languagesFor(getApplication<Application>().resources.configuration.locales[0].language)
        Profile(
            app = app, language = ClueLanguage.valueOf(prefs.getString("language", clues.name)!!), level = Level.valueOf(prefs.getString("level", "A1")!!),
            progress = Scheduler.decode(prefs.getString("progress", "")!!),
        )
    }

    private fun useCollection(text: String) {
        val news = WordFile.parseLenient(text).filter { it.answer !in builtInAnswers }.distinctBy { it.answer }
        news.forEach { dictionary.putIfAbsent(it.text, it) }
        lexicon = builtIn + news
    }

    private fun saved(f: File) = runCatching { f.readText() }.getOrNull() ?: runCatching { asset(f.name) }.getOrDefault("")

    /** The file is complete and replaces the built-in one, so that words can be added and corrected without a new app. A much shorter one is not trusted. */
    internal fun useDialect(text: String) { Dialect.parse(text).takeIf { it.size > dialect.size / 2 }?.let { newDialect = it } }

    internal fun useAdded(lists: String, questions: String, verbs: String) {
        addedFamilies = verbs; addedGrammar = questions
        val known = lexicon.map { it.text }.toSet()
        val more = MoreWords.parse(lists).mapValues { it.value intersect known }
        val exam = (builtInExam - ExamArea.ALL).mapValues { (a, words) -> words + more["EXAM_$a"].orEmpty() }
        examWords = exam + (ExamArea.ALL to exam.values.flatten().toSet())
        jobWords = builtInJobs.mapValues { (j, words) -> words + more["JOB_$j"].orEmpty() }
    }

    private fun useFeed(text: String) {
        trending = WordFile.parseLenient(text)
        feedDate = text.lineSequence().firstOrNull()?.takeIf { it.startsWith("# ") && trending.isNotEmpty() }?.drop(2)
    }

    private fun newsWords(all: Collection<Game>): List<Word> = WordFile.parseLenient(all.flatMap { it.newsWords }.distinct().joinToString("\n"))

    private fun learn(news: List<Word>) = news.forEach {
        if (it.answer !in builtInAnswers && dictionary[it.text]?.trendTopic == null) dictionary[it.text] = it  // with its topic and link
    }

    private fun download(url: String): String {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 10_000; c.readTimeout = 10_000
        return try { c.inputStream.bufferedReader().use { it.readText() } } finally { c.disconnect() }
    }

    /** All personal data, readable by people and programs. The sign-in token is a secret and stays out. */
    internal fun exportText(): String = Json(SaveJson) { prettyPrint = true }.encodeToString(buildJsonObject {
        put("app", "Wortgitter ${BuildConfig.VERSION_NAME}")
        put("exportedAt", Instant.now().toString())
        account?.let { a -> putJsonObject("account") { put("email", a.email); put("emailConfirmed", a.confirmed); put("userId", a.uid) } }
        put("profile", SaveJson.encodeToJsonElement(profile))
        put("grids", SaveJson.encodeToJsonElement(history))
    })

    fun export(uri: Uri, done: (Boolean) -> Unit) {
        viewModelScope.launch {
            loading?.join()
            done(withContext(io) { runCatching { val text = exportText(); getApplication<Application>().contentResolver.openOutputStream(uri, "wt")!!.use { it.write(text.toByteArray()) } }.isSuccess })
        }
    }

    // --- Saving ---

    private fun write(f: File, text: String) {
        val tmp = File(f.path + ".tmp")
        tmp.writeText(text)
        tmp.renameTo(f)
    }

    private fun saveProfile(p: Profile) { profile = p; write(profileFile, SaveJson.encodeToString(p)) }

    private fun storeGame(g: Game) {
        synchronized(gameDir) {
            games = games + (g.id to g)
            write(File(gameDir, "${g.id}.json"), SaveJson.encodeToString(g))
        }
    }

    private var changed: Set<String>
        get() = accountPrefs.getStringSet("changed", emptySet())!!.toSet()
        set(v) = accountPrefs.edit { putStringSet("changed", v) }

    private fun saveGame(g: Game) {
        val stamped = g.copy(updatedAt = maxOf(System.currentTimeMillis(), g.updatedAt + 1),
            letters = if (g.finishedAt != null) "" else letters.entries.joinToString(";") { (c, l) -> "${c.first},${c.second},$l" })
        game = stamped
        storeGame(stamped)
        if (stamped.id !in changed) changed = changed + stamped.id
    }

    /** [start] = false keeps the choices of the welcome screen while the learner goes on to the login form. */
    fun configure(
        app: AppLanguage = profile.app, language: ClueLanguage = profile.language, level: Level = profile.level,
        nickname: String = profile.nickname, start: Boolean = true,
    ) {
        if (start) { ready = true; prefs.edit { putString("level", level.name) } }
        saveProfile(profile.copy(app = app, language = language, level = level, nickname = nickname, settingsAt = System.currentTimeMillis()))
    }

    // --- Level test ---

    var levelTest by mutableStateOf<LevelTest?>(null); private set
    /** Uses only the built-in words and questions, which are the best checked ones. */
    fun startLevelTest() { levelTest = LevelTest.build(builtIn, builtInGrammar, language, Random(System.nanoTime())) }
    fun answerLevelTest(right: Boolean) { levelTest = levelTest?.answer(right) }
    fun closeLevelTest() { levelTest = null }
    /** Plays at this level from now on; at the first start this also begins the app. */
    fun useLevel(l: Level) { configure(level = l); closeLevelTest() }

    // --- Grids ---

    /** There is no daily limit: every call starts another grid. */
    fun newGame(topic: Topic, exam: ExamArea? = null, job: JobArea? = null, own: OwnList? = null, listen: Boolean = false) {
        val now = System.currentTimeMillis()
        val words = plan(topic, exam, job, own, 9)
        if (words.isEmpty()) { if (own != null) newGame(Topic.MIXED, listen = listen); return }  // the learner's list has become empty
        start(GridGenerator.generate(words.map { it.answer }, now), words, Game(gameId(now), now, now, levelOf(exam), topic, emptyList(), exam = exam, job = job, own = own, listen = listen))
    }

    /** Another one like [g]; a small one if big puzzles are not offered at the present level. */
    fun another(g: Game) = if (g.big && bigAllowed) newBigGame(g.topic, g.exam, g.job, g.own) else newGame(g.topic, g.exam, g.job, g.own, g.listen)

    private fun levelOf(exam: ExamArea?) = if (exam != null) Level.B1 else profile.level

    private fun plan(topic: Topic, exam: ExamArea?, job: JobArea?, own: OwnList?, count: Int): List<Word> {
        val round = games.values.count { it.startedAt.toDay() == today }
        val avoid = history.firstOrNull()?.slots?.map { it.word }?.toSet().orEmpty()
        val list = exam?.let(examWords::getValue) ?: job?.let(jobWords::getValue)
        if (own != null) return ownWords(own).let { all -> Planner.pickFrom(all, all.map { it.text }.toSet(), profile.progress, profile.level, today, round, avoid, count) }
        return if (list != null) Planner.pickFrom(lexicon, list, profile.progress, levelOf(exam), today, round, avoid, count)
            else Planner.pick(lexicon, trending, profile.progress, profile.level, today, round, topic, avoid, count)
    }

    /** A big puzzle is being made. */
    var building by mutableStateOf(false); private set
    private var bigJob: Job? = null
    private var moves = 0
    /** The learner has gone to another tab. */
    fun moved() { moves++ }
    private fun place() = listOf(game?.id, card, round != null, speakRound != null, grammarOpen, prepositionsOpen, familiesOpen, dialectOpen, levelTest != null, reading, reporting, moves)
    val bigAllowed get() = profile.level >= BigGrid.FROM

    fun newBigGame(topic: Topic = Topic.MIXED, exam: ExamArea? = null, job: JobArea? = null, own: OwnList? = null) {
        if (building || !bigAllowed) return
        building = true
        val now = System.currentTimeMillis(); val level = profile.level
        val mixed = topic == Topic.MIXED && exam == null && job == null && own == null
        // Words of the subject or list come first; other words of the level only close the gaps between them.
        val list = if (mixed) emptyList() else plan(topic, exam, job, own, BigGrid.LIST_CHOICE).filter(topic::fits)
        val others = (trending + lexicon).filter { mixed || it.level <= levelOf(exam) }
        val words = (list + others).distinctBy { it.answer }
        val wanted = if (!mixed) emptyMap() else Planner.wanted(lexicon, trending, profile.progress, level, today, history.filter { it.big }.take(5).flatMap { g -> g.slots.map { it.word } }.toSet())
        val from = place()
        bigJob = viewModelScope.launch {
            try {
                val grid = withContext(io) { if (mixed) BigGrid.generate(wanted, BigGrid.rows(level), now) else BigGrid.ofList(list.map { it.answer }, words.map { it.answer }, BigGrid.rows(levelOf(exam)), now) }
                val here = place() == from
                if (grid != null && grid.placements.isNotEmpty()) {
                    val g = Game(gameId(now), now, now, if (exam != null) Level.B1 else level, topic, emptyList(), exam = exam, job = job, own = own, big = true)
                    // If the learner has started something else by now, the puzzle waits on the home page.
                    if (here) start(grid, words, g) else fill(grid, words, g).let { storeGame(it); changed = changed + it.id }
                } else if (here) newGame(topic, exam, job, own)
            } finally { building = false }
        }
    }

    private fun gameId(now: Long) = "$now-${(1000..9999).random()}"

    private fun fill(grid: Grid, words: List<Word>, empty: Game): Game {
        val slots = grid.placements.map { p ->
            val w = words.first { it.answer == p.word }
            GameSlot(w.text, p.row, p.col, p.across, p.number, Clues.stage(profile.progress[w.text]))
        }
        // Another phone of the same learner may not have loaded these words yet.
        val news = words.filter { it.answer !in builtInAnswers && slots.any { s -> s.word == it.text } }.map(WordFile::encode)
        return empty.copy(slots = slots, newsWords = news).also { learn(newsWords(listOf(it))) }
    }

    private fun start(grid: Grid, words: List<Word>, empty: Game) {
        val g = fill(grid, words, empty)
        letters = emptyMap()
        saveGame(g)
        select(0)
    }

    private fun Long.toDay() = java.time.Instant.ofEpochMilli(this).atZone(ZoneId.systemDefault()).toLocalDate().toEpochDay()

    fun open(g: Game) {
        if (g.slots.any { it.word !in dictionary }) return
        game = g
        letters = if (g.finishedAt != null) solution(g) else g.letters.split(";").filter { it.isNotEmpty() }
            .associate { it.split(",").let { (r, c, l) -> (r.toInt() to c.toInt()) to l[0] } }
        select(g.slots.indexOfFirst { !it.solved }.coerceAtLeast(0))
    }

    private fun solution(g: Game) = g.slots.flatMap { s -> entry(s).let { it.cells.zip(it.word.answer.toList()) } }.toMap()

    fun closeGame() { game = null; closeCard(); sync() }

    fun entry(s: GameSlot) = Entry(s, dictionary.getValue(s.word))
    val entries: List<Entry> by derivedStateOf { game?.slots.orEmpty().map(::entry) }
    val finished: Boolean get() = game?.finishedAt != null

    /** The cursor is where the learner tapped, not where the app put it. */
    private var tapped = false

    fun select(index: Int) {
        selected = index; tapped = false
        val cells = entries[index].cells
        cursor = cells.firstOrNull { it !in letters } ?: cells[0]
    }

    /** A tap on a number opens the word that starts there. Tapping the same cell again switches between across and down. */
    fun tap(cell: Cell) {
        val here = entries.indices.filter { cell in entries[it].cells }
        if (here.isEmpty()) return
        val starting = here.filter { entries[it].cells[0] == cell }
        selected = when {
            starting.size == 1 && !(tapped && cell == cursor) -> starting[0]
            cell == cursor -> here.firstOrNull { it != selected } ?: selected
            else -> here.sortedWith(compareBy({ entries[it].slot.solved }, { it != selected }, { entries[it].slot.across != entries[selected].slot.across }))[0]
        }
        cursor = cell; tapped = true
        if (finished) openCard(entries[selected].word)
    }

    /** To the next or previous open word. */
    fun step(by: Int) {
        val open = entries.indices.filter { finished || !entries[it].slot.solved || it == selected }
        select(open[(open.indexOf(selected) + by).mod(open.size)])
    }

    private fun locked(cell: Cell) = entries.any { it.slot.solved && cell in it.cells }

    fun type(ch: Char) {
        val e = entries.getOrNull(selected) ?: return
        if (e.slot.solved) return
        tapped = false
        if (!locked(cursor)) letters = letters + (cursor to ch)
        cursor = e.cells.drop(e.cells.indexOf(cursor) + 1).firstOrNull { !locked(it) } ?: cursor
        checkSolved()
    }

    fun erase() {
        val e = entries.getOrNull(selected) ?: return
        if (e.slot.solved) return
        tapped = false
        if (cursor !in letters || locked(cursor)) cursor = e.cells.take(e.cells.indexOf(cursor)).lastOrNull { !locked(it) } ?: cursor
        if (!locked(cursor)) letters = letters - cursor
        saveGame(game!!)
    }

    private fun change(indices: Collection<Int>, f: (GameSlot) -> GameSlot): Game =
        game!!.let { g -> g.copy(slots = g.slots.mapIndexed { i, s -> if (i in indices) f(s) else s }) }

    fun ladder(e: Entry) = if (listening) Clues.LISTEN_LADDER else Clues.ladder(e.word, e.slot.stage)

    /** On a phone without a German voice, a listening puzzle continues with written clues. */
    val listening: Boolean get() = game?.listen == true && canSpeak

    /** For learners who cannot listen right now. */
    fun readInstead() { game?.let { g -> saveGame(g.copy(listen = false, slots = g.slots.map { it.copy(hints = minOf(it.hints, Clues.ladder(dictionary.getValue(it.word), it.stage).size)) })) } }

    // --- The learner's own words ---

    fun isSaved(w: Word) = (profile.saved[w.text] ?: 0) > 0

    fun toggleSaved(w: Word) {
        // Later than the last change, even if the clock was set back.
        val at = maxOf(System.currentTimeMillis(), kotlin.math.abs(profile.saved[w.text] ?: 0) + 1)
        if (w.text !in dictionary) dictionary[w.text] = w
        saveProfile(profile.copy(saved = profile.saved + (w.text to if (isSaved(w)) -at else at)))
    }

    fun ownWords(l: OwnList): List<Word> = when (l) {
        OwnList.DIFFICULT -> profile.progress.filterValues { it.difficult }.keys
        OwnList.SAVED -> profile.saved.filterValues { it > 0 }.entries.sortedByDescending { it.value }.map { it.key }
    }.mapNotNull(dictionary::get)

    fun search(query: String): List<Word> = Search.find(dictionary.values, query, language)

    fun hint() {
        val e = entries.getOrNull(selected) ?: return
        if (!e.slot.solved && e.slot.hints < ladder(e).size) saveGame(change(listOf(selected)) { it.copy(hints = it.hints + 1) })
    }

    fun reveal() {
        val e = entries.getOrNull(selected) ?: return
        if (e.slot.solved) return
        letters = letters + e.cells.zip(e.word.answer.toList())
        game = change(listOf(selected)) { it.copy(revealed = true) }
        checkSolved()
    }

    /** A filled word with at least one wrong letter. */
    fun isWrong(e: Entry): Boolean {
        val typed = e.cells.map { letters[it] }
        return null !in typed && typed.joinToString("") != e.word.answer
    }

    private fun checkSolved() {
        val newly = entries.indices.filter { i ->
            !entries[i].slot.solved && entries[i].cells.map { letters[it] ?: ' ' }.joinToString("") == entries[i].word.answer
        }
        if (newly.isEmpty()) return saveGame(game!!)
        var progress = profile.progress
        // A word that only its crossings filled says nothing about what the learner knows, so it is neither reviewed nor shown.
        newly.filter { it == selected || entries[it].slot.hints > 0 }.map(entries::get).forEach { (s, w) ->
            progress = progress + (w.text to Scheduler.review(progress[w.text], s.hints, s.revealed, today))
        }
        saveProfile(profile.copy(progress = progress))
        val g = change(newly) { it.copy(solved = true) }
        saveGame(if (g.slots.all { it.solved }) g.copy(finishedAt = System.currentTimeMillis()) else g)
        if (selected in newly) { card = entries[selected].word; quiz = card?.article != null }
        if (finished) sync()
    }

    /** Returns whether the article was right. A wrong one brings the word back tomorrow. */
    fun answerArticle(article: String): Boolean {
        val w = card ?: return false
        quiz = false
        val right = article == w.article
        if (!right) profile.progress[w.text]?.let {
            saveProfile(profile.copy(progress = profile.progress +
                (w.text to it.copy(box = (it.box - 1).coerceAtLeast(0), dueDay = today + 1, seen = it.seen + 1, misses = maxOf(it.misses, 1)))))
        }
        return right
    }

    fun openCard(w: Word) { card = w; quiz = false }

    fun closeCard() {
        card = null; quiz = false
        if (!finished && entries.getOrNull(selected)?.slot?.solved == true) // on to the next open word; earlier ones that were skipped come after the last one
            (1..entries.size).map { (selected + it) % entries.size }.firstOrNull { !entries[it].slot.solved }?.let(::select)
    }

    // --- Text of the day ---

    fun openText() { readingRegion = false; reading = newsText != null }
    fun openRegionNews() { readingRegion = true; reading = true }
    fun closeText() { reading = false; closeCard() }
    fun textWords(t: NewsText) = t.words(lexicon)

    // --- Quick round ---

    fun newRound() {
        val avoid = round?.questions?.map { it.word.text }?.toSet().orEmpty()
        val seed = games.size + rounds++
        val words = Planner.pick(lexicon, trending, profile.progress, profile.level, today, seed, avoid = avoid, count = Quiz.SIZE)
        words.forEach { if (it.text !in dictionary) dictionary[it.text] = it }
        round = Round(Quiz.build(words, lexicon, profile.progress, language, canSpeak && !silent, Random(today * 1000 + seed)))
    }

    fun typeLetter(ch: Char) { round?.let { r -> if (!r.answered && r.typed.length < (r.question?.word?.answer?.length ?: 0)) round = r.copy(typed = r.typed + ch) } }

    fun eraseLetter() { round?.let { r -> if (!r.answered) round = r.copy(typed = r.typed.dropLast(1)) } }

    fun checkTyped() { round?.let { r -> r.question?.let { answer(r, r.typed == it.word.answer) } } }

    fun giveUp() { round?.let { answer(it, false) } }

    fun pick(w: Word) { round?.let { r -> r.question?.let { if (!r.answered) answer(r.copy(picked = w), w == it.word) } } }

    private fun answer(r: Round, right: Boolean) {
        val q = r.question ?: return
        if (r.answered) return
        saveProfile(profile.copy(progress = profile.progress + (q.word.text to Quiz.review(profile.progress[q.word.text], q.kind, right, today))))
        round = r.copy(results = r.results + right)
    }

    fun nextQuestion() {
        val r = round ?: return
        if (!r.answered) return
        round = r.copy(index = r.index + 1, typed = "", picked = null)
        if (r.index + 1 == r.questions.size) finishRound("QUICK", r.results)
    }

    /** For learners who cannot listen right now: the remaining listening questions become gap sentences. */
    fun withoutSound() {
        val r = round ?: return
        silent = true
        round = r.copy(typed = "", questions = r.questions.mapIndexed { i, q -> if (i >= r.index && q.kind == QuestionKind.LISTEN) Quiz.gap(q.word, lexicon, language, Random(i)) else q })
    }

    fun closeRound() { round = null; silent = false; closeCard(); sync() }

    // --- Speaking ---

    /** Whether the phone offers speech recognition. */
    var canRecognise by mutableStateOf(false)
    var speakRound by mutableStateOf<SpeakRound?>(null); private set

    /** The next text is read slowly. */
    var slow = false

    fun newSpeaking(sentences: Boolean = speakRound?.sentences == true) {
        val avoid = speakRound?.words?.map { it.text }?.toSet().orEmpty()
        fun fits(w: Word) = !sentences || w.fullSentence.count { it == ' ' } < MAX_SPOKEN  // long sentences are hard to repeat
        val words = Planner.pick(lexicon.filter(::fits), trending.filter(::fits), profile.progress, profile.level, today, games.size + rounds++, avoid = avoid, count = Quiz.SIZE)
        words.forEach { if (it.text !in dictionary) dictionary[it.text] = it }
        speakRound = SpeakRound(words, sentences = sentences)
    }

    /** Saying a word that is on screen does not prove that it is known, so the review plan stays as it is. */
    fun heard(guesses: List<String>) {
        val r = speakRound ?: return
        val w = r.word ?: return
        if (r.right) return
        if (r.sentences) {
            val h = Speech.compare(w.fullSentence, guesses)
            speakRound = r.copy(heard = h.guess, right = h.good, parts = h.words)
            return
        }
        val match = Speech.match(w, guesses)
        speakRound = r.copy(heard = match ?: guesses.firstOrNull().orEmpty(), right = match != null)
    }

    fun nextSpeaking() {
        val r = speakRound ?: return
        if (r.word == null) return
        speakRound = r.copy(index = r.index + 1, heard = null, right = false, parts = emptyList(), results = r.results + r.right)
        if (r.index + 1 == r.words.size && (r.results + r.right).any { it }) finishRound("SPEAKING", r.results + r.right)
    }

    fun closeSpeaking() { speakRound = null; closeCard() }

    // --- Grammar ---

    /** The page about prepositions is open. Its questions are grammar questions too. */
    var prepositionsOpen by mutableStateOf(false); private set
    fun openPrepositions() { prepositionsOpen = true }
    fun closePrepositions() { prepositionsOpen = false; sync() }

    /** The page about verb families. Its questions are kept apart from the other grammar questions, but work the same way. */
    private val familyItems by derivedStateOf { families.questions(language) }
    var familiesOpen by mutableStateOf(false); private set
    var familyScroll = ScrollState(0); private set
    fun openFamilies() { grammarLevel = profile.level; familyScroll = ScrollState(0); familiesOpen = true }
    fun closeFamilies() { familiesOpen = false; sync() }
    fun familyProgress() = familyItems.filter { it.level == grammarLevel }.let { Grammar.known(it, profile.grammar) to it.size }

    /** The page about Austrian words and dialect. Its questions work like those about verb families, but have no level. */
    private val dialectItems by derivedStateOf { Dialect.questions(dialect, language) }
    private val dialectOfRegion by derivedStateOf { Dialect.of(dialect, profile.region).flatMap { listOf(it.word + "-m", it.word + "-s") }.toSet().let { mine -> dialectItems.filter { it.word in mine } } }
    var dialectOpen by mutableStateOf(false); private set
    var dialectScroll = LazyListState(); private set
    /** The part of the overview that is open. */
    var dialectPart by mutableStateOf("")
    fun openDialect() { dialectScroll = LazyListState(); dialectPart = profile.region?.code.orEmpty(); dialectOpen = true }
    fun closeDialect() { dialectOpen = false; sync() }
    fun dialectProgress() = dialectOfRegion.let { Grammar.known(it, profile.grammar) to it.size }
    fun chooseRegion(r: Region?) = saveProfile(profile.copy(region = r, settingsAt = System.currentTimeMillis()))

    fun newDialectRound() {
        // Among the new words, those of the learner's own Bundesland come first.
        val own = profile.region?.let { r -> dialect.filter { r in it.regions }.flatMap { listOf(it.word + "-m", it.word + "-s") } }.orEmpty().toSet()
        val questions = Grammar.pick(Dialect.next(dialectOfRegion, profile.grammar), Level.A1, null, profile.grammar, own, today, Random(System.nanoTime()))
        grammarRound = GrammarRound(Level.A1, null, questions)
    }

    fun openGrammar() { grammarLevel = profile.level; grammarOpen = true }
    fun closeGrammar() { grammarOpen = false; sync() }
    fun chooseGrammarLevel(l: Level) { grammarLevel = l }
    fun grammarTopics() = grammarItems.filter { it.level == grammarLevel }.map { it.topic }.distinct()
    private fun grammarOf(t: GrammarTopic) = grammarItems.filter { it.level == grammarLevel && it.topic == t }
    fun grammarTotal(t: GrammarTopic) = grammarOf(t).size
    fun grammarKnown(t: GrammarTopic) = Grammar.known(grammarOf(t), profile.grammar)

    /** Translation of the sentence, or of the single word. */
    fun grammarMeaning(i: GrammarItem): String? = i.translations.getOrNull(language.ordinal)
        ?: dictionary[i.word]?.let { if (i.topic == GrammarTopic.CASES) it.sentenceIn(language) else it.translation(language) }

    fun newGrammarRound(t: GrammarTopic?) {
        if (dialectOpen) return newDialectRound()
        val questions = Grammar.pick(if (familiesOpen) familyItems else grammarItems, grammarLevel, t, profile.grammar, profile.progress.keys, today, Random(System.nanoTime()))
        grammarRound = GrammarRound(grammarLevel, t, questions)
    }

    fun pickGrammar(option: String) {
        val r = grammarRound ?: return
        val i = r.question?.item ?: return
        if (r.picked != null) return
        saveProfile(profile.copy(grammar = profile.grammar + (i.key to Scheduler.review(profile.grammar[i.key], 0, option != i.right, today))))
        grammarRound = r.copy(picked = option, results = r.results + (option == i.right))
    }

    fun nextGrammar() {
        val r = grammarRound ?: return
        if (r.picked == null) return
        grammarRound = r.copy(index = r.index + 1, picked = null)
        if (r.index + 1 == r.questions.size) finishRound(kindOf(r), r.results)
    }

    /** PREPOSITION, FAMILY or DIALECT if all questions are about it, otherwise GRAMMAR. */
    private fun kindOf(r: GrammarRound) = r.questions.map { it.item.topic.name.substringBefore("_") }.distinct().singleOrNull()
        ?.takeIf { it in setOf("PREPOSITION", "FAMILY", "DIALECT") } ?: "GRAMMAR"

    private fun finishRound(kind: String, results: List<Boolean>) { saveProfile(profile.withRound(kind, results, System.currentTimeMillis(), today)); sync() }

    fun closeGrammarRound() { grammarRound = null }

    // --- Account ---

    private fun cloud(block: suspend (Backend) -> Unit) {
        val b = backend ?: return
        if (busy) return
        busy = true; cloudError = null
        viewModelScope.launch {
            try { loading?.join(); block(b) } catch (e: CancellationException) { throw e } catch (e: Exception) { fail(e) } finally { busy = false }
            if (again) { again = false; sync() }
        }
    }

    /** Anything unexpected, such as an answer that cannot be read, is an error message too and never closes the app. */
    private fun errorOf(e: Exception) = (e as? CloudException)?.error ?: CloudError.OTHER

    private fun fail(e: Exception) {
        cloudError = errorOf(e)
        // The grids stay on the device and still belong to "owner", so signing in again continues where it stopped.
        if (cloudError == CloudError.SIGNED_OUT) storeAccount(null)
    }

    private fun storeAccount(a: Account?) {
        account = a
        accountPrefs.edit { putString("account", a?.let { SaveJson.encodeToString(it) }); if (a != null) putString("owner", a.uid) }
        if (a == null) { ranking = null; ranked = null }
    }

    /** Number of finished syncs. */
    var syncs by mutableIntStateOf(0); private set
    private var uploaded = "" to 0
    private var ranked: Pair<Pair<String, Int>, Long>? = null

    /**
     * Each row of the ranking counts as a read, and those are limited per day for all learners together. So it is only fetched while
     * it is on screen, and again when the learner's own row has changed or after some minutes.
     */
    fun showRanking() {
        val b = backend ?: return; val a = account ?: return
        val now = System.currentTimeMillis()
        if (ranking != null && ranked?.let { (row, at) -> row == uploaded && now - at in 0..RANKING_AGE } == true) return
        ranked = uploaded to now
        viewModelScope.launch {
            try {
                val rows = withContext(io) { b.ranking(a, Stats.week(now)) }
                if (account?.uid == a.uid) ranking = rows
            } catch (e: CancellationException) { throw e } catch (e: Exception) { ranked = null; cloudError = errorOf(e) }
        }
    }

    private var again = false

    fun sync() {
        if (account == null) return
        if (busy) { again = true; return }
        cloud { syncNow(it) }
    }

    private suspend fun syncNow(b: Backend) {
        val a = account ?: return
        val sent = games; val ids = changed
        val r = withContext(io) { b.sync(a, profile, sent, ids, accountPrefs.getString("cursor", "")!!, System.currentTimeMillis()) }
        if (account?.uid != a.uid) return
        // The learner may have played on in the meantime, so merge instead of overwriting.
        saveProfile(Profile.merge(profile, r.profile))
        val incoming = r.games.values.filter { games[it.id] != it }
        learn(withContext(io) { newsWords(incoming) })
        val better = incoming.map { g -> games[g.id]?.let { Game.merge(it, g) } ?: g }.filter { it != games[it.id] }
        games = games + better.associateBy { it.id }
        better.firstOrNull { it.id == game?.id }?.let(::open)
        // The first sync of a new phone brings all grids. One that the learner changes meanwhile has been saved already.
        withContext(io) { better.forEach { g -> synchronized(gameDir) { if (games[g.id] === g) write(File(gameDir, "${g.id}.json"), SaveJson.encodeToString(g)) } } }
        changed = changed.filter { games[it] != sent[it] && games[it] != r.games[it] }.toSet()
        accountPrefs.edit { putString("cursor", r.cursor) }
        uploaded = profile.nickname to Stats.weekPoints(games.values, System.currentTimeMillis()); syncs++
        if (!a.confirmed && withContext(io) { b.isConfirmed(a) } && account?.uid == a.uid) storeAccount(a.copy(confirmed = true))
    }

    fun signUp(email: String, password: String) = cloud { b ->
        val a = withContext(io) {
            b.signUp(email, password).also {
                // The account exists either way; the email can be sent again from the profile.
                try { b.sendConfirmation(it, mailLanguage) } catch (_: CloudException) {}
            }
        }
        begin(b, a)
    }

    private val mailLanguage get() = profile.app.name.lowercase()

    fun resendConfirmation(done: () -> Unit) = cloud { b ->
        val a = account ?: return@cloud
        withContext(io) { b.sendConfirmation(a, mailLanguage) }
        done()
    }

    /** The link is opened in a browser, so look again when the learner comes back to the app. */
    fun checkConfirmation() { if (account?.confirmed == false) sync() }

    fun signIn(email: String, password: String) = cloud { b ->
        val a = withContext(io) { b.signIn(email, password) }
        saveProfile(profile.copy(settingsAt = 0))  // the settings stored in the account win over this device's
        begin(b, a)
    }

    private suspend fun begin(b: Backend, a: Account) {
        val owner = accountPrefs.getString("owner", null)
        if (owner != null && owner != a.uid) wipe()  // never mix two people's learning data
        storeAccount(a)
        accountPrefs.edit { putString("cursor", "") }
        changed = games.keys
        ready = true
        prefs.edit { putString("level", profile.level.name) }
        syncNow(b)
    }

    /** What the learner is reporting, while the form is open. */
    var reporting by mutableStateOf<String?>(null); private set
    fun openReport(about: String) { reporting = about }
    fun closeReport() { reporting = null }
    fun reportTitle(about: String): String {
        val name = about.substringAfter(": ")
        return when (about.substringBefore(": ")) {
            "grammar" -> (grammarItems + familyItems + dialectItems).firstOrNull { it.key == name }?.answered ?: name
            "nickname" -> name.substringBeforeLast(" (")
            "text" -> name.substringAfter(" ")
            else -> name.removeSuffix(" (news)")
        }
    }

    fun report(about: String, reason: ReportReason, note: String, done: (CloudError?) -> Unit) {
        val b = backend ?: return
        val r = Report(about, reason, note, "${BuildConfig.VERSION_NAME} ${profile.app} $language ${profile.level}")
        viewModelScope.launch { done(try { withContext(io) { b.report(r) }; null } catch (e: CancellationException) { throw e } catch (e: Exception) { errorOf(e) }) }
    }

    fun sendPasswordReset(email: String, done: () -> Unit) = cloud { b ->
        withContext(io) { b.sendPasswordReset(email, mailLanguage) }
        done()
    }

    /** Uploads everything first; without a connection the learner stays signed in and loses nothing. */
    fun signOut() = cloud { b -> syncNow(b); storeAccount(null); wipe() }

    fun deleteAccount(password: String) = cloud { b ->
        val a = account ?: return@cloud
        withContext(io) { b.deleteAccount(a, password, Stats.allWeeks(System.currentTimeMillis())) }
        storeAccount(null); wipe()
    }

    private fun wipe() {
        bigJob?.cancel()
        game = null; card = null; games = emptyMap()
        gameDir.listFiles().orEmpty().forEach { it.delete() }
        saveProfile(Profile(profile.app, profile.language, profile.level))
        accountPrefs.edit { clear() }
    }

    private companion object {
        const val RANKING_AGE = 5 * 60_000L

        fun defaultBackend(): Backend? =
            if (BuildConfig.FIREBASE_API_KEY.isEmpty() || BuildConfig.FIREBASE_PROJECT.isEmpty()) null
            else Cloud(BuildConfig.FIREBASE_API_KEY, BuildConfig.FIREBASE_PROJECT)
    }
}

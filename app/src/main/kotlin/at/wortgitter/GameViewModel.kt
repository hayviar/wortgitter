package at.wortgitter

import android.app.Application
import android.content.Context
import androidx.compose.runtime.*
import androidx.core.content.edit
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import at.wortgitter.core.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate

typealias Cell = Pair<Int, Int>

/** One entry of today's grid with the learner's help so far. */
data class Slot(val place: Placement, val word: Word, val stage: ClueStage, val hints: Int = 0, val revealed: Boolean = false, val solved: Boolean = false)

class GameViewModel(app: Application) : AndroidViewModel(app) {
    private val prefs = app.getSharedPreferences("wortgitter", Context.MODE_PRIVATE)
    private fun asset(name: String) = getApplication<Application>().assets.open(name).bufferedReader().use { it.readText() }

    var ready by mutableStateOf(prefs.contains("level")); private set
    var language by mutableStateOf(ClueLanguage.valueOf(prefs.getString("language", "EN")!!)); private set
    var level by mutableStateOf(Level.valueOf(prefs.getString("level", "A1")!!)); private set
    var progress by mutableStateOf(Scheduler.decode(prefs.getString("progress", "")!!)); private set
    var streak by mutableIntStateOf(prefs.getInt("streak", 0)); private set
    var feedDate by mutableStateOf<String?>(null); private set

    private val bundled = WordFile.parse(asset("words.txt"))
    /** Trend words the learner has met; kept because tomorrow's feed no longer contains them. */
    private var kept = WordFile.parseLenient(prefs.getString("kept", "")!!)
    private var trending = emptyList<Word>()

    var grid by mutableStateOf<Grid?>(null); private set
    var slots by mutableStateOf<List<Slot>>(emptyList()); private set
    var letters by mutableStateOf<Map<Cell, Char>>(emptyMap()); private set
    var selected by mutableIntStateOf(0); private set
    var cursor by mutableStateOf(0 to 0); private set
    /** The word whose card is shown. */
    var card by mutableStateOf<Word?>(null); private set
    var quiz by mutableStateOf(false); private set
    private var day = 0L

    init {
        useFeed(prefs.getString("feed", null) ?: runCatching { asset("trends.txt") }.getOrDefault(""))
        if (ready) openToday()
        if (BuildConfig.TREND_FEED_URL.startsWith("https://")) viewModelScope.launch {
            val text = withContext(Dispatchers.IO) { runCatching { download(BuildConfig.TREND_FEED_URL) }.getOrNull() }
            if (text != null && WordFile.parseLenient(text).isNotEmpty()) {
                prefs.edit { putString("feed", text) }
                useFeed(text)
                if (ready && letters.isEmpty() && slots.none { it.hints > 0 || it.solved }) newGrid()
            }
        }
    }

    val lexicon: List<Word> get() = (bundled + kept).distinctBy { it.answer }
    val finished: Boolean get() = slots.isNotEmpty() && slots.all { it.solved }
    val today: Long get() = LocalDate.now().toEpochDay()

    private fun useFeed(text: String) {
        trending = WordFile.parseLenient(text)
        feedDate = text.lineSequence().firstOrNull()?.takeIf { it.startsWith("# ") && trending.isNotEmpty() }?.drop(2)
    }

    private fun download(url: String): String {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 10_000; c.readTimeout = 10_000
        return try { c.inputStream.bufferedReader().use { it.readText() } } finally { c.disconnect() }
    }

    fun configure(lang: ClueLanguage, lvl: Level) {
        val levelChanged = !ready || lvl != level
        language = lang; level = lvl; ready = true
        prefs.edit { putString("language", lang.name); putString("level", lvl.name) }
        if (levelChanged) newGrid()
    }

    /** Called when the app comes to the front, so a new day brings a new grid. */
    fun openToday() {
        if (!ready || (day == today && grid != null)) return
        if (prefs.getLong("planDay", -1) != today || !restore()) newGrid()
    }

    fun newGrid() {
        day = today
        val words = DailyPlanner.pick(lexicon, trending, progress, level, day)
        kept = (kept + words.filter { it.trendTopic != null }).associateBy { it.answer }.values.toList()
        letters = emptyMap()
        show(words, day + prefs.getInt("round", 0))
        prefs.edit {
            putString("kept", kept.joinToString("\n", transform = WordFile::encode))
            putInt("round", prefs.getInt("round", 0) + 1)
            putString("planWords", words.joinToString("\n", transform = WordFile::encode))
            putLong("planSeed", day + prefs.getInt("round", 0))
            putString("planStages", slots.joinToString(",") { it.stage.name })
        }
        save()
    }

    private fun show(words: List<Word>, seed: Long) {
        val g = GridGenerator.generate(words.map { it.answer }, seed)
        slots = g.placements.map { p -> words.first { it.answer == p.word }.let { Slot(p, it, Clues.stage(progress[it.text])) } }
        grid = g
        select(0)
    }

    private fun save() = prefs.edit {
        putLong("planDay", day)
        putString("letters", letters.entries.joinToString(";") { (c, l) -> "${c.first},${c.second},$l" })
        putString("slots", slots.joinToString(";") { "${it.hints},${it.revealed},${it.solved}" })
        putString("progress", Scheduler.encode(progress))
        putInt("streak", streak)
    }

    private fun restore(): Boolean = runCatching {
        show(WordFile.parse(prefs.getString("planWords", "")!!), prefs.getLong("planSeed", 0))
        val stages = prefs.getString("planStages", "")!!.split(",")
        val saved = prefs.getString("slots", "")!!.split(";").map { it.split(",") }
        check(saved.size == slots.size && stages.size == slots.size)
        slots = slots.mapIndexed { i, s ->
            s.copy(stage = ClueStage.valueOf(stages[i]), hints = saved[i][0].toInt(), revealed = saved[i][1].toBoolean(), solved = saved[i][2].toBoolean())
        }
        letters = prefs.getString("letters", "")!!.split(";").filter { it.isNotEmpty() }
            .associate { it.split(",").let { (r, c, l) -> (r.toInt() to c.toInt()) to l[0] } }
        day = today
        select(slots.indexOfFirst { !it.solved }.coerceAtLeast(0))
    }.isSuccess

    fun select(index: Int) {
        selected = index
        val cells = slots[index].place.cells()
        cursor = cells.firstOrNull { it !in letters } ?: cells[0]
    }

    /** Tapping the current cell again switches between across and down. */
    fun tap(cell: Cell) {
        val here = slots.indices.filter { cell in slots[it].place.cells() }
        if (here.isEmpty()) return
        selected = when {
            cell == cursor -> here.firstOrNull { it != selected } ?: selected
            selected in here -> selected
            else -> here[0]
        }
        cursor = cell
    }

    fun step(by: Int) = select((selected + by).mod(slots.size))

    private fun locked(cell: Cell) = slots.any { it.solved && cell in it.place.cells() }

    fun type(ch: Char) {
        if (slots[selected].solved) return
        if (!locked(cursor)) letters = letters + (cursor to ch)
        val cells = slots[selected].place.cells()
        val at = cells.indexOf(cursor)
        cursor = cells.drop(at + 1).firstOrNull { !locked(it) } ?: cursor
        checkSolved()
    }

    fun erase() {
        if (slots[selected].solved) return
        if (cursor !in letters || locked(cursor)) {
            val cells = slots[selected].place.cells()
            cursor = cells.take(cells.indexOf(cursor)).lastOrNull { !locked(it) } ?: cursor
        }
        if (!locked(cursor)) letters = letters - cursor
        save()
    }

    fun ladder(s: Slot) = Clues.ladder(s.word, s.stage)

    fun hint() {
        val s = slots[selected]
        if (s.solved || s.hints >= ladder(s).size) return
        slots = slots.mapIndexed { i, o -> if (i == selected) o.copy(hints = o.hints + 1) else o }
        save()
    }

    fun reveal() {
        val s = slots[selected]
        if (s.solved) return
        slots = slots.mapIndexed { i, o -> if (i == selected) o.copy(revealed = true) else o }
        letters = letters + s.place.cells().zip(s.place.word.toList())
        checkSolved()
    }

    /** A filled word with at least one wrong letter. */
    fun isWrong(s: Slot): Boolean {
        val typed = s.place.cells().map { letters[it] }
        return null !in typed && typed.joinToString("") != s.place.word
    }

    private fun checkSolved() {
        val newly = slots.indices.filter { i ->
            !slots[i].solved && slots[i].place.cells().map { letters[it] ?: ' ' }.joinToString("") == slots[i].place.word
        }
        if (newly.isNotEmpty()) {
            newly.forEach { i ->
                val s = slots[i]
                progress = progress + (s.word.text to Scheduler.review(progress[s.word.text], s.hints, s.revealed, today))
            }
            slots = slots.mapIndexed { i, o -> if (i in newly) o.copy(solved = true) else o }
            card = slots[if (selected in newly) selected else newly[0]].word
            quiz = card?.article != null
            if (finished) countStreak()
        }
        save()
    }

    /** Missing a single day does not break the streak. */
    private fun countStreak() {
        val last = prefs.getLong("lastDone", -100)
        if (last == today) return
        streak = if (today - last <= 2) streak + 1 else 1
        prefs.edit { putLong("lastDone", today) }
    }

    /** Returns whether the article was right. A wrong one brings the word back tomorrow. */
    fun answerArticle(article: String): Boolean {
        val w = card ?: return false
        quiz = false
        val right = article == w.article
        if (!right) progress[w.text]?.let {
            progress = progress + (w.text to it.copy(box = (it.box - 1).coerceAtLeast(0), dueDay = today + 1))
            save()
        }
        return right
    }

    fun openCard(w: Word) { card = w; quiz = false }

    fun closeCard() {
        card = null; quiz = false
        if (slots.isNotEmpty() && slots[selected].solved) slots.indexOfFirst { !it.solved }.takeIf { it >= 0 }?.let(::select)
    }
}

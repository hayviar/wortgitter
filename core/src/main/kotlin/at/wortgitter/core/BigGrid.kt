package at.wortgitter.core

import kotlin.random.Random

/**
 * The large black-and-white puzzle. Words lie in every second row and column, so about every second letter belongs to two
 * words, and the pattern looks the same upside down. Completely filled grids would need far more words than learners know.
 */
object BigGrid {
    val FROM = Level.A2
    const val COLS = 11
    fun rows(level: Level) = if (level == Level.B1) 13 else 11
    /** Words offered to [ofList]; it places about a dozen of them. */
    const val LIST_CHOICE = 40
    private const val LIST_ROWS = 14
    private const val MIN_WORD = 3
    private const val MAX_WORD = 10

    /**
     * [wanted] holds the usable answers. Higher values are placed more often. Returns null if the words cannot fill any
     * pattern. The effort is limited by steps, not time, so a [seed] always gives the same grid.
     */
    fun generate(wanted: Map<String, Int>, rows: Int, seed: Long, patterns: Int = 300, choices: Int = 30): Grid? {
        val rnd = Random(seed)
        val byLength = wanted.keys.filter { it.length in MIN_WORD..MAX_WORD }.groupBy { it.length }
        val found = mutableListOf<List<Placement>>()
        for (i in 0 until patterns) {
            val white = pattern(rows, rnd) ?: continue
            fill(slots(white, rows), byLength, wanted, rnd)?.let { found += it }
            if (found.size == choices) break
        }
        // Full patterns with many wanted words win. The few three-letter words would otherwise be in every puzzle.
        return found.maxByOrNull { g ->
            g.flatMap { it.cells() }.toSet().size + g.sumOf { 2 * wanted.getValue(it.word) - (if (it.word.length == MIN_WORD) 5 else 0) }
        }?.let(GridGenerator::normalise)
    }

    /**
     * A big puzzle of one topic or word list. Only a fifth of the words in a strict pattern would come from a short list,
     * so this one has a freer layout with more black cells, and every word is from the list.
     */
    fun ofList(answers: List<String>, seed: Long): Grid = GridGenerator.generate(answers, seed, maxSize = COLS, attempts = 80, maxRows = LIST_ROWS)

    /** All ways to blacken cells of one line. Only cells in [free] may change; single white cells are fine where [crossed]. */
    private fun lines(base: BooleanArray, free: List<Int>, crossed: (Int) -> Boolean): List<BooleanArray> =
        (0 until (1 shl free.size)).mapNotNull { bits ->
            val line = base.copyOf()
            free.forEachIndexed { i, at -> if (bits shr i and 1 == 1) line[at] = false }
            line.takeIf { runs(it).all { r -> r.count() in MIN_WORD..MAX_WORD || r.count() == 1 && crossed(r.first) } }
        }

    private fun runs(line: BooleanArray): List<IntRange> {
        val out = mutableListOf<IntRange>(); var start = -1
        for (i in 0..line.size) {
            val white = i < line.size && line[i]
            if (white && start < 0) start = i
            if (!white && start >= 0) { out += start until i; start = -1 }
        }
        return out
    }

    /** Few black cells are preferred, because they mean longer words and more crossings. */
    private fun choose(lines: List<BooleanArray>, rnd: Random): BooleanArray? =
        lines.takeIf { it.isNotEmpty() }?.let { all -> List(3) { all.random(rnd) }.maxBy { l -> l.count { it } } }

    private val rowLines = lines(BooleanArray(COLS) { true }, (0 until COLS).toList()) { it % 2 == 0 }

    internal fun pattern(rows: Int, rnd: Random): Array<BooleanArray>? {
        val w = Array(rows) { r -> BooleanArray(COLS) { c -> r % 2 == 0 || c % 2 == 0 } }
        for (r in 0..rows / 2 step 2) {
            val own = r == rows - 1 - r
            val line = choose(if (own) rowLines.filter { l -> l.indices.all { l[it] == l[COLS - 1 - it] } } else rowLines, rnd) ?: return null
            w[r] = line.copyOf(); w[rows - 1 - r] = line.reversedArray()
        }
        fun inRowWord(r: Int, c: Int) = (c > 0 && w[r][c - 1]) || (c < COLS - 1 && w[r][c + 1])
        for (c in 0 until COLS / 2 step 2) {
            val options = lines(BooleanArray(rows) { w[it][c] }, (1 until rows step 2).toList()) { r -> r % 2 == 0 && inRowWord(r, c) }
            val line = choose(options, rnd) ?: return null
            for (r in 0 until rows) { w[r][c] = line[r]; w[rows - 1 - r][COLS - 1 - c] = line[r] }
        }
        // Single cells of a row need a word going down through them, and everything must hang together.
        for (r in 0 until rows step 2) for (c in 0 until COLS)
            if (w[r][c] && !inRowWord(r, c) && !((r > 0 && w[r - 1][c]) || (r < rows - 1 && w[r + 1][c]))) return null
        return w.takeIf(::connected)
    }

    private fun connected(w: Array<BooleanArray>): Boolean {
        val white = w.indices.flatMap { r -> w[r].indices.filter { w[r][it] }.map { r to it } }.toSet()
        val seen = mutableSetOf(white.first()); val todo = ArrayDeque(seen)
        while (todo.isNotEmpty()) {
            val (r, c) = todo.removeFirst()
            listOf(r + 1 to c, r - 1 to c, r to c + 1, r to c - 1).filter { it in white && seen.add(it) }.forEach(todo::add)
        }
        return seen.size == white.size
    }

    private class Slot(val row: Int, val col: Int, val across: Boolean, val cells: IntArray)

    private fun slots(w: Array<BooleanArray>, rows: Int): List<Slot> =
        (0 until rows).flatMap { r -> runs(w[r]).filter { it.count() > 1 }.map { run -> Slot(r, run.first, true, run.map { r * COLS + it }.toIntArray()) } } +
            (0 until COLS).flatMap { c ->
                runs(BooleanArray(rows) { w[it][c] }).filter { it.count() > 1 }.map { run -> Slot(run.first, c, false, run.map { it * COLS + c }.toIntArray()) }
            }

    /** Always fills the place with the fewest possible words next, and gives up on a pattern after [MAX_STEPS] tries. */
    private fun fill(slots: List<Slot>, byLength: Map<Int, List<String>>, wanted: Map<String, Int>, rnd: Random): List<Placement>? {
        val board = CharArray(slots.maxOf { it.cells.last() } + 1)
        val used = HashSet<String>(); val out = arrayOfNulls<String>(slots.size)
        val order = wanted.mapValues { it.value + rnd.nextDouble() }
        var steps = 0
        fun fits(s: Slot) = byLength[s.cells.size].orEmpty().filter { w ->
            w !in used && s.cells.indices.all { board[s.cells[it]] == EMPTY || board[s.cells[it]] == w[it] }
        }
        fun go(): Boolean {
            val open = slots.indices.filter { out[it] == null }
            if (open.isEmpty()) return true
            val (at, words) = open.map { it to fits(slots[it]) }.minBy { it.second.size }
            val cells = slots[at].cells
            for (w in words.sortedByDescending(order::getValue)) {
                if (++steps > MAX_STEPS) return false
                val before = CharArray(cells.size) { board[cells[it]] }
                cells.forEachIndexed { i, c -> board[c] = w[i] }
                used += w; out[at] = w
                if (go()) return true
                used -= w; out[at] = null
                cells.forEachIndexed { i, c -> board[c] = before[i] }
            }
            return false
        }
        return if (go()) slots.mapIndexed { i, s -> Placement(out[i]!!, s.row, s.col, s.across) } else null
    }

    private const val EMPTY = '\u0000'
    private const val MAX_STEPS = 300
}

package at.wortgitter.core

import kotlin.random.Random

/**
 * The large black-and-white puzzle. Words may lie side by side wherever all letters next to each other form words.
 * A layout is filled up, then small parts are emptied and filled again, and changes that leave fewer black cells are kept.
 * Completely filled grids would need far more words than learners know; nearly a third of the cells stays black.
 */
object BigGrid {
    val FROM = Level.A2
    const val COLS = 11
    fun rows(level: Level) = if (level == Level.B1) 13 else 11
    /** Words offered to [ofList]. */
    const val LIST_CHOICE = 60
    /** Fewer words are no big puzzle. */
    private const val MIN_WORDS = 9

    /**
     * [wanted] holds the usable answers. Higher values are placed more often. Returns null if too few words fit. The effort
     * is limited by [turns], not time, so a [seed] always gives the same grid.
     */
    fun generate(wanted: Map<String, Int>, rows: Int, seed: Long, turns: Int = 1000): Grid? {
        val usable = wanted.filterKeys { it.length in Builder.MIN_WORD..maxOf(rows, COLS) }
        return if (usable.size < MIN_WORDS) null else Builder(rows, COLS, usable, Random(seed)).run(turns).takeIf { it.placements.size >= MIN_WORDS }
    }

    /** A big puzzle of one topic or word list. Other words ([fill]) only close the gaps between its words. */
    fun ofList(answers: List<String>, fill: Collection<String>, rows: Int, seed: Long): Grid? =
        generate(fill.associateWith { 0 } + answers.associateWith { LIST_WORD }, rows, seed)

    const val LIST_WORD = 30
}

private class Builder(private val rows: Int, private val cols: Int, value: Map<String, Int>, private val rnd: Random) {
    private val board = CharArray(rows * cols)
    private val code = IntArray(rows * cols)  // number of the letter on the board
    private val all = value.keys.filter { it.length in MIN_WORD..maxOf(rows, cols) }.toTypedArray()
    private val ids = all.withIndex().associate { it.value to it.index }
    private val worth = IntArray(all.size) { value.getValue(all[it]) }
    class Put(val word: Int, val start: Int, val step: Int)
    private var placed = ArrayList<Put>()
    private val used = BooleanArray(all.size)
    private val longest = all.maxOf { it.length }

    private fun lineLen(step: Int) = if (step == 1) cols else rows
    private fun at(cell: Int, step: Int) = if (step == 1) cell % cols else cell / cols

    /** Results of [side] on the present board, plus 3; 0 is unknown. */
    private val letters = all.flatMap { it.toList() }.distinct().withIndex().associate { it.value to it.index }
    private val spelled = Array(all.size) { i -> IntArray(all[i].length) { letters.getValue(all[i][it]) } }
    private val sidesOf = IntArray(rows * cols * 2 * letters.size)
    /** The words of each length that have a certain letter at a certain place. */
    private val index = Array(longest + 1) { len -> Array(len) { i -> Array(letters.size) { l -> all.indices.filter { all[it].length == len && spelled[it][i] == l }.toIntArray() } } }
    private val byLength = Array(longest + 1) { len -> all.indices.filter { all[it].length == len }.toIntArray() }

    private fun sideOf(cell: Int, word: Int, i: Int, step: Int): Int {
        val k = ((cell * 2 + if (step == 1) 0 else 1) * letters.size) + spelled[word][i]
        if (sidesOf[k] == 0) sidesOf[k] = side(cell, all[word][i], step) + 3
        return sidesOf[k] - 3
    }

    /** Word completed at right angles by a letter in an empty cell: -1 none, -2 not a word. */
    private fun side(cell: Int, ch: Char, step: Int): Int {
        var a = cell; var b = cell
        while (at(a, step) > 0 && board[a - step] != E) a -= step
        while (at(b, step) < lineLen(step) - 1 && board[b + step] != E) b += step
        if (a == b) return -1
        val sb = StringBuilder(); var c = a
        while (c <= b) { sb.append(if (c == cell) ch else board[c]); c += step }
        val id = ids[sb.toString()] ?: return -2
        return if (used[id]) -2 else id
    }

    /** A word that can be placed, with the words that it completes at right angles. */
    private inner class Option(val put: Put, val gain: Double, val sides: List<Put>)

    /** Part of the board where new words are looked for: everything else was full before the last words went. */
    private var top = 0; private var bottom = rows - 1; private var left = 0; private var right = cols - 1

    /** The most useful word that fits somewhere. [first]: the board is empty, so it need not cross another word. */
    private fun best(first: Boolean): Option? {
        var best: Option? = null
        sidesOf.fill(0)
        for (step in intArrayOf(1, cols)) {
            val n = lineLen(step)
            for (line in 0 until (if (step == 1) rows else cols)) {
                val base = if (step == 1) line * cols else line
                if (if (step == 1) line !in top..bottom else line !in left..right) continue
                val from = if (step == 1) left else top; val to = if (step == 1) right else bottom
                for (s in 0..minOf(n - MIN_WORD, to)) {
                    if (s > 0 && board[base + (s - 1) * step] != E) continue
                    for (len in maxOf(MIN_WORD, from - s + 1)..minOf(n - s, longest)) {
                        if (s + len < n && board[base + (s + len) * step] != E) continue
                        var fixed = -1; var free = 0; var list = NONE
                        for (i in 0 until len) if (board[base + (s + i) * step] == E) free++ else {
                            val fits = index[len][i][code[base + (s + i) * step]]
                            if (fixed < 0 || fits.size < list.size) list = fits  // the letter with the fewest words
                            fixed = i
                        }
                        if (free == 0 || (fixed < 0 && !first)) continue
                        if (fixed < 0) list = byLength[len]
                        words@ for (id in list) {
                            if (used[id]) continue
                            val w = all[id]
                            for (i in 0 until len) { val b = board[base + (s + i) * step]; if (b != E && b != w[i]) continue@words }
                            val other = if (step == 1) cols else 1
                            var g = free * CELL + worth[id] * VALUE + (len - free) * 4 + rnd.nextDouble() * NOISE
                            var sides: MutableList<Put>? = null
                            for (i in 0 until len) {
                                val c = base + (s + i) * step
                                if (board[c] != E) continue
                                val x = sideOf(c, id, i, other)
                                if (x == -2 || x == id) continue@words
                                if (x >= 0) {
                                    if (sides == null) sides = mutableListOf()
                                    if (sides.any { it.word == x }) continue@words
                                    var a = c; while (at(a, other) > 0 && board[a - other] != E) a -= other
                                    sides += Put(x, a, other); g += 15 + worth[x] * VALUE
                                }
                            }
                            if (best == null || g > best.gain) best = Option(Put(id, base + s * step, step), g, sides.orEmpty())
                        }
                    }
                }
            }
        }
        return best
    }

    /** A longer word takes the place of a shorter one in the same line, such as Dienstag of Dienst. */
    private fun set(p: Put) {
        val w = all[p.word]
        placed.removeAll { q -> (q.step == p.step && q.start in p.start until p.start + w.length * p.step && (q.start - p.start) % p.step == 0).also { if (it) used[q.word] = false } }
        for (i in w.indices) { board[p.start + i * p.step] = w[i]; code[p.start + i * p.step] = spelled[p.word][i] }
        used[p.word] = true; placed.add(p)
    }
    private fun fill() { while (true) { val o = best(placed.isEmpty()) ?: return; set(o.put); o.sides.forEach(::set) } }
    private fun load(l: List<Put>) { board.fill(E); used.fill(false); placed = ArrayList(); l.forEach(::set) }

    /** What is left when some words go: a connected part in which every run of letters is still a placed word. */
    private fun keep(l: List<Put>): List<Put> {
        var rest = l
        while (true) {
            load(rest)
            if (rest.isEmpty()) return rest
            val across = BooleanArray(board.size); val down = BooleanArray(board.size)
            for (p in rest) (if (p.step == 1) across else down)[p.start] = true
            // runs that belong to no word: drop one of the words in it
            var bad = -1
            loop@ for (step in intArrayOf(1, cols)) for (c in board.indices) {
                if (board[c] == E || (at(c, step) > 0 && board[c - step] != E) || at(c, step) == lineLen(step) - 1 || board[c + step] == E) continue
                if (!(if (step == 1) across else down)[c]) { bad = c; break@loop }
            }
            if (bad >= 0) { rest = rest.filter { p -> all[p.word].indices.none { p.start + it * p.step == bad } }; continue }
            // Crossing words are connected; the largest connected part stays.
            val group = IntArray(rest.size) { it }
            fun root(i: Int): Int { var x = i; while (group[x] != x) x = group[x]; return x }
            val owner = IntArray(board.size) { -1 }
            rest.forEachIndexed { i, p -> for (k in all[p.word].indices) { val c = p.start + k * p.step; if (owner[c] < 0) owner[c] = i else group[root(i)] = root(owner[c]) } }
            val largest = rest.indices.groupBy(::root).values.maxBy { it.size }
            if (largest.size == rest.size) return rest
            rest = largest.map(rest::get)
        }
    }

    private fun score() = board.count { it != E } * CELL + placed.sumOf { worth[it.word] * VALUE }

    fun run(turns: Int): Grid {
        fill()
        var now = placed.toList(); var nowScore = score(); var finest = now; var finestScore = nowScore
        for (t in 0 until turns) {
            val h = 3 + rnd.nextInt(4); val w = 3 + rnd.nextInt(4); val r0 = rnd.nextInt(rows - h + 1); val c0 = rnd.nextInt(cols - w + 1)
            val rest = keep(now.filter { p ->
                val inside = all[p.word].indices.count { val c = p.start + it * p.step; c / cols in r0 until r0 + h && c % cols in c0 until c0 + w }
                inside * 2 <= all[p.word].length
            })
            val gone = now.filter { it !in rest }
            if (gone.isEmpty()) { top = 0; bottom = rows - 1; left = 0; right = cols - 1 } else {
                val ends = gone.map { it.start + (all[it.word].length - 1) * it.step }
                top = maxOf(0, gone.minOf { it.start / cols } - 1); bottom = minOf(rows - 1, ends.maxOf { it / cols } + 1)
                left = maxOf(0, gone.minOf { it.start % cols } - 1); right = minOf(cols - 1, ends.maxOf { it % cols } + 1)
            }
            fill()
            // At first a slightly worse layout is accepted too, to get out of dead ends.
            val s = score()
            if (s >= nowScore - HEAT * (1 - t.toDouble() / turns) * rnd.nextDouble()) { now = placed.toList(); nowScore = s }
            if (s > finestScore) { finest = placed.toList(); finestScore = s }
        }
        return GridGenerator.normalise(finest.map { Placement(all[it.word], it.start / cols, it.start % cols, it.step == 1) })
    }

    companion object {
        const val MIN_WORD = 2
        private const val E = '\u0000'
        private val NONE = IntArray(0)
        private const val CELL = 10.0
        private const val VALUE = 1.0
        private const val NOISE = 30.0
        private const val HEAT = 14.0
    }
}

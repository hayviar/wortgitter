package at.wortgitter.core

import kotlin.random.Random

data class Placement(val word: String, val row: Int, val col: Int, val across: Boolean, val number: Int = 0) {
    fun cells(): List<Pair<Int, Int>> =
        word.indices.map { if (across) row to col + it else row + it to col }
}

data class Grid(val rows: Int, val cols: Int, val placements: List<Placement>) {
    val solution: Map<Pair<Int, Int>, Char> by lazy {
        placements.flatMap { p -> p.cells().mapIndexed { i, c -> c to p.word[i] } }.toMap()
    }
    val crossings: Int get() = placements.sumOf { it.word.length } - solution.size
}

object GridGenerator {
    /** Tries many random layouts and keeps the one with most words, then most crossings, then least area. */
    /** Grids are wider than high, because clue and keyboard leave little height on a phone. 9 x 11 holds as many words as 10 x 10. */
    const val MAX_ROWS = 9
    const val MAX_COLS = 11

    fun generate(answers: List<String>, seed: Long, maxSize: Int = MAX_COLS, attempts: Int = 300, maxRows: Int = MAX_ROWS): Grid {
        val words = answers.distinct().filter { it.length in 2..maxSize }
        require(words.isNotEmpty()) { "No usable words" }
        val rnd = Random(seed)
        return (0 until attempts)
            .map { attempt(words, rnd, maxSize, maxRows) }
            .maxWith(compareBy({ it.placements.size }, { it.crossings }, { -it.rows * it.cols }))
    }

    private fun attempt(words: List<String>, rnd: Random, max: Int, maxRows: Int): Grid {
        val order = words.shuffled(rnd).map { it to it.length + rnd.nextInt(4) }.sortedByDescending { it.second }.map { it.first }
        val board = HashMap<Pair<Int, Int>, Char>()
        val placed = mutableListOf<Placement>()
        fun put(p: Placement) {
            p.cells().forEachIndexed { i, c -> board[c] = p.word[i] }
            placed += p
        }
        put(Placement(order[0], 0, 0, order[0].length > maxRows || rnd.nextBoolean()))
        var pending = order.drop(1)
        while (true) {
            val left = mutableListOf<String>()
            for (w in pending) {
                val best = candidates(w, board, placed, max, maxRows).maxByOrNull { (_, score) -> score * 10 + rnd.nextInt(8) }
                if (best == null) left += w else put(best.first)
            }
            if (left.isEmpty() || left.size == pending.size) break
            pending = left
        }
        return normalise(placed)
    }

    private fun candidates(w: String, board: Map<Pair<Int, Int>, Char>, placed: List<Placement>, max: Int, maxRows: Int): List<Pair<Placement, Int>> {
        val out = LinkedHashMap<Placement, Int>()
        val r0 = board.keys.minOf { it.first }; val r1 = board.keys.maxOf { it.first }
        val c0 = board.keys.minOf { it.second }; val c1 = board.keys.maxOf { it.second }
        for ((cell, ch) in board) for (i in w.indices) if (w[i] == ch) for (across in listOf(true, false)) {
            val p = if (across) Placement(w, cell.first, cell.second - i, true)
            else Placement(w, cell.first - i, cell.second, false)
            if (p in out) continue
            val (er, ec) = p.cells().last()
            if (maxOf(r1, er) - minOf(r0, p.row) >= maxRows || maxOf(c1, ec) - minOf(c0, p.col) >= max) continue
            // APFEL must not hide inside ERDAPFEL.
            if (placed.any { it.across == across && it.cells().any(p.cells()::contains) }) continue
            fits(p, board)?.let { out[p] = it }
        }
        return out.toList()
    }

    /** Number of crossings, or null if the word would touch or overlap another one illegally. */
    private fun fits(p: Placement, board: Map<Pair<Int, Int>, Char>): Int? {
        val dr = if (p.across) 0 else 1
        val dc = 1 - dr
        val cells = p.cells()
        val (er, ec) = cells.last()
        if ((p.row - dr to p.col - dc) in board || (er + dr to ec + dc) in board) return null
        var crossings = 0
        cells.forEachIndexed { i, (r, c) ->
            val existing = board[r to c]
            when {
                existing == null ->
                    if ((r + dc to c + dr) in board || (r - dc to c - dr) in board) return null
                existing != p.word[i] -> return null
                else -> crossings++
            }
        }
        return crossings.takeIf { it in 1 until p.word.length }
    }

    internal fun normalise(placed: List<Placement>): Grid {
        val r0 = placed.minOf { it.row }; val c0 = placed.minOf { it.col }
        val moved = placed.map { it.copy(row = it.row - r0, col = it.col - c0) }
        val numbers = moved.map { it.row to it.col }.distinct()
            .sortedWith(compareBy({ it.first }, { it.second }))
            .withIndex().associate { it.value to it.index + 1 }
        val cells = moved.flatMap { it.cells() }
        return Grid(
            cells.maxOf { it.first } + 1, cells.maxOf { it.second } + 1,
            moved.map { it.copy(number = numbers.getValue(it.row to it.col)) }
                .sortedWith(compareBy({ !it.across }, { it.number })),
        )
    }
}

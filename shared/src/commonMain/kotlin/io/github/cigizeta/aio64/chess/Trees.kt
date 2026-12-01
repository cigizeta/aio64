package io.github.cigizeta.aio64.chess

/** The open trees (at most [MAX]) and which one is on the board. There is
 * always at least one. */
class Trees(initial: GameTree = GameTree()) {
    private val _list = mutableListOf(initial)
    val list: List<GameTree> get() = _list

    var currentIndex: Int = 0
        private set

    val current: GameTree get() = _list[currentIndex]

    sealed interface OpenResult {
        data class Opened(val index: Int) : OpenResult
        /** The same played game was already open; it became current. */
        data class AlreadyOpen(val index: Int) : OpenResult
        data object Full : OpenResult
    }

    /** Opens [tree] as the current one, unless its played game is already
     * open (that one becomes current) or [MAX] trees are open. */
    fun open(tree: GameTree): OpenResult {
        tree.ref?.let { ref ->
            val existing = _list.indexOfFirst { it.ref == ref }
            if (existing >= 0) {
                currentIndex = existing
                return OpenResult.AlreadyOpen(existing)
            }
        }
        if (_list.size >= MAX) return OpenResult.Full
        _list += tree
        currentIndex = _list.lastIndex
        return OpenResult.Opened(currentIndex)
    }

    fun select(index: Int) {
        require(index in _list.indices)
        currentIndex = index
    }

    val canClose: Boolean get() = _list.size > 1

    /** Closes the tree at [index]; the last remaining tree cannot be closed. */
    fun close(index: Int) {
        require(index in _list.indices)
        if (!canClose) return
        _list.removeAt(index)
        if (currentIndex >= index && currentIndex > 0) currentIndex--
    }

    /** The names that closing the tree at [index] would change, as
     * (now, after) pairs in menu order: the later trees of its kind move
     * down by one. Empty when no name changes. */
    fun renamesOnClose(index: Int): List<Pair<String, String>> {
        if (!canClose) return emptyList()
        val after = of(_list.filterIndexed { i, _ -> i != index }, 0)
        return menuOrder().filter { it != index }.mapNotNull { i ->
            val now = label(i)
            val then = after.label(if (i > index) i - 1 else i)
            if (now != then) now to then else null
        }
    }

    fun indexOf(ref: GameRef): Int = _list.indexOfFirst { it.ref == ref }

    /** The open live tree of Lichess game [gameId], or -1. */
    fun liveIndex(gameId: String): Int = _list.indexOfFirst { it.live?.gameId == gameId }

    /** Puts [tree] in place of the tree at [index], current if that one was. */
    fun replace(index: Int, tree: GameTree) {
        require(index in _list.indices)
        _list[index] = tree
    }

    /**
     * The tree's name. A played game: "<white> (1850) vs <black> (1987), 1-0".
     * An analysis: "Analysis N" (from "+"), "FEN N" (pasted FEN), "PGN N"
     * (pasted PGN without player names) or "PGN: <white> vs <black>, 1-0".
     * N counts the trees of the same name in the order they were opened,
     * so the numbers always run from 1 without gaps: closing a tree
     * renumbers the later ones of its kind (the developer's choice over
     * fixed numbers with gaps). Pasted trees are marked at the front,
     * where a long name is never cut off: a name starting with PGN or FEN
     * has no protected main line.
     */
    fun label(index: Int): String {
        val tree = _list[index]
        tree.live?.let { live ->
            val opponent = tree.headers[if (live.myColor == Color.WHITE) "Black" else "White"] ?: "?"
            return "Lichess: vs $opponent"
        }
        if (tree.isPlayedGame) return players(tree)
        val prefix = numberedPrefix(tree) ?: return "PGN: ${players(tree)}"
        val n = _list.take(index + 1).count { !it.isPlayedGame && numberedPrefix(it) == prefix }
        return "$prefix $n"
    }

    /**
     * The trees' indexes in the order the tree menu lists them: Analysis,
     * then PGN, then FEN (each as opened, so by number), then live games
     * (as opened), then played games, the most recent first (ties as
     * opened). Only the menu is sorted; [list] keeps the order the trees
     * were opened in.
     */
    fun menuOrder(): List<Int> = _list.indices.sortedWith(
        compareBy<Int> { group(_list[it]) }
            .thenByDescending { if (_list[it].isPlayedGame && !_list[it].isLive) endedAt(_list[it]) else "" },
    )

    private fun group(tree: GameTree): Int = when {
        tree.isLive -> 3
        tree.isPlayedGame -> 4
        tree.origin == GameTree.Origin.NEW -> 0
        tree.origin == GameTree.Origin.PGN -> 1
        else -> 2
    }

    /** "2026.11.24 18:03:12": the game's end in UTC (EndDate, EndTime), for
     * sorting, as All Games lists games by their end. Trees saved before
     * the end was recorded, and games still in progress, have none: they
     * sort after the others. */
    private fun endedAt(tree: GameTree): String {
        val date = tree.headers["EndDate"] ?: return ""
        return date + " " + tree.headers["EndTime"].orEmpty()
    }

    /** The prefix of a numbered name, or null for a pasted PGN with both
     * player names (named after them instead). */
    private fun numberedPrefix(tree: GameTree): String? = when (tree.origin) {
        GameTree.Origin.NEW -> "Analysis"
        GameTree.Origin.FEN -> "FEN"
        GameTree.Origin.PGN -> if (hasPlayers(tree)) null else "PGN"
    }


    private fun hasPlayers(tree: GameTree): Boolean =
        listOf("White", "Black").all { tree.headers[it]?.takeIf { v -> v.isNotBlank() && v != "?" } != null }

    private fun players(tree: GameTree): String {
        val h = tree.headers
        fun side(name: String, elo: String) =
            (h[name] ?: "?") + (h[elo]?.takeIf { it.isNotBlank() && it != "?" }?.let { " ($it)" } ?: "")
        return "${side("White", "WhiteElo")} vs ${side("Black", "BlackElo")}, ${h["Result"] ?: "*"}"
    }

    companion object {
        /** Trees restored from a saved session (1 to [MAX] of them). */
        fun of(trees: List<GameTree>, current: Int): Trees {
            require(trees.isNotEmpty() && trees.size <= MAX)
            val result = Trees(trees.first())
            result._list.addAll(trees.drop(1))
            result.currentIndex = current.coerceIn(0, trees.lastIndex)
            return result
        }

        const val MAX = 10
        const val FULL_MESSAGE = "10 trees open: close one to open another."
    }
}

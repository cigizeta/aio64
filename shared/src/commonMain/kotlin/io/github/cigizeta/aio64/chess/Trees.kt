package io.github.cigizeta.aio64.chess

/**
 * The open trees (the user's "boards": at most [MAX], plus one live game)
 * and which one is on the board. There is always at least one. [list] is
 * kept in the menu's order (developer, 2026-12-01: one order, the one
 * shown): the live game, then Analysis, PGN, FEN (each as opened), then
 * played games, the most recently ended first (ties as opened). So "the
 * next board" is the next one in the menu.
 */
class Trees(initial: GameTree = GameTree()) {
    private val _list = mutableListOf(initial)
    val list: List<GameTree> get() = _list

    /** The menu's order; stable, so equal keys keep the order of opening. */
    private val order: Comparator<GameTree> = compareBy<GameTree> { group(it) }
        .thenByDescending { if (it.isPlayedGame && !it.isLive) endedAt(it) else "" }

    /** Puts [list] back in the menu's order (after a tree changed kind, a
     * live game ending), the current tree staying current. */
    fun regroup() {
        val cur = current
        _list.sortWith(order)
        currentIndex = _list.indexOfFirst { it === cur }
    }

    var currentIndex: Int = 0
        private set

    val current: GameTree get() = _list[currentIndex]

    sealed interface OpenResult {
        data class Opened(val index: Int) : OpenResult
        /** The same played game was already open; it became current. */
        data class AlreadyOpen(val index: Int) : OpenResult
        data object Full : OpenResult
    }

    /**
     * Opens [tree] as the current one, unless its played game is already
     * open (that one becomes current) or [MAX] trees are open. A live game
     * is never counted and is at most one (developer, 2026-12-01): it
     * takes the place of the live game already open, if any. Nothing is
     * lost: a live tree holds only what Lichess has.
     */
    fun open(tree: GameTree): OpenResult {
        tree.ref?.let { ref ->
            // A finished game's copy is not the playing board holding the
            // same game, ended (the phone's Analyse).
            val existing = _list.indexOfFirst { it.ref == ref && it.isLive == tree.isLive }
            if (existing >= 0) {
                currentIndex = existing
                return OpenResult.AlreadyOpen(existing)
            }
        }
        if (tree.isLive) {
            val live = _list.indexOfFirst { it.isLive }
            if (live >= 0) {
                _list[live] = tree
                currentIndex = live
                return OpenResult.Opened(live)
            }
        } else if (_list.count { !it.isLive } >= MAX) {
            return OpenResult.Full
        }
        // Into its place in the menu's order.
        _list += tree
        currentIndex = _list.lastIndex
        regroup()
        return OpenResult.Opened(currentIndex)
    }

    /**
     * The phone's boards, one of each kind ([Kind]): [tree] becomes current
     * in place of the board of its kind, whatever it held (a finished
     * game's work is discarded when another is opened, developer
     * 2026-12-22); the other kinds stay. A live tree replaces the live
     * game, as [open] does.
     */
    fun openAlone(tree: GameTree) {
        if (tree.isLive) {
            open(tree)
            return
        }
        val kind = kind(tree)
        _list.removeAll { kind(it) == kind }
        _list += tree
        currentIndex = _list.lastIndex
        regroup()
    }

    /** The phone's boards, for a session saved with more: one of each
     * kind, the current one where it is of that kind, else the first. */
    fun keepAlone() {
        val cur = current
        val kept = Kind.entries.mapNotNull { kind ->
            if (kind(cur) == kind) cur else _list.firstOrNull { kind(it) == kind }
        }
        _list.retainAll { it in kept }
        currentIndex = _list.indexOfFirst { it === cur }
    }

    /** The phone's Analysis board (an analysis, no game behind it), or -1. */
    val analysisIndex: Int get() = _list.indexOfFirst { kind(it) == Kind.ANALYSIS }

    /**
     * The phone's kinds of board: the live game, a watched game
     * (running or over), a finished game (from its list), and the Analysis
     * tab's board (new or pasted). Opening one never touches the others
     * (developer, 2026-12-22).
     */
    enum class Kind { LIVE, WATCHED, GAME, ANALYSIS }

    fun kind(tree: GameTree): Kind = when {
        // A calculation is the live game's, and never in the list.
        tree.isLive || tree.isCalculation -> Kind.LIVE
        tree.watched != null -> Kind.WATCHED
        tree.ref != null -> Kind.GAME
        else -> Kind.ANALYSIS
    }

    fun select(index: Int) {
        require(index in _list.indices)
        currentIndex = index
    }

    val canClose: Boolean get() = _list.size > 1

    /**
     * Closes the tree at [index]; the last remaining tree cannot be closed.
     * Closing the current tree makes the next one in the menu current, or
     * the one above when it was the last; any other stays current.
     */
    fun close(index: Int) {
        require(index in _list.indices)
        if (!canClose) return
        _list.removeAt(index)
        if (currentIndex > index) currentIndex--
        currentIndex = currentIndex.coerceAtMost(_list.lastIndex)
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

    /** Puts [tree] in place of the tree at [index], current if that one
     * was, then where its kind belongs in the menu. */
    fun replace(index: Int, tree: GameTree) {
        require(index in _list.indices)
        _list[index] = tree
        regroup()
    }

    /**
     * The tree's name. A played game: "<white> (1850) vs <black> (1987), 1-0".
     * An analysis: "Analysis N" (from "+"), "FEN N" (pasted FEN), "PGN N"
     * (pasted PGN without player names) or "PGN: <white> vs <black>, 1-0".
     * N counts the trees of the same name in the order they were opened
     * (their order in [list]),
     * so the numbers always run from 1 without gaps: closing a tree
     * renumbers the later ones of its kind (the developer's choice over
     * fixed numbers with gaps). Pasted trees are marked at the front,
     * where a long name is never cut off: a name starting with PGN or FEN
     * has no protected main line.
     */
    fun label(index: Int): String {
        val tree = _list[index]
        tree.live?.let { live ->
            val black = live.myColor == Color.WHITE
            val opponent = tree.headers[if (black) "Black" else "White"] ?: "?"
            // The rating too, as every played game's name has it.
            val elo = tree.headers[if (black) "BlackElo" else "WhiteElo"]?.takeIf { it.isNotBlank() && it != "?" }
            // No "Lichess:" (developer): the playing icon beside it says it
            // is the ongoing game, and every game is from Lichess.
            return "vs $opponent" + (elo?.let { " ($it)" } ?: "")
        }
        if (tree.isPlayedGame || tree.watched != null) return players(tree)
        val prefix = numberedPrefix(tree) ?: return "PGN: ${players(tree)}"
        val n = _list.take(index + 1).count { kind(it) == Kind.ANALYSIS && numberedPrefix(it) == prefix }
        return "$prefix $n"
    }

    /** The trees' indexes in the menu's order: [list]'s own order. */
    fun menuOrder(): List<Int> = _list.indices.toList()

    /**
     * The menu's section of tree [index], split by a rule from the next:
     * 0 the live game, 1 analyses (Analysis, PGN, FEN), 2 finished games.
     */
    fun menuSection(index: Int): Int {
        val tree = _list[index]
        return when {
            tree.isLive -> 0
            tree.isPlayedGame -> 2
            else -> 1
        }
    }

    private fun group(tree: GameTree): Int = when {
        tree.isLive -> 0
        tree.isPlayedGame -> 4
        tree.origin == GameTree.Origin.NEW -> 1
        tree.origin == GameTree.Origin.PGN -> 2
        else -> 3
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
        /** Trees restored from a saved session (1 to [MAX] of them, plus
         * one live game; one more when a live game ended meanwhile). */
        fun of(trees: List<GameTree>, current: Int): Trees {
            require(trees.isNotEmpty() && trees.size <= MAX + 1)
            val result = Trees(trees.first())
            result._list.addAll(trees.drop(1))
            result.currentIndex = current.coerceIn(0, trees.lastIndex)
            // Sessions saved before the list kept the menu's order.
            result.regroup()
            return result
        }

        // 8: the desktop's limit, from when the phone listed its boards
        // (developer, 2026-12-21); the phone now has one board.
        const val MAX = 8
        // The user's word is "board" (developer, 2026-12-01), never "tree";
        // the limit says what counts.
        const val FULL_MESSAGE =
            "You can have at most 8 boards open; the ongoing Lichess game does not count. Close one to open another."
    }
}

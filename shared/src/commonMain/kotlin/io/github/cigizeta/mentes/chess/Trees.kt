package io.github.cigizeta.mentes.chess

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

    fun indexOf(ref: GameRef): Int = _list.indexOfFirst { it.ref == ref }

    /** "<white> (1850) vs <black> (1987), 1-0" for a played game,
     * "Analysis N" for an analysis tree (N counts analysis trees in order). */
    fun label(index: Int): String {
        val tree = _list[index]
        if (!tree.isPlayedGame) {
            val n = _list.take(index + 1).count { !it.isPlayedGame }
            return "Analysis $n"
        }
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

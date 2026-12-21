package io.github.cigizeta.aio64.chess

/**
 * A position in a game tree. The root has no move. Children are in order:
 * the first is the main continuation, the others are variations.
 */
class Node internal constructor(
    val parent: Node?,
    val move: Move?,
    val san: String?,
    val position: Position,
) {
    private val _children = mutableListOf<Node>()
    val children: List<Node> get() = _children

    /** Number of moves from the root. */
    val ply: Int = if (parent == null) 0 else parent.ply + 1

    /** True when every ancestor link is a first child (the main line). */
    val isMainLine: Boolean
        get() {
            var node = this
            while (true) {
                val p = node.parent ?: return true
                if (p.children.first() !== node) return false
                node = p
            }
        }

    /** The existing child for [move], or a new one appended as a variation
     * (or as the main continuation when there was none). */
    internal fun child(move: Move): Node =
        _children.firstOrNull { it.move == move }
            ?: Node(this, move, position.san(move), position.play(move)).also { _children += it }

    internal fun remove(child: Node) {
        _children.remove(child)
    }

    /** Moves [child] one place earlier among the children. */
    internal fun raise(child: Node) {
        val i = _children.indexOf(child)
        if (i > 0) {
            _children.removeAt(i)
            _children.add(i - 1, child)
        }
    }

    /** Moves from the root to this node, in order. */
    fun path(): List<Node> = generateSequence(this) { it.parent }.toList().asReversed().drop(1)

    /** This node and the first-child chain after it. */
    fun mainContinuation(): List<Node> = generateSequence(this) { it.children.firstOrNull() }.toList()
}

/** Where a played game came from, so it is opened at most once. */
data class GameRef(val site: String, val id: String)

/** A Lichess correspondence game still being played, and your color in it.
 * While a tree has one, nothing that could help is allowed on it. */
data class LiveGame(val gameId: String, val myColor: Color)

/**
 * One tree: a game (played, with players and result) or an analysis, plus
 * the developer's variations, the current node and the board's flip.
 */
class GameTree(
    startFen: String = START_FEN,
    /** PGN-style headers: White, Black, WhiteElo, BlackElo, Result, ...
     * Replaced when a live game ends (result, end date). */
    headers: Map<String, String> = emptyMap(),
    /** Null for an analysis tree. */
    val ref: GameRef? = null,
    /** Set while the game is still being played on Lichess. */
    live: LiveGame? = null,
) {
    var headers: Map<String, String> = headers

    var live: LiveGame? = live

    val isLive: Boolean get() = live != null

    val root: Node = Node(null, null, null, Position.fromFen(startFen) ?: error("bad FEN: $startFen"))

    var current: Node = root
        private set

    var flipped: Boolean = false

    val isPlayedGame: Boolean get() = ref != null

    /** Where an analysis tree came from, for its name. */
    var origin: Origin = Origin.NEW
    enum class Origin { NEW, FEN, PGN }

    /** Plays [move] from the current node (reusing an existing child) and
     * makes the result current. The move must be legal. */
    fun play(move: Move): Node {
        require(move in current.position.legalMoves) { "illegal move ${move.uci}" }
        current = current.child(move)
        return current
    }

    fun goTo(node: Node) {
        require(node.root() === root) { "node from another tree" }
        current = node
    }

    fun back() { current.parent?.let { current = it } }
    fun forward() { current.children.firstOrNull()?.let { current = it } }
    fun first() { current = root }
    fun last() { current = current.mainContinuation().last() }

    /** Removes [node] and everything after it; its parent becomes current
     * if the current node was among the removed. The root stays. */
    fun delete(node: Node) {
        val parent = node.parent ?: return
        require(node.root() === root) { "node from another tree" }
        val currentGone = generateSequence(current) { it.parent }.any { it === node }
        parent.remove(node)
        if (currentGone) current = parent
    }

    /** Where the variation through [node] branches off: the nearest node,
     * [node] or before it, that is not its parent's first child. Null on
     * the main line. */
    private fun variationStart(node: Node): Node? =
        generateSequence(node) { it.parent }.firstOrNull { n -> n.parent?.let { it.children.first() !== n } == true }

    /**
     * Whether the variation through [node] can be raised: there is one, and
     * in a played game it would not take the place of the moves played (the
     * main line of a played game is always the game).
     */
    fun canRaise(node: Node): Boolean {
        val start = variationStart(node) ?: return false
        val parent = start.parent ?: return false
        return !(isPlayedGame && parent.isMainLine && parent.children.indexOf(start) == 1)
    }

    /** Raises the variation through [node] one place among its siblings;
     * raised from second place, it becomes the main continuation there. */
    fun raise(node: Node) {
        require(node.root() === root) { "node from another tree" }
        if (!canRaise(node)) return
        val start = variationStart(node) ?: return
        start.parent?.raise(start)
    }

    /** The main line's last node (the game's final position). */
    val end: Node get() = root.mainContinuation().last()

    /**
     * Brings the main line up to [uciMoves], the game's moves from the
     * start: moves already there are kept, missing ones appended. False,
     * changing nothing, when the main line has a move [uciMoves] lacks or
     * contradicts, or a move is illegal. A board at the old end follows to
     * the new end.
     */
    fun extendMainLine(uciMoves: List<String>): Boolean {
        val line = root.mainContinuation().drop(1)
        if (line.size > uciMoves.size) return false
        for ((i, node) in line.withIndex()) if (node.move?.uci != uciMoves[i]) return false
        // Checked before anything changes: every new move must be legal.
        var position = (line.lastOrNull() ?: root).position
        val fresh = uciMoves.drop(line.size).map { uci ->
            position.moveFromUci(uci)?.also { position = position.play(it) } ?: return false
        }
        val followEnd = current === end
        var node = line.lastOrNull() ?: root
        for (move in fresh) node = node.child(move)
        if (followEnd) current = node
        return true
    }

    private fun Node.root(): Node = generateSequence(this) { it.parent }.last()

    companion object {
        /** A tree whose main line is [uciMoves] from [startFen], current at
         * the start; null when the FEN is malformed or a move is illegal. */
        fun fromUci(
            startFen: String?,
            uciMoves: List<String>,
            headers: Map<String, String> = emptyMap(),
            ref: GameRef? = null,
            live: LiveGame? = null,
        ): GameTree? {
            val fen = startFen ?: START_FEN
            if (Position.fromFen(fen) == null) return null
            val tree = GameTree(fen, headers, ref, live)
            var node = tree.root
            for (uci in uciMoves) node = node.child(node.position.moveFromUci(uci) ?: return null)
            return tree
        }
    }
}

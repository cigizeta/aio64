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

    /** Moves from the root to this node, in order. */
    fun path(): List<Node> = generateSequence(this) { it.parent }.toList().asReversed().drop(1)

    /** This node and the first-child chain after it. */
    fun mainContinuation(): List<Node> = generateSequence(this) { it.children.firstOrNull() }.toList()
}

/** Where a played game came from, so it is opened at most once. */
data class GameRef(val site: String, val id: String)

/**
 * One tree: a game (played, with players and result) or an analysis, plus
 * the developer's variations, the current node and the board's flip.
 */
class GameTree(
    startFen: String = START_FEN,
    /** PGN-style headers: White, Black, WhiteElo, BlackElo, Result, ... */
    val headers: Map<String, String> = emptyMap(),
    /** Null for an analysis tree. */
    val ref: GameRef? = null,
) {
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

    /** The main line's last node (the game's final position). */
    val end: Node get() = root.mainContinuation().last()

    private fun Node.root(): Node = generateSequence(this) { it.parent }.last()

    companion object {
        /** A tree whose main line is [uciMoves] from [startFen], current at
         * the start; null when the FEN is malformed or a move is illegal. */
        fun fromUci(
            startFen: String?,
            uciMoves: List<String>,
            headers: Map<String, String> = emptyMap(),
            ref: GameRef? = null,
        ): GameTree? {
            val fen = startFen ?: START_FEN
            if (Position.fromFen(fen) == null) return null
            val tree = GameTree(fen, headers, ref)
            var node = tree.root
            for (uci in uciMoves) node = node.child(node.position.moveFromUci(uci) ?: return null)
            return tree
        }
    }
}

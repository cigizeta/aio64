package io.github.cigizeta.aio64

import io.github.cigizeta.aio64.chess.Color
import io.github.cigizeta.aio64.chess.GameRef
import io.github.cigizeta.aio64.chess.LiveGame
import io.github.cigizeta.aio64.chess.GameTree
import io.github.cigizeta.aio64.chess.Pgn
import io.github.cigizeta.aio64.chess.PgnException
import io.github.cigizeta.aio64.chess.Trees
import io.github.cigizeta.aio64.settings.Account
import io.github.cigizeta.aio64.ui.HomeTab
import io.github.cigizeta.aio64.ui.PortraitPlace
import io.github.cigizeta.aio64.ui.PortraitTab
import kotlinx.serialization.Serializable

/** What session.json holds: the open trees and the window. */
@Serializable
data class Session(
    val trees: List<SavedTree> = emptyList(),
    val currentTree: Int = 0,
    val window: SavedWindow? = null,
    /** Portrait: where the user was. Absent in older sessions, which had
     * the two flags below instead. */
    val place: PortraitPlace? = null,
    /** Older sessions only: the Ongoing games list was shown last. */
    val ongoingShown: Boolean = false,
    /** Older sessions only: the Finished games list was shown last. */
    val finishedShown: Boolean = false,
    /** Portrait: the Finished games page last shown, from 0. */
    val finishedPage: Int = 0,
    /** Portrait: the account Finished games is filtered by; null for all. */
    val finishedAccount: Account? = null,
    /** The Analysis board's tab last shown, by name (PortraitTab); null
     * for the moves. Kept by the desktop only. Older sessions: the finished
     * games' too. */
    val analysisTab: String? = null,
    /** The same for the finished games. */
    val finishedTab: String? = null,
)

/** One tree as PGN (headers, moves, variations), plus what PGN cannot
 * hold: the current move (child indexes from the start), flip, game ref. */
@Serializable
data class SavedTree(
    val pgn: String,
    val currentPath: List<Int> = emptyList(),
    val flipped: Boolean = false,
    val refSite: String? = null,
    val refId: String? = null,
    /** "FEN" or "PGN" for a pasted tree (its name); absent otherwise. */
    val origin: String? = null,
    /** A Lichess game still being played: its ID and your color ("white"
     * or "black"); absent otherwise. */
    val liveId: String? = null,
    val liveColor: String? = null,
)

/** Window bounds in dp. */
@Serializable
data class SavedWindow(
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float,
    val maximized: Boolean = false,
)

/**
 * The open trees as the session saves them. A live game is saved with its
 * real moves only (the first [realMoves] of its main line; null: all of
 * them): tries never are, and it comes back in play mode at its latest
 * position. A watched game is not saved: it goes on without Aio64, and is
 * likely over at the next start.
 */
fun Trees.toSession(window: SavedWindow?, realMoves: (GameTree) -> Int? = { null }): Session {
    val kept = list.filter { it.watched == null }
    return Session(kept.map { it.toSaved(realMoves) }, kept.indexOf(current).coerceAtLeast(0), window)
}

private fun GameTree.toSaved(realMoves: (GameTree) -> Int?): SavedTree {
    val live = live
    if (live != null) {
        val moves = root.mainContinuation().drop(1).let { line -> realMoves(this)?.let { line.take(it) } ?: line }
        val real = GameTree.fromUci(root.position.fen, moves.map { it.move!!.uci }, headers, ref, live)!!
        return SavedTree(
            Pgn.write(real), List(moves.size) { 0 }, flipped, ref?.site, ref?.id,
            liveId = live.gameId, liveColor = live.myColor.name.lowercase(),
        )
    }
    val path = generateSequence(current) { it.parent }
        .mapNotNull { node -> node.parent?.children?.indexOf(node) }
        .toList()
        .asReversed()
    return SavedTree(
        Pgn.write(this), path, flipped, ref?.site, ref?.id,
        origin.takeIf { it != GameTree.Origin.NEW }?.name,
    )
}

/**
 * The saved trees, skipping any that no longer read; null when none do.
 * Live games come back live when [liveAllowed] (there is a Lichess token),
 * and are dropped otherwise: their state could not be checked.
 */
fun Session.restoreTrees(liveAllowed: Boolean = true): Trees? {
    // At most one live game: the current tree if live, else the first.
    // (Older sessions could hold several.)
    val liveKept = trees.getOrNull(currentTree)?.liveId?.let { currentTree }
        ?: trees.indexOfFirst { it.liveId != null }
    val kept = trees.indices.filter { trees[it].liveId == null || (liveAllowed && it == liveKept) }
    val restored = kept.map { trees[it] }.mapNotNull { saved ->
        val ref = if (saved.refSite != null && saved.refId != null) GameRef(saved.refSite, saved.refId) else null
        val tree = try {
            Pgn.read(saved.pgn) { ref }.singleOrNull()?.tree
        } catch (e: PgnException) {
            null
        } ?: return@mapNotNull null
        var node = tree.root
        for (i in saved.currentPath) node = node.children.getOrNull(i) ?: break
        tree.goTo(node)
        tree.flipped = saved.flipped
        // Older sessions, or an unknown value: a plain analysis.
        tree.origin = GameTree.Origin.entries.firstOrNull { it.name == saved.origin } ?: GameTree.Origin.NEW
        if (saved.liveId != null) {
            val color = Color.entries.firstOrNull { it.name.equals(saved.liveColor, ignoreCase = true) } ?: return@mapNotNull null
            tree.live = LiveGame(saved.liveId, color)
            tree.last()
        }
        tree
    }.take(Trees.MAX + 1)
    if (restored.isEmpty()) return null
    // The current tree's place among the kept ones; a dropped current tree
    // gives way to the nearest kept one before it.
    val current = kept.indexOfLast { it <= currentTree }.coerceAtLeast(0)
    return Trees.of(restored, current.coerceIn(0, restored.lastIndex))
}

/** Portrait: where the user was; an older session's flags are read as the
 * same place (neither flag: the board). */
fun Session.portraitPlace(): PortraitPlace = place ?: when {
    ongoingShown -> PortraitPlace(HomeTab.Ongoing, board = false)
    finishedShown -> PortraitPlace(HomeTab.Finished, board = false)
    else -> PortraitPlace(board = true)
}

/** The Analysis board's tab. Not Game review, which it lacks: an older
 * session may name it, from a finished game. */
fun Session.tabOfAnalysis(): PortraitTab = tabNamed(analysisTab).takeIf { it != PortraitTab.Review } ?: PortraitTab.Moves

/** The finished games' tab. */
fun Session.tabOfFinished(): PortraitTab = tabNamed(finishedTab)

private fun tabNamed(name: String?) = PortraitTab.entries.firstOrNull { it.name == name } ?: PortraitTab.Moves

/** Convenience for a fresh start. */
fun freshTrees(): Trees = Trees(GameTree())

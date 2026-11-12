package io.github.cigizeta.mentes.games

/** The master database (built by the Gradle task buildMaster), as the UI sees it. */
interface MasterService {
    /** What the Explorer reads from the position with [hash] (see
     * Position.zobrist), or why it cannot. */
    suspend fun explore(hash: Long): MasterLookup

    /** The game with [key] (see [MasterGame.key]), to open in a tree; null
     * if the database no longer holds it. */
    suspend fun game(key: String): MasterRecord?
}

sealed interface MasterLookup {
    /** No master.sqlite in the data folder. */
    data object Missing : MasterLookup

    /** A build or append was stopped before its end. */
    data object Unfinished : MasterLookup

    /** [games]: the stronger player's rating highest first. */
    data class Found(val moves: List<MoveStat>, val games: List<MasterGame>) : MasterLookup
}

/**
 * One master game that reached a position, at [ply]. [key] is the game's
 * duplicate key in hex: it stays the same across rebuilds, so a tree opened
 * from it still finds it after the database is built again. [date] as in
 * PGN ("2024.05.12", parts may be "??").
 */
data class MasterGame(
    val key: String,
    val white: String,
    val black: String,
    val whiteElo: Int?,
    val blackElo: Int?,
    val result: String,
    val date: String?,
    val event: String?,
    val ply: Int,
)

/** A master game's moves, in UCI, with what a tree shows of it. */
data class MasterRecord(
    val key: String,
    val white: String,
    val black: String,
    val whiteElo: Int?,
    val blackElo: Int?,
    val result: String,
    val date: String?,
    val event: String?,
    val site: String?,
    val round: String?,
    val initialFen: String?,
    val moves: List<String>,
)

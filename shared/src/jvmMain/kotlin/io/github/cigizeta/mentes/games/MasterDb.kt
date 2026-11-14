package io.github.cigizeta.mentes.games

import io.github.cigizeta.mentes.settings.DataDir
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.nio.file.Files
import java.nio.file.Path
import java.sql.Connection
import java.sql.DriverManager
import java.sql.ResultSet

/** How many games reaching a position the Explorer lists. */
private const val MASTER_GAMES = 50

/**
 * Reads the master database built by MasterBuild. The app never writes
 * to it: the connection is query-only (a plain read-only open could fail,
 * since the build leaves the file in WAL mode, whose reader needs the
 * shared-memory file).
 *
 * One connection, opened on first use and kept, so SQLite's page cache
 * survives between positions. A missing or unfinished database is checked
 * again on every call, so a build finished later is picked up.
 */
class MasterDb(private val file: Path = DataDir.path.resolve("master.sqlite")) : MasterService, AutoCloseable {
    private var conn: Connection? = null
    private val lock = Any()

    override suspend fun explore(hash: Long): MasterLookup = withContext(Dispatchers.IO) {
        synchronized(lock) {
            val c = when (val o = open()) {
                is Opened.Ready -> o.conn
                Opened.Missing -> return@withContext MasterLookup.Missing
                Opened.Unfinished -> return@withContext MasterLookup.Unfinished
            }
            MasterLookup.Found(moves(c, hash), gamesAt(c, hash))
        }
    }

    override suspend fun game(key: String): MasterRecord? = withContext(Dispatchers.IO) {
        synchronized(lock) {
            val c = (open() as? Opened.Ready)?.conn ?: return@withContext null
            val bytes = runCatching { key.chunked(2).map { it.toInt(16).toByte() }.toByteArray() }.getOrNull()
                ?: return@withContext null
            c.prepareStatement(
                """
                SELECT white, black, white_elo, black_elo, result, date, event, site, round, initial_fen, moves
                FROM games WHERE key = ?
                """.trimIndent(),
            ).use { st ->
                st.setBytes(1, bytes)
                st.executeQuery().use { rs ->
                    if (!rs.next()) return@withContext null
                    MasterRecord(
                        key = key,
                        white = rs.getString(1),
                        black = rs.getString(2),
                        whiteElo = rs.intOrNull(3),
                        blackElo = rs.intOrNull(4),
                        result = rs.getString(5),
                        date = rs.getString(6),
                        event = rs.getString(7),
                        site = rs.getString(8),
                        round = rs.getString(9),
                        initialFen = rs.getString(10),
                        moves = rs.getString(11).split(' ').filter { it.isNotEmpty() },
                    )
                }
            }
        }
    }

    private sealed interface Opened {
        data object Missing : Opened
        data object Unfinished : Opened
        class Ready(val conn: Connection) : Opened
    }

    private fun open(): Opened {
        conn?.let { return Opened.Ready(it) }
        if (!Files.isRegularFile(file)) return Opened.Missing
        val c = DriverManager.getConnection("jdbc:sqlite:${file.toAbsolutePath()}")
        try {
            c.createStatement().use { it.execute("PRAGMA query_only = 1") }
            val phase = runCatching {
                c.prepareStatement("SELECT value FROM meta WHERE key = 'phase'").use { st ->
                    st.executeQuery().use { rs -> if (rs.next()) rs.getString(1) else null }
                }
            }.getOrNull()
            if (phase != "done") {
                c.close()
                return Opened.Unfinished
            }
        } catch (e: Throwable) {
            c.close()
            throw e
        }
        conn = c
        return Opened.Ready(c)
    }

    /**
     * Frequent positions have their totals stored (move_stats); the others
     * are counted from the index, each game once per move.
     */
    private fun moves(c: Connection, hash: Long): List<MoveStat> {
        val stored = c.prepareStatement("SELECT next, white, draws, black FROM move_stats WHERE hash = ?").use { st ->
            st.setLong(1, hash)
            st.executeQuery().use { rs ->
                buildList { while (rs.next()) add(MoveStat(rs.getString(1), rs.getInt(2), rs.getInt(3), rs.getInt(4))) }
            }
        }
        val list = stored.ifEmpty {
            c.prepareStatement(
                """
                SELECT next, result, COUNT(DISTINCT game_id) FROM positions
                WHERE hash = ? AND next IS NOT NULL GROUP BY next, result
                """.trimIndent(),
            ).use { st ->
                st.setLong(1, hash)
                st.executeQuery().use { rs ->
                    val byMove = linkedMapOf<String, IntArray>()
                    while (rs.next()) byMove.getOrPut(rs.getString(1)) { IntArray(3) }[rs.getInt(2)] += rs.getInt(3)
                    byMove.map { (uci, n) -> MoveStat(uci, n[0], n[1], n[2]) }
                }
            }
        }
        return list.sortedByDescending { it.games }
    }

    /** The first entries of the index for [hash]: highest rated first; a
     * game reaching the position twice is listed once, at its first ply. */
    private fun gamesAt(c: Connection, hash: Long): List<MasterGame> {
        val firstPly = linkedMapOf<Long, Int>()
        c.prepareStatement(
            "SELECT game_id, ply FROM positions WHERE hash = ? ORDER BY top_elo DESC, game_id LIMIT ?",
        ).use { st ->
            st.setLong(1, hash)
            // Repetitions take extra entries; four per game is plenty.
            st.setInt(2, MASTER_GAMES * 4)
            st.executeQuery().use { rs ->
                while (rs.next()) {
                    val id = rs.getLong(1)
                    val ply = rs.getInt(2)
                    val known = firstPly[id]
                    if (known == null) {
                        if (firstPly.size == MASTER_GAMES) break
                        firstPly[id] = ply
                    } else if (ply < known) {
                        firstPly[id] = ply
                    }
                }
            }
        }
        if (firstPly.isEmpty()) return emptyList()
        val rows = c.prepareStatement(
            "SELECT id, key, white, black, white_elo, black_elo, result, date, event FROM games WHERE id IN (" +
                firstPly.keys.joinToString(",") + ")",
        ).use { st ->
            st.executeQuery().use { rs ->
                buildMap {
                    while (rs.next()) {
                        val id = rs.getLong(1)
                        put(
                            id,
                            MasterGame(
                                key = rs.getBytes(2).joinToString("") { "%02x".format(it) },
                                white = rs.getString(3),
                                black = rs.getString(4),
                                whiteElo = rs.intOrNull(5),
                                blackElo = rs.intOrNull(6),
                                result = rs.getString(7),
                                date = rs.getString(8),
                                event = rs.getString(9),
                                ply = firstPly.getValue(id),
                            ),
                        )
                    }
                }
            }
        }
        return firstPly.keys.mapNotNull { rows[it] }
    }

    private fun ResultSet.intOrNull(i: Int): Int? = getInt(i).takeUnless { wasNull() }

    override fun close() {
        synchronized(lock) {
            conn?.let { runCatching { it.close() } }
            conn = null
        }
    }
}

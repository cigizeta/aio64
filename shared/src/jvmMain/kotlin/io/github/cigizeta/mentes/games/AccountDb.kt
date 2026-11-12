package io.github.cigizeta.mentes.games

import io.github.cigizeta.mentes.chess.Position
import io.github.cigizeta.mentes.chess.START_FEN
import io.github.cigizeta.mentes.settings.Account
import io.github.cigizeta.mentes.settings.Site
import java.nio.file.Files
import java.nio.file.Path
import java.sql.Connection
import java.sql.DriverManager
import java.sql.PreparedStatement
import java.sql.Types

/**
 * One SQLite file per account, in the data folder's accounts/. Only the
 * sync writes it. The tables are general: a file could hold finished games
 * from either site. Only the current format is known: after a format
 * change, the developer deletes the files and syncs again.
 */
class AccountDb(val account: Account, dir: Path) : AutoCloseable {
    val file: Path = fileFor(account, dir)
    private val conn: Connection

    init {
        Files.createDirectories(dir)
        conn = DriverManager.getConnection("jdbc:sqlite:${file.toAbsolutePath()}")
        conn.createStatement().use { s ->
            s.execute("PRAGMA journal_mode = WAL")
            s.execute("CREATE TABLE IF NOT EXISTS meta (key TEXT PRIMARY KEY, value TEXT NOT NULL) WITHOUT ROWID")
            s.execute(siteTables(account.site))
            GAME_TABLES.forEach { s.execute(it) }
        }
        setMeta("site", account.site.key)
        setMeta("username", account.username)
    }

    fun getMeta(key: String): String? = conn.prepareStatement("SELECT value FROM meta WHERE key = ?").use { st ->
        st.setString(1, key)
        st.executeQuery().use { rs -> if (rs.next()) rs.getString(1) else null }
    }

    fun setMeta(key: String, value: String) {
        conn.prepareStatement("INSERT OR REPLACE INTO meta (key, value) VALUES (?, ?)").use { st ->
            st.setString(1, key)
            st.setString(2, value)
            st.executeUpdate()
        }
    }

    /** Runs [work] in one transaction: all of it is written, or none. */
    fun <T> transaction(work: () -> T): T {
        conn.autoCommit = false
        try {
            val result = work()
            conn.commit()
            return result
        } catch (e: Throwable) {
            conn.rollback()
            throw e
        } finally {
            conn.autoCommit = true
        }
    }

    private val insertGame: PreparedStatement by lazy {
        conn.prepareStatement(
            """
            INSERT OR IGNORE INTO games (site, site_id, white, black, white_rating, black_rating, result,
              termination, time_control, rated, started_at, ended_at, initial_fen, moves, speed)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """.trimIndent(),
        )
    }

    private val insertPosition: PreparedStatement by lazy {
        conn.prepareStatement("INSERT OR IGNORE INTO positions (hash, game_id, ply, next) VALUES (?, ?, ?, ?)")
    }

    /** Stores a game and every position in it (for the Explorer); false
     * if it was already stored. */
    fun storeGame(g: GameRecord): Boolean {
        val st = insertGame
        st.setString(1, g.site.key)
        st.setString(2, g.siteId)
        st.setString(3, g.white)
        st.setString(4, g.black)
        st.setIntOrNull(5, g.whiteRating)
        st.setIntOrNull(6, g.blackRating)
        st.setString(7, g.result)
        st.setString(8, g.termination)
        st.setString(9, g.timeControl)
        st.setInt(10, if (g.rated) 1 else 0)
        if (g.startedAt == null) st.setNull(11, Types.INTEGER) else st.setLong(11, g.startedAt)
        st.setLong(12, g.endedAt)
        st.setString(13, g.initialFen)
        st.setString(14, g.moves.joinToString(" "))
        st.setString(15, speedOf(g.timeControl).key)
        if (st.executeUpdate() != 1) return false
        val id = conn.createStatement().use { s -> s.executeQuery("SELECT last_insert_rowid()").use { rs -> rs.next(); rs.getLong(1) } }

        // Each position before a move, with that move; the final one with none.
        val pos = insertPosition
        var position = Position.fromFen(g.initialFen ?: START_FEN) ?: return true
        for (ply in 0..g.moves.size) {
            val next = g.moves.getOrNull(ply)
            pos.setLong(1, position.zobrist)
            pos.setLong(2, id)
            pos.setInt(3, ply)
            pos.setString(4, next)
            pos.addBatch()
            if (next != null) position = position.play(position.moveFromUci(next) ?: break)
        }
        pos.executeBatch()
        return true
    }

    /** Games matching [filter], newest first, at most [limit]. */
    fun games(filter: GameFilter, limit: Int): List<GameSummary> {
        val where = mutableListOf<String>()
        val args = mutableListOf<Any>()
        val user = account.username
        // The account's side: its username is White's or Black's name.
        val isWhite = "white = ?"
        val isBlack = "black = ?"
        filter.playedWhite?.let { where += if (it) isWhite else isBlack; args += user }
        if (filter.opponent.isNotBlank()) {
            where += "(($isWhite AND black LIKE ?) OR ($isBlack AND white LIKE ?))"
            val like = "%${filter.opponent.trim()}%"
            args.addAll(listOf(user, like, user, like))
        }
        when (filter.outcome) {
            Outcome.Won -> { where += "(($isWhite AND result = '1-0') OR ($isBlack AND result = '0-1'))"; args.addAll(listOf(user, user)) }
            Outcome.Lost -> { where += "(($isWhite AND result = '0-1') OR ($isBlack AND result = '1-0'))"; args.addAll(listOf(user, user)) }
            Outcome.Drawn -> where += "result = '1/2-1/2'"
            null -> {}
        }
        filter.termination?.let { where += "termination = ?"; args += it }
        filter.speed?.let { where += "speed = ?"; args += it.key }
        filter.rated?.let { where += "rated = ?"; args += if (it) 1 else 0 }
        filter.from?.let { where += "ended_at >= ?"; args += it }
        filter.to?.let { where += "ended_at < ?"; args += it }
        filter.thematic?.let { where += if (it) "initial_fen IS NOT NULL" else "initial_fen IS NULL" }

        val sql = buildString {
            append("SELECT site_id, white, black, white_rating, black_rating, result, termination, speed, rated, ended_at, initial_fen FROM games")
            if (where.isNotEmpty()) append(" WHERE ").append(where.joinToString(" AND "))
            append(" ORDER BY ended_at DESC LIMIT ?")
        }
        return conn.prepareStatement(sql).use { st ->
            args.forEachIndexed { i, a ->
                when (a) {
                    is String -> st.setString(i + 1, a)
                    is Int -> st.setInt(i + 1, a)
                    is Long -> st.setLong(i + 1, a)
                }
            }
            st.setInt(args.size + 1, limit)
            st.executeQuery().use { rs ->
                buildList {
                    while (rs.next()) {
                        add(
                            GameSummary(
                                account = account,
                                siteId = rs.getString(1),
                                white = rs.getString(2),
                                black = rs.getString(3),
                                whiteRating = rs.getInt(4).takeUnless { rs.wasNull() },
                                blackRating = rs.getInt(5).takeUnless { rs.wasNull() },
                                result = rs.getString(6),
                                termination = rs.getString(7),
                                speed = Speed.entries.firstOrNull { it.key == rs.getString(8) } ?: Speed.Daily,
                                rated = rs.getInt(9) != 0,
                                endedAt = rs.getLong(10),
                                thematic = rs.getString(11) != null,
                            ),
                        )
                    }
                }
            }
        }
    }

    /** Moves played from the position [hash], counted once per game. */
    fun moveStats(hash: Long): List<MoveStat> = conn.prepareStatement(
        """
        SELECT p.next, g.result, COUNT(DISTINCT g.id)
        FROM positions p JOIN games g ON g.id = p.game_id
        WHERE p.hash = ? AND p.next IS NOT NULL
        GROUP BY p.next, g.result
        """.trimIndent(),
    ).use { st ->
        st.setLong(1, hash)
        st.executeQuery().use { rs ->
            val byMove = linkedMapOf<String, IntArray>()
            while (rs.next()) {
                val counts = byMove.getOrPut(rs.getString(1)) { IntArray(3) }
                val i = when (rs.getString(2)) { "1-0" -> 0; "0-1" -> 2; else -> 1 }
                counts[i] += rs.getInt(3)
            }
            byMove.map { (uci, c) -> MoveStat(uci, c[0], c[1], c[2]) }
        }
    }

    /** The newest games that reached the position [hash] (first time). */
    fun gamesAt(hash: Long, limit: Int): List<GameAt> = conn.prepareStatement(
        """
        SELECT g.site_id, g.white, g.black, g.white_rating, g.black_rating, g.result, g.termination,
          g.speed, g.rated, g.ended_at, g.initial_fen, MIN(p.ply)
        FROM positions p JOIN games g ON g.id = p.game_id
        WHERE p.hash = ?
        GROUP BY g.id ORDER BY g.ended_at DESC LIMIT ?
        """.trimIndent(),
    ).use { st ->
        st.setLong(1, hash)
        st.setInt(2, limit)
        st.executeQuery().use { rs ->
            buildList {
                while (rs.next()) {
                    add(
                        GameAt(
                            GameSummary(
                                account = account,
                                siteId = rs.getString(1),
                                white = rs.getString(2),
                                black = rs.getString(3),
                                whiteRating = rs.getInt(4).takeUnless { rs.wasNull() },
                                blackRating = rs.getInt(5).takeUnless { rs.wasNull() },
                                result = rs.getString(6),
                                termination = rs.getString(7),
                                speed = Speed.entries.firstOrNull { it.key == rs.getString(8) } ?: Speed.Daily,
                                rated = rs.getInt(9) != 0,
                                endedAt = rs.getLong(10),
                                thematic = rs.getString(11) != null,
                            ),
                            rs.getInt(12),
                        ),
                    )
                }
            }
        }
    }

    /** The stored game with [siteId], or null. */
    fun game(siteId: String): GameRecord? = conn.prepareStatement(
        """
        SELECT white, black, white_rating, black_rating, result, termination, time_control, rated,
          started_at, ended_at, initial_fen, moves
        FROM games WHERE site_id = ?
        """.trimIndent(),
    ).use { st ->
        st.setString(1, siteId)
        st.executeQuery().use { rs ->
            if (!rs.next()) return@use null
            GameRecord(
                site = account.site,
                siteId = siteId,
                white = rs.getString(1),
                black = rs.getString(2),
                whiteRating = rs.getInt(3).takeUnless { rs.wasNull() },
                blackRating = rs.getInt(4).takeUnless { rs.wasNull() },
                result = rs.getString(5),
                termination = rs.getString(6),
                timeControl = rs.getString(7),
                rated = rs.getInt(8) != 0,
                startedAt = rs.getLong(9).takeUnless { rs.wasNull() },
                endedAt = rs.getLong(10),
                initialFen = rs.getString(11),
                moves = rs.getString(12).split(' ').filter { it.isNotEmpty() },
            )
        }
    }

    fun countGames(): Int = conn.createStatement().use { s ->
        s.executeQuery("SELECT count(*) FROM games").use { rs -> rs.next(); rs.getInt(1) }
    }

    // --- Lichess: games in progress at the last sync (IDs only) ---

    fun addPending(siteId: String, startedAt: Long) {
        conn.prepareStatement("INSERT OR IGNORE INTO pending (site_id, started_at) VALUES (?, ?)").use { st ->
            st.setString(1, siteId)
            st.setLong(2, startedAt)
            st.executeUpdate()
        }
    }

    fun deletePending(siteId: String) {
        conn.prepareStatement("DELETE FROM pending WHERE site_id = ?").use { st ->
            st.setString(1, siteId)
            st.executeUpdate()
        }
    }

    fun pendingIds(): List<String> = conn.createStatement().use { s ->
        s.executeQuery("SELECT site_id FROM pending").use { rs ->
            buildList { while (rs.next()) add(rs.getString(1)) }
        }
    }

    // --- Chess.com: monthly archives ---

    data class Archive(val etag: String?, val lastModified: String?, val complete: Boolean)

    fun archive(month: String): Archive? =
        conn.prepareStatement("SELECT etag, last_modified, complete FROM archives WHERE month = ?").use { st ->
            st.setString(1, month)
            st.executeQuery().use { rs ->
                if (rs.next()) Archive(rs.getString(1), rs.getString(2), rs.getInt(3) != 0) else null
            }
        }

    fun saveArchive(month: String, archive: Archive) {
        conn.prepareStatement(
            "INSERT OR REPLACE INTO archives (month, etag, last_modified, complete) VALUES (?, ?, ?, ?)",
        ).use { st ->
            st.setString(1, month)
            st.setString(2, archive.etag)
            st.setString(3, archive.lastModified)
            st.setInt(4, if (archive.complete) 1 else 0)
            st.executeUpdate()
        }
    }

    override fun close() {
        runCatching { conn.close() }
    }

    private fun PreparedStatement.setIntOrNull(index: Int, value: Int?) {
        if (value == null) setNull(index, Types.INTEGER) else setInt(index, value)
    }

    companion object {
        fun fileFor(account: Account, dir: Path): Path =
            dir.resolve("${account.site.key}-${account.username.lowercase()}.sqlite")

        /** Deletes an account's file (and SQLite's WAL side files). */
        fun delete(account: Account, dir: Path) {
            val file = fileFor(account, dir)
            listOf("", "-wal", "-shm").forEach { Files.deleteIfExists(file.resolveSibling(file.fileName.toString() + it)) }
        }

        private val GAME_TABLES = listOf(
            """
            CREATE TABLE IF NOT EXISTS games (
              id INTEGER PRIMARY KEY,
              site TEXT NOT NULL,
              site_id TEXT NOT NULL,
              white TEXT NOT NULL COLLATE NOCASE,
              black TEXT NOT NULL COLLATE NOCASE,
              white_rating INTEGER,
              black_rating INTEGER,
              result TEXT NOT NULL,
              termination TEXT NOT NULL,
              time_control TEXT NOT NULL,
              rated INTEGER NOT NULL,
              started_at INTEGER,
              ended_at INTEGER NOT NULL,
              initial_fen TEXT,
              moves TEXT NOT NULL,
              speed TEXT NOT NULL,
              UNIQUE (site, site_id)
            )
            """.trimIndent(),
            "CREATE INDEX IF NOT EXISTS games_ended_at ON games (ended_at)",
            // Every position of every game, before each move (next) and at
            // the end (next NULL), by Zobrist hash: the Explorer's index.
            """
            CREATE TABLE IF NOT EXISTS positions (
              hash INTEGER NOT NULL,
              game_id INTEGER NOT NULL REFERENCES games (id),
              ply INTEGER NOT NULL,
              next TEXT,
              PRIMARY KEY (hash, game_id, ply)
            ) WITHOUT ROWID
            """.trimIndent(),
        )

        private fun siteTables(site: Site): String = when (site) {
            // Every Lichess game created up to the cursor is either in games or here.
            Site.Lichess -> """
                CREATE TABLE IF NOT EXISTS pending (
                  site_id TEXT PRIMARY KEY,
                  started_at INTEGER NOT NULL
                ) WITHOUT ROWID
            """.trimIndent()
            // A complete month is never fetched again.
            Site.ChessCom -> """
                CREATE TABLE IF NOT EXISTS archives (
                  month TEXT PRIMARY KEY,
                  etag TEXT,
                  last_modified TEXT,
                  complete INTEGER NOT NULL DEFAULT 0
                ) WITHOUT ROWID
            """.trimIndent()
        }
    }
}

package io.github.cigizeta.aio64.games

import io.github.cigizeta.aio64.chess.Position
import io.github.cigizeta.aio64.chess.START_FEN
import io.github.cigizeta.aio64.chess.Color
import io.github.cigizeta.aio64.lichess.OngoingGame
import io.github.cigizeta.aio64.lichess.Player
import io.github.cigizeta.aio64.settings.Account
import io.github.cigizeta.aio64.settings.Site
import java.nio.file.Files
import java.nio.file.Path
import java.sql.Connection
import java.sql.DriverManager
import java.sql.PreparedStatement
import java.sql.ResultSet
import java.sql.Types

/**
 * Every account's games in one SQLite file, so that each list across
 * accounts is one exact query. Each game belongs to one account: a game
 * between two of your own accounts is stored, and listed, once per account
 * (a rare case, not worth a link table). Deleting an account removes its
 * games, positions and sync state by cascade.
 *
 * Opened per operation (cheap): the sync writes through its own connection
 * while the screens read through theirs, which WAL mode allows. Only the
 * current format is known: after a format change, the developer deletes the
 * file and syncs again.
 */
class GamesDb(val file: Path) : AutoCloseable {
    private val conn: Connection

    init {
        Files.createDirectories(file.toAbsolutePath().parent)
        conn = DriverManager.getConnection("jdbc:sqlite:${file.toAbsolutePath()}")
        conn.createStatement().use { s ->
            s.execute("PRAGMA journal_mode = WAL")
            // Off by default in SQLite, per connection: the cascades need it.
            s.execute("PRAGMA foreign_keys = ON")
            TABLES.forEach { s.execute(it) }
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

    /** A value of the whole database (e.g. the last sync's time), or null. */
    fun meta(key: String): String? = conn.prepareStatement("SELECT value FROM meta WHERE key = ?").use { st ->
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

    /** The account's id, its row created if missing. */
    fun accountId(account: Account): Long {
        conn.prepareStatement("INSERT OR IGNORE INTO accounts (site, username) VALUES (?, ?)").use { st ->
            st.setString(1, account.site.key)
            st.setString(2, account.username)
            st.executeUpdate()
        }
        return existingId(account)!!
    }

    private fun existingId(account: Account): Long? =
        conn.prepareStatement("SELECT id FROM accounts WHERE site = ? AND username = ?").use { st ->
            st.setString(1, account.site.key)
            st.setString(2, account.username)
            st.executeQuery().use { rs -> if (rs.next()) rs.getLong(1) else null }
        }

    /** The account's side of the database, for the sync. */
    fun of(account: Account): AccountGames = AccountGames(this, account, accountId(account))

    /** Removes the account with its games, positions and sync state, then
     * gives the freed space back to the disk. */
    fun deleteAccount(account: Account) {
        val id = existingId(account) ?: return
        conn.prepareStatement("DELETE FROM accounts WHERE id = ?").use { st ->
            st.setLong(1, id)
            st.executeUpdate()
        }
        closeStatements()
        conn.createStatement().use { it.execute("VACUUM") }
    }

    /** Removes the account's games beyond its [keep] most recent (by end
     * time), with their positions; returns how many were removed. They are
     * not fetched again: the Lichess cursor only moves forward, and a
     * complete Chess.com month is never fetched again. */
    fun keepMostRecent(account: Account, keep: Int): Int {
        val id = existingId(account) ?: return 0
        return conn.prepareStatement(
            """
            DELETE FROM games WHERE id IN (
              SELECT id FROM games WHERE account_id = ? ORDER BY ended_at DESC, id DESC LIMIT -1 OFFSET ?
            )
            """.trimIndent(),
        ).use { st ->
            st.setLong(1, id)
            st.setInt(2, keep)
            st.executeUpdate()
        }
    }

    fun countGames(account: Account): Int {
        val id = existingId(account) ?: return 0
        return conn.prepareStatement("SELECT count(*) FROM games WHERE account_id = ?").use { st ->
            st.setLong(1, id)
            st.executeQuery().use { rs -> rs.next(); rs.getInt(1) }
        }
    }

    // --- Reading, across accounts ---

    /** Games matching [filter], newest first: [limit] of them after
     * skipping [offset]. Only games of [accounts] are listed. */
    fun games(filter: GameFilter, accounts: List<Account>, offset: Int, limit: Int): List<GameSummary> {
        val where = mutableListOf<String>()
        val args = mutableListOf<Any>()
        // Checked accounts, among those in Settings.
        accountsClause(if (filter.accounts.isEmpty()) accounts else accounts.filter { it in filter.accounts }, where, args)
        // The account's side: its username is White's or Black's name.
        val isWhite = "g.white = a.username"
        val isBlack = "g.black = a.username"
        // A set of both booleans (or none) is no restriction.
        fun Set<Boolean>.only(): Boolean? = singleOrNull()
        filter.playedWhite.only()?.let { where += if (it) isWhite else isBlack }
        val site = filter.opponentSite
        if (site != null && filter.opponent.isNotBlank()) {
            // Picked from the suggestions: that name on that site (names
            // compare ignoring case, as the columns are NOCASE).
            where += "a.site = ? AND (($isWhite AND g.black = ?) OR ($isBlack AND g.white = ?))"
            val name = filter.opponent.trim()
            args.addAll(listOf(site.key, name, name))
        } else if (filter.opponent.isNotBlank()) {
            where += "(($isWhite AND g.black LIKE ?) OR ($isBlack AND g.white LIKE ?))"
            val like = "%${filter.opponent.trim()}%"
            args.addAll(listOf(like, like))
        }
        if (filter.outcomes.isNotEmpty()) {
            where += filter.outcomes.joinToString(" OR ", "(", ")") {
                when (it) {
                    Outcome.Won -> "(($isWhite AND g.result = '1-0') OR ($isBlack AND g.result = '0-1'))"
                    Outcome.Lost -> "(($isWhite AND g.result = '0-1') OR ($isBlack AND g.result = '1-0'))"
                    Outcome.Drawn -> "g.result = '1/2-1/2'"
                }
            }
        }
        fun inList(column: String, values: Collection<String>) {
            if (values.isEmpty()) return
            where += values.joinToString(", ", "$column IN (", ")") { "?" }
            args.addAll(values)
        }
        inList("g.termination", filter.terminations)
        inList("g.speed", filter.speeds.map { it.key })
        filter.rated.only()?.let { where += "g.rated = ?"; args += if (it) 1 else 0 }
        filter.from?.let { where += "g.ended_at >= ?"; args += it }
        filter.to?.let { where += "g.ended_at < ?"; args += it }
        filter.thematic.only()?.let { where += if (it) "g.initial_fen IS NOT NULL" else "g.initial_fen IS NULL" }

        val sql = buildString {
            append("SELECT $SUMMARY FROM games g JOIN accounts a ON a.id = g.account_id")
            append(" WHERE ").append(where.joinToString(" AND "))
            append(" ORDER BY g.ended_at DESC, g.id DESC LIMIT ? OFFSET ?")
        }
        return conn.prepareStatement(sql).use { st ->
            args.forEachIndexed { i, a -> st.bind(i + 1, a) }
            st.setInt(args.size + 1, limit)
            st.setInt(args.size + 2, offset)
            st.executeQuery().use { rs -> buildList { while (rs.next()) add(rs.summary()) } }
        }
    }

    /** Up to [limit] opponents of [accounts] whose name contains [text]
     * (ignoring case), one per site and name, most-played first. Your own
     * accounts (any in the file) are never suggested. */
    fun opponents(text: String, accounts: List<Account>, limit: Int): List<OpponentSuggestion> {
        val where = mutableListOf<String>()
        val args = mutableListOf<Any>()
        accountsClause(accounts, where, args)
        val sql = """
            SELECT t.site, t.opponent, COUNT(*) AS n FROM (
              SELECT a.site AS site,
                CASE WHEN g.white = a.username THEN g.black ELSE g.white END AS opponent
              FROM games g JOIN accounts a ON a.id = g.account_id
              WHERE ${where.joinToString(" AND ")}
            ) t
            WHERE t.opponent LIKE ?
              AND NOT EXISTS (SELECT 1 FROM accounts o WHERE o.site = t.site AND o.username = t.opponent)
            GROUP BY t.site, t.opponent COLLATE NOCASE
            ORDER BY n DESC, t.opponent COLLATE NOCASE
            LIMIT ?
        """.trimIndent()
        return conn.prepareStatement(sql).use { st ->
            args.forEachIndexed { i, a -> st.bind(i + 1, a) }
            st.setString(args.size + 1, "%${text.trim()}%")
            st.setInt(args.size + 2, limit)
            st.executeQuery().use { rs ->
                buildList {
                    while (rs.next()) {
                        val site = Site.entries.first { it.key == rs.getString(1) }
                        add(OpponentSuggestion(site, rs.getString(2), rs.getInt(3)))
                    }
                }
            }
        }
    }

    /** The [limit] most recent games of [accounts] that reached the
     * position [hash], each at its first ply there. */
    fun gamesAt(hash: Long, accounts: List<Account>, limit: Int): List<GameAt> {
        val where = mutableListOf("p.hash = ?")
        val args = mutableListOf<Any>(hash)
        accountsClause(accounts, where, args)
        val sql = """
            SELECT $SUMMARY, MIN(p.ply)
            FROM positions p JOIN games g ON g.id = p.game_id JOIN accounts a ON a.id = g.account_id
            WHERE ${where.joinToString(" AND ")}
            GROUP BY g.id ORDER BY g.ended_at DESC, g.id DESC LIMIT ?
        """.trimIndent()
        return conn.prepareStatement(sql).use { st ->
            args.forEachIndexed { i, a -> st.bind(i + 1, a) }
            st.setInt(args.size + 1, limit)
            st.executeQuery().use { rs -> buildList { while (rs.next()) add(GameAt(rs.summary(), rs.getInt(SUMMARY_COLUMNS + 1))) } }
        }
    }

    /** The account's stored game with [siteId], or null. */
    fun game(account: Account, siteId: String): GameRecord? {
        val id = existingId(account) ?: return null
        return conn.prepareStatement(
            """
            SELECT white, black, white_rating, black_rating, result, termination, time_control, rated,
              started_at, ended_at, initial_fen, moves
            FROM games WHERE account_id = ? AND site_id = ?
            """.trimIndent(),
        ).use { st ->
            st.setLong(1, id)
            st.setString(2, siteId)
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
    }

    /** Restricts a query to [accounts] (the ones in Settings); none
     * matches nothing. */
    private fun accountsClause(accounts: List<Account>, where: MutableList<String>, args: MutableList<Any>) {
        if (accounts.isEmpty()) {
            where += "0"
            return
        }
        where += accounts.joinToString(" OR ", "(", ")") { "(a.site = ? AND a.username = ?)" }
        accounts.forEach { args += it.site.key; args += it.username }
    }

    // --- Writing, for one account (see AccountGames) ---

    // Kept open across a sync's many games; closed before VACUUM, which
    // refuses to run while any statement of the connection is open.
    private var insertGameStatement: PreparedStatement? = null
    private var insertPositionStatement: PreparedStatement? = null

    private val insertGame: PreparedStatement
        get() = insertGameStatement ?: conn.prepareStatement(
            """
            INSERT OR IGNORE INTO games (account_id, site, site_id, white, black, white_rating, black_rating,
              result, termination, time_control, rated, started_at, ended_at, initial_fen, moves, speed)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """.trimIndent(),
        ).also { insertGameStatement = it }

    private val insertPosition: PreparedStatement
        get() = insertPositionStatement
            ?: conn.prepareStatement("INSERT OR IGNORE INTO positions (hash, game_id, ply) VALUES (?, ?, ?)")
                .also { insertPositionStatement = it }

    private fun closeStatements() {
        insertGameStatement?.close()
        insertPositionStatement?.close()
        insertGameStatement = null
        insertPositionStatement = null
    }

    internal fun storeGame(accountId: Long, g: GameRecord): Boolean {
        val st = insertGame
        st.setLong(1, accountId)
        st.setString(2, g.site.key)
        st.setString(3, g.siteId)
        st.setString(4, g.white)
        st.setString(5, g.black)
        st.setIntOrNull(6, g.whiteRating)
        st.setIntOrNull(7, g.blackRating)
        st.setString(8, g.result)
        st.setString(9, g.termination)
        st.setString(10, g.timeControl)
        st.setInt(11, if (g.rated) 1 else 0)
        if (g.startedAt == null) st.setNull(12, Types.INTEGER) else st.setLong(12, g.startedAt)
        st.setLong(13, g.endedAt)
        st.setString(14, g.initialFen)
        st.setString(15, g.moves.joinToString(" "))
        st.setString(16, speedOf(g.timeControl).key)
        if (st.executeUpdate() != 1) return false
        val id = conn.createStatement().use { s -> s.executeQuery("SELECT last_insert_rowid()").use { rs -> rs.next(); rs.getLong(1) } }

        // Every position of the game, before each move and at the end.
        val pos = insertPosition
        var position = Position.fromFen(g.initialFen ?: START_FEN) ?: return true
        for (ply in 0..g.moves.size) {
            pos.setLong(1, position.zobrist)
            pos.setLong(2, id)
            pos.setInt(3, ply)
            pos.addBatch()
            val next = g.moves.getOrNull(ply) ?: break
            position = position.play(position.moveFromUci(next) ?: break)
        }
        pos.executeBatch()
        return true
    }

    internal fun lichessCursor(accountId: Long): Long =
        conn.prepareStatement("SELECT lichess_cursor FROM accounts WHERE id = ?").use { st ->
            st.setLong(1, accountId)
            st.executeQuery().use { rs -> if (rs.next()) rs.getLong(1) else 0L }
        }

    internal fun setLichessCursor(accountId: Long, cursor: Long) {
        conn.prepareStatement("UPDATE accounts SET lichess_cursor = ? WHERE id = ?").use { st ->
            st.setLong(1, cursor)
            st.setLong(2, accountId)
            st.executeUpdate()
        }
    }

    internal fun addPending(accountId: Long, siteId: String, startedAt: Long) {
        conn.prepareStatement("INSERT OR IGNORE INTO pending (account_id, site_id, started_at) VALUES (?, ?, ?)").use { st ->
            st.setLong(1, accountId)
            st.setString(2, siteId)
            st.setLong(3, startedAt)
            st.executeUpdate()
        }
    }

    internal fun deletePending(accountId: Long, siteId: String) {
        conn.prepareStatement("DELETE FROM pending WHERE account_id = ? AND site_id = ?").use { st ->
            st.setLong(1, accountId)
            st.setString(2, siteId)
            st.executeUpdate()
        }
    }

    internal fun pendingIds(accountId: Long): List<String> =
        conn.prepareStatement("SELECT site_id FROM pending WHERE account_id = ?").use { st ->
            st.setLong(1, accountId)
            st.executeQuery().use { rs -> buildList { while (rs.next()) add(rs.getString(1)) } }
        }

    // --- Ongoing Lichess correspondence games ---

    /** Adds [game], or updates it as the ongoing list now shows it. */
    internal fun saveOngoing(accountId: Long, game: OngoingGame) {
        conn.prepareStatement(
            """
            INSERT OR REPLACE INTO ongoing (account_id, site_id, my_color, opponent, opponent_rating, rated,
              is_my_turn, seconds_left, fen, last_move)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """.trimIndent(),
        ).use { st ->
            st.setLong(1, accountId)
            st.setString(2, game.gameId)
            st.setString(3, if (game.myColor == Color.WHITE) "white" else "black")
            st.setString(4, game.opponent.name)
            st.setIntOrNull(5, game.opponent.rating)
            st.setInt(6, if (game.rated) 1 else 0)
            st.setInt(7, if (game.isMyTurn) 1 else 0)
            if (game.secondsLeft == null) st.setNull(8, Types.INTEGER) else st.setLong(8, game.secondsLeft)
            st.setString(9, game.fen)
            st.setString(10, game.lastMove)
            st.executeUpdate()
        }
    }

    /** The account's ongoing games: your turn first, then the least time
     * left; unlimited games (no clock) after the timed ones. */
    internal fun ongoing(accountId: Long): List<OngoingGame> =
        conn.prepareStatement(
            """
            SELECT site_id, my_color, opponent, opponent_rating, rated, is_my_turn, seconds_left, fen, last_move
            FROM ongoing WHERE account_id = ?
            ORDER BY is_my_turn DESC, seconds_left IS NULL, seconds_left, site_id
            """.trimIndent(),
        ).use { st ->
            st.setLong(1, accountId)
            st.executeQuery().use { rs ->
                buildList {
                    while (rs.next()) {
                        add(
                            OngoingGame(
                                gameId = rs.getString(1),
                                myColor = if (rs.getString(2) == "white") Color.WHITE else Color.BLACK,
                                opponent = Player(rs.getString(3), rs.getInt(4).takeUnless { rs.wasNull() }),
                                rated = rs.getInt(5) != 0,
                                isMyTurn = rs.getInt(6) != 0,
                                secondsLeft = rs.getLong(7).takeUnless { rs.wasNull() },
                                fen = rs.getString(8),
                                lastMove = rs.getString(9),
                            ),
                        )
                    }
                }
            }
        }

    internal fun deleteOngoing(accountId: Long, siteId: String) {
        conn.prepareStatement("DELETE FROM ongoing WHERE account_id = ? AND site_id = ?").use { st ->
            st.setLong(1, accountId)
            st.setString(2, siteId)
            st.executeUpdate()
        }
    }

    data class Archive(val etag: String?, val lastModified: String?, val complete: Boolean)

    internal fun archive(accountId: Long, month: String): Archive? =
        conn.prepareStatement("SELECT etag, last_modified, complete FROM archives WHERE account_id = ? AND month = ?").use { st ->
            st.setLong(1, accountId)
            st.setString(2, month)
            st.executeQuery().use { rs ->
                if (rs.next()) Archive(rs.getString(1), rs.getString(2), rs.getInt(3) != 0) else null
            }
        }

    internal fun saveArchive(accountId: Long, month: String, archive: Archive) {
        conn.prepareStatement(
            "INSERT OR REPLACE INTO archives (account_id, month, etag, last_modified, complete) VALUES (?, ?, ?, ?, ?)",
        ).use { st ->
            st.setLong(1, accountId)
            st.setString(2, month)
            st.setString(3, archive.etag)
            st.setString(4, archive.lastModified)
            st.setInt(5, if (archive.complete) 1 else 0)
            st.executeUpdate()
        }
    }

    override fun close() {
        runCatching { closeStatements() }
        runCatching { conn.close() }
    }

    private fun PreparedStatement.setIntOrNull(index: Int, value: Int?) {
        if (value == null) setNull(index, Types.INTEGER) else setInt(index, value)
    }

    private fun PreparedStatement.bind(index: Int, value: Any) {
        when (value) {
            is String -> setString(index, value)
            is Int -> setInt(index, value)
            is Long -> setLong(index, value)
            else -> error("unsupported argument: $value")
        }
    }

    private fun ResultSet.summary() = GameSummary(
        account = Account(Site.entries.first { it.key == getString(1) }, getString(2)),
        siteId = getString(3),
        white = getString(4),
        black = getString(5),
        whiteRating = getInt(6).takeUnless { wasNull() },
        blackRating = getInt(7).takeUnless { wasNull() },
        result = getString(8),
        termination = getString(9),
        speed = Speed.entries.firstOrNull { it.key == getString(10) } ?: Speed.Daily,
        rated = getInt(11) != 0,
        endedAt = getLong(12),
        thematic = getString(13) != null,
    )

    companion object {
        /** The file in the data folder. */
        const val FILE_NAME = "games.sqlite"

        private const val SUMMARY = "a.site, a.username, g.site_id, g.white, g.black, g.white_rating, " +
            "g.black_rating, g.result, g.termination, g.speed, g.rated, g.ended_at, g.initial_fen"
        private const val SUMMARY_COLUMNS = 13

        private val TABLES = listOf(
            "CREATE TABLE IF NOT EXISTS meta (key TEXT PRIMARY KEY, value TEXT NOT NULL) WITHOUT ROWID",
            // Lichess's cursor: every game created up to it is stored or pending.
            """
            CREATE TABLE IF NOT EXISTS accounts (
              id INTEGER PRIMARY KEY,
              site TEXT NOT NULL,
              username TEXT NOT NULL COLLATE NOCASE,
              lichess_cursor INTEGER NOT NULL DEFAULT 0,
              UNIQUE (site, username)
            )
            """.trimIndent(),
            """
            CREATE TABLE IF NOT EXISTS games (
              id INTEGER PRIMARY KEY,
              account_id INTEGER NOT NULL REFERENCES accounts (id) ON DELETE CASCADE,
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
              UNIQUE (account_id, site, site_id)
            )
            """.trimIndent(),
            "CREATE INDEX IF NOT EXISTS games_ended_at ON games (ended_at)",
            // Every position of every game by Zobrist hash: the Explorer's index.
            """
            CREATE TABLE IF NOT EXISTS positions (
              hash INTEGER NOT NULL,
              game_id INTEGER NOT NULL REFERENCES games (id) ON DELETE CASCADE,
              ply INTEGER NOT NULL,
              PRIMARY KEY (hash, game_id, ply)
            ) WITHOUT ROWID
            """.trimIndent(),
            // Without it, deleting a game's positions scans the largest table.
            "CREATE INDEX IF NOT EXISTS positions_game ON positions (game_id)",
            // Lichess: games in progress at the last sync (IDs only).
            """
            CREATE TABLE IF NOT EXISTS pending (
              account_id INTEGER NOT NULL REFERENCES accounts (id) ON DELETE CASCADE,
              site_id TEXT NOT NULL,
              started_at INTEGER NOT NULL,
              PRIMARY KEY (account_id, site_id)
            ) WITHOUT ROWID
            """.trimIndent(),
            // Lichess correspondence games in progress, as the ongoing list last
            // showed them. Kept apart from `games` on purpose: `games` and
            // `positions` feed All Games, its filters and the Explorer, and no
            // query there must ever reach a game still being played. When a
            // game ends, its final version goes to `games` and its row here is
            // deleted, in one transaction (`finish`).
            """
            CREATE TABLE IF NOT EXISTS ongoing (
              account_id INTEGER NOT NULL REFERENCES accounts (id) ON DELETE CASCADE,
              site_id TEXT NOT NULL,
              my_color TEXT NOT NULL,
              opponent TEXT NOT NULL,
              opponent_rating INTEGER,
              rated INTEGER NOT NULL,
              is_my_turn INTEGER NOT NULL,
              seconds_left INTEGER,
              fen TEXT NOT NULL,
              last_move TEXT,
              PRIMARY KEY (account_id, site_id)
            ) WITHOUT ROWID
            """.trimIndent(),
            // Chess.com: monthly archives; a complete month is never fetched again.
            """
            CREATE TABLE IF NOT EXISTS archives (
              account_id INTEGER NOT NULL REFERENCES accounts (id) ON DELETE CASCADE,
              month TEXT NOT NULL,
              etag TEXT,
              last_modified TEXT,
              complete INTEGER NOT NULL DEFAULT 0,
              PRIMARY KEY (account_id, month)
            ) WITHOUT ROWID
            """.trimIndent(),
        )
    }
}

/** One account's side of [GamesDb], for the sync. */
class AccountGames internal constructor(private val db: GamesDb, val account: Account, private val id: Long) {
    fun <T> transaction(work: () -> T): T = db.transaction(work)
    fun storeGame(g: GameRecord): Boolean = db.storeGame(id, g)
    var lichessCursor: Long
        get() = db.lichessCursor(id)
        set(value) = db.setLichessCursor(id, value)
    fun addPending(siteId: String, startedAt: Long) = db.addPending(id, siteId, startedAt)
    fun deletePending(siteId: String) = db.deletePending(id, siteId)
    fun pendingIds(): List<String> = db.pendingIds(id)
    fun archive(month: String): GamesDb.Archive? = db.archive(id, month)
    fun saveArchive(month: String, archive: GamesDb.Archive) = db.saveArchive(id, month, archive)

    fun saveOngoing(game: OngoingGame) = db.saveOngoing(id, game)
    fun ongoing(): List<OngoingGame> = db.ongoing(id)
    fun deleteOngoing(siteId: String) = db.deleteOngoing(id, siteId)

    /**
     * The game [record] has ended: its final version is stored in `games`
     * (positions indexed only now) and it leaves `ongoing` and `pending`,
     * all in one transaction. Returns false if it was already stored.
     */
    fun finish(record: GameRecord): Boolean = db.transaction {
        val stored = db.storeGame(id, record)
        db.deleteOngoing(id, record.siteId)
        db.deletePending(id, record.siteId)
        stored
    }
}

package io.github.cigizeta.aio64.games

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteStatement
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import io.github.cigizeta.aio64.chess.Color
import io.github.cigizeta.aio64.chess.Position
import io.github.cigizeta.aio64.chess.START_FEN
import io.github.cigizeta.aio64.lichess.OngoingGame
import io.github.cigizeta.aio64.lichess.Player
import io.github.cigizeta.aio64.review.Eval
import io.github.cigizeta.aio64.review.ReviewRules
import io.github.cigizeta.aio64.review.StoredReview
import io.github.cigizeta.aio64.settings.Account
import io.github.cigizeta.aio64.settings.Site
import java.nio.file.Files
import java.nio.file.Path

/**
 * Every account's games in one SQLite file, so that each list across
 * accounts is one exact query. Each game belongs to one account: a game
 * between two followed accounts is stored once per account, and the lists
 * show it once (see [games] and [gamesAt]). Deleting an account removes its
 * games, positions and sync state by cascade.
 *
 * SQLite itself comes compiled into androidx.sqlite's bundled driver, the
 * same code on the desktop and on the phone.
 *
 * Opened per operation (cheap): the sync writes through its own connection
 * while the screens read through theirs, which WAL mode allows. Only the
 * current format is known: after a format change, the developer deletes the
 * file and syncs again.
 */
class GamesDb(val file: Path) : AutoCloseable {
    private val conn: SQLiteConnection

    // Before init, which runs a transaction.
    private var depth = 0

    init {
        Files.createDirectories(file.toAbsolutePath().parent)
        conn = BundledSQLiteDriver().open(file.toAbsolutePath().toString())
        // A second connection writing (the background sync) makes this one
        // wait up to 10 s instead of failing at once.
        conn.execSQL("PRAGMA busy_timeout = 10000")
        // Off by default in SQLite, per connection: the cascades need it.
        conn.execSQL("PRAGMA foreign_keys = ON")
        prepareOnce()
    }

    /** The file's setup, once per file per process: on a new file, several
     * connections running it at once met "database is locked" at a fresh
     * install's first launch (switching to WAL needs the file alone and may
     * fail at once instead of waiting). */
    private fun prepareOnce() {
        val key = file.toAbsolutePath().normalize().toString()
        synchronized(prepared) {
            if (key in prepared) return
            conn.prepare("PRAGMA journal_mode = WAL").use { it.step() }
            // One transaction: another process (the `--check` task) waits on
            // the busy timeout instead of meeting half a schema.
            transaction {
                // Reviews made before the single level (a `level` column) are
                // dropped (developer, 2026-12-23): only a few test reviews existed.
                val leveled = conn.prepare("SELECT 1 FROM pragma_table_info('reviews') WHERE name = 'level'").use { it.step() }
                if (leveled) conn.execSQL("DROP TABLE reviews")
                // The engine's results once were kept by node budget (a `nodes`
                // column), the first ones without a score: their depth is not
                // known (2026-12-25), so they are searched again. The saved
                // reviews stay.
                val byNodes = conn.prepare("SELECT 1 FROM pragma_table_info('evals') WHERE name = 'nodes'").use { it.step() }
                if (byNodes) conn.execSQL("DROP TABLE evals")
                TABLES.forEach { conn.execSQL(it) }
                // The rules' version came later (2026-12-25): added, the
                // reviews kept, as made with older rules.
                val rules = conn.prepare("SELECT 1 FROM pragma_table_info('reviews') WHERE name = 'rules'").use { it.step() }
                if (!rules) conn.execSQL("ALTER TABLE reviews ADD COLUMN rules INTEGER NOT NULL DEFAULT 0")
                // The losses came later (2026-12-26): older reviews have none,
                // so no accuracy until they are made again.
                val losses = conn.prepare("SELECT 1 FROM pragma_table_info('reviews') WHERE name = 'losses'").use { it.step() }
                if (!losses) conn.execSQL("ALTER TABLE reviews ADD COLUMN losses TEXT")
                // Your rating came later (2026-12-24): added, not the table
                // dropped, whose rows tell which games ended meanwhile.
                val myRating = conn.prepare("SELECT 1 FROM pragma_table_info('ongoing') WHERE name = 'my_rating'").use { it.step() }
                if (!myRating) conn.execSQL("ALTER TABLE ongoing ADD COLUMN my_rating INTEGER")
            }
            prepared += key
        }
    }

    /** Runs [work] in one transaction: all of it is written, or none. A
     * transaction inside another is part of the outer one. */
    fun <T> transaction(work: () -> T): T {
        if (depth > 0) {
            depth++
            try { return work() } finally { depth-- }
        }
        conn.execSQL("BEGIN IMMEDIATE")
        depth = 1
        try {
            val result = work()
            conn.execSQL("COMMIT")
            return result
        } catch (e: Throwable) {
            runCatching { conn.execSQL("ROLLBACK") }
            throw e
        } finally {
            depth = 0
        }
    }

    /** A value of the whole database (e.g. the last sync's time), or null. */
    fun meta(key: String): String? = query("SELECT value FROM meta WHERE key = ?", key) { if (it.step()) it.getText(0) else null }

    fun setMeta(key: String, value: String) {
        update("INSERT OR REPLACE INTO meta (key, value) VALUES (?, ?)", key, value)
    }

    fun deleteMeta(key: String) {
        update("DELETE FROM meta WHERE key = ?", key)
    }

    /** When [account]'s last sync that ran to the end ended, its site's
     * other accounts synced with it included, in epoch milliseconds; null if
     * none ever did. Shown, and used for the daily sync, never to choose
     * what to read: a game finished during the sync may not be stored yet. */
    fun syncedAt(account: Account): Long? = meta(syncedKey(account))?.toLongOrNull()

    fun setSyncedAt(account: Account, time: Long) = setMeta(syncedKey(account), time.toString())

    /** The account's id, its row created if missing. */
    fun accountId(account: Account): Long {
        update("INSERT OR IGNORE INTO accounts (site, username) VALUES (?, ?)", account.site.key, account.username)
        return existingId(account)!!
    }

    private fun existingId(account: Account): Long? =
        query("SELECT id FROM accounts WHERE site = ? AND username = ?", account.site.key, account.username) {
            if (it.step()) it.getLong(0) else null
        }

    /** The account's side of the database, for the sync. */
    fun of(account: Account): AccountGames = AccountGames(this, account, accountId(account))

    /** Removes the account with its games, positions and sync state, then
     * gives the freed space back to the disk. */
    fun deleteAccount(account: Account) {
        val id = existingId(account) ?: return
        update("DELETE FROM accounts WHERE id = ?", id)
        // Keyed by name in meta, so not cascaded: an account added again
        // starts with no notifications on its first read.
        deleteMeta(listedKey(account))
        deleteMeta(syncedKey(account))
        closeStatements()
        conn.execSQL("VACUUM")
    }

    /** Removes the account's games beyond its [keep] most recent (by end
     * time), with their positions; returns how many were removed. They are
     * not fetched again: the Lichess cursor only moves forward, and a
     * complete Chess.com month is never fetched again. */
    fun keepMostRecent(account: Account, keep: Int): Int {
        val id = existingId(account) ?: return 0
        return update(
            """
            DELETE FROM games WHERE id IN (
              SELECT id FROM games WHERE account_id = ? ORDER BY ended_at DESC, id DESC LIMIT -1 OFFSET ?
            )
            """.trimIndent(),
            id, keep,
        )
    }

    fun countGames(account: Account): Int {
        val id = existingId(account) ?: return 0
        return query("SELECT count(*) FROM games WHERE account_id = ?", id) { it.step(); it.getLong(0).toInt() }
    }

    // --- Reading, across accounts ---

    /** Games matching [filter], newest first: [limit] of them after
     * skipping [offset]. Only games of [accounts] are listed, each game
     * once even when two of them played it (the first account's copy). */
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

        // One row per game (site and site id), the copy with the smallest
        // id; SQLite takes the bare columns from the row of MIN.
        val sql = """
            SELECT $SUMMARY, MIN(g.id) AS gid FROM games g JOIN accounts a ON a.id = g.account_id $REVIEW_JOIN
            WHERE ${where.joinToString(" AND ")}
            GROUP BY g.site, g.site_id
            ORDER BY g.ended_at DESC, gid DESC LIMIT ? OFFSET ?
        """.trimIndent()
        return query(sql, *args.toTypedArray(), limit, offset) { st -> buildList { while (st.step()) add(st.summary()) } }
    }

    /** Up to [limit] opponents of [accounts] whose name contains [text]
     * (ignoring case), one per site and name, most-played first. Followed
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
        return query(sql, *args.toTypedArray(), "%${text.trim()}%", limit) { st ->
            buildList {
                while (st.step()) {
                    val site = Site.entries.first { it.key == st.getText(0) }
                    add(OpponentSuggestion(site, st.getText(1), st.getLong(2).toInt()))
                }
            }
        }
    }

    /** The [limit] most recent games of [accounts] that reached the
     * position [hash], each once (even when two of them played it) at its
     * first ply there. */
    fun gamesAt(hash: Long, accounts: List<Account>, limit: Int): List<GameAt> {
        val where = mutableListOf("p.hash = ?")
        val args = mutableListOf<Any>(hash)
        accountsClause(accounts, where, args)
        // Every copy of a game has the same moves, so the same first ply.
        val sql = """
            SELECT $SUMMARY, MIN(p.ply), MIN(g.id) AS gid
            FROM positions p JOIN games g ON g.id = p.game_id JOIN accounts a ON a.id = g.account_id $REVIEW_JOIN
            WHERE ${where.joinToString(" AND ")}
            GROUP BY g.site, g.site_id ORDER BY g.ended_at DESC, gid DESC LIMIT ?
        """.trimIndent()
        return query(sql, *args.toTypedArray(), limit) { st ->
            buildList { while (st.step()) add(GameAt(st.summary(), st.getLong(SUMMARY_COLUMNS).toInt())) }
        }
    }

    /** The account's stored game with [siteId], or null. */
    fun game(account: Account, siteId: String): GameRecord? {
        val id = existingId(account) ?: return null
        return gameWhere("account_id = ? AND site_id = ?", account.site, siteId, id, siteId)
    }

    /** The stored game [siteId] on [site], whichever account's copy, or
     * null (the review queue knows games by site and ID). */
    fun game(site: Site, siteId: String): GameRecord? =
        gameWhere("site = ? AND site_id = ? ORDER BY id LIMIT 1", site, siteId, site.key, siteId)

    private fun gameWhere(where: String, site: Site, siteId: String, vararg args: Any): GameRecord? =
        query(
            """
            SELECT white, black, white_rating, black_rating, result, termination, time_control, rated,
              started_at, ended_at, initial_fen, moves
            FROM games WHERE $where
            """.trimIndent(),
            *args,
        ) { st ->
            if (!st.step()) return@query null
            GameRecord(
                site = site,
                siteId = siteId,
                white = st.getText(0),
                black = st.getText(1),
                whiteRating = st.intOrNull(2),
                blackRating = st.intOrNull(3),
                result = st.getText(4),
                termination = st.getText(5),
                timeControl = st.getText(6),
                rated = st.getLong(7) != 0L,
                startedAt = st.longOrNull(8),
                endedAt = st.getLong(9),
                initialFen = st.textOrNull(10),
                moves = st.getText(11).split(' ').filter { it.isNotEmpty() },
            )
        }

    /** The saved review of the game [siteId] on [site], or null. A game
     * between two followed accounts is stored twice; both copies carry the
     * same review (see [saveReview]). */
    fun review(site: Site, siteId: String): StoredReview? = query(
        """
        SELECT r.reviewed_at, r.classes, r.rules, r.losses FROM reviews r JOIN games g ON g.id = r.game_id
        WHERE g.site = ? AND g.site_id = ? ORDER BY r.reviewed_at DESC LIMIT 1
        """.trimIndent(),
        site.key, siteId,
    ) { st -> if (st.step()) StoredReview(st.getLong(0), st.getText(1), st.getLong(2).toInt(), st.textOrNull(3)) else null }

    /** Saves [review] for every stored copy of the game [siteId] on
     * [site]; false when the game is not stored. */
    fun saveReview(site: Site, siteId: String, review: StoredReview): Boolean = update(
        """
        INSERT OR REPLACE INTO reviews (game_id, reviewed_at, classes, rules, losses)
        SELECT id, ?, ?, ?, ? FROM games WHERE site = ? AND site_id = ?
        """.trimIndent(),
        review.reviewedAt, review.classes, review.rules, review.losses, site.key, siteId,
    ) > 0

    // --- The review queue: games by site and ID, first in, first out. ---

    /** Queues the game; false when it is not stored or already queued. */
    fun enqueue(site: Site, siteId: String, at: Long): Boolean {
        val game = game(site, siteId) ?: return false
        if (game.moves.size < ReviewRules.MIN_PLIES) return false
        return update("INSERT OR IGNORE INTO review_queue (site, site_id, queued_at) VALUES (?, ?, ?)", site.key, siteId, at) > 0
    }

    fun dequeue(site: Site, siteId: String) {
        update("DELETE FROM review_queue WHERE site = ? AND site_id = ?", site.key, siteId)
    }

    /** The queued games, oldest request first. */
    fun queue(): List<Pair<Site, String>> = query("SELECT site, site_id FROM review_queue ORDER BY queued_at, rowid") { st ->
        buildList {
            while (st.step()) {
                val site = Site.entries.firstOrNull { it.key == st.getText(0) } ?: continue
                add(site to st.getText(1))
            }
        }
    }

    // --- The games the user marked as studied, stored here or not. ---

    /** Marks the game as studied, or no longer so. */
    fun setStudied(site: Site, siteId: String, studied: Boolean, at: Long) {
        if (studied) {
            update("INSERT OR IGNORE INTO studied (site, site_id, studied_at) VALUES (?, ?, ?)", site.key, siteId, at)
        } else {
            update("DELETE FROM studied WHERE site = ? AND site_id = ?", site.key, siteId)
        }
    }

    fun studied(): Set<Pair<Site, String>> = query("SELECT site, site_id FROM studied") { st ->
        buildSet {
            while (st.step()) {
                val site = Site.entries.firstOrNull { it.key == st.getText(0) } ?: continue
                add(site to st.getText(1))
            }
        }
    }

    // --- The engine's results per position, shared by every review. ---

    fun eval(key: String, depth: Int, moves: String): Eval? = query(
        "SELECT cp, mate, pv FROM evals WHERE fen = ? AND moves = ? AND depth >= ? ORDER BY depth DESC LIMIT 1",
        key, moves, depth,
    ) { st ->
        if (!st.step()) return@query null
        Eval(st.intOrNull(0), st.intOrNull(1), st.getText(2).split(' ').filter { it.isNotEmpty() })
    }

    fun saveEval(key: String, depth: Int, moves: String, eval: Eval) {
        update(
            "INSERT OR REPLACE INTO evals (fen, moves, depth, cp, mate, pv) VALUES (?, ?, ?, ?, ?, ?)",
            key, moves, depth, eval.cp, eval.mate, eval.pv.joinToString(" "),
        )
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
    private var insertGameStatement: SQLiteStatement? = null
    private var insertPositionStatement: SQLiteStatement? = null

    private val insertGame: SQLiteStatement
        get() = insertGameStatement ?: conn.prepare(
            """
            INSERT OR IGNORE INTO games (account_id, site, site_id, white, black, white_rating, black_rating,
              result, termination, time_control, rated, started_at, ended_at, initial_fen, moves, speed)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """.trimIndent(),
        ).also { insertGameStatement = it }

    private val insertPosition: SQLiteStatement
        get() = insertPositionStatement
            ?: conn.prepare("INSERT OR IGNORE INTO positions (hash, game_id, ply) VALUES (?, ?, ?)")
                .also { insertPositionStatement = it }

    private fun closeStatements() {
        insertGameStatement?.close()
        insertPositionStatement?.close()
        insertGameStatement = null
        insertPositionStatement = null
    }

    internal fun storeGame(accountId: Long, g: GameRecord): Boolean {
        val st = insertGame
        st.reset()
        st.bindAll(
            accountId, g.site.key, g.siteId, g.white, g.black, g.whiteRating, g.blackRating, g.result, g.termination,
            g.timeControl, if (g.rated) 1 else 0, g.startedAt, g.endedAt, g.initialFen, g.moves.joinToString(" "),
            speedOf(g.timeControl).key,
        )
        st.step()
        if (changes() != 1) return false
        val id = query("SELECT last_insert_rowid()") { it.step(); it.getLong(0) }

        // Every position of the game, before each move and at the end. One
        // transaction (the caller's, or this one) keeps the many inserts fast.
        transaction {
            val pos = insertPosition
            var position = Position.fromFen(g.initialFen ?: START_FEN) ?: return@transaction
            for (ply in 0..g.moves.size) {
                pos.reset()
                pos.bindAll(position.zobrist, id, ply)
                pos.step()
                val next = g.moves.getOrNull(ply) ?: break
                position = position.play(position.moveFromUci(next) ?: break)
            }
        }
        return true
    }

    internal fun lichessCursor(accountId: Long): Long =
        query("SELECT lichess_cursor FROM accounts WHERE id = ?", accountId) { if (it.step()) it.getLong(0) else 0L }

    internal fun setLichessCursor(accountId: Long, cursor: Long) {
        update("UPDATE accounts SET lichess_cursor = ? WHERE id = ?", cursor, accountId)
    }

    internal fun addPending(accountId: Long, siteId: String, startedAt: Long) {
        update("INSERT OR IGNORE INTO pending (account_id, site_id, started_at) VALUES (?, ?, ?)", accountId, siteId, startedAt)
    }

    internal fun deletePending(accountId: Long, siteId: String) {
        update("DELETE FROM pending WHERE account_id = ? AND site_id = ?", accountId, siteId)
    }

    internal fun pendingIds(accountId: Long): List<String> =
        query("SELECT site_id FROM pending WHERE account_id = ?", accountId) { st -> buildList { while (st.step()) add(st.getText(0)) } }

    // --- Ongoing Lichess correspondence games ---

    /** Adds [game], or updates it as the ongoing list now shows it. */
    internal fun saveOngoing(accountId: Long, game: OngoingGame) {
        update(
            """
            INSERT OR REPLACE INTO ongoing (account_id, site_id, my_color, opponent, opponent_rating, rated,
              is_my_turn, seconds_left, fen, last_move, my_rating)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """.trimIndent(),
            accountId, game.gameId, if (game.myColor == Color.WHITE) "white" else "black", game.opponent.name,
            game.opponent.rating, if (game.rated) 1 else 0, if (game.isMyTurn) 1 else 0, game.secondsLeft, game.fen,
            game.lastMove, game.myRating,
        )
    }

    /** The account's ongoing games: your turn first, then the least time
     * left; unlimited games (no clock) after the timed ones. */
    internal fun ongoing(accountId: Long): List<OngoingGame> =
        query(
            """
            SELECT site_id, my_color, opponent, opponent_rating, rated, is_my_turn, seconds_left, fen, last_move, my_rating
            FROM ongoing WHERE account_id = ?
            ORDER BY is_my_turn DESC, seconds_left IS NULL, seconds_left, site_id
            """.trimIndent(),
            accountId,
        ) { st ->
            buildList {
                while (st.step()) {
                    add(
                        OngoingGame(
                            gameId = st.getText(0),
                            myColor = if (st.getText(1) == "white") Color.WHITE else Color.BLACK,
                            opponent = Player(st.getText(2), st.intOrNull(3)),
                            rated = st.getLong(4) != 0L,
                            isMyTurn = st.getLong(5) != 0L,
                            secondsLeft = st.longOrNull(6),
                            fen = st.getText(7),
                            lastMove = st.textOrNull(8),
                            myRating = st.intOrNull(9),
                        ),
                    )
                }
            }
        }

    internal fun deleteOngoing(accountId: Long, siteId: String) {
        update("DELETE FROM ongoing WHERE account_id = ? AND site_id = ?", accountId, siteId)
    }

    data class Archive(val etag: String?, val lastModified: String?, val complete: Boolean)

    internal fun archive(accountId: Long, month: String): Archive? =
        query("SELECT etag, last_modified, complete FROM archives WHERE account_id = ? AND month = ?", accountId, month) { st ->
            if (st.step()) Archive(st.textOrNull(0), st.textOrNull(1), st.getLong(2) != 0L) else null
        }

    internal fun saveArchive(accountId: Long, month: String, archive: Archive) {
        update(
            "INSERT OR REPLACE INTO archives (account_id, month, etag, last_modified, complete) VALUES (?, ?, ?, ?, ?)",
            accountId, month, archive.etag, archive.lastModified, if (archive.complete) 1 else 0,
        )
    }

    override fun close() {
        runCatching { closeStatements() }
        runCatching { conn.close() }
    }

    // --- Statements ---

    /** Prepares [sql] with [args] bound, and hands it to [read]. */
    private inline fun <T> query(sql: String, vararg args: Any?, read: (SQLiteStatement) -> T): T =
        conn.prepare(sql).use { st ->
            st.bindAll(*args)
            read(st)
        }

    /** Runs [sql] with [args] bound; returns the rows it changed. */
    private fun update(sql: String, vararg args: Any?): Int {
        query(sql, *args) { it.step() }
        return changes()
    }

    private fun changes(): Int = query("SELECT changes()") { it.step(); it.getLong(0).toInt() }

    private fun SQLiteStatement.bindAll(vararg args: Any?) {
        args.forEachIndexed { i, value ->
            val index = i + 1
            when (value) {
                null -> bindNull(index)
                is String -> bindText(index, value)
                is Int -> bindLong(index, value.toLong())
                is Long -> bindLong(index, value)
                else -> error("unsupported argument: $value")
            }
        }
    }

    private fun SQLiteStatement.intOrNull(column: Int): Int? = if (isNull(column)) null else getLong(column).toInt()
    private fun SQLiteStatement.longOrNull(column: Int): Long? = if (isNull(column)) null else getLong(column)
    private fun SQLiteStatement.textOrNull(column: Int): String? = if (isNull(column)) null else getText(column)

    private fun SQLiteStatement.summary() = GameSummary(
        account = Account(Site.entries.first { it.key == getText(0) }, getText(1)),
        siteId = getText(2),
        white = getText(3),
        black = getText(4),
        whiteRating = intOrNull(5),
        blackRating = intOrNull(6),
        result = getText(7),
        termination = getText(8),
        speed = Speed.entries.firstOrNull { it.key == getText(9) } ?: Speed.Daily,
        rated = getLong(10) != 0L,
        endedAt = getLong(11),
        thematic = !isNull(12),
        whiteMovesFirst = textOrNull(12)?.split(' ')?.getOrNull(1) != "b",
        reviewClasses = textOrNull(13),
        reviewable = getLong(14) != 0L,
        reviewLosses = textOrNull(15),
    )

    companion object {
        /** The file in the data folder. */
        const val FILE_NAME = "games.sqlite"

        /** The files already set up in this process, by absolute path. */
        private val prepared = mutableSetOf<String>()

        /** The meta key set once [account]'s ongoing list has been saved.
         * Lowercase, as usernames are compared without case. */
        internal fun listedKey(account: Account) = "ongoing-listed:${account.site.key}:${account.username.lowercase()}"

        private fun syncedKey(account: Account) = "synced:${account.site.key}:${account.username.lowercase()}"

        // The instr: two moves or more (ReviewRules.MIN_PLIES), that is a
        // space between them.
        private const val SUMMARY = "a.site, a.username, g.site_id, g.white, g.black, g.white_rating, " +
            "g.black_rating, g.result, g.termination, g.speed, g.rated, g.ended_at, g.initial_fen, r.classes, " +
            "instr(g.moves, ' ') > 0, r.losses"
        private const val SUMMARY_COLUMNS = 16

        /** Joined wherever [SUMMARY] is read: the game's review, if any.
         * Every copy of a game carries the same review, so the copy that
         * GROUP BY keeps has it. */
        private const val REVIEW_JOIN = "LEFT JOIN reviews r ON r.game_id = g.id"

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
            // Every position of every game by Zobrist hash, to find games by position.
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
            // `positions` feed the game lists, and no query there must ever
            // reach a game still being played. When a game ends, its final
            // version goes to `games` and its row here is deleted, in one
            // transaction (`finish`).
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
              my_rating INTEGER,
              PRIMARY KEY (account_id, site_id)
            ) WITHOUT ROWID
            """.trimIndent(),
            // Game review: one row per reviewed game, one class code per ply of
            // its main line in `classes`, and the version of the rules it was
            // made with (0: before there were versions). `losses`: what each
            // ply gave away, in ten-thousandths of a point, separated by
            // spaces, "-" for a forced move. Kept apart from
            // `games`, which is never rewritten; removed with its game.
            """
            CREATE TABLE IF NOT EXISTS reviews (
              game_id INTEGER PRIMARY KEY REFERENCES games (id) ON DELETE CASCADE,
              reviewed_at INTEGER NOT NULL,
              classes TEXT NOT NULL,
              rules INTEGER NOT NULL DEFAULT 0,
              losses TEXT
            )
            """.trimIndent(),
            // The games waiting for a review, by site and ID: a game between
            // two followed accounts is stored twice but queued once. A game
            // no longer stored (its account deleted) is dropped when reached.
            """
            CREATE TABLE IF NOT EXISTS review_queue (
              site TEXT NOT NULL,
              site_id TEXT NOT NULL,
              queued_at INTEGER NOT NULL,
              PRIMARY KEY (site, site_id)
            )
            """.trimIndent(),
            // The games the user marked as studied, by site and ID, not tied
            // to `games`: the mark is the user's own work, so it outlives the
            // game's account and is back if that is added again.
            """
            CREATE TABLE IF NOT EXISTS studied (
              site TEXT NOT NULL,
              site_id TEXT NOT NULL,
              studied_at INTEGER NOT NULL,
              PRIMARY KEY (site, site_id)
            ) WITHOUT ROWID
            """.trimIndent(),
            // The engine's result per searched position, shared by every review:
            // keyed by the FEN without its move number, the moves the search was
            // restricted to (empty: all), and the depth. The score is
            // the side to move's: `cp` or `mate`, the other null.
            """
            CREATE TABLE IF NOT EXISTS evals (
              fen TEXT NOT NULL,
              moves TEXT NOT NULL,
              depth INTEGER NOT NULL,
              cp INTEGER,
              mate INTEGER,
              pv TEXT NOT NULL,
              PRIMARY KEY (fen, moves, depth)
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
    fun count(): Int = db.countGames(account)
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
    /** Whether the ongoing list was ever saved (notifications start after it). */
    var listedOngoing: Boolean
        get() = db.meta(GamesDb.listedKey(account)) != null
        set(value) {
            if (value) db.setMeta(GamesDb.listedKey(account), "1") else db.deleteMeta(GamesDb.listedKey(account))
        }

    /** When the ongoing list was last read from Lichess and saved, in epoch
     * milliseconds; kept in the same entry as [listedOngoing]. Null when
     * never, or when saved before read times were kept (its value "1"). */
    var ongoingReadAt: Long?
        get() = db.meta(GamesDb.listedKey(account))?.toLongOrNull()?.takeIf { it > 1 }
        set(value) {
            if (value != null) db.setMeta(GamesDb.listedKey(account), value.toString()) else db.deleteMeta(GamesDb.listedKey(account))
        }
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

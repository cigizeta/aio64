package io.github.cigizeta.mentes.games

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
 * from either site.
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
        val version = getMeta("schema_version")
        if (version != null && version != SCHEMA_VERSION) rebuild()
        setMeta("schema_version", SCHEMA_VERSION)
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
              termination, time_control, rated, started_at, ended_at, initial_fen, moves, source)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """.trimIndent(),
        )
    }

    /** Stores a game; false if it was already stored. */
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
        st.setString(15, g.source)
        return st.executeUpdate() == 1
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

    /**
     * After a format change: every stored game is rebuilt from its source,
     * in one transaction, without contacting any site. Games that no longer
     * parse are dropped. meta, pending and archives are kept.
     */
    private fun rebuild() {
        val sources = conn.createStatement().use { s ->
            s.executeQuery("SELECT site, source FROM games").use { rs ->
                buildList { while (rs.next()) add(rs.getString(1) to rs.getString(2)) }
            }
        }
        transaction {
            conn.createStatement().use { s ->
                DROP_TABLES.forEach { s.execute(it) }
                GAME_TABLES.forEach { s.execute(it) }
            }
            for ((site, source) in sources) {
                val siteEnum = Site.entries.firstOrNull { it.key == site } ?: continue
                (reparse(siteEnum, source) as? Parsed.Game)?.let { storeGame(it.record) }
            }
        }
    }

    override fun close() {
        runCatching { conn.close() }
    }

    private fun PreparedStatement.setIntOrNull(index: Int, value: Int?) {
        if (value == null) setNull(index, Types.INTEGER) else setInt(index, value)
    }

    companion object {
        /** Bumped when the format changes: games are then rebuilt from each
         * game's stored source. */
        const val SCHEMA_VERSION = "1"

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
              source TEXT NOT NULL,
              UNIQUE (site, site_id)
            )
            """.trimIndent(),
            "CREATE INDEX IF NOT EXISTS games_ended_at ON games (ended_at)",
        )

        private val DROP_TABLES = listOf("DROP TABLE IF EXISTS games")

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

package io.github.cigizeta.mentes.games

import com.github.luben.zstd.ZstdInputStream
import io.github.cigizeta.mentes.chess.Pgn
import io.github.cigizeta.mentes.chess.PgnException
import io.github.cigizeta.mentes.chess.Position
import io.github.cigizeta.mentes.chess.START_FEN
import io.github.cigizeta.mentes.settings.DataDir
import java.io.BufferedReader
import java.io.InputStreamReader
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import java.security.MessageDigest
import java.sql.Connection
import java.sql.DriverManager
import java.sql.Types
import kotlin.system.exitProcess

/** Games per committed batch while loading; each batch prints one line. */
private const val LOAD_BATCH = 10_000

/** Games per committed batch while indexing positions. */
private const val POSITION_BATCH = 2_000

/**
 * Builds or extends the master database (master.sqlite in the data folder)
 * from PGN files, plain or zstd-compressed. Run by the Gradle tasks
 * buildMaster and appendMaster while the app is closed.
 *
 * Resumable: every batch is committed together with its progress, so
 * running the same command again continues where it stopped, and Ctrl+C
 * loses at most the batch in progress. The phases, recorded in meta:
 * load (games), positions (the Explorer's index rows), indexes, done.
 * There is no option to start over: delete the file by hand.
 */
fun main(args: Array<String>) {
    // The Gradle task appends the mode after the files given with --args.
    val mode = args.lastOrNull()
    // Git Bash style "/g/dir/file" is accepted as "G:/dir/file".
    val files = args.dropLast(1).map { Paths.get(it.replace(Regex("^/([a-zA-Z])/"), "$1:/")) }
    if (mode !in setOf("build", "append") || files.isEmpty()) {
        System.err.println("Usage: <file.pgn[.zst]>... (build|append)")
        exitProcess(2)
    }
    files.firstOrNull { !Files.isRegularFile(it) }?.let {
        System.err.println("Not a file: ${it.fileName}")
        exitProcess(2)
    }
    val dbFile = DataDir.path.resolve("master.sqlite")
    val exists = Files.exists(dbFile)
    if (mode == "append" && !exists) {
        System.err.println("No master database yet: run buildMaster first.")
        exitProcess(1)
    }
    MasterBuild(dbFile).use { b ->
        if (mode == "build" && b.built) {
            println("The master database is already built. To add files, run appendMaster; to start over, delete master.sqlite.")
            return
        }
        b.run(files)
    }
}

class MasterBuild(file: Path) : AutoCloseable {
    private val conn: Connection = DriverManager.getConnection("jdbc:sqlite:${file.toAbsolutePath()}")
    private val started = System.nanoTime()

    init {
        conn.createStatement().use { s ->
            s.execute("PRAGMA journal_mode = WAL")
            s.execute("PRAGMA synchronous = NORMAL")
            s.execute("PRAGMA cache_size = -262144")
            SCHEMA.forEach { s.execute(it) }
        }
    }

    /** True once a build or append has finished all its phases. */
    val built: Boolean get() = meta("built") == "1"

    fun run(files: List<Path>) {
        setMeta("phase", "load")
        for (f in files) load(f)
        setMeta("phase", "positions")
        positions()
        setMeta("phase", "indexes")
        indexes()
        setMeta("phase", "stats")
        stats()
        setMeta("phase", "done")
        setMeta("built", "1")
        val games = count("SELECT count(*) FROM games")
        println("Done in ${elapsed()}: $games games in the master database.")
    }

    // --- Phase 1: games ---

    private fun load(file: Path) {
        val name = file.fileName.toString()
        val row = fileRow(name)
        if (row?.finished == true) {
            println("[load] $name: already loaded (${row.read} games read), skipped.")
            return
        }
        var read = row?.read ?: 0L
        var added = row?.added ?: 0L
        var skipped = row?.skipped ?: 0L
        var rejected = row?.rejected ?: 0L
        if (read > 0) println("[load] $name: resuming after $read games.")
        val since = System.nanoTime()
        var readHere = 0L

        val insert = conn.prepareStatement(
            """
            INSERT OR IGNORE INTO games (key, white, black, white_elo, black_elo, result, date, event, site,
              round, eco, initial_fen, moves)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """.trimIndent(),
        )
        val batch = mutableListOf<String>()

        fun commit(finished: Boolean) {
            conn.autoCommit = false
            try {
                for (text in batch) {
                    val g = parse(text)
                    if (g == null) { rejected++; continue }
                    insert.setBytes(1, g.key)
                    insert.setString(2, g.white)
                    insert.setString(3, g.black)
                    insert.setIntOrNull(4, g.whiteElo)
                    insert.setIntOrNull(5, g.blackElo)
                    insert.setString(6, g.result)
                    insert.setString(7, g.date)
                    insert.setString(8, g.event)
                    insert.setString(9, g.site)
                    insert.setString(10, g.round)
                    insert.setString(11, g.eco)
                    insert.setString(12, g.initialFen)
                    insert.setString(13, g.moves.joinToString(" "))
                    if (insert.executeUpdate() == 1) added++ else skipped++
                }
                read += batch.size
                readHere += batch.size
                saveFileRow(name, read, added, skipped, rejected, finished)
                conn.commit()
            } catch (e: Throwable) {
                conn.rollback()
                throw e
            } finally {
                conn.autoCommit = true
            }
            batch.clear()
            val secs = (System.nanoTime() - since) / 1e9
            val rate = if (secs > 0) (readHere / secs).toLong() else 0
            println(
                "[load] $name: $read games read, $added added, $skipped duplicates, $rejected unreadable; " +
                    "${elapsed()}, $rate games/s",
            )
        }

        insert.use {
            reader(file).use { r ->
                val games = PgnSplitter(r)
                var toSkip = read
                while (toSkip > 0 && games.skip()) toSkip--
                while (true) {
                    val text = games.next() ?: break
                    batch += text
                    if (batch.size == LOAD_BATCH) commit(finished = false)
                }
                commit(finished = true)
            }
        }
    }

    private fun reader(file: Path): BufferedReader {
        val raw = Files.newInputStream(file).buffered(1 shl 20)
        val input = if (file.fileName.toString().endsWith(".zst")) ZstdInputStream(raw).buffered(1 shl 20) else raw
        return BufferedReader(InputStreamReader(input, Charsets.UTF_8), 1 shl 20)
    }

    private class Parsed(
        val key: ByteArray, val white: String, val black: String, val whiteElo: Int?, val blackElo: Int?,
        val result: String, val date: String?, val event: String?, val site: String?, val round: String?,
        val eco: String?, val initialFen: String?, val moves: List<String>,
    )

    /** One game's PGN as a row, or null if unreadable. Only the main line is kept. */
    private fun parse(text: String): Parsed? {
        val game = try {
            Pgn.read(text).firstOrNull()
        } catch (_: PgnException) {
            null
        } ?: return null
        val h = game.headers
        val moves = mutableListOf<String>()
        var node = game.tree.root
        while (true) {
            node = node.children.firstOrNull() ?: break
            moves += node.move!!.uci
        }
        val fen = game.tree.root.position.fen.takeIf { it != START_FEN }
        val white = h["White"] ?: "?"
        val black = h["Black"] ?: "?"
        val result = h["Result"]?.takeIf { it in RESULTS } ?: "*"
        val date = h["Date"]
        return Parsed(
            key = gameKey(white, black, date, result, fen, moves),
            white = white, black = black,
            whiteElo = h["WhiteElo"]?.toIntOrNull(), blackElo = h["BlackElo"]?.toIntOrNull(),
            result = result, date = date, event = h["Event"], site = h["Site"], round = h["Round"],
            eco = h["ECO"], initialFen = fen, moves = moves,
        )
    }

    // --- Phase 2: positions ---

    private fun positions() {
        var last = meta("positions_done")?.toLong() ?: 0L
        val total = count("SELECT count(*) FROM games WHERE id > $last")
        if (total == 0L) {
            println("[positions] nothing to index.")
            return
        }
        println("[positions] $total games to index.")
        val since = System.nanoTime()
        var done = 0L
        val select = conn.prepareStatement(
            """
            SELECT id, result, initial_fen, moves, max(coalesce(white_elo, 0), coalesce(black_elo, 0))
            FROM games WHERE id > ? ORDER BY id LIMIT ?
            """.trimIndent(),
        )
        val insert = conn.prepareStatement(
            "INSERT INTO positions (hash, top_elo, game_id, ply, next, result) VALUES (?, ?, ?, ?, ?, ?)",
        )
        select.use {
            insert.use {
                while (true) {
                    select.setLong(1, last)
                    select.setInt(2, POSITION_BATCH)
                    val rows = select.executeQuery().use { rs ->
                        buildList {
                            while (rs.next()) add(Row(rs.getLong(1), rs.getString(2), rs.getString(3), rs.getString(4), rs.getInt(5)))
                        }
                    }
                    if (rows.isEmpty()) break
                    conn.autoCommit = false
                    try {
                        for (row in rows) {
                            var position = Position.fromFen(row.fen ?: START_FEN) ?: continue
                            val moves = row.moves.split(' ').filter { it.isNotEmpty() }
                            val result = when (row.result) { "1-0" -> 0; "0-1" -> 2; else -> 1 }
                            // Each position before a move, with that move; the final one with none.
                            for (ply in 0..moves.size) {
                                val next = moves.getOrNull(ply)
                                insert.setLong(1, position.zobrist)
                                insert.setInt(2, row.topElo)
                                insert.setLong(3, row.id)
                                insert.setInt(4, ply)
                                if (next == null) insert.setNull(5, Types.VARCHAR) else insert.setString(5, next)
                                insert.setInt(6, result)
                                insert.addBatch()
                                if (next != null) position = position.play(position.moveFromUci(next) ?: break)
                            }
                        }
                        insert.executeBatch()
                        last = rows.last().id
                        setMeta("positions_done", last.toString())
                        conn.commit()
                    } catch (e: Throwable) {
                        conn.rollback()
                        throw e
                    } finally {
                        conn.autoCommit = true
                    }
                    done += rows.size
                    if (done % LOAD_BATCH < POSITION_BATCH || rows.size < POSITION_BATCH) {
                        val secs = (System.nanoTime() - since) / 1e9
                        val rate = if (secs > 0) (done / secs).toLong() else 0
                        println("[positions] $done of $total games; ${elapsed()}, $rate games/s")
                    }
                }
            }
        }
    }

    private class Row(val id: Long, val result: String, val fen: String?, val moves: String, val topElo: Int)

    // --- Phase 3: indexes ---

    private fun indexes() {
        for ((name, sql) in INDEXES) {
            if (count("SELECT count(*) FROM sqlite_master WHERE type = 'index' AND name = '$name'") > 0) {
                println("[indexes] $name: already built.")
                continue
            }
            println("[indexes] $name: building (one step; if stopped, it starts again)...")
            conn.createStatement().use { it.execute(sql) }
            println("[indexes] $name: built; ${elapsed()}")
        }
    }

    // --- Phase 4: move totals for frequent positions ---

    /**
     * Fills move_stats for every position reached by at least
     * [STATS_MIN_GAMES] games, counting each game once per move, by one
     * pass over the index in hash order. Rebuilt from scratch whenever games
     * were added since it was last finished; resumable by the last hash
     * done.
     */
    private fun stats() {
        val games = count("SELECT count(*) FROM games")
        if (meta("stats_games")?.toLong() == games) {
            println("[stats] up to date.")
            return
        }
        var last = meta("stats_last")?.toLong()
        if (meta("stats_for")?.toLong() != games) {
            conn.createStatement().use { it.execute("DELETE FROM move_stats") }
            setMeta("stats_for", games.toString())
            conn.createStatement().use { it.execute("DELETE FROM meta WHERE key = 'stats_last'") }
            last = null
        } else if (last != null) {
            println("[stats] resuming.")
        }
        val since = System.nanoTime()
        val sql = "SELECT hash, game_id, next, result FROM positions INDEXED BY positions_explorer" +
            (if (last != null) " WHERE hash > ?" else "") + " ORDER BY hash, top_elo DESC, game_id"
        val insert = conn.prepareStatement("INSERT INTO move_stats (hash, next, white, draws, black) VALUES (?, ?, ?, ?, ?)")

        var rows = 0L
        var hashesSinceCommit = 0
        var curHash: Long? = null
        var gamesAtHash = 0
        var curGame = -1L
        val gameMoves = HashSet<String>()
        var gameResult = 1
        val totals = HashMap<String, IntArray>()

        fun endGame() {
            for (m in gameMoves) totals.getOrPut(m) { IntArray(3) }[gameResult]++
            gameMoves.clear()
        }

        fun endHash() {
            endGame()
            val h = curHash ?: return
            if (gamesAtHash >= STATS_MIN_GAMES) {
                for ((next, c) in totals) {
                    insert.setLong(1, h)
                    insert.setString(2, next)
                    insert.setInt(3, c[0])
                    insert.setInt(4, c[1])
                    insert.setInt(5, c[2])
                    insert.addBatch()
                }
            }
            totals.clear()
            gamesAtHash = 0
            curGame = -1L
            hashesSinceCommit++
            if (hashesSinceCommit >= 100_000) {
                insert.executeBatch()
                setMeta("stats_last", h.toString())
                conn.commit()
                hashesSinceCommit = 0
                val secs = (System.nanoTime() - since) / 1e9
                println("[stats] $rows rows read; ${elapsed()}, ${if (secs > 0) (rows / secs).toLong() else 0} rows/s")
            }
        }

        // Reads from a second connection, so commits here do not end the read.
        val reader = DriverManager.getConnection(conn.metaData.url)
        conn.autoCommit = false
        try {
            reader.use { r ->
                r.prepareStatement(sql).use { st ->
                    if (last != null) st.setLong(1, last)
                    st.executeQuery().use { rs ->
                        while (rs.next()) {
                            rows++
                            val hash = rs.getLong(1)
                            if (hash != curHash) {
                                endHash()
                                curHash = hash
                            }
                            val game = rs.getLong(2)
                            if (game != curGame) {
                                endGame()
                                curGame = game
                                gamesAtHash++
                                gameResult = rs.getInt(4)
                            }
                            rs.getString(3)?.let { gameMoves += it }
                        }
                    }
                }
            }
            endHash()
            insert.executeBatch()
            setMeta("stats_games", games.toString())
            conn.commit()
        } catch (e: Throwable) {
            conn.rollback()
            throw e
        } finally {
            conn.autoCommit = true
            insert.close()
        }
        val n = count("SELECT count(*) FROM move_stats")
        println("[stats] done: $n moves in frequent positions; ${elapsed()}")
    }

    // --- Bookkeeping ---

    private class FileRow(val read: Long, val added: Long, val skipped: Long, val rejected: Long, val finished: Boolean)

    private fun fileRow(name: String): FileRow? =
        conn.prepareStatement("SELECT games_read, added, skipped, rejected, finished FROM files WHERE name = ?").use { st ->
            st.setString(1, name)
            st.executeQuery().use { rs ->
                if (rs.next()) FileRow(rs.getLong(1), rs.getLong(2), rs.getLong(3), rs.getLong(4), rs.getInt(5) != 0) else null
            }
        }

    private fun saveFileRow(name: String, read: Long, added: Long, skipped: Long, rejected: Long, finished: Boolean) {
        conn.prepareStatement(
            "INSERT OR REPLACE INTO files (name, games_read, added, skipped, rejected, finished) VALUES (?, ?, ?, ?, ?, ?)",
        ).use { st ->
            st.setString(1, name)
            st.setLong(2, read)
            st.setLong(3, added)
            st.setLong(4, skipped)
            st.setLong(5, rejected)
            st.setInt(6, if (finished) 1 else 0)
            st.executeUpdate()
        }
    }

    private fun meta(key: String): String? = conn.prepareStatement("SELECT value FROM meta WHERE key = ?").use { st ->
        st.setString(1, key)
        st.executeQuery().use { rs -> if (rs.next()) rs.getString(1) else null }
    }

    private fun setMeta(key: String, value: String) {
        conn.prepareStatement("INSERT OR REPLACE INTO meta (key, value) VALUES (?, ?)").use { st ->
            st.setString(1, key)
            st.setString(2, value)
            st.executeUpdate()
        }
    }

    private fun count(sql: String): Long = conn.createStatement().use { s -> s.executeQuery(sql).use { rs -> rs.next(); rs.getLong(1) } }

    private fun elapsed(): String {
        val s = (System.nanoTime() - started) / 1_000_000_000
        return "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60)
    }

    override fun close() {
        runCatching { conn.close() }
    }

    private fun java.sql.PreparedStatement.setIntOrNull(index: Int, value: Int?) {
        if (value == null) setNull(index, Types.INTEGER) else setInt(index, value)
    }

    companion object {
        private val RESULTS = setOf("1-0", "0-1", "1/2-1/2", "*")

        /** Duplicates: the same players, date, result, start and moves. */
        fun gameKey(white: String, black: String, date: String?, result: String, fen: String?, moves: List<String>): ByteArray {
            val md = MessageDigest.getInstance("SHA-256")
            val text = listOf(white, black, date ?: "", result, fen ?: "", moves.joinToString(" ")).joinToString("\u0000")
            return md.digest(text.toByteArray(Charsets.UTF_8)).copyOf(16)
        }

        private val SCHEMA = listOf(
            "CREATE TABLE IF NOT EXISTS meta (key TEXT PRIMARY KEY, value TEXT NOT NULL) WITHOUT ROWID",
            // Per PGN file (by name): games read so far, and the counts.
            """
            CREATE TABLE IF NOT EXISTS files (
              name TEXT PRIMARY KEY,
              games_read INTEGER NOT NULL,
              added INTEGER NOT NULL,
              skipped INTEGER NOT NULL,
              rejected INTEGER NOT NULL,
              finished INTEGER NOT NULL
            ) WITHOUT ROWID
            """.trimIndent(),
            // The main line only, as UCI moves. key: see gameKey.
            """
            CREATE TABLE IF NOT EXISTS games (
              id INTEGER PRIMARY KEY,
              key BLOB NOT NULL UNIQUE,
              white TEXT NOT NULL,
              black TEXT NOT NULL,
              white_elo INTEGER,
              black_elo INTEGER,
              result TEXT NOT NULL,
              date TEXT,
              event TEXT,
              site TEXT,
              round TEXT,
              eco TEXT,
              initial_fen TEXT,
              moves TEXT NOT NULL
            )
            """.trimIndent(),
            // Every position of every game, before each move (next) and at
            // the end (next NULL). top_elo: the stronger player's rating (0
            // if neither is rated); result: 0 White won, 1 drawn, 2 Black
            // won. Both copied from the game so the Explorer reads only the
            // index. Indexed after the bulk load (INDEXES).
            """
            CREATE TABLE IF NOT EXISTS positions (
              hash INTEGER NOT NULL,
              top_elo INTEGER NOT NULL,
              game_id INTEGER NOT NULL,
              ply INTEGER NOT NULL,
              next TEXT,
              result INTEGER NOT NULL
            )
            """.trimIndent(),
            // Per move, the games' results from White's side, for positions
            // reached by at least STATS_MIN_GAMES games; rarer positions
            // are counted from the index at once.
            """
            CREATE TABLE IF NOT EXISTS move_stats (
              hash INTEGER NOT NULL,
              next TEXT NOT NULL,
              white INTEGER NOT NULL,
              draws INTEGER NOT NULL,
              black INTEGER NOT NULL,
              PRIMARY KEY (hash, next)
            ) WITHOUT ROWID
            """.trimIndent(),
        )

        /** Positions with at least this many games get move_stats rows. */
        const val STATS_MIN_GAMES = 50

        // Covering, in the order the Explorer lists games: by position, the
        // stronger player's rating first; so the top games are the first
        // entries, and the moves of rare positions are read from it too.
        private val INDEXES = listOf(
            "positions_explorer" to
                "CREATE INDEX positions_explorer ON positions (hash, top_elo DESC, game_id, ply, next, result)",
        )
    }
}

/**
 * Splits a PGN stream into games without parsing them: a game ends where
 * a tag line follows its movetext.
 */
internal class PgnSplitter(private val reader: BufferedReader) {
    private var pending: String? = null

    /** The next game's text, or null at the end. */
    fun next(): String? {
        val sb = StringBuilder()
        return if (read { sb.append(it).append('\n') }) sb.toString() else null
    }

    /** Skips the next game; false at the end. */
    fun skip(): Boolean = read {}

    private inline fun read(take: (String) -> Unit): Boolean {
        var any = false
        var inMoves = false
        while (true) {
            val line = pending?.also { pending = null } ?: reader.readLine() ?: return any
            val trimmed = line.trimStart()
            if (trimmed.startsWith('[') && inMoves) {
                pending = line
                return true
            }
            if (trimmed.isNotEmpty()) {
                any = true
                if (!trimmed.startsWith('[') && !trimmed.startsWith('%')) inMoves = true
            }
            take(line)
        }
    }
}

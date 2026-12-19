package io.github.cigizeta.aio64.bookgen

import com.github.luben.zstd.ZstdOutputStream
import io.github.cigizeta.aio64.book.MoveCounts
import io.github.cigizeta.aio64.book.Polyglot
import io.github.cigizeta.aio64.chess.Position
import java.io.File
import java.io.OutputStream
import java.util.zip.GZIPOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import org.apache.commons.compress.archivers.sevenz.SevenZOutputFile
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorOutputStream
import org.tukaani.xz.LZMA2Options
import org.tukaani.xz.XZOutputStream

class BookGenTest {
    private fun read(pgn: String): List<RawGame> {
        val stream = PgnStream(pgn.reader())
        return generateSequence { stream.next() }.toList()
    }

    private fun game(moves: String, result: String = "1-0", whiteElo: Int? = null, blackElo: Int? = null): RawGame =
        RawGame(
            buildMap {
                put("Result", result)
                whiteElo?.let { put("WhiteElo", "$it") }
                blackElo?.let { put("BlackElo", "$it") }
            },
            moves.split(' ').filter { it.isNotEmpty() },
        )

    /** A small table: no need for 256 MB here. */
    private fun counted(games: List<RawGame>, minGames: Int = 1, tableBits: Int = 16) =
        count(minGames, tableBits) { action -> games.forEach(action) }

    private fun Counted.at(vararg uci: String): Map<String, MoveCounts> {
        val position = uci.fold(Position.start()) { p, m -> p.play(p.moveFromUci(m)!!) }
        val key = Polyglot.key(position)
        val names = position.legalMoves.associate { Polyglot.encodeMove(position, it) to it.uci }
        return moves.filter { it.key == key }.associateBy { names.getValue(it.move) }
    }

    // Reading

    @Test
    fun onlyTagsAndTheMainLineAreKept() {
        val games = read(
            """
            [Event "A \"quoted\" name [with brackets]"]
            [WhiteElo "2500"]
            [Result "1/2-1/2"]

            1. e4 {a comment with [Event "x"] and (more)} e5 (1... c5 2. Nf3 (2. c3 d5) 2... d6 1-0) 2.Nf3 $1 Nc6!? ; to the end
            % an escaped line
            3. Bb5 !? a6 1/2-1/2
            """.trimIndent(),
        )
        val game = games.single()
        assertEquals(listOf("e4", "e5", "Nf3", "Nc6!?", "Bb5", "a6"), game.moves)
        assertEquals("A \"quoted\" name [with brackets]", game.tags["Event"])
        assertEquals(Result.DRAW, game.result)
        assertEquals(2500, game.whiteElo)
        assertEquals(null, game.blackElo)
    }

    @Test
    fun gamesAreSplitWithoutBlankLinesAndWithoutResults() {
        val games = read("\u00EF\u00BB\u00BF[White \"A\"]\r\n1. e4 *\r\n[White \"B\"]\r\n1. d4 d5\r\n[White \"C\"]\r\n\r\n1-0\r\n\r\n[White \"D\"]\r\n1. c4")
        assertEquals(listOf("A", "B", "C", "D"), games.map { it.tags["White"] })
        assertEquals(listOf(listOf("e4"), listOf("d4", "d5"), emptyList(), listOf("c4")), games.map { it.moves })
    }

    @Test
    fun variantsAndOtherStartsAreRecognized() {
        fun tags(vararg tags: Pair<String, String>) = RawGame(mapOf(*tags), emptyList())
        assertTrue(tags("Variant" to "Crazyhouse").isVariant)
        assertTrue(!tags("Variant" to "Standard").isVariant)
        assertTrue(tags("FEN" to "4k3/8/8/8/8/8/8/4K2R w K - 0 1").isOtherStart)
        assertTrue(!tags("FEN" to "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1").isOtherStart)
        assertTrue(!tags().isOtherStart)
    }

    @Test
    fun everyKindOfFileGivesTheSameGames() {
        val folder = kotlin.io.path.createTempDirectory("bookgen").toFile()
        try {
            val one = "[White \"A\"]\n\n1. e4 e5 1-0\n"
            val two = "[White \"B\"]\n\n1. d4 d5 0-1\n"
            val whole = (one + "\n" + two).encodeToByteArray()
            fun compressed(name: String, wrap: (OutputStream) -> OutputStream) =
                File(folder, name).also { file -> wrap(file.outputStream()).use { it.write(whole) } }

            val files = listOf(
                compressed("games.pgn") { it },
                compressed("games.pgn.gz") { GZIPOutputStream(it) },
                compressed("games.pgn.zst") { ZstdOutputStream(it) },
                compressed("games.pgn.bz2") { BZip2CompressorOutputStream(it) },
                compressed("games.pgn.xz") { XZOutputStream(it, LZMA2Options()) },
                // Archives: two files, and one that is not PGN.
                File(folder, "games.zip").also { file ->
                    ZipOutputStream(file.outputStream()).use { zip ->
                        for ((name, text) in listOf("1.pgn" to one, "readme.txt" to "1. c4 *", "more/2.PGN" to two)) {
                            zip.putNextEntry(ZipEntry(name))
                            zip.write(text.encodeToByteArray())
                            zip.closeEntry()
                        }
                    }
                },
                File(folder, "games.7z").also { file ->
                    SevenZOutputFile(file).use { archive ->
                        for ((name, text) in listOf("1.pgn" to one, "readme.txt" to "1. c4 *", "2.pgn" to two)) {
                            val source = File(folder, "source").also { it.writeText(text) }
                            archive.putArchiveEntry(archive.createArchiveEntry(source, name))
                            archive.write(text.encodeToByteArray())
                            archive.closeArchiveEntry()
                        }
                    }
                },
            )
            for (file in files) {
                val collection = Collection(file)
                assertEquals("games", collection.name)
                val games = mutableListOf<RawGame>()
                collection.forEachGame { games += it }
                assertEquals(listOf("A" to listOf("e4", "e5"), "B" to listOf("d4", "d5")), games.map { it.tags["White"] to it.moves }, file.name)
            }
            assertFailsWith<InputException> { Collection(File(folder, "games.rar").also { it.writeText("") }) }
            assertFailsWith<InputException> { Collection(File(folder, "absent.pgn")) }
        } finally {
            folder.deleteRecursively()
        }
    }

    // Counting

    @Test
    fun resultsAndTheMoversRatingsAreCounted() {
        val counted = counted(
            listOf(
                game("e4 c5", "1-0", whiteElo = 2400, blackElo = 2600),
                game("e4 c5", "1/2-1/2", whiteElo = 2501),
                game("e4 e5", "0-1", blackElo = 2700),
                game("d4", "*"),
            ),
        )
        val start = counted.at()
        val e4 = start.getValue("e2e4")
        assertEquals(listOf(3, 1, 1, 1, 2, 2451), listOf(e4.games, e4.white, e4.draws, e4.black, e4.rated, e4.rating))
        val c5 = counted.at("e2e4").getValue("c7c5")
        assertEquals(listOf(2, 1, 1, 0, 1, 2600), listOf(c5.games, c5.white, c5.draws, c5.black, c5.rated, c5.rating))
        val d4 = start.getValue("d2d4")
        assertEquals(listOf(1, 0, 0, 0, 0, 0), listOf(d4.games, d4.white, d4.draws, d4.black, d4.rated, d4.rating))
    }

    @Test
    fun aRepeatedPositionCountsOncePerGameAndTranspositionsPool() {
        val repeated = counted(listOf(game("Nf3 Nf6 Ng1 Ng8 Nf3 Nf6 Ng1 Ng8 e4")))
        assertEquals(mapOf("g1f3" to 1, "e2e4" to 1), repeated.at().mapValues { it.value.games })
        val transposed = counted(listOf(game("d4 d5 c4 e6"), game("c4 d5 d4 e6")))
        assertEquals(2, transposed.at("d2d4", "d7d5", "c2c4").getValue("e7e6").games)
    }

    @Test
    fun aGameCountsUpToAnUnreadableMoveAndOthersAreSkipped() {
        val counted = counted(
            listOf(
                game("e4 e5 Ke4 Nf6"),
                game("e4"),
                RawGame(mapOf("Variant" to "Atomic"), listOf("e4")),
                RawGame(mapOf("FEN" to "4k3/8/8/8/8/8/4P3/4K3 w - - 0 1"), listOf("e4")),
            ),
        )
        assertEquals(listOf(2, 1, 1, 1), listOf(counted.games, counted.cut, counted.otherStart, counted.variants))
        assertEquals(2, counted.at().getValue("e2e4").games)
        assertEquals(2, counted.moves.size)
    }

    /** Against a plain count, with so few counters that they all collide. */
    @Test
    fun theTablesSizeNeverChangesTheResult() {
        val random = Random(1)
        val games = List(600) {
            var position = Position.start()
            val moves = mutableListOf<String>()
            repeat(20) {
                val legal = position.legalMoves
                if (legal.isEmpty()) return@repeat
                val move = legal[random.nextInt(minOf(3, legal.size))]
                moves += position.san(move)
                position = position.play(move)
            }
            RawGame(emptyMap(), moves)
        }
        val plain = HashMap<Pair<Long, String>, Int>()
        for (game in games) {
            var position = Position.start()
            val seen = HashSet<Pair<Long, String>>()
            for (san in game.moves) {
                val move = position.legalMoves.first { position.san(it) == san }
                if (seen.add(Polyglot.key(position) to move.uci)) plain.merge(Polyglot.key(position) to move.uci, 1, Int::plus)
                position = position.play(move)
            }
        }
        for (minGames in listOf(1, 10)) {
            val expected = plain.filterValues { it >= minGames }
            assertTrue(expected.isNotEmpty())
            val wide = counted(games, minGames)
            assertEquals(expected.size, wide.moves.size)
            assertEquals(expected.values.sorted(), wide.moves.map { it.games }.sorted())
            assertEquals(wide.moves, counted(games, minGames, tableBits = 4).moves)
        }
    }

    @Test
    fun aMinimumAboveTheCountersLimitHolds() {
        val counted = counted(List(300) { game("e4") } + List(299) { game("d4") }, minGames = 300)
        assertEquals(mapOf("e2e4" to 300), counted.at().mapValues { it.value.games })
    }

    // The command line

    @Test
    fun theCommandLineIsRead() {
        assertEquals(10, Options.parse(listOf("games.pgn")).minGames)
        val options = Options.parse(listOf("--min-games", "25", "games.pgn"))
        assertEquals("games.pgn" to 25, options.file to options.minGames)
        for (bad in listOf(emptyList(), listOf("a.pgn", "b.pgn"), listOf("a.pgn", "--min-games"), listOf("a.pgn", "--min-games", "0"), listOf("a.pgn", "--other"))) {
            assertFailsWith<InputException> { Options.parse(bad) }
        }
    }
}

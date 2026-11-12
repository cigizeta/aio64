package io.github.cigizeta.mentes.games

import java.io.BufferedReader
import java.io.StringReader
import java.nio.file.Files
import java.sql.DriverManager
import kotlin.test.Test
import kotlin.test.assertEquals

class MasterBuildTest {
    private val pgn = """
        [Event "A"]
        [White "W1"]
        [Black "B1"]
        [Date "2020.01.01"]
        [Result "1-0"]

        1. e4 e5 2. Nf3 {a comment} Nc6 (2... d6) 1-0

        [Event "B"]
        [White "W2"]
        [Black "B2"]
        [Date "2020.01.02"]
        [Result "1/2-1/2"]

        1. d4 d5
        2. c4 1/2-1/2
        [Event "A again"]
        [White "W1"]
        [Black "B1"]
        [Date "2020.01.01"]
        [Result "1-0"]

        1. e4 e5 2. Nf3 Nc6 1-0

        [Event "Broken"]
        [White "X"]
        [Black "Y"]
        [Result "*"]

        1. e5 *
    """.trimIndent()

    @Test
    fun splitsGamesWithoutParsing() {
        val s = PgnSplitter(BufferedReader(StringReader(pgn)))
        assertEquals(true, s.skip())
        val second = s.next()!!
        assertEquals(true, second.contains("W2") && second.contains("2. c4"))
        assertEquals(true, s.next()!!.contains("A again"))
        assertEquals(true, s.next()!!.contains("Broken"))
        assertEquals(null, s.next())
    }

    @Test
    fun buildsSkipsDuplicatesAndResumes() {
        val dir = Files.createTempDirectory("mentes-master-test")
        val file = dir.resolve("games.pgn")
        Files.writeString(file, pgn)
        val db = dir.resolve("master.sqlite")

        MasterBuild(db).use { it.run(listOf(file)) }
        // Running again: the file is already loaded, nothing changes.
        MasterBuild(db).use {
            assertEquals(true, it.built)
            it.run(listOf(file))
        }

        DriverManager.getConnection("jdbc:sqlite:$db").use { c ->
            fun q(sql: String) = c.createStatement().use { s -> s.executeQuery(sql).use { rs -> rs.next(); rs.getLong(1) } }
            assertEquals(2, q("SELECT count(*) FROM games"))
            assertEquals(1, q("SELECT skipped FROM files"))
            assertEquals(1, q("SELECT rejected FROM files"))
            // 5 positions for the 4-ply game (main line only), 4 for the 3-ply one.
            assertEquals(9, q("SELECT count(*) FROM positions"))
            assertEquals(1, q("SELECT count(*) FROM sqlite_master WHERE name = 'positions_explorer'"))
        }
    }
}

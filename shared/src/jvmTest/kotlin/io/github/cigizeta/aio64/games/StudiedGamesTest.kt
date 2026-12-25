package io.github.cigizeta.aio64.games

import io.github.cigizeta.aio64.chess.GameTree
import io.github.cigizeta.aio64.chess.Trees
import io.github.cigizeta.aio64.settings.Account
import io.github.cigizeta.aio64.settings.Site
import io.github.cigizeta.aio64.ui.AnalysisState
import kotlinx.coroutines.runBlocking
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class StudiedGamesTest {
    private val me = Account(Site.Lichess, "Alice")

    private val record = GameRecord(
        site = Site.Lichess, siteId = "g1", white = "Alice", black = "Bob", whiteRating = 1500, blackRating = 1500,
        result = "1-0", termination = "resignation", timeControl = "3d", rated = true,
        startedAt = 0, endedAt = 1_000, initialFen = null, moves = listOf("e2e4", "e7e5", "g1f3"),
    )

    private fun file() = Files.createTempDirectory("aio64-studied-test").resolve(GamesDb.FILE_NAME)

    @Test
    fun aMarkIsSetAndCleared() {
        GamesDb(file()).use { db ->
            assertTrue(db.studied().isEmpty())
            db.setStudied(Site.Lichess, "g1", true, 1)
            // Marked twice: one mark. The same ID on the other site is
            // another game.
            db.setStudied(Site.Lichess, "g1", true, 2)
            db.setStudied(Site.ChessCom, "g1", true, 3)
            assertEquals(setOf(Site.Lichess to "g1", Site.ChessCom to "g1"), db.studied())
            db.setStudied(Site.Lichess, "g1", false, 4)
            assertEquals(setOf(Site.ChessCom to "g1"), db.studied())
        }
    }

    @Test
    fun aMarkOutlivesItsGamesAccount() {
        GamesDb(file()).use { db ->
            db.of(me).storeGame(record)
            db.setStudied(Site.Lichess, "g1", true, 1)
            db.deleteAccount(me)
            assertNull(db.game(Site.Lichess, "g1"))
            assertEquals(setOf(Site.Lichess to "g1"), db.studied())
        }
    }

    @Test
    fun theBoardFollowsTheMark() = runBlocking {
        val file = file()
        fun state() = AnalysisState(Trees(GameTree())).also { it.games = LocalGames({ listOf(me) }, file) }
        val state = state()
        // An analysis is no finished game: nothing to mark.
        assertNull(state.isStudied())
        state.markStudied(true)
        assertTrue(state.studiedGames.isEmpty())

        state.openPlayed(record)
        assertEquals(false, state.isStudied())
        state.markStudied(true)
        assertEquals(true, state.isStudied())

        // The app opened again.
        val later = state()
        later.loadStudied()
        later.openPlayed(record)
        assertEquals(true, later.isStudied())
        later.markStudied(false)
        assertEquals(false, later.isStudied())
        assertTrue(later.games!!.studied().isEmpty())
    }
}

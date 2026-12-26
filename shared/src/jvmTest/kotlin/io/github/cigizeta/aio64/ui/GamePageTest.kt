package io.github.cigizeta.aio64.ui

import io.github.cigizeta.aio64.chess.Color
import io.github.cigizeta.aio64.chess.GameRef
import io.github.cigizeta.aio64.chess.GameTree
import io.github.cigizeta.aio64.chess.LiveGame
import io.github.cigizeta.aio64.chess.Trees
import io.github.cigizeta.aio64.chess.WatchedGame
import io.github.cigizeta.aio64.games.key
import io.github.cigizeta.aio64.settings.Site
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** The game's page that ☰ opens. */
class GamePageTest {
    private fun page(tree: GameTree) = AnalysisState(Trees(tree)).gamePage()
    private fun finished(site: Site, id: String) = GameTree(ref = GameRef(site.key, id))

    @Test
    fun aFinishedGameHasItsSitesPage() {
        assertEquals(Site.Lichess to "https://lichess.org/abcd1234", page(finished(Site.Lichess, "abcd1234")))
        assertEquals(Site.ChessCom to "https://www.chess.com/game/live/123", page(finished(Site.ChessCom, "live/123")))
        assertEquals(Site.ChessCom to "https://www.chess.com/game/daily/9", page(finished(Site.ChessCom, "daily/9")))
        // Stored without its address.
        assertNull(page(finished(Site.ChessCom, "0b1c-22")))
    }

    /** TV's ☰ is never empty: with a human playing, this is all it has. */
    @Test
    fun aWatchedGameAlwaysHasOne() {
        for (betweenBots in listOf(true, false)) for (over in listOf(true, false)) {
            val tree = GameTree().also { it.watched = WatchedGame("g1", betweenBots, over) }
            assertEquals(Site.Lichess to "https://lichess.org/g1", page(tree))
        }
    }

    @Test
    fun anAnalysisAndYourOngoingGameHaveNone() {
        assertNull(page(GameTree()))
        assertNull(page(GameTree(ref = GameRef(Site.Lichess.key, "g1"), live = LiveGame("g1", Color.WHITE))))
    }
}

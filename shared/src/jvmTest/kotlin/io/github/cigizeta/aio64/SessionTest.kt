package io.github.cigizeta.aio64

import io.github.cigizeta.aio64.chess.Color
import io.github.cigizeta.aio64.chess.GameRef
import io.github.cigizeta.aio64.chess.GameTree
import io.github.cigizeta.aio64.chess.LiveGame
import io.github.cigizeta.aio64.chess.Trees
import io.github.cigizeta.aio64.chess.moveFromSan
import io.github.cigizeta.aio64.settings.Account
import io.github.cigizeta.aio64.settings.SessionStore
import io.github.cigizeta.aio64.settings.Site
import io.github.cigizeta.aio64.ui.HomeTab
import io.github.cigizeta.aio64.ui.ListScroll
import io.github.cigizeta.aio64.ui.PortraitPlace
import io.github.cigizeta.aio64.ui.PortraitTab
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SessionTest {
    private fun GameTree.playSan(vararg sans: String) {
        for (san in sans) play(assertNotNull(current.position.moveFromSan(san), san))
    }

    @Test
    fun treesRoundTripThroughFile() {
        val analysis = GameTree()
        analysis.playSan("e4", "e5", "Nf3")
        analysis.back()
        analysis.back()
        analysis.playSan("c5", "Nf3") // variation, current inside it
        analysis.flipped = true

        val headers = mapOf("White" to "Alice", "Black" to "Bob", "Result" to "1-0")
        val played = GameTree.fromUci(null, listOf("d2d4", "d7d5"), headers, GameRef("lichess", "abcd1234"))!!

        val trees = Trees.of(listOf(analysis, played), current = 0)
        val dir = Files.createTempDirectory("aio64-session-test")
        val window = SavedWindow(10f, 20f, 800f, 600f, maximized = true)
        SessionStore(dir).save(trees.toSession(window))

        val loaded = assertNotNull(SessionStore(dir).load())
        assertEquals(window, loaded.window)
        val restored = assertNotNull(loaded.restoreTrees())
        assertEquals(2, restored.list.size)
        assertEquals(0, restored.currentIndex)

        val a = restored.list[0]
        assertTrue(a.flipped)
        assertEquals(listOf("e4", "c5", "Nf3"), a.current.path().map { it.san })
        assertEquals(listOf("e4", "e5", "Nf3"), a.end.path().map { it.san })

        val p = restored.list[1]
        assertEquals(GameRef("lichess", "abcd1234"), p.ref)
        assertEquals("Alice vs Bob, 1-0", restored.label(1))
        assertTrue(p.current === p.root)
    }

    @Test
    fun finishedGamesPageAndAccountRoundTrip() {
        val dir = Files.createTempDirectory("aio64-session-test")
        val account = Account(Site.Lichess, "Alice")
        val session = Trees.of(listOf(GameTree()), current = 0).toSession(null)
            .copy(finishedPage = 3, finishedAccount = account)
        SessionStore(dir).save(session)
        val loaded = assertNotNull(SessionStore(dir).load())
        assertEquals(3, loaded.finishedPage)
        assertEquals(account, loaded.finishedAccount)
    }

    @Test
    fun theAnalysisBoardAndTheFinishedGamesKeepTheirOwnTabs() {
        val dir = Files.createTempDirectory("aio64-session-test")
        SessionStore(dir).save(Session(analysisTab = "AskAi", finishedTab = "Review"))
        val loaded = assertNotNull(SessionStore(dir).load())
        assertEquals(PortraitTab.AskAi, loaded.tabOfAnalysis())
        assertEquals(PortraitTab.Review, loaded.tabOfFinished())
    }

    @Test
    fun anOlderSessionsTabIsTheAnalysisBoardsButNeverGameReview() {
        assertEquals(PortraitTab.Explorer, Session(analysisTab = "Explorer").tabOfAnalysis())
        assertEquals(PortraitTab.Moves, Session(analysisTab = "Explorer").tabOfFinished())
        assertEquals(PortraitTab.Moves, Session(analysisTab = "Review").tabOfAnalysis())
        assertEquals(PortraitTab.Moves, Session().tabOfAnalysis())
    }

    @Test
    fun portraitPlaceRoundTrips() {
        val dir = Files.createTempDirectory("aio64-session-test")
        val place = PortraitPlace(HomeTab.Ongoing, board = true, ListScroll(40, 12), ListScroll(3, 0))
        SessionStore(dir).save(Session(place = place))
        assertEquals(place, assertNotNull(SessionStore(dir).load()).portraitPlace())
    }

    @Test
    fun anOlderSessionsFlagsGiveThePlace() {
        assertEquals(PortraitPlace(HomeTab.Ongoing, board = false), Session(ongoingShown = true).portraitPlace())
        assertEquals(PortraitPlace(HomeTab.Finished, board = false), Session(finishedShown = true).portraitPlace())
        assertEquals(PortraitPlace(board = true), Session().portraitPlace())
    }

    @Test
    fun liveGamesComeBackLiveWithTheirRealMovesOnly() {
        val analysis = GameTree()
        val live = GameTree.fromUci(
            null, listOf("e2e4", "e7e5"), mapOf("White" to "Me", "Black" to "Bob"),
            GameRef("lichess", "live1"), LiveGame("live1", Color.BLACK),
        )!!
        live.flipped = true
        // A try after the two real moves, and a try beside them; the board on a try.
        live.goTo(live.end)
        live.playSan("Nf3")
        live.first()
        live.playSan("d4")
        val other = GameTree()
        val session = Trees.of(listOf(analysis, live, other), current = 1).toSession(null) { 2 }

        val restored = assertNotNull(session.restoreTrees(liveAllowed = true))
        assertEquals(3, restored.list.size)
        // The live game first, as in the menu, and still current.
        assertEquals(0, restored.currentIndex)
        val r = restored.list[0]
        assertEquals(LiveGame("live1", Color.BLACK), r.live)
        assertEquals(GameRef("lichess", "live1"), r.ref)
        assertTrue(r.flipped)
        assertEquals(listOf("e2e4", "e7e5"), r.end.path().map { it.move!!.uci })
        assertEquals(1, r.root.children.size, "tries are never saved")
        assertTrue(r.current === r.end, "back at the latest position")
        assertEquals("Me", r.headers["White"])
    }

    @Test
    fun anOlderSessionWithSeveralLiveGamesKeepsOne() {
        fun live(id: String) = GameTree.fromUci(null, emptyList(), emptyMap(), GameRef("lichess", id), LiveGame(id, Color.WHITE))!!
        // "b" current, as the session records it.
        val session = Trees.of(listOf(GameTree(), live("a"), live("b")), current = 2).toSession(null)
        val restored = assertNotNull(session.restoreTrees())
        // The current one stays; the other goes.
        assertEquals(listOf("b"), restored.list.mapNotNull { it.live?.gameId })
        assertEquals("b", restored.current.live?.gameId)
    }

    @Test
    fun withoutATokenLiveGamesAreDropped() {
        val analysis = GameTree()
        val live = GameTree.fromUci(null, listOf("e2e4"), emptyMap(), GameRef("lichess", "live1"), LiveGame("live1", Color.WHITE))!!
        val other = GameTree()
        // The live game was current: the tree before it takes its place.
        val session = Trees.of(listOf(analysis, live, other), current = 1).toSession(null)
        val restored = assertNotNull(session.restoreTrees(liveAllowed = false))
        assertEquals(2, restored.list.size)
        assertEquals(0, restored.currentIndex)
        assertTrue(restored.list.none { it.isLive })
        // Only live games open: a fresh start.
        assertNull(Trees.of(listOf(live), current = 0).toSession(null).restoreTrees(liveAllowed = false))
    }

    @Test
    fun aLiveGameFromALaterPositionKeepsItsStart() {
        val afterE4 = "rnbqkbnr/pppppppp/8/8/4P3/8/PPPP1PPP/RNBQKBNR b KQkq - 0 1"
        val live = GameTree(afterE4, emptyMap(), GameRef("lichess", "live1"), LiveGame("live1", Color.BLACK))
        val r = assertNotNull(Trees.of(listOf(live), current = 0).toSession(null).restoreTrees()).list.single()
        assertEquals(afterE4, r.root.position.fen)
        assertTrue(r.isLive)
    }

    @Test
    fun missingOrCorruptFile() {
        val dir = Files.createTempDirectory("aio64-session-test")
        assertNull(SessionStore(dir).load())
        Files.writeString(dir.resolve("session.json"), "{ broken")
        assertNull(SessionStore(dir).load())
        assertTrue(Files.exists(dir.resolve("session.json.bad")))
    }

    @Test
    fun unreadableTreeIsSkipped() {
        val session = Session(
            listOf(SavedTree("1. e4 e4 *"), SavedTree("1. d4 *", currentPath = listOf(0))),
            currentTree = 1,
        )
        val trees = assertNotNull(session.restoreTrees())
        assertEquals(1, trees.list.size)
        assertEquals("d4", trees.current.current.san)
    }
}

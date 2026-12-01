package io.github.cigizeta.aio64

import io.github.cigizeta.aio64.chess.Color
import io.github.cigizeta.aio64.chess.GameRef
import io.github.cigizeta.aio64.chess.GameTree
import io.github.cigizeta.aio64.chess.LiveGame
import io.github.cigizeta.aio64.chess.Trees
import io.github.cigizeta.aio64.chess.moveFromSan
import io.github.cigizeta.aio64.settings.SessionStore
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
    fun liveGamesAreNeverSaved() {
        val analysis = GameTree()
        val live = GameTree.fromUci(
            null, listOf("e2e4"), mapOf("White" to "Me", "Black" to "Bob"),
            GameRef("lichess", "live1"), LiveGame("live1", Color.WHITE),
        )!!
        val other = GameTree()
        // The live game is current: the tree before it takes its place.
        val session = Trees.of(listOf(analysis, live, other), current = 1).toSession(null)
        assertEquals(2, session.trees.size)
        assertEquals(0, session.currentTree)
        assertTrue(session.trees.none { it.refId == "live1" })
        // Only live games open: nothing to save, a fresh start next time.
        assertNull(Session(Trees.of(listOf(live), current = 0).toSession(null).trees).restoreTrees())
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

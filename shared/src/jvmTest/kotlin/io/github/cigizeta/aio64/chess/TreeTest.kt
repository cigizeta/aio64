package io.github.cigizeta.aio64.chess

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class TreeTest {
    private fun GameTree.playSan(vararg sans: String) {
        for (san in sans) play(assertNotNull(current.position.moveFromSan(san), san))
    }

    @Test
    fun playReusesExistingChildAndAddsVariations() {
        val tree = GameTree()
        tree.playSan("e4", "e5")
        tree.first()
        tree.playSan("e4")
        assertEquals(1, tree.root.children.size)
        tree.playSan("c5")
        val e4 = tree.root.children[0]
        assertEquals(listOf("e5", "c5"), e4.children.map { it.san })
        assertFalse(tree.current.isMainLine)
    }

    @Test
    fun deleteFromHere() {
        val tree = GameTree()
        tree.playSan("e4", "e5", "Nf3")
        tree.back()
        tree.playSan("f4", "exf4") // a variation at move 2
        val f4 = tree.current.parent!!
        tree.goTo(f4.children.first()) // exf4: current is inside the deleted line
        tree.delete(f4)
        // The board goes to the move before; the main line is untouched.
        assertEquals("e5", tree.current.san)
        assertEquals(listOf("Nf3"), tree.current.children.map { it.san })
        // Deleting a main-line move with the current elsewhere keeps the current.
        tree.first()
        tree.delete(tree.root.children.first())
        assertSame(tree.root, tree.current)
        assertEquals(emptyList(), tree.root.children)
    }

    @Test
    fun raiseLine() {
        val tree = GameTree()
        tree.playSan("e4", "e5", "Nf3")
        tree.back()
        tree.back()
        tree.playSan("c5", "Nf3") // second at move 1...
        tree.back()
        tree.back()
        tree.playSan("e6") // ...third
        val e4 = tree.root.children.first()
        assertFalse(tree.canRaise(e4)) // the main line has nothing to raise
        tree.raise(tree.current)
        assertEquals(listOf("e5", "e6", "c5"), e4.children.map { it.san })
        // From deep inside a variation: its start is raised.
        val nf3 = e4.children.last().children.first()
        tree.raise(nf3)
        assertEquals(listOf("e5", "c5", "e6"), e4.children.map { it.san })
        tree.raise(nf3)
        assertEquals(listOf("c5", "e5", "e6"), e4.children.map { it.san })
        assertTrue(nf3.isMainLine)
    }

    @Test
    fun raiseNeverReplacesAPlayedGamesMoves() {
        val tree = GameTree(ref = GameRef("lichess", "abcd1234"))
        tree.playSan("e4", "e5", "Nf3")
        tree.back()
        tree.back()
        tree.playSan("c5") // second at move 1
        tree.back()
        tree.playSan("e6") // third
        val e4 = tree.root.children.first()
        assertFalse(tree.canRaise(e4.children[1])) // c5 would replace e5, played
        tree.raise(e4.children[1])
        assertEquals(listOf("e5", "c5", "e6"), e4.children.map { it.san })
        assertTrue(tree.canRaise(e4.children[2])) // e6 above c5: allowed
        tree.raise(e4.children[2])
        assertEquals(listOf("e5", "e6", "c5"), e4.children.map { it.san })
    }

    @Test
    fun navigation() {
        val tree = GameTree()
        tree.playSan("e4", "e5", "Nf3")
        tree.first()
        assertSame(tree.root, tree.current)
        tree.last()
        assertEquals("Nf3", tree.current.san)
        tree.back()
        assertEquals("e5", tree.current.san)
        tree.forward()
        assertEquals("Nf3", tree.current.san)
    }

    @Test
    fun illegalMoveRefused() {
        assertFailsWith<IllegalArgumentException> { GameTree().play(Move.parseUci("e2e5")!!) }
    }

    @Test
    fun sanParsingIsLenient() {
        val p = Position.start()
        assertEquals("g1f3", p.moveFromSan("Ngf3")?.uci)
        assertEquals("g1f3", p.moveFromSan("Nf3!?")?.uci)
        assertEquals("e2e4", p.moveFromSan("e4")?.uci)
        assertNull(p.moveFromSan("e5"))
        val castle = Position.fromFen("r3k2r/8/8/8/8/8/8/R3K2R w KQkq - 0 1")!!
        assertEquals("e1g1", castle.moveFromSan("O-O")?.uci)
        assertEquals("e1c1", castle.moveFromSan("0-0-0")?.uci)
        val promo = Position.fromFen("8/P6k/8/8/8/8/8/K7 w - - 0 1")!!
        assertEquals("a7a8q", promo.moveFromSan("a8=Q+")?.uci)
        assertEquals("a7a8n", promo.moveFromSan("a8N")?.uci)
        // Ambiguous without a hint.
        // Rooks on a1 and h1, the king off the first rank: both reach d1.
        val rooks = Position.fromFen("4k3/8/8/8/8/8/4K3/R6R w - - 0 1")!!
        assertNull(rooks.moveFromSan("Rd1"))
        assertEquals("a1d1", rooks.moveFromSan("Rad1")?.uci)
    }

    @Test
    fun pgnRoundTripWithVariations() {
        val pgn = """
            [Event "Test"]
            [White "Alice"]
            [Black "Bob"]
            [Result "1-0"]

            1. e4 e5 (1... c5 2. Nf3 (2. c3) 2... d6) 2. Nf3 {a comment} Nc6 ${'$'}1 3. Bb5 1-0
        """.trimIndent()
        val game = Pgn.read(pgn).single()
        assertEquals("Alice", game.headers["White"])
        val written = Pgn.write(game.tree)
        assertTrue(written.contains("1. e4 e5 (1... c5 2. Nf3 (2. c3) 2... d6) 2. Nf3 Nc6 3. Bb5 1-0"), written)
        val again = Pgn.read(written).single()
        assertEquals(written, Pgn.write(again.tree))
    }

    @Test
    fun pgnSeveralGamesAndFen() {
        val pgn = """
            [White "A"]
            [Result "0-1"]

            1. f3 e5 2. g4 Qh4# 0-1

            [White "B"]
            [SetUp "1"]
            [FEN "4k3/8/8/8/8/8/8/4K2R w K - 0 1"]
            [Result "*"]

            1. O-O *
        """.trimIndent()
        val games = Pgn.read(pgn)
        assertEquals(2, games.size)
        assertEquals(Status.CHECKMATE, games[0].tree.end.position.status)
        assertEquals("O-O", games[1].tree.end.san)
        assertTrue(Pgn.write(games[1].tree).contains("[FEN \"4k3/8/8/8/8/8/8/4K2R w K - 0 1\"]"))
    }

    @Test
    fun pgnBlackToMoveStart() {
        val tree = GameTree("4k3/8/8/8/8/8/4P3/4K3 b - - 0 7")
        tree.playSan("Kd7", "e4")
        assertEquals("7... Kd7 8. e4", Pgn.movetext(tree))
    }

    @Test
    fun pgnIllegalMoveFails() {
        assertFailsWith<PgnException> { Pgn.read("1. e4 e4 *") }
    }

    @Test
    fun treesCapAndLastTreeRule() {
        val trees = Trees()
        assertFalse(trees.canClose)
        trees.close(0)
        assertEquals(1, trees.list.size)
        repeat(Trees.MAX - 1) { assertIs<Trees.OpenResult.Opened>(trees.open(GameTree())) }
        assertEquals(Trees.OpenResult.Full, trees.open(GameTree()))
        assertEquals(Trees.MAX, trees.list.size)
    }

    @Test
    fun closingTheCurrentBoardGoesToTheNextInTheMenu() {
        val played = GameTree(headers = mapOf("White" to "A", "Black" to "B", "Result" to "1-0"), ref = GameRef("lichess", "p1"))
        val trees = Trees()
        trees.open(played)
        trees.open(GameTree())
        // Kept in the menu's order: the analyses before the played game,
        // whatever the order of opening.
        assertEquals(listOf("Analysis 1", "Analysis 2", "A vs B, 1-0"), trees.list.indices.map { trees.label(it) })
        assertEquals(1, trees.currentIndex)

        // The current one closed: the next below becomes current.
        trees.close(1)
        assertEquals("A vs B, 1-0", trees.label(trees.currentIndex))
        // The last one closed: the one above.
        trees.close(1)
        assertEquals("Analysis 1", trees.label(trees.currentIndex))

        // Closing another board leaves the current one current.
        trees.open(GameTree())
        trees.select(1)
        trees.close(0)
        assertEquals("Analysis 1", trees.label(trees.currentIndex), "renumbered, still the same board")
        assertEquals(0, trees.currentIndex)
    }

    @Test
    fun treesPlayedGameOpensOnce() {
        val trees = Trees()
        val ref = GameRef("lichess", "abcd1234")
        val headers = mapOf("White" to "Alice", "WhiteElo" to "1850", "Black" to "Bob", "BlackElo" to "1987", "Result" to "1-0")
        assertIs<Trees.OpenResult.Opened>(trees.open(GameTree(headers = headers, ref = ref)))
        trees.select(0)
        assertEquals(Trees.OpenResult.AlreadyOpen(1), trees.open(GameTree(headers = headers, ref = ref)))
        assertEquals(1, trees.currentIndex)
        assertEquals("Alice (1850) vs Bob (1987), 1-0", trees.label(1))
        assertEquals("Analysis 1", trees.label(0))
    }
}

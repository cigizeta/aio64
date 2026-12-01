package io.github.cigizeta.aio64.chess

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PasteTest {
    private fun problem(fen: String) = Position.fromFen(fen)!!.problem()

    @Test
    fun legalPositionsHaveNoProblem() {
        assertNull(problem(START_FEN))
        assertNull(problem("rnbqkbnr/pppppppp/8/8/4P3/8/PPPP1PPP/RNBQKBNR b KQkq e3 0 1"))
        // The side to move may be in check.
        assertNull(problem("4k3/8/8/8/8/8/8/4K2r w - - 0 1"))
    }

    @Test
    fun impossiblePositionsAreRejected() {
        assertEquals("White has no king.", problem("8/8/8/8/8/8/8/8 w - - 0 1"))
        assertEquals("Black has no king.", problem("8/8/8/8/8/8/8/4K3 w - - 0 1"))
        assertEquals("White has more than one king.", problem("4k3/8/8/8/8/8/8/K3K3 w - - 0 1"))
        assertEquals("A pawn stands on the first or eighth rank.", problem("P3k3/8/8/8/8/8/8/4K3 w - - 0 1"))
        assertEquals("A pawn stands on the first or eighth rank.", problem("4k3/8/8/8/8/8/8/p3K3 w - - 0 1"))
        assertEquals("White has more than 8 pawns.", problem("4k3/8/8/8/8/P7/PPPPPPPP/4K3 w - - 0 1"))
        assertEquals("White is in check, but it is not their move.", problem("4k3/8/8/8/8/8/8/4K2r b - - 0 1"))
    }

    @Test
    fun contradictedRightsAreDropped() {
        // A kingside right without its rook.
        assertEquals("4k3/8/8/8/8/8/8/4K3 w - - 0 1", Position.fromFen("4k3/8/8/8/8/8/8/4K3 w K - 0 1")!!.sanitized().fen)
        // An en passant square no pawn passed.
        assertEquals(
            "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR b KQkq - 0 1",
            Position.fromFen("rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR b KQkq e3 0 1")!!.sanitized().fen,
        )
        // Consistent ones stay.
        val afterE4 = "rnbqkbnr/pppppppp/8/8/4P3/8/PPPP1PPP/RNBQKBNR b KQkq e3 0 1"
        assertEquals(afterE4, Position.fromFen(afterE4)!!.sanitized().fen)
    }

    @Test
    fun aFenOpensItsPosition() {
        val fen = "rnbqkbnr/pppppppp/8/8/4P3/8/PPPP1PPP/RNBQKBNR b KQkq e3 0 1"
        val ok = assertIs<Paste.Result.Ok>(Paste.read("  $fen \n"))
        assertEquals(fen, ok.tree.root.position.fen)
        assertTrue(ok.tree.root.children.isEmpty())
        assertNull(ok.tree.ref)
        assertNull(ok.notice)
    }

    @Test
    fun anIllegalFenIsRefusedWithItsProblem() {
        val refused = assertIs<Paste.Result.Refused>(Paste.read("8/8/8/8/8/8/8/8 w - - 0 1"))
        assertEquals("Not a legal position: White has no king.", refused.message)
    }

    @Test
    fun aPgnOpensAtTheRoot() {
        val pgn = """
            [Event "Paste test"]
            [SetUp "1"]
            [FEN "rnbqkbnr/pppppppp/8/8/4P3/8/PPPP1PPP/RNBQKBNR b KQkq e3 0 1"]

            1... c5 2. Nf3 d6 3. d4 cxd4 4. Nxd4 Nf6 5. Nc3 a6 *
        """.trimIndent()
        val ok = assertIs<Paste.Result.Ok>(Paste.read(pgn))
        assertEquals("Paste test", ok.tree.headers["Event"])
        assertEquals(ok.tree.root, ok.tree.current)
        assertEquals("c5", ok.tree.root.children.first().san)
        assertNull(ok.tree.ref)
        assertNull(ok.notice)
    }

    @Test
    fun severalGamesAreRefused() {
        val refused = assertIs<Paste.Result.Refused>(Paste.read("1. e4 e5 *\n\n1. d4 d5 *"))
        assertEquals("This PGN holds 2 games: paste one only.", refused.message)
    }

    @Test
    fun anIllegalFenHeaderIsRefused() {
        val refused = assertIs<Paste.Result.Refused>(Paste.read("[SetUp \"1\"]\n[FEN \"8/8/8/8/8/8/8/8 w - - 0 1\"]\n\n*"))
        assertEquals("Not a legal position: White has no king.", refused.message)
    }

    @Test
    fun aSingleGameHasNoNotice() {
        val ok = assertIs<Paste.Result.Ok>(Paste.read("1. e4 e5 2. Nf3 *"))
        assertNull(ok.notice)
    }

    @Test
    fun pastedTreesAreNamedAtTheFront() {
        fun pasted(text: String) = assertIs<Paste.Result.Ok>(Paste.read(text)).tree
        val trees = Trees(GameTree())
        trees.open(pasted(START_FEN))
        trees.open(pasted("1. e4 *"))
        trees.open(pasted("[White \"Alice\"]\n[Black \"Bob\"]\n[Result \"1-0\"]\n\n1. e4 1-0"))
        trees.open(GameTree())
        trees.open(pasted(START_FEN))
        assertEquals(
            // In the menu's order: by kind, each kind as opened.
            listOf("Analysis 1", "Analysis 2", "PGN 1", "PGN: Alice vs Bob, 1-0", "FEN 1", "FEN 2"),
            trees.list.indices.map { trees.label(it) },
        )
    }

    @Test
    fun theMenuIsGroupedAndPlayedGamesAreMostRecentlyEndedFirst() {
        fun pasted(text: String) = assertIs<Paste.Result.Ok>(Paste.read(text)).tree
        fun played(id: String, start: String, end: String?, endTime: String = "12:00:00") = GameTree(
            headers = buildMap {
                put("White", "W$id"); put("Black", "B$id"); put("Result", "*")
                put("Date", start); put("UTCTime", "08:00:00")
                end?.let { put("EndDate", it); put("EndTime", endTime) }
            },
            ref = GameRef("lichess", id),
        )
        val trees = Trees(GameTree())
        // Started first but ended last: a long correspondence game.
        trees.open(played("long", "2026.09.01", "2026.11.25"))
        trees.open(pasted(START_FEN))
        trees.open(played("new", "2026.11.20", "2026.11.20", "09:00:00"))
        trees.open(pasted("1. e4 *"))
        trees.open(GameTree())
        trees.open(played("later", "2026.11.20", "2026.11.20", "21:00:00"))
        // Saved before the end was recorded: after the others.
        trees.open(played("unknown", "2026.11.30", null))
        // A live game, opened last, comes first.
        trees.open(
            GameTree(
                headers = mapOf("White" to "Me", "Black" to "Bob"),
                ref = GameRef("lichess", "live1"),
                live = LiveGame("live1", Color.WHITE),
            ),
        )
        assertEquals(
            listOf(
                "Lichess: vs Bob",
                "Analysis 1", "Analysis 2", "PGN 1", "FEN 1",
                "Wlong vs Blong, *", "Wlater vs Blater, *", "Wnew vs Bnew, *", "Wunknown vs Bunknown, *",
            ),
            trees.menuOrder().map { trees.label(it) },
        )
        // Three sections, split by rules: the live game, analyses, finished games.
        assertEquals(listOf(0, 1, 1, 1, 1, 2, 2, 2, 2), trees.menuOrder().map { trees.menuSection(it) })
    }

    @Test
    fun closingRenumbersWithoutGaps() {
        fun pasted(text: String) = assertIs<Paste.Result.Ok>(Paste.read(text)).tree
        val trees = Trees(GameTree())
        trees.open(GameTree())
        trees.open(GameTree())
        trees.open(pasted(START_FEN))
        assertEquals(listOf("Analysis 3" to "Analysis 2"), trees.renamesOnClose(1))
        assertEquals(emptyList(), trees.renamesOnClose(2))
        trees.close(3)
        trees.close(1)
        assertEquals(listOf("Analysis 1", "Analysis 2"), trees.list.indices.map { trees.label(it) })
        trees.open(GameTree())
        assertEquals("Analysis 3", trees.label(2))
    }

    @Test
    fun otherTextIsRefused() {
        assertEquals(Paste.NO_TEXT, assertIs<Paste.Result.Refused>(Paste.read("  \n ")).message)
        assertEquals(Paste.UNREADABLE, assertIs<Paste.Result.Refused>(Paste.read("hello there")).message)
        assertEquals(Paste.UNREADABLE, assertIs<Paste.Result.Refused>(Paste.read("1. e4 e5 2. Ke3 *")).message)
    }
}

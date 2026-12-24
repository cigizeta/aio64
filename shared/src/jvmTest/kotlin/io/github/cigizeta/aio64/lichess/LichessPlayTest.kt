package io.github.cigizeta.aio64.lichess

import io.github.cigizeta.aio64.chess.Color
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LichessPlayTest {

    @Test
    fun theExportGivesDeadlinesAndRatings() {
        val day = 86_400_000L
        val text = """
            {"id":"a","daysPerTurn":3,"lastMoveAt":1000,"createdAt":1,"players":{"white":{"rating":2200},"black":{"rating":2100}}}
            {"id":"b","daysPerTurn":1,"createdAt":500}
            {"id":"c","lastMoveAt":1000}
            not json
        """.trimIndent()
        assertEquals(
            mapOf(
                "a" to ExportInfo(1000 + 3 * day, 2200, 2100),
                "b" to ExportInfo(500 + day, null, null),
                // No days per move: no clock.
                "c" to ExportInfo(null, null, null),
            ),
            LichessPlay.exportInfo(text),
        )
    }

    private fun oneLine(s: String) = s.trimIndent().replace("\n", "")

    @Test
    fun ongoingKeepsCorrespondenceStandardOnly() {
        val text = oneLine(
            """
            {"nowPlaying":[
             {"gameId":"corr1","color":"white","fen":"8/8/8/8/8/8/8/8 w - - 0 1","isMyTurn":true,"lastMove":"e2e4",
              "opponent":{"id":"bob","username":"Bob","rating":1900},"rated":true,"secondsLeft":86000,
              "speed":"correspondence","variant":{"key":"standard","name":"Standard"}},
             {"gameId":"unl1","color":"black","fen":"f","isMyTurn":false,"lastMove":"",
              "opponent":{"username":"Carol"},"rated":false,
              "speed":"correspondence","variant":{"key":"standard"}},
             {"gameId":"blitz","color":"white","fen":"f","isMyTurn":true,"opponent":{"username":"X"},
              "speed":"blitz","variant":{"key":"standard"}},
             {"gameId":"c960","color":"white","fen":"f","isMyTurn":true,"opponent":{"username":"Y"},
              "speed":"correspondence","variant":{"key":"chess960"}}
            ],"nbMyTurn":2}
            """,
        )
        val games = LichessPlay.ongoing(text)
        assertEquals(listOf("corr1", "unl1"), games.map { it.gameId })
        val corr = games[0]
        assertEquals(Color.WHITE, corr.myColor)
        assertEquals(Player("Bob", 1900), corr.opponent)
        assertTrue(corr.isMyTurn)
        assertEquals(86000L, corr.secondsLeft)
        assertEquals("e2e4", corr.lastMove)
        assertTrue(corr.rated)
        // Unlimited: no clock, so no seconds left; an empty last move is none.
        val unlimited = games[1]
        assertNull(unlimited.secondsLeft)
        assertNull(unlimited.lastMove)
        assertNull(unlimited.opponent.rating)
        assertTrue(LichessPlay.ongoing("not json").isEmpty())
    }

    @Test
    fun seeksReadWhatTheMobileAppReads() {
        val text = oneLine(
            """
            [{"id":"s1","username":"Me","rating":1700,"variant":{"key":"standard"},"perf":{"key":"correspondence"},"mode":1,"days":3},
             {"id":"s2","username":"Bob","rating":1500,"variant":"standard","perf":"correspondence","mode":0,"provisional":true},
             {"id":"s3","username":"Carol","rating":1500,"variant":{"key":"chess960"},"perf":{"key":"chess960"},"mode":0,"days":2}]
            """,
        )
        assertEquals(
            listOf(Seek("s1", "Me", 3, rated = true), Seek("s2", "Bob", null, rated = false)),
            LichessPlay.seeks(text),
        )
        assertEquals(emptyList(), LichessPlay.seeks("[]"))
        // Undocumented, so it may change: not to be taken for "no seeks".
        assertNull(LichessPlay.seeks("""{"not":"a list"}"""))
    }

    @Test
    fun myCorrespondenceRating() {
        fun account(perf: String) = """{"id":"me","username":"Me","perfs":{"blitz":{"rating":1500},"correspondence":$perf}}"""
        assertEquals(MyRating(1924, provisional = false), LichessPlay.myRating(account("""{"games":80,"rating":1924,"rd":50,"prog":3}""")))
        assertEquals(MyRating(1500, provisional = true), LichessPlay.myRating(account("""{"games":0,"rating":1500,"rd":500,"prog":0,"prov":true}""")))
        assertNull(LichessPlay.myRating("""{"id":"me","username":"Me"}"""))
    }

    @Test
    fun eventsKeepCorrespondenceGamesAndChallenges() {
        assertEquals(
            LichessEvent.GameStart("g1"),
            LichessPlay.event("""{"type":"gameStart","game":{"gameId":"g1","speed":"correspondence","variant":{"key":"standard"}}}"""),
        )
        assertEquals(
            LichessEvent.GameFinish("g2"),
            LichessPlay.event("""{"type":"gameFinish","game":{"gameId":"g2","speed":"correspondence","variant":{"key":"standard"}}}"""),
        )
        assertNull(LichessPlay.event("""{"type":"gameStart","game":{"gameId":"g3","speed":"rapid","variant":{"key":"standard"}}}"""))
        assertEquals(LichessEvent.ChallengesChanged, LichessPlay.event("""{"type":"challengeDeclined","challenge":{"id":"c"}}"""))
        assertNull(LichessPlay.event("""{"type":"somethingNew"}"""))
        assertNull(LichessPlay.event("garbage"))
    }

    @Test
    fun gameStreamFullThenStates() {
        val full = assertIs<GameUpdate.Full>(
            LichessPlay.gameUpdate(
                oneLine(
                    """
                    {"type":"gameFull","id":"g1","rated":true,"variant":{"key":"standard"},"speed":"correspondence",
                     "white":{"id":"me","name":"Me","rating":1700},"black":{"id":"bob","name":"Bob","rating":1800},
                     "initialFen":"startpos",
                     "state":{"type":"gameState","moves":"e2e4 e7e5","wtime":259200000,"btime":250000000,
                              "status":"started","wdraw":false,"bdraw":true}}
                    """,
                ),
            ),
        ).game
        assertEquals("g1", full.gameId)
        assertNull(full.initialFen)
        assertEquals("Bob", full.black.name)
        assertEquals(listOf("e2e4", "e7e5"), full.state.moves)
        assertTrue(full.state.blackOffersDraw)
        assertFalse(full.state.isOver)

        val over = assertIs<GameUpdate.State>(
            LichessPlay.gameUpdate("""{"type":"gameState","moves":"e2e4 e7e5 d1h5","status":"resign","winner":"white"}"""),
        ).state
        assertTrue(over.isOver)
        assertEquals(Color.WHITE, over.winner)
        // Unlimited games have no clocks.
        assertNull(over.whiteMillis)

        assertNull(LichessPlay.gameUpdate("""{"type":"chatLine","username":"x","text":"hi"}"""))
        assertNull(LichessPlay.gameUpdate("""{"type":"opponentGone","gone":true}"""))
    }

    @Test
    fun theTimeControlIsTheWaitingSidesClock() {
        fun days(white: Long?, black: Long?) = GameState(emptyList(), white, black, "started", null, false, false).daysPerMove
        assertEquals(3, days(259_200_000, 250_000_000))
        assertEquals(1, days(5_000, 86_400_000))
        assertEquals(14, days(1_209_600_000, 1_209_600_000))
        // Unlimited: no clocks, or a huge number.
        assertNull(days(null, null))
        assertNull(days(2_147_483_647, 2_147_483_647))
    }

    @Test
    fun tokenAndAccount() {
        // A placeholder key, not shaped like a real token.
        val token = "TOKEN"
        assertEquals(
            TokenInfo(setOf("board:play", "challenge:read", "challenge:write"), expires = null),
            LichessPlay.tokenInfo("""{"$token":{"userId":"me","scopes":"board:play,challenge:read,challenge:write","expires":null}}""", token),
        )
        assertEquals(
            TokenInfo(emptySet(), expires = 1_830_000_000_000),
            LichessPlay.tokenInfo("""{"$token":{"userId":"me","scopes":"","expires":1830000000000}}""", token),
        )
        assertNull(LichessPlay.tokenInfo("""{"$token":null}""", token))
        assertEquals("Me", LichessPlay.accountName("""{"id":"me","username":"Me"}"""))
        assertEquals("s1", LichessPlay.seekId("""{"id":"s1"}"""))
    }
}

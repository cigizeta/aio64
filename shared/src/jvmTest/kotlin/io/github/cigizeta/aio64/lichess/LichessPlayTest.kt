package io.github.cigizeta.aio64.lichess

import io.github.cigizeta.aio64.chess.Color
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LichessPlayTest {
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
    fun challengesKeepCorrespondenceAndUnlimitedStandard() {
        val text = oneLine(
            """
            {"in":[
              {"id":"c1","direction":"in","status":"created","rated":true,"color":"random",
               "challenger":{"id":"bob","name":"Bob","rating":1800,"title":"FM"},"destUser":{"id":"me","name":"Me","rating":1700},
               "variant":{"key":"standard"},"speed":"correspondence",
               "timeControl":{"type":"correspondence","daysPerTurn":3}},
              {"id":"c2","status":"created","rated":false,"color":"white",
               "challenger":{"name":"Carol"},"destUser":{"name":"Me"},
               "variant":{"key":"standard"},"speed":"correspondence","timeControl":{"type":"unlimited"}},
              {"id":"c3","rated":false,"color":"white","challenger":{"name":"D"},"destUser":{"name":"Me"},
               "variant":{"key":"standard"},"speed":"blitz","timeControl":{"type":"clock","limit":180,"increment":2}},
              {"id":"c4","rated":false,"color":"white","challenger":{"name":"E"},"destUser":{"name":"Me"},
               "variant":{"key":"atomic"},"speed":"correspondence","timeControl":{"type":"correspondence","daysPerTurn":2}}
            ],"out":[
              {"id":"o1","rated":false,"color":"black","challenger":{"name":"Me"},"destUser":{"name":"Frank","rating":2000},
               "variant":{"key":"standard"},"speed":"correspondence","timeControl":{"type":"correspondence","daysPerTurn":7}}
            ]}
            """,
        )
        val lists = LichessPlay.challenges(text)
        assertEquals(listOf("c1", "c2"), lists.incoming.map { it.id })
        assertEquals(Player("Bob", 1800, "FM"), lists.incoming[0].challenger)
        assertEquals(3, lists.incoming[0].daysPerTurn)
        assertNull(lists.incoming[1].daysPerTurn)
        assertTrue(lists.incoming[1].incoming, "no direction: taken from the list")
        val out = lists.outgoing.single()
        assertFalse(out.incoming)
        assertEquals("Frank", out.destination.name)
        assertEquals("black", out.color)
        assertEquals(7, out.daysPerTurn)
    }

    @Test
    fun seeksReadWhatTheMobileAppReads() {
        val text = oneLine(
            """
            [{"id":"s1","username":"Me","rating":1700,"variant":"standard","perf":"correspondence","mode":1,"days":3,"color":""},
             {"id":"s2","username":"Bob","rating":1500,"variant":{"key":"standard"},"perf":"correspondence","mode":0,"days":7,"color":"white"},
             {"id":"s3","username":"Carol","rating":1500,"variant":"chess960","perf":"chess960","mode":0,"days":2}]
            """,
        )
        val seeks = LichessPlay.seeks(text)
        assertEquals(listOf("s1", "s2"), seeks.map { it.id })
        assertTrue(seeks[0].rated)
        assertNull(seeks[0].color)
        assertFalse(seeks[1].rated)
        assertEquals("white", seeks[1].color)
        assertTrue(LichessPlay.seeks("""{"not":"a list"}""").isEmpty())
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
    fun playersAndProfiles() {
        assertEquals(
            listOf(PlayerHit("Magnus", "GM"), PlayerHit("magnolia", null)),
            LichessPlay.autocomplete("""{"result":[{"id":"magnus","name":"Magnus","title":"GM"},{"id":"magnolia","name":"magnolia"}]}"""),
        )
        val profile = LichessPlay.profile(
            oneLine(
                """
                {"id":"bob","username":"Bob","title":"IM","createdAt":1500000000000,"url":"https://lichess.org/@/Bob",
                 "profile":{"flag":"IT"},
                 "perfs":{"correspondence":{"games":40,"rating":2100,"rd":60,"prog":5},
                          "blitz":{"games":3,"rating":1500,"rd":200,"prog":0,"prov":true},
                          "storm":{"runs":4,"score":20}}}
                """,
            ),
        )!!
        assertEquals("Bob", profile.username)
        assertEquals("IM", profile.title)
        assertEquals("IT", profile.flag)
        assertEquals(Rating(2100, 40, false), profile.ratings["correspondence"])
        assertTrue(profile.ratings.getValue("blitz").provisional)
        assertFalse("storm" in profile.ratings, "no rating, not a rating")
        assertFalse(profile.disabled)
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

    @Test
    fun requestsAlwaysHaveDaysPerMove() {
        GameRequest(days = 3, rated = true, color = "random")
        assertFailsWith<IllegalArgumentException> { GameRequest(days = 4, rated = true, color = "random") }
        assertFailsWith<IllegalArgumentException> { GameRequest(days = 3, rated = true, color = "green") }
    }
}

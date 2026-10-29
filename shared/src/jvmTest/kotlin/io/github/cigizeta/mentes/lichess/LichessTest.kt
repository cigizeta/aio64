package io.github.cigizeta.mentes.lichess

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull

// Samples use the real field names with invented values.
class LichessTest {
    @Test
    fun parsesTokenTest() {
        val known = """{"tok_a":{"scopes":"board:play","userId":"someone","expires":null}}"""
        val info = LichessJson.decodeFromString<Map<String, TokenInfo?>>(known)["tok_a"]
        assertEquals("board:play", info?.scopes)
        assertEquals("someone", info?.userId)

        val unknown = """{"tok_b":null}"""
        assertNull(LichessJson.decodeFromString<Map<String, TokenInfo?>>(unknown)["tok_b"])
    }

    @Test
    fun parsesAccount() {
        val account = LichessJson.decodeFromString<Account>("""{"id":"someone","username":"SomeOne","perfs":{}}""")
        assertEquals("SomeOne", account.username)
    }

    @Test
    fun parsesGameFull() {
        val json = """
            {"type":"gameFull","id":"aaaaaaaa","variant":{"key":"standard","name":"Standard"},
             "speed":"correspondence","initialFen":"startpos",
             "white":{"id":"p1","name":"P1","title":"FM","rating":2200},
             "black":{"aiLevel":3},
             "state":{"type":"gameState","moves":"e2e4 c7c5 g1f3","status":"started"}}
        """.trimIndent()
        val game = LichessJson.decodeFromString<GameFull>(json)
        assertEquals("FM P1", game.white.displayName)
        assertEquals("Stockfish level 3", game.black.displayName)
        assertEquals(listOf("e2e4", "c7c5", "g1f3"), game.state.uciMoves)
        assertEquals(emptyList<String>(), GameState(moves = "").uciMoves)
    }

    @Test
    fun acceptsOnlyBoardPlay() {
        assertEquals(ScopeCheck.Accepted, checkScopes("board:play"))
        assertIs<ScopeCheck.Refused>(checkScopes(""))
        assertIs<ScopeCheck.Refused>(checkScopes(null))
        assertIs<ScopeCheck.Refused>(checkScopes("challenge:write"))
        assertEquals(
            ScopeCheck.Refused(listOf("board:play", "challenge:write")),
            checkScopes("board:play,challenge:write"),
        )
    }

    @Test
    fun keepsStandardCorrespondenceYourTurnFirst() {
        val json = """
            {"nowPlaying":[
              {"gameId":"aaaaaaaa","color":"white","isMyTurn":false,"speed":"correspondence",
               "variant":{"key":"standard","name":"Standard"},"opponent":{"id":"p1","username":"P1","rating":1500}},
              {"gameId":"bbbbbbbb","color":"black","isMyTurn":true,"speed":"blitz",
               "variant":{"key":"standard","name":"Standard"},"opponent":{"id":"p2","username":"P2"}},
              {"gameId":"cccccccc","color":"black","isMyTurn":true,"speed":"correspondence",
               "variant":{"key":"chess960","name":"Chess960"},"opponent":{"id":"p3","username":"P3"}},
              {"gameId":"dddddddd","color":"black","isMyTurn":true,"speed":"correspondence","lastMove":"e2e4",
               "variant":{"key":"standard","name":"Standard"},"opponent":{"id":"p4","username":"P4","rating":1600}},
              {"gameId":"eeeeeeee","color":"white","isMyTurn":false,"speed":"correspondence",
               "variant":{"key":"standard","name":"Standard"},"opponent":{"username":"A.I. level 3","ai":3}}
            ],"nbMyTurn":3}
        """.trimIndent()
        val games = correspondenceGames(LichessJson.decodeFromString<Playing>(json))
        assertEquals(listOf("dddddddd", "aaaaaaaa", "eeeeeeee"), games.map { it.gameId })
        assertEquals(1, games.count { it.isMyTurn })
        assertEquals(3, games.last().opponent.ai)
    }
}

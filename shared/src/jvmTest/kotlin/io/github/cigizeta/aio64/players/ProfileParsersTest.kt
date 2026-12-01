package io.github.cigizeta.aio64.players

import io.github.cigizeta.aio64.settings.Site
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ProfileParsersTest {
    @Test
    fun lichessSlowestFirstUnplayedLeftOut() {
        val p = assertNotNull(
            ProfileParsers.lichess(
                """{"id":"bob","username":"Bob","title":"IM","createdAt":1500000000000,"url":"https://lichess.org/@/Bob",""" +
                    """"profile":{"flag":"IT"},"perfs":{"blitz":{"games":3,"rating":1500,"prov":true},""" +
                    """"correspondence":{"games":40,"rating":2100},"bullet":{"games":0,"rating":1500},""" +
                    """"puzzle":{"games":900,"rating":2400}}}""",
            ),
        )
        assertEquals(Site.Lichess, p.site)
        assertEquals("Bob", p.username)
        assertEquals("IM", p.title)
        assertEquals("IT", p.country)
        assertEquals(1500000000000, p.memberSince)
        assertEquals(
            listOf(RatingLine("Correspondence", 2100, 40), RatingLine("Blitz", 1500, 3, provisional = true)),
            p.ratings,
        )
        assertNull(ProfileParsers.lichess("not json"))
    }

    @Test
    fun chessComDailyFirstCountryFromItsUrl() {
        val player = """{"username":"alice","title":"FM","country":"https://api.chess.com/pub/country/FR",""" +
            """"joined":1600000000,"url":"https://www.chess.com/member/alice","status":"premium"}"""
        val stats = """{"chess_blitz":{"last":{"rating":1800},"record":{"win":10,"loss":5,"draw":1}},""" +
            """"chess_daily":{"last":{"rating":1900},"record":{"win":3,"loss":0,"draw":2}},"tactics":{"highest":{"rating":2000}}}"""
        val p = assertNotNull(ProfileParsers.chessCom(player, stats))
        assertEquals(Site.ChessCom, p.site)
        assertEquals("FR", p.country)
        assertEquals(1600000000000, p.memberSince)
        assertEquals(listOf(RatingLine("Daily", 1900, 5), RatingLine("Blitz", 1800, 16)), p.ratings)
        assertFalse(p.closed)

        // Stats unreadable: the card still shows, without ratings.
        assertEquals(emptyList(), assertNotNull(ProfileParsers.chessCom(player, null)).ratings)
        assertTrue(assertNotNull(ProfileParsers.chessCom("""{"username":"gone","status":"closed:fair_play_violations"}""", null)).closed)
        assertNull(ProfileParsers.chessCom("{}", null))

        // The name as the player writes it, from the profile URL.
        val cased = """{"username":"improvingalignment","url":"https://www.chess.com/member/ImprovingAlignment"}"""
        assertEquals("ImprovingAlignment", assertNotNull(ProfileParsers.chessCom(cased, null)).username)
    }

    @Test
    fun suggestionsOnLichessFromFourLetters() {
        assertNull(suggestTerm(Site.Lichess, "mag"))
        assertNull(suggestTerm(Site.Lichess, "  mag  "), "spaces do not count")
        assertEquals("magn", suggestTerm(Site.Lichess, " magn "))
        assertNull(suggestTerm(Site.ChessCom, "magnus"), "Chess.com has no search")
    }

    @Test
    fun suggestionsShortestFirstThenAlphabetical() {
        val sent = listOf("fatto", "Fattt", "Fattn", "fatt", "fattu", "FATTO").map { io.github.cigizeta.aio64.lichess.PlayerHit(it, null) }
        val expected = listOf("fatt", "Fattn", "FATTO", "fatto", "Fattt", "fattu")
        assertEquals(expected, sortSuggestions(sent).map { it.name })
        // The same names in any order give the same list.
        assertEquals(expected, sortSuggestions(sent.reversed()).map { it.name })
    }

    @Test
    fun challengeOnlyOnOthersLichessProfilesWithAToken() {
        fun profile(site: Site, name: String, closed: Boolean = false) =
            PlayerProfile(site, name, null, null, null, emptyList(), "u", closed)
        assertTrue(ProfileParsers.canChallenge(profile(Site.Lichess, "Bob"), owner = "Me"))
        assertFalse(ProfileParsers.canChallenge(profile(Site.Lichess, "me"), owner = "Me"), "not yourself")
        assertFalse(ProfileParsers.canChallenge(profile(Site.Lichess, "Bob"), owner = null), "no token")
        assertFalse(ProfileParsers.canChallenge(profile(Site.ChessCom, "Bob"), owner = "Me"), "Lichess only")
        assertFalse(ProfileParsers.canChallenge(profile(Site.Lichess, "Bob", closed = true), owner = "Me"))
    }
}

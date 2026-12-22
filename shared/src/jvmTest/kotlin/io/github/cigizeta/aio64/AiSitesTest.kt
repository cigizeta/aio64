package io.github.cigizeta.aio64

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class AiSitesTest {
    private fun site(id: String) = AiSites.all.single { it.id == id }

    @Test
    fun theSevenAndroidAis() {
        assertEquals(
            listOf("ChatGPT", "Claude", "DeepSeek", "Gemini", "Grok", "Mistral", "Perplexity"),
            AiSites.all.map { it.name },
        )
    }

    @Test
    fun aShortQuestionGoesInTheAddress() {
        val (address, shared) = AiSites.address(site("claude"), "Explain 1. e4 e5?")
        assertEquals("https://claude.ai/new?q=Explain%201.%20e4%20e5%3F", address)
        assertEquals(Shared.Sent, shared)
    }

    @Test
    fun aLongQuestionIsPastedAtTheSitesHome() {
        val (address, shared) = AiSites.address(site("chatgpt"), "x".repeat(AiSites.MAX_ADDRESS))
        assertEquals("https://chatgpt.com/", address)
        assertEquals(Shared.Pasted, shared)
    }

    @Test
    fun aSiteWithoutAnAddressForQuestionsIsAlwaysPasted() {
        val (address, shared) = AiSites.address(site("gemini"), "short")
        assertEquals("https://gemini.google.com/app", address)
        assertEquals(Shared.Pasted, shared)
        assertTrue(AiSites.all.all { it.home.startsWith("https://") })
    }
}

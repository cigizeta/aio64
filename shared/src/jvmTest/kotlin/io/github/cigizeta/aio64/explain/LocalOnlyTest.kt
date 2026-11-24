package io.github.cigizeta.aio64.explain

import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class LocalOnlyTest {
    @Test
    fun onlyThisMachineIsAllowed() {
        assertNull(ChatCompletions.refusal("http://localhost:11434/v1"))
        assertNull(ChatCompletions.refusal("http://127.0.0.1:1234/v1"))
        assertNull(ChatCompletions.refusal("http://[::1]:11434/v1"))
        assertNull(ChatCompletions.refusal(" HTTP://LOCALHOST:11434/v1 "))
        assertNotNull(ChatCompletions.refusal("https://api.openai.com/v1"))
        assertNotNull(ChatCompletions.refusal("https://openrouter.ai/api/v1"))
        // A name that only starts like a local one is not local.
        assertNotNull(ChatCompletions.refusal("http://localhost.example.com/v1"))
        assertNotNull(ChatCompletions.refusal("not a url"))
    }
}

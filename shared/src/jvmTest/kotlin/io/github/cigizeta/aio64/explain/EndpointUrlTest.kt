package io.github.cigizeta.aio64.explain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class EndpointUrlTest {
    @Test
    fun anyServerIsAllowed() {
        for (url in listOf(
            "http://localhost:11434/v1",
            "http://127.0.0.1:1234/v1",
            "http://[::1]:11434/v1",
            " HTTP://LOCALHOST:11434/v1 ",
            "http://192.168.1.10:11434/v1",
            "http://mypc:11434/v1/",
            "https://example.com/v1",
            "https://example.com",
        )) assertNull(EndpointUrl.refusal(url), url)
    }

    @Test
    fun addressesThatMayCarryAKeyAreRefused() {
        for (url in listOf(
            "https://example.com/v1?key=abc",
            "https://example.com/v1#abc",
            "https://user:secret@example.com/v1",
            "https://token@example.com/v1",
        )) assertNotNull(EndpointUrl.refusal(url), url)
        // An @ in the path is not a user.
        assertNull(EndpointUrl.refusal("https://example.com/@me/v1"))
    }

    @Test
    fun whatIsNotAnAddressIsRefused() {
        for (url in listOf("", "not a url", "localhost:11434/v1", "ftp://example.com", "http://", "http://a b/v1", "http://host:port/v1")) {
            assertNotNull(EndpointUrl.refusal(url), url)
        }
    }

    @Test
    fun homeAddresses() {
        fun home(host: String) = EndpointUrl.isHome("http://$host:11434/v1")
        for (host in listOf(
            "10.0.0.1", "172.16.0.1", "172.31.255.255", "192.168.0.1", "169.254.1.1", "100.64.0.1", "100.127.0.1",
            "[fd12::1]", "[fe80::1]", "mypc", "mypc.local", "MyPC.LAN", "mypc.home.arpa",
        )) assertTrue(home(host), host)
        for (host in listOf(
            "172.15.0.1", "172.32.0.1", "192.169.0.1", "100.63.0.1", "100.128.0.1", "8.8.8.8",
            "[2001:db8::1]", "example.com", "local.example.com", "10.example.com",
            // This machine needs no permission.
            "localhost", "127.0.0.1", "127.1.2.3", "[::1]",
        )) assertFalse(home(host), host)
    }

    @Test
    fun unencryptedOnTheInternetIsNoted() {
        assertEquals("The question travels unencrypted.", EndpointUrl.note("http://example.com/v1"))
        assertNull(EndpointUrl.note("https://example.com/v1"))
        assertNull(EndpointUrl.note("http://192.168.1.10:11434/v1"))
        assertNull(EndpointUrl.note("http://localhost:11434/v1"))
        // Refused addresses have their own message.
        assertNull(EndpointUrl.note("http://example.com/v1?key=abc"))
    }
}

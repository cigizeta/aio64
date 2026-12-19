package io.github.cigizeta.aio64.explain

/**
 * The rules for Explain's base URL. Any server is allowed, on this machine or
 * on the internet, as long as it needs no key: Aio64 never sends one, so a
 * paid service refuses and no one can run up a bill.
 */
object EndpointUrl {
    // Parsed here, not with Ktor's Url: that one fills in "localhost" for
    // text without a scheme.
    private val URL = Regex("""^(https?)://(\[[0-9a-f:.]+]|[^\s/:?#@\[\]\\]+)(?::\d{1,5})?(?:/\S*)?$""", RegexOption.IGNORE_CASE)
    private val SCHEME = Regex("""^https?://""", RegexOption.IGNORE_CASE)

    /** Null if [url] may be used, else why not. An address that may carry a
     * key is refused: it would be a way around the rule. (A key hidden in the
     * path cannot be recognized.) */
    fun refusal(url: String): String? {
        val text = url.trim()
        val scheme = SCHEME.find(text) ?: return "The address must start with http:// or https://."
        if ('?' in text || '#' in text) {
            return "Nothing after a ? or # is allowed: it could be a key, and Aio64 never uses one."
        }
        if ('@' in text.substring(scheme.range.last + 1).substringBefore('/')) {
            return "No user name or password is allowed in the address."
        }
        return if (URL.matches(text)) null else "This is not a valid address."
    }

    /** True for this very machine; on a phone, the phone. */
    fun isThisMachine(url: String): Boolean {
        val host = host(url) ?: return false
        return host == "localhost" || host == "::1" || ipv4(host)?.get(0) == 127
    }

    /**
     * True for an address that looks like one of the user's own network: a
     * private or link-local IP, 100.64.0.0/10 (some VPNs), a name that only a
     * home network knows.
     */
    fun isHome(url: String): Boolean {
        val host = host(url) ?: return false
        if (isThisMachine(url)) return false
        ipv4(host)?.let { (a, b) ->
            return a == 10 || (a == 172 && b in 16..31) || (a == 192 && b == 168) ||
                (a == 169 && b == 254) || (a == 100 && b in 64..127)
        }
        if (':' in host) {
            // fc00::/7 (private) and fe80::/10 (link-local).
            val first = host.substringBefore(':').toIntOrNull(16) ?: return false
            return first and 0xfe00 == 0xfc00 || first and 0xffc0 == 0xfe80
        }
        return '.' !in host || HOME_ENDINGS.any { host.endsWith(it) }
    }

    /** Something to know about an allowed address, or null. */
    fun note(url: String): String? {
        val plain = url.trim().startsWith("http://", ignoreCase = true)
        return if (plain && refusal(url) == null && !isThisMachine(url) && !isHome(url)) {
            "The question travels unencrypted."
        } else {
            null
        }
    }

    private val HOME_ENDINGS = listOf(".local", ".lan", ".home", ".home.arpa")

    /** The host in lower case, an IPv6 one without brackets. */
    private fun host(url: String): String? =
        URL.find(url.trim())?.groupValues?.get(2)?.lowercase()?.removeSurrounding("[", "]")?.removeSuffix(".")

    private fun ipv4(host: String): List<Int>? {
        val parts = host.split('.').map { it.toIntOrNull() ?: return null }
        return parts.takeIf { it.size == 4 && it.all { n -> n in 0..255 } }
    }
}

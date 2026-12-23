package io.github.cigizeta.aio64.review

import io.github.cigizeta.aio64.games.GameRecord
import io.github.cigizeta.aio64.games.key
import io.github.cigizeta.aio64.localDate
import io.github.cigizeta.aio64.settings.Account
import io.github.cigizeta.aio64.settings.Site

/**
 * A "Review ready" notification's title and text, the same on Windows and
 * Android: the players, the followed one first (the other order when
 * neither or both are followed: White first), then the day the game ended.
 */
fun reviewReadyText(record: GameRecord, followed: List<Account>): Pair<String, String> {
    fun isFollowed(name: String) = followed.any { it.site == record.site && it.username.equals(name, ignoreCase = true) }
    val blackFirst = isFollowed(record.black) && !isFollowed(record.white)
    val (first, second) = if (blackFirst) record.black to record.white else record.white to record.black
    return "Review ready" to "$first vs $second, ${localDate(record.endedAt)}"
}

/** The tag of a game's "Review ready" notification: apart from its
 * correspondence one, which the game's ID alone tags. */
fun reviewTag(site: Site, siteId: String): String = "review-${site.key}-$siteId"

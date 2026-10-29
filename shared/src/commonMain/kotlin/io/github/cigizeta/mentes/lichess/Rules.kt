package io.github.cigizeta.mentes.lichess

/** The only scope Mentes needs; anything more is refused (least privilege). */
const val REQUIRED_SCOPE = "board:play"

sealed interface ScopeCheck {
    data object Accepted : ScopeCheck
    data class Refused(val scopes: List<String>) : ScopeCheck
}

fun checkScopes(scopes: String?): ScopeCheck {
    val list = scopes.orEmpty().split(',').map { it.trim() }.filter { it.isNotEmpty() }
    return if (list == listOf(REQUIRED_SCOPE)) ScopeCheck.Accepted else ScopeCheck.Refused(list)
}

/**
 * The ongoing games Mentes plays: standard correspondence only. Your-turn
 * games first; otherwise Lichess's own order (most urgent first) is kept,
 * since the sort is stable.
 */
fun correspondenceGames(playing: Playing): List<PlayingGame> =
    playing.nowPlaying
        .filter { it.speed == "correspondence" && it.variant.key == "standard" }
        .sortedByDescending { it.isMyTurn }

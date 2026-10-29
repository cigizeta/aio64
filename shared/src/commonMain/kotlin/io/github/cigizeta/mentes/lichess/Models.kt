package io.github.cigizeta.mentes.lichess

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Only the fields Mentes uses; Lichess sends many more. */
val LichessJson = Json { ignoreUnknownKeys = true }

/** One entry of `POST /api/token/test`; Lichess answers `null` for an unknown token. */
@Serializable
data class TokenInfo(
    val userId: String? = null,
    /** Comma-separated, empty for a scopeless token. */
    val scopes: String? = null,
    val expires: Long? = null,
)

@Serializable
data class Account(val username: String)

@Serializable
data class Playing(val nowPlaying: List<PlayingGame> = emptyList())

@Serializable
data class PlayingGame(
    val gameId: String,
    val fullId: String = "",
    /** The user's color: "white" or "black". */
    val color: String,
    val fen: String = "",
    val lastMove: String = "",
    val isMyTurn: Boolean = false,
    val speed: String = "",
    val variant: Variant = Variant(),
    val opponent: Opponent = Opponent(),
)

@Serializable
data class Variant(val key: String = "standard")

@Serializable
data class Opponent(
    val id: String? = null,
    val username: String = "",
    val rating: Int? = null,
    /** Set for a game against the Lichess AI. */
    val ai: Int? = null,
)

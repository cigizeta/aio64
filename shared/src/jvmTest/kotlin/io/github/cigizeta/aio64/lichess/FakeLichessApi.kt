package io.github.cigizeta.aio64.lichess

/** A Lichess without the network: tests set what it answers and read what
 * it was asked. Anything not set fails loudly. */
open class FakeLichessApi : LichessApi, TokenApi {
    var account: String = "Me"
    var scopes: Map<String, Set<String>> = emptyMap()
    var ongoingGames: List<OngoingGame> = emptyList()
    var seeks: List<Seek> = emptyList()
    var seeksFail: Boolean = false
    /** Why a post is refused; null to accept it. */
    var postRefused: String? = null
    /** Null to fail. */
    var rating: MyRating? = null
    /** Game ID to its export line. */
    var exports: Map<String, String> = emptyMap()
    val calls: MutableList<String> = mutableListOf()

    override fun accountName(): String = account
    override fun tokenInfo(token: String): TokenInfo? = scopes[token]?.let { TokenInfo(it, expires = null) }
    override fun ongoing(): List<OngoingGame> = ongoingGames.also { calls += "ongoing" }
    /** Deadlines and ratings by game ID, null to fail; not recorded in [calls]. */
    var infos: Map<String, ExportInfo>? = emptyMap()
    override fun exportInfo(gameIds: List<String>): Map<String, ExportInfo> =
        infos?.filterKeys { it in gameIds } ?: throw LichessException("export unavailable")
    override fun lobbySeeks(): List<Seek> {
        calls += "seeks"
        if (seeksFail) throw LichessException("seeks unavailable")
        return seeks
    }
    override fun postSeek(request: SeekRequest): String {
        calls += "postSeek ${request.days}"
        postRefused?.let { throw LichessException(it) }
        return "seek"
    }
    override fun myRating(): MyRating {
        calls += "myRating"
        return rating ?: throw LichessException("rating unavailable")
    }
    override fun move(gameId: String, uci: String) { calls += "move $gameId $uci" }
    override fun resign(gameId: String) { calls += "resign $gameId" }
    override fun draw(gameId: String, accept: Boolean) { calls += "draw $gameId $accept" }
    /** Games Lichess has deleted. */
    var deleted: Set<String> = emptySet()
    override fun exportGame(gameId: String): String =
        if (gameId in deleted) throw LichessException("not found", notFound = true) else exports[gameId]?.also { calls += "export $gameId" } ?: throw LichessException("no export for $gameId")
    override fun events(): LineStream = error("events not faked")
    override fun gameStream(gameId: String): LineStream = error("game stream not faked")
}

/** A stream that hands out [lines], then ends. */
class ListLineStream(lines: List<String>) : LineStream {
    private val rest = ArrayDeque(lines)
    override fun next(): String? = rest.removeFirstOrNull()
    override fun close() = rest.clear()
}

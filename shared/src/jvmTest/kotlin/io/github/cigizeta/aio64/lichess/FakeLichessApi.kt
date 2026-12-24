package io.github.cigizeta.aio64.lichess

/** A Lichess without the network: tests set what it answers and read what
 * it was asked. Anything not set fails loudly. */
open class FakeLichessApi : LichessApi, TokenApi {
    var account: String = "Me"
    var scopes: Map<String, Set<String>> = emptyMap()
    var ongoingGames: List<OngoingGame> = emptyList()
    var challengeLists: ChallengeLists = ChallengeLists(emptyList(), emptyList())
    var seeks: List<Seek> = emptyList()
    var seeksFail: Boolean = false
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
    override fun challenges(): ChallengeLists = challengeLists.also { calls += "challenges" }
    override fun lobbySeeks(): List<Seek> {
        calls += "seeks"
        if (seeksFail) throw LichessException("seeks unavailable")
        return seeks
    }
    override fun postSeek(request: GameRequest): String = "seek".also { calls += "postSeek ${request.days}" }
    override fun acceptChallenge(id: String) { calls += "accept $id" }
    override fun declineChallenge(id: String) { calls += "decline $id" }
    override fun cancelChallenge(id: String) { calls += "cancel $id" }
    override fun move(gameId: String, uci: String) { calls += "move $gameId $uci" }
    override fun resign(gameId: String) { calls += "resign $gameId" }
    override fun draw(gameId: String, accept: Boolean) { calls += "draw $gameId $accept" }
    override fun exportGame(gameId: String): String =
        exports[gameId]?.also { calls += "export $gameId" } ?: throw LichessException("no export for $gameId")
    override fun events(): LineStream = error("events not faked")
    override fun gameStream(gameId: String): LineStream = error("game stream not faked")
}

/** A stream that hands out [lines], then ends. */
class ListLineStream(lines: List<String>) : LineStream {
    private val rest = ArrayDeque(lines)
    override fun next(): String? = rest.removeFirstOrNull()
    override fun close() = rest.clear()
}

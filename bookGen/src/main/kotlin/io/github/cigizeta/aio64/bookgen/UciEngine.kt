package io.github.cigizeta.aio64.bookgen

import io.github.cigizeta.aio64.engine.InfoLine
import io.github.cigizeta.aio64.engine.Uci
import java.io.Closeable
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Stockfish for the book: one thread, 64 MB hash, one line, synchronous.
 * Each search starts from a fresh `ucinewgame`, so a position's evaluation
 * does not depend on which positions this engine searched before: the same
 * book on every run, however the positions are spread over the engines.
 */
class UciEngine(executable: File) : Closeable {
    private val process = ProcessBuilder(executable.absolutePath).redirectErrorStream(true).start()
    private val input = process.inputStream.bufferedReader()
    private val output = process.outputStream.bufferedWriter()

    /** The name Stockfish reports, e.g. "Stockfish 19". */
    val name: String

    init {
        send("uci")
        var reported = "Stockfish"
        waitFor("uciok") { line -> if (line.startsWith("id name ")) reported = line.removePrefix("id name ").trim() }
        name = reported
        send("setoption name Threads value 1")
        send("setoption name Hash value 64")
        send("setoption name MultiPV value 1")
    }

    /** The last full line of a search of [fen] to [depth], from the side to
     * move's point of view (as UCI reports it). */
    fun search(fen: String, depth: Int): InfoLine {
        send("ucinewgame")
        send("isready")
        waitFor("readyok")
        send("position fen $fen")
        send("go depth $depth")
        var last: InfoLine? = null
        waitFor("bestmove") { line -> Uci.parseInfo(line)?.takeIf { it.multipv == 1 }?.let { last = it } }
        return last ?: error("Stockfish gave no evaluation for $fen")
    }

    private fun send(command: String) {
        output.write(command)
        output.newLine()
        output.flush()
    }

    private fun waitFor(prefix: String, onLine: (String) -> Unit = {}) {
        while (true) {
            val line = input.readLine() ?: error("Stockfish stopped")
            if (line.startsWith(prefix)) return
            onLine(line)
        }
    }

    override fun close() {
        runCatching { send("quit") }
        if (!process.waitFor(2, TimeUnit.SECONDS)) process.destroy()
    }
}

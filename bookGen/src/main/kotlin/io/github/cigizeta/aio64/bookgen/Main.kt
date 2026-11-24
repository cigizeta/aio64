package io.github.cigizeta.aio64.bookgen

import io.github.cigizeta.aio64.book.BookEntry
import io.github.cigizeta.aio64.book.BookEval
import io.github.cigizeta.aio64.book.BookFormat
import io.github.cigizeta.aio64.book.BookHeader
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread
import kotlin.time.TimeSource

/** Every position of the book is evaluated at this depth: one fixed depth
 * for all entries, so they are comparable, and with one thread per engine,
 * so every run gives the same book. 20 is also the depth Explain trusts. */
const val DEPTH = 20

/**
 * Writes `aio64-book-<version>.bin` into the book folder: Stockfish's
 * evaluation, at [DEPTH], of every position a move of the openings files
 * leads to. Resumable: evaluations go to a progress file as they come, and
 * a rerun skips those already done.
 */
fun main(args: Array<String>) {
    val version = args.singleOrNull()?.toIntOrNull()?.takeIf { it in 1..65535 }
        ?: fail("usage: ./gradlew :bookGen:run --args=\"<book version, 1 to 65535>\"")
    val bookDir = System.getProperty("aio64.bookDir").orEmpty()
        .ifEmpty { fail("Set aio64.bookDir (the book folder) in local.properties.") }
        .let(::File).also { if (!it.isDirectory && !it.mkdirs()) fail("Cannot create the book folder from local.properties.") }
    val stockfish = File(System.getProperty("aio64.stockfish").orEmpty())
    if (!stockfish.isFile) fail("Stockfish not found; run through Gradle (it fetches it).")

    val tree = OpeningTree.fromResources()
    println("Openings: ${tree.lines} lines, ${tree.edges.size} book moves, ${tree.children.size} positions to evaluate.")

    val engineName = UciEngine(stockfish).use { it.name }
    val progress = Progress(File(bookDir, "aio64-book-$version.progress.tsv"), engineName, DEPTH)
    val todo = ConcurrentLinkedQueue(tree.children.values.filter { it.zobrist !in progress.done })
    println("Already evaluated: ${progress.done.size}; to do: ${todo.size}.")

    val started = TimeSource.Monotonic.markNow()
    val total = todo.size
    val finished = AtomicInteger()
    val cores = Runtime.getRuntime().availableProcessors()
    val workers = (1..cores.coerceAtMost(maxOf(total, 1))).map { n ->
        thread(name = "engine-$n") {
            UciEngine(stockfish).use { engine ->
                while (true) {
                    val position = todo.poll() ?: break
                    progress.add(position.zobrist, position.fen, evaluate(engine, position))
                    val f = finished.incrementAndGet()
                    if (f % 100 == 0 || f == total) {
                        val elapsed = started.elapsedNow().inWholeSeconds
                        val eta = elapsed * (total - f) / f
                        println("  $f / $total ($elapsed s, ETA ${eta / 60}m ${eta % 60}s)")
                    }
                }
            }
        }
    }
    workers.forEach { it.join() }

    val evals: Map<Long, BookEval> = progress.done
    val entries = tree.edges.map { edge ->
        BookEntry(edge.parent, edge.move, evals[edge.child] ?: fail("missing evaluation (rerun to resume)"), DEPTH)
    }
    val bytes = BookFormat.write(BookHeader(version, DEPTH, engineName), entries)
    val out = File(bookDir, "aio64-book-$version.bin")
    out.writeBytes(bytes)
    val sha = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
    println("Wrote ${out.name}: ${entries.size} entries, ${bytes.size} bytes, ${started.elapsedNow().inWholeSeconds} s.")
    println("SHA-256: $sha")
}

/** The position's evaluation from White's side: Stockfish at [DEPTH], or the
 * rules when the game is over (no legal move). */
fun evaluate(engine: UciEngine, position: io.github.cigizeta.aio64.chess.Position): BookEval {
    val white = position.sideToMove == io.github.cigizeta.aio64.chess.Color.WHITE
    if (position.legalMoves.isEmpty()) {
        return when (position.status) {
            // The side to move is mated: the move that led here mates at once.
            io.github.cigizeta.aio64.chess.Status.CHECKMATE -> BookEval.Mate(if (white) -1 else 1)
            else -> BookEval.Cp(0)
        }
    }
    val line = engine.search(position.fen, DEPTH)
    val sign = if (white) 1 else -1
    return line.mate?.let { BookEval.Mate(it * sign) } ?: BookEval.Cp((line.cp ?: 0) * sign)
}

fun fail(message: String): Nothing {
    System.err.println(message)
    kotlin.system.exitProcess(1)
}

/** Evaluations done so far, kept in a TSV file (key, FEN, evaluation) so a
 * stopped run resumes. Its first line records the engine and depth; a
 * progress file from another engine or depth is refused. */
class Progress(private val file: File, engine: String, depth: Int) {
    private val headerLine = "# $engine, depth $depth"
    val done: MutableMap<Long, BookEval> = ConcurrentHashMap()

    init {
        if (file.isFile) {
            val lines = file.readLines()
            if (lines.firstOrNull() != headerLine) {
                fail("${file.name} was made by another engine or depth (${lines.firstOrNull()}); delete it to start over.")
            }
            lines.drop(1).filter { it.isNotBlank() }.forEach { line ->
                val (key, _, raw) = line.split('\t')
                done[key.toLong()] = BookFormat.decodeEval(raw.toInt())
            }
        } else {
            file.writeText("$headerLine\n")
        }
    }

    @Synchronized
    fun add(key: Long, fen: String, eval: BookEval) {
        file.appendText("$key\t$fen\t${BookFormat.encodeEval(eval)}\n")
        done[key] = eval
    }
}

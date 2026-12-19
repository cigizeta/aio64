package io.github.cigizeta.aio64.bookgen

import io.github.cigizeta.aio64.book.GameBook
import io.github.cigizeta.aio64.book.Polyglot
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import kotlin.system.exitProcess
import kotlin.time.TimeSource

private const val USAGE = "Usage: ./gradlew :bookGen:run --args=\"'<PGN file>' [--min-games 10]\""

/** What the command line asks for. */
class Options(val file: String, val minGames: Int) {
    companion object {
        const val MIN_GAMES = 10

        fun parse(args: List<String>): Options {
            var file: String? = null
            var minGames = MIN_GAMES
            var i = 0
            while (i < args.size) {
                val arg = args[i++]
                when {
                    arg == "--min-games" -> minGames = args.getOrNull(i++)?.toIntOrNull()?.takeIf { it > 0 }
                        ?: throw InputException("--min-games needs a number, 1 or more.\n$USAGE")
                    arg.startsWith("--") -> throw InputException("Unknown option: $arg\n$USAGE")
                    file == null -> file = arg
                    else -> throw InputException("One PGN file only; a path with spaces needs quotes.\n$USAGE")
                }
            }
            return Options(windowsPath(file ?: throw InputException(USAGE)), minGames)
        }

        /** Git Bash's "/c/folder" as Windows knows it. */
        private fun windowsPath(path: String): String =
            if (File.separatorChar == '\\') path.replace(Regex("^/([A-Za-z])/"), "$1:/") else path
    }
}

/**
 * Counts the moves of a PGN collection and writes two books of them into the
 * book folder: `<name>-n10.bin` in Polyglot format, each move weighted by its
 * number of games, and `<name>-n10.a64` in Aio64's own, with results and
 * ratings. 10 is the minimum of games for a move to enter.
 */
fun main(args: Array<String>) {
    try {
        build(Options.parse(args.toList()))
    } catch (e: InputException) {
        System.err.println(e.message)
        exitProcess(1)
    }
}

private fun build(options: Options) {
    val folder = File(System.getProperty("aio64.bookDir").orEmpty()
        .ifEmpty { throw InputException("Set aio64.bookDir (the book folder) in local.properties.") })
    if (!folder.isDirectory && !folder.mkdirs()) throw InputException("Cannot create the book folder named in local.properties.")
    val collection = Collection(File(options.file))

    println("Reading ${collection.name} twice; a move enters with at least ${options.minGames} games.")
    val started = TimeSource.Monotonic.markNow()
    fun seconds() = started.elapsedNow().inWholeSeconds
    val counted = count(
        options.minGames,
        progress = { pass, games -> if (games % 50_000 == 0) println("  pass $pass of 2: ${grouped(games)} games, ${seconds()} s") },
        finished = { pass, games -> println("Finished pass $pass of 2: ${grouped(games)} games, ${seconds()} s") },
        games = collection::forEachGame,
    )
    if (counted.games == 0) throw InputException("No games to count in ${options.file}.")

    val name = "${collection.name}-n${options.minGames}"
    write(File(folder, "$name.bin"), Polyglot.write(counted.moves))
    write(File(folder, "$name.a64"), GameBook.write(options.minGames, counted.games, counted.moves))

    println("Games counted: ${grouped(counted.games)}")
    if (counted.cut > 0) println("  of which up to an unreadable move: ${grouped(counted.cut)}")
    if (counted.otherStart > 0) println("Skipped, another starting position: ${grouped(counted.otherStart)}")
    if (counted.variants > 0) println("Skipped, not standard chess: ${grouped(counted.variants)}")
    println("Positions: ${grouped(counted.moves.distinctBy { it.key }.size)}, moves: ${grouped(counted.moves.size)}")
    println("Written to the book folder: $name.bin, $name.a64")
    println("Time: ${seconds()} s")
}

/** "863,790". */
private fun grouped(number: Int): String = number.toString().reversed().chunked(3).joinToString(",").reversed()

/** Under a temporary name until complete: a stopped run leaves no half book. */
private fun write(file: File, bytes: ByteArray) {
    val temporary = File(file.path + ".tmp")
    temporary.writeBytes(bytes)
    Files.move(temporary.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
}

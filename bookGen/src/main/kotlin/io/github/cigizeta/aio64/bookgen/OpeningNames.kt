package io.github.cigizeta.aio64.bookgen

import io.github.cigizeta.aio64.games.ResourceOpenings
import java.io.File

/**
 * Writes the openings' names by position into the folder given, for the
 * Android app, which would take too long to work them out at every start.
 * Run by the Android build.
 */
object OpeningNames {
    @JvmStatic
    fun main(args: Array<String>) {
        val file = File(args.single(), ResourceOpenings.NAMES)
        file.parentFile.mkdirs()
        val names = ResourceOpenings.replayAll()
        check(names.isNotEmpty()) { "No openings files." }
        file.writeText(ResourceOpenings.write(names))
    }
}

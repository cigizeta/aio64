package io.github.cigizeta.aio64.lichess

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** How long a game stream may stay silent before it counts as dead.
 * Lichess's keep-alive lines come every few seconds; 20 s is several missed
 * ones. */
internal const val STREAM_SILENCE_MILLIS = 20_000L

/** The wait before a dropped stream is opened again; doubled each time. */
private const val FIRST_WAIT_MILLIS = 5_000L

/**
 * Reads a game stream line by line until [onLine] returns true, opening it
 * again whenever it drops, or until canceled. One stream is open at a time.
 *
 * A connection can die without an error (sleep, a network change): a stream
 * silent for [silenceMillis], keep-alive lines included, is taken as dead,
 * closed and reopened; so is one that [isDead] gives up on, asked every few
 * seconds.
 *
 * The callbacks run in the caller's context, the blocking calls on [io]:
 * closing too, which can wait for a blocked read to let go of the stream
 * (on the UI thread, that froze the app for seconds; developer, 2026-12-23).
 */
internal suspend fun followStream(
    io: CoroutineDispatcher,
    /** A monotonic clock in milliseconds. */
    now: () -> Long,
    silenceMillis: Long,
    open: () -> LineStream,
    /** Called with each stream opened, before its first line. */
    onOpen: (LineStream) -> Unit = {},
    isDead: () -> Boolean = { false },
    /** Asked after a stream dropped: whether it was of use, so that the
     * waits start again from the shortest. */
    wasUseful: () -> Boolean = { true },
    onDrop: () -> Unit = {},
    /** Waits before the next try. */
    wait: suspend (millis: Long) -> Unit = { delay(it) },
    longestWaitMillis: Long = 5 * 60_000L,
    /** Every line but the keep-alive ones; true ends it all. A
     * [LichessException] drops the stream. */
    onLine: (String) -> Boolean,
) {
    var backoff = FIRST_WAIT_MILLIS
    while (true) {
        // Kept here from inside the call: canceled while opening, withContext
        // would drop its result and leave the stream open.
        var stream: LineStream? = null
        var asked: Long? = null
        try {
            withContext(io) { stream = open() }
            val opened = checkNotNull(stream)
            onOpen(opened)
            if (readLines(io, now, silenceMillis, opened, isDead, onLine)) return
        } catch (e: LichessException) {
            asked = e.retryAfterMillis
        } finally {
            withContext(NonCancellable + io) { stream?.close() }
        }
        currentCoroutineContext().ensureActive()
        if (stream != null && wasUseful()) backoff = FIRST_WAIT_MILLIS
        asked?.let { backoff = it }
        onDrop()
        wait(backoff)
        backoff = (backoff * 2).coerceAtMost(longestWaitMillis)
    }
}

/** One stream, to its end: true when [onLine] ended it. */
private suspend fun readLines(
    io: CoroutineDispatcher,
    now: () -> Long,
    silenceMillis: Long,
    stream: LineStream,
    isDead: () -> Boolean,
    onLine: (String) -> Boolean,
): Boolean = coroutineScope {
    // A flow only as a value safe to share between threads.
    val heard = MutableStateFlow(now())
    // Closing the stream is what ends a blocked read, next() then returning
    // null: done here when the stream is dead, and when all of this is
    // canceled. Started at once, so that a cancellation always finds it.
    val watchdog = launch(start = CoroutineStart.UNDISPATCHED) {
        try {
            while (now() - heard.value <= silenceMillis && !isDead()) delay(silenceMillis / 4)
        } finally {
            withContext(NonCancellable + io) { stream.close() }
        }
    }
    try {
        var over = false
        while (!over) {
            val line = withContext(io) { stream.next() } ?: break
            heard.value = now()
            // An empty line is proof of life, nothing more.
            over = line.isNotEmpty() && onLine(line)
        }
        over
    } finally {
        watchdog.cancel()
    }
}

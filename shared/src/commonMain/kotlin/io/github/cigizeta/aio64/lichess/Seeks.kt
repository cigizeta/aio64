package io.github.cigizeta.aio64.lichess

import kotlinx.serialization.Serializable

/** The days per move Lichess accepts for correspondence seeks. */
val DAYS_PER_MOVE: List<Int> = listOf(1, 2, 3, 5, 7, 10, 14)

/** One of your correspondence seeks not yet accepted. Lichess's list gives
 * neither its rating range nor, if ever asked, a color. */
data class Seek(val id: String, val username: String, val days: Int?, val rated: Boolean)

/** A correspondence seek to post. Always with days per move: without them
 * it would be a real-time 10+5 seek. No color: Lichess ignores it for these
 * seeks and picks one at random. [ratings]: the opponent's, null for any. */
data class SeekRequest(val days: Int, val rated: Boolean, val ratings: IntRange?) {
    init {
        require(days in DAYS_PER_MOVE) { "days per move must be one of $DAYS_PER_MOVE" }
        require(ratings == null || ratings.first < ratings.last) { "the rating range is empty" }
    }

    /** The fields of `POST /api/board/seek`. */
    fun form(): Map<String, String> = buildMap {
        put("days", days.toString())
        put("rated", rated.toString())
        put("variant", "standard")
        ratings?.let { put("ratingRange", "${it.first}-${it.last}") }
    }
}

/** Your correspondence rating; [provisional] while Lichess is unsure of it. */
data class MyRating(val rating: Int, val provisional: Boolean)

/** The seek form's choices, remembered. The opponent's rating is a gap:
 * at most [below] under yours and [above] over it. */
@Serializable
data class SeekChoices(
    val days: Int = DEFAULT_DAYS,
    val rated: Boolean = true,
    val below: Int = MAX_GAP,
    val above: Int = MAX_GAP,
) {
    /** Within what the form offers, whatever a settings file held. */
    fun normalized(): SeekChoices = SeekChoices(
        days = days.takeIf { it in DAYS_PER_MOVE } ?: DEFAULT_DAYS,
        rated = rated,
        below = gap(below),
        above = gap(above),
    )

    private fun gap(value: Int): Int = value.coerceIn(0, MAX_GAP) / GAP_STEP * GAP_STEP

    /** What the gap comes to for [mine] (null: not known). */
    fun ratings(mine: MyRating?): SeekRatings = when {
        mine == null -> SeekRatings.Unknown
        // No range, as Lichess's own app does. It sends none for the widest
        // gap either; here that is a range as any other, since the form
        // shows it as one (developer, 2026-12-24).
        mine.provisional -> SeekRatings.Anyone
        below == 0 && above == 0 -> SeekRatings.Empty
        // Kept within Lichess's limits, and never empty at either of them.
        else -> SeekRatings.Between(
            (mine.rating - below).coerceIn(LOWEST_RATING, HIGHEST_RATING - GAP_STEP),
            (mine.rating + above).coerceIn(LOWEST_RATING + GAP_STEP, HIGHEST_RATING),
        )
    }

    /** The seek to post, or null when it cannot be: a range asked for is
     * never dropped silently. */
    fun request(mine: MyRating?): SeekRequest? = when (val ratings = ratings(mine)) {
        SeekRatings.Anyone -> SeekRequest(days, rated, null)
        is SeekRatings.Between -> SeekRequest(days, rated, ratings.min..ratings.max)
        SeekRatings.Empty, SeekRatings.Unknown -> null
    }

    companion object {
        /** Before any seek was posted (developer, 2026-12-24). */
        const val DEFAULT_DAYS: Int = 1
        const val MAX_GAP: Int = 500
        const val GAP_STEP: Int = 50

        /** The ratings Lichess takes in a range. */
        const val LOWEST_RATING: Int = 400
        const val HIGHEST_RATING: Int = 2900
    }
}

/** The opponents' ratings a seek asks for. */
sealed interface SeekRatings {
    /** Any rating: no range is sent. */
    data object Anyone : SeekRatings
    data class Between(val min: Int, val max: Int) : SeekRatings
    /** No gap on either side: nothing to ask for. */
    data object Empty : SeekRatings
    /** Your rating is not known, so the gap comes to nothing. */
    data object Unknown : SeekRatings
}

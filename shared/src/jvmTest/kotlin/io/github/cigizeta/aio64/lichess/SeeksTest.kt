package io.github.cigizeta.aio64.lichess

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class SeeksTest {
    private fun gap(below: Int, above: Int) = SeekChoices(below = below, above = above)
    private fun rated(rating: Int) = MyRating(rating, provisional = false)

    @Test
    fun theGapIsAddedToMyRating() {
        assertEquals(SeekRatings.Between(1824, 2124), gap(100, 200).ratings(rated(1924)))
        assertEquals(SeekRatings.Between(1924, 2424), gap(0, 500).ratings(rated(1924)))
        assertEquals(1824..2124, gap(100, 200).request(rated(1924))!!.ratings)
    }

    @Test
    fun theWidestGapIsARangeAsAnyOther() {
        assertEquals(SeekRatings.Between(1424, 2424), gap(500, 500).ratings(rated(1924)))
    }

    @Test
    fun aProvisionalRatingAsksForAnyone() {
        assertEquals(SeekRatings.Anyone, gap(100, 0).ratings(MyRating(1500, provisional = true)))
        assertEquals(SeekRequest(1, rated = true, ratings = null), gap(100, 0).request(MyRating(1500, provisional = true)))
    }

    @Test
    fun aRangeIsNeverDroppedWhenMyRatingIsUnknown() {
        assertEquals(SeekRatings.Unknown, gap(100, 200).ratings(null))
        assertNull(gap(100, 200).request(null))
        assertNull(gap(500, 500).request(null))
    }

    @Test
    fun noGapAtAllCannotBePosted() {
        assertEquals(SeekRatings.Empty, gap(0, 0).ratings(rated(1924)))
        assertNull(gap(0, 0).request(rated(1924)))
    }

    @Test
    fun theRangeStaysWithinLichessLimitsAndIsNeverEmpty() {
        assertEquals(SeekRatings.Between(400, 750), gap(500, 200).ratings(rated(550)))
        assertEquals(SeekRatings.Between(2600, 2900), gap(200, 500).ratings(rated(2800)))
        assertEquals(SeekRatings.Between(400, 450), gap(500, 0).ratings(rated(400)))
        assertEquals(SeekRatings.Between(2850, 2900), gap(0, 500).ratings(rated(3000)))
    }

    @Test
    fun theFormHasARangeOnlyWhenAskedForAndNeverAColor() {
        assertEquals(
            mapOf("days" to "3", "rated" to "true", "variant" to "standard"),
            SeekRequest(3, rated = true, ratings = null).form(),
        )
        assertEquals(
            mapOf("days" to "14", "rated" to "false", "variant" to "standard", "ratingRange" to "1824-2124"),
            SeekRequest(14, rated = false, ratings = 1824..2124).form(),
        )
    }

    @Test
    fun requestsAlwaysHaveDaysPerMove() {
        assertFailsWith<IllegalArgumentException> { SeekRequest(4, rated = true, ratings = null) }
        assertFailsWith<IllegalArgumentException> { SeekRequest(3, rated = true, ratings = 1500..1500) }
    }

    @Test
    fun savedChoicesAreBroughtIntoWhatTheFormOffers() {
        assertEquals(SeekChoices(1, rated = false, below = 0, above = 500), SeekChoices(4, rated = false, below = -10, above = 900).normalized())
        assertEquals(SeekChoices(7, rated = true, below = 100, above = 150), SeekChoices(7, rated = true, below = 120, above = 150).normalized())
    }
}

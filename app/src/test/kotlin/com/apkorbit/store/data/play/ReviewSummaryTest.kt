package com.apkorbit.store.data.play

import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Test

class ReviewSummaryTest {
    private fun r(rating: Int, text: String) = UserReview(text.hashCode().toString(), "u", "", rating, "", text, 0, "", "")

    @Test
    fun findsWhatHappyAndUnhappyReviewersRepeat() {
        val reviews = listOf(
            r(5, "Smooth graphics and great multiplayer"),
            r(5, "Amazing graphics, multiplayer is fun"),
            r(4, "Graphics are smooth"),
            r(1, "Too many ads, crashes on start"),
            r(2, "Constant crashes and ads everywhere"),
            r(1, "ads ads ads"),
        )
        val s = ReviewSummary.of(reviews)!!
        assertTrue(s.praised.any { "graphics" in it }, s.praised.toString())
        assertTrue(s.complaints.any { "ads" in it }, s.complaints.toString())
        assertTrue(s.complaints.any { "crashes" in it }, s.complaints.toString())
        assertEquals(6, s.basedOn)
    }

    @Test
    fun arabicReviewsWork() {
        val reviews = listOf(
            r(5, "الرسومات رائعة واللعب الجماعي ممتع"),
            r(5, "رسومات خرافية"),
            r(1, "إعلانات كثيرة جدا"),
            r(2, "كثرة الإعلانات مزعجة"),
        )
        val s = ReviewSummary.of(reviews)!!
        assertTrue(s.praised.any { "رسومات" in it }, s.praised.toString())
        assertTrue(s.complaints.any { "إعلانات" in it }, s.complaints.toString())
    }

    @Test
    fun tooFewReviewsGiveNoSummary() {
        assertNull(ReviewSummary.of(listOf(r(5, "good"), r(1, "bad"))))
    }
}

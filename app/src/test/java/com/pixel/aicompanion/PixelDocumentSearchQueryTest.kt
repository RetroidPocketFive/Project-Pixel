package com.pixel.aicompanion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PixelDocumentSearchQueryTest {
    @Test
    fun removesQuestionWordsAndPunctuation() {
        assertEquals(
            listOf("recipe", "paprika"),
            PixelDocumentSearchQuery.terms("What recipe have paprika?")
        )
    }

    @Test
    fun keepsUsefulCookingTermsInNaturalQuestions() {
        assertEquals(
            listOf("chicken", "recipe", "smoked", "paprika"),
            PixelDocumentSearchQuery.terms("Which chicken recipe uses smoked paprika?")
        )
    }

    @Test
    fun removesDuplicateTermsAndLimitsQuerySize() {
        assertEquals(
            listOf("paprika", "chicken"),
            PixelDocumentSearchQuery.terms("paprika paprika chicken rice cumin", maxTerms = 2)
        )
    }

    @Test
    fun returnsNoTermsForStopWordOnlyQuestions() {
        assertTrue(PixelDocumentSearchQuery.terms("what is it").isEmpty())
    }

    @Test
    fun returnsNoTermsWhenLimitIsZero() {
        assertTrue(PixelDocumentSearchQuery.terms("smoked paprika", maxTerms = 0).isEmpty())
    }
}

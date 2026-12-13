package com.pixel.aicompanion

import org.junit.Assert.assertEquals
import org.junit.Test

class PixelInteractionStateTest {
    @Test
    fun eachInteractionStateSelectsItsExpectedFaceExpression() {
        assertEquals(PixelExpression.NEUTRAL, PixelInteractionState.IDLE.expression)
        assertEquals(PixelExpression.BORED, PixelInteractionState.BORED.expression)
        assertEquals(PixelExpression.CURIOUS, PixelInteractionState.LISTENING.expression)
        assertEquals(PixelExpression.THINKING, PixelInteractionState.THINKING.expression)
        assertEquals(PixelExpression.SPEAKING, PixelInteractionState.SPEAKING.expression)
        assertEquals(PixelExpression.HAPPY, PixelInteractionState.RESPONDING.expression)
        assertEquals(PixelExpression.CONFUSED, PixelInteractionState.ERROR.expression)
        assertEquals(PixelExpression.SLEEPY, PixelInteractionState.SLEEPING.expression)
    }
}

package com.pixel.aicompanion

/**
 * Describes what Pixel is doing at the interaction level.
 *
 * Voice and AI services can update this state later without needing
 * to know how the face is drawn.
 */
enum class PixelInteractionState(val expression: PixelExpression) {
    IDLE(PixelExpression.NEUTRAL),
    BORED(PixelExpression.BORED),
    LISTENING(PixelExpression.CURIOUS),
    THINKING(PixelExpression.THINKING),
    SPEAKING(PixelExpression.SPEAKING),
    RESPONDING(PixelExpression.HAPPY),
    ERROR(PixelExpression.CONFUSED),
    SLEEPING(PixelExpression.SLEEPY)
}

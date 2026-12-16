package com.pixel.aicompanion

/**
 * Describes what Pixel is doing at the interaction level.
 *
 * The response state uses the speaking face. There is no separate SPEAKING
 * interaction state because it duplicates the response phase.
 */
enum class PixelInteractionState(val expression: PixelExpression) {
    IDLE(PixelExpression.NEUTRAL),
    BORED(PixelExpression.BORED),
    LISTENING(PixelExpression.CURIOUS),
    THINKING(PixelExpression.THINKING),
    RESPONDING(PixelExpression.SPEAKING),
    ERROR(PixelExpression.CONFUSED),
    SLEEPING(PixelExpression.SLEEPY)
}

package com.pixel.aicompanion.ai

/**
 * Builds model requests with Pixel's communication guidance at the start.
 * Existing system messages are removed to prevent duplicate instructions.
 */
object PixelGenerationRequestFactory {
    fun create(
        messages: List<PixelMessage>,
        maxNewTokens: Int = 256,
        temperature: Float = 0.7f
    ): GenerationRequest {
        val conversationMessages = messages.filter { it.role != MessageRole.SYSTEM }
        return GenerationRequest(
            messages = listOf(PixelCommunicationStyle.systemMessage()) + conversationMessages,
            maxNewTokens = maxNewTokens,
            temperature = temperature
        )
    }
}

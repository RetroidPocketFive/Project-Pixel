package com.pixel.aicompanion.ai

/**
 * Stable contract between Pixel Core and any AI inference backend.
 *
 * Pixel Core must not depend on a specific model family, file format, or
 * inference runtime. A future llama.cpp, another on-device runtime, or an
 * explicitly configured remote provider can implement this contract.
 */
interface PixelAiEngine {
    val descriptor: PixelAiEngineDescriptor

    suspend fun generate(
        request: PixelAiRequest,
        options: PixelAiGenerationOptions = PixelAiGenerationOptions()
    ): PixelAiResponse

    fun close()
}

data class PixelAiEngineDescriptor(
    val engineId: String,
    val displayName: String,
    val modelName: String,
    val location: PixelAiExecutionLocation,
    val capabilities: Set<PixelAiCapability> = emptySet()
)

enum class PixelAiExecutionLocation {
    ON_DEVICE,
    HOME_SERVER,
    REMOTE_SERVICE
}

enum class PixelAiCapability {
    CHAT,
    STREAMING,
    TOOL_CALLING,
    IMAGE_INPUT,
    AUDIO_INPUT
}

data class PixelAiRequest(
    val systemInstruction: String,
    val userMessage: String,
    val conversationContext: List<PixelAiMessage> = emptyList()
)

data class PixelAiMessage(
    val role: PixelAiMessageRole,
    val content: String
)

enum class PixelAiMessageRole {
    USER,
    ASSISTANT
}

data class PixelAiGenerationOptions(
    val temperature: Float = 0.7f,
    val maxOutputTokens: Int = 512
)

data class PixelAiResponse(
    val text: String,
    val inputTokens: Int? = null,
    val outputTokens: Int? = null,
    val finishReason: String? = null
)

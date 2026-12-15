package com.pixel.aicompanion.ai

import kotlinx.coroutines.flow.Flow

/** A model file and its provenance, independent of any particular runtime. */
data class PixelModelDescriptor(
    val id: String,
    val displayName: String,
    val family: String,
    val format: ModelFormat,
    val quantisation: String? = null,
    val expectedMemoryMb: Int? = null,
    val contextWindowTokens: Int? = null,
    val licence: String? = null,
    val source: String? = null
)

enum class ModelFormat {
    GGUF,
    OTHER
}

data class PixelMessage(
    val role: MessageRole,
    val content: String
)

enum class MessageRole {
    SYSTEM,
    USER,
    ASSISTANT
}

data class GenerationRequest(
    val messages: List<PixelMessage>,
    val maxNewTokens: Int = 256,
    val temperature: Float = 0.7f
)

sealed interface GenerationEvent {
    data class Token(val text: String) : GenerationEvent
    data object Completed : GenerationEvent
    data class Failed(val message: String, val recoverable: Boolean = true) : GenerationEvent
}

enum class EngineState {
    NOT_LOADED,
    LOADING,
    READY,
    GENERATING,
    ERROR
}

data class EngineStatus(
    val state: EngineState = EngineState.NOT_LOADED,
    val activeModelId: String? = null,
    val message: String? = null
)

data class EngineCapabilities(
    val streaming: Boolean,
    val cancellation: Boolean,
    val supportedFormats: Set<ModelFormat>,
    val maximumContextTokens: Int? = null
)

sealed interface EngineOperationResult {
    data object Success : EngineOperationResult
    data class Failure(val message: String) : EngineOperationResult
}

/**
 * Stable boundary between Pixel Core and a replaceable inference runtime.
 * Implementations must not store the user's only copy of memory or history.
 */
interface PixelAiEngine {
    suspend fun load(model: PixelModelDescriptor): EngineOperationResult

    fun generate(request: GenerationRequest): Flow<GenerationEvent>

    fun cancel()

    suspend fun unload()

    fun status(): EngineStatus

    fun capabilities(): EngineCapabilities
}

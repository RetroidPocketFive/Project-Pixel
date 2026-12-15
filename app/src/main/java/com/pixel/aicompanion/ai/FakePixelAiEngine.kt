package com.pixel.aicompanion.ai

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

/**
 * A predictable placeholder used to test Pixel Core before a real model runtime
 * is installed. It does not perform AI inference.
 */
class FakePixelAiEngine : PixelAiEngine {
    private var currentStatus = EngineStatus()

    override suspend fun load(model: PixelModelDescriptor): EngineOperationResult {
        currentStatus = EngineStatus(
            state = EngineState.READY,
            activeModelId = model.id,
            message = "Fake engine ready. No AI model has been loaded."
        )
        return EngineOperationResult.Success
    }

    override fun generate(request: GenerationRequest): Flow<GenerationEvent> = flow {
        if (currentStatus.state != EngineState.READY &&
            currentStatus.state != EngineState.GENERATING
        ) {
            emit(GenerationEvent.Failed("Load an AI model before generating a response."))
            return@flow
        }

        currentStatus = currentStatus.copy(state = EngineState.GENERATING)
        val response = "Pixel's test engine is connected. Real AI inference is not installed yet."
        emit(GenerationEvent.Token(response))
        currentStatus = currentStatus.copy(state = EngineState.READY)
        emit(GenerationEvent.Completed)
    }

    override fun cancel() {
        if (currentStatus.state == EngineState.GENERATING) {
            currentStatus = currentStatus.copy(
                state = EngineState.READY,
                message = "Generation cancelled."
            )
        }
    }

    override suspend fun unload() {
        currentStatus = EngineStatus(
            state = EngineState.NOT_LOADED,
            message = "No model is loaded."
        )
    }

    override fun status(): EngineStatus = currentStatus

    override fun capabilities() = EngineCapabilities(
        streaming = true,
        cancellation = true,
        supportedFormats = setOf(ModelFormat.GGUF, ModelFormat.OTHER)
    )
}

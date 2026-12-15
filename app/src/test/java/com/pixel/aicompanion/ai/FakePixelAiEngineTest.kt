package com.pixel.aicompanion.ai

import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FakePixelAiEngineTest {
    private val model = PixelModelDescriptor(
        id = "test-model",
        displayName = "Pixel Test Model",
        family = "test",
        format = ModelFormat.GGUF
    )

    @Test
    fun engineStartsWithoutAModel() {
        val engine = FakePixelAiEngine()

        assertEquals(EngineState.NOT_LOADED, engine.status().state)
    }

    @Test
    fun loadingModelMakesEngineReady() = runBlocking {
        val engine = FakePixelAiEngine()

        assertEquals(EngineOperationResult.Success, engine.load(model))
        assertEquals(EngineState.READY, engine.status().state)
        assertEquals("test-model", engine.status().activeModelId)
    }

    @Test
    fun generationStreamsResponseAndCompletes() = runBlocking {
        val engine = FakePixelAiEngine()
        engine.load(model)

        val events = engine.generate(
            GenerationRequest(
                messages = listOf(PixelMessage(MessageRole.USER, "Hello Pixel"))
            )
        ).toList()

        assertTrue(events.first() is GenerationEvent.Token)
        assertEquals(GenerationEvent.Completed, events.last())
        assertEquals(EngineState.READY, engine.status().state)
    }

    @Test
    fun generationWithoutModelReturnsFailure() = runBlocking {
        val engine = FakePixelAiEngine()

        val events = engine.generate(
            GenerationRequest(
                messages = listOf(PixelMessage(MessageRole.USER, "Hello"))
            )
        ).toList()

        assertTrue(events.single() is GenerationEvent.Failed)
    }

    @Test
    fun unloadReturnsEngineToNotLoadedState() = runBlocking {
        val engine = FakePixelAiEngine()
        engine.load(model)

        engine.unload()

        assertEquals(EngineState.NOT_LOADED, engine.status().state)
        assertEquals(null, engine.status().activeModelId)
    }
}

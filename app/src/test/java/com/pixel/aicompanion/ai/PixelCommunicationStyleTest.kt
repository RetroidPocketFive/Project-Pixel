package com.pixel.aicompanion.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PixelCommunicationStyleTest {
    @Test
    fun generationRequestStartsWithOnePixelSystemMessage() {
        val request = PixelGenerationRequestFactory.create(
            listOf(
                PixelMessage(MessageRole.SYSTEM, "old system message"),
                PixelMessage(MessageRole.USER, "Hello Pixel")
            )
        )

        assertEquals(MessageRole.SYSTEM, request.messages.first().role)
        assertEquals(PixelCommunicationStyle.STE_SYSTEM_INSTRUCTION, request.messages.first().content)
        assertEquals(1, request.messages.count { it.role == MessageRole.SYSTEM })
        assertEquals("Hello Pixel", request.messages.last().content)
    }

    @Test
    fun createsSystemMessage() {
        val message = PixelCommunicationStyle.systemMessage()

        assertEquals(MessageRole.SYSTEM, message.role)
        assertTrue(message.content.contains("ASD-STE100"))
        assertTrue(message.content.contains("Prefer short sentences"))
        assertTrue(message.content.contains("UK English"))
    }

    @Test
    fun systemInstructionRequiresHonestCapabilityReporting() {
        val instruction = PixelCommunicationStyle.STE_SYSTEM_INSTRUCTION

        assertTrue(instruction.length < 1200)
        assertTrue(instruction.contains("Do not invent measurements"))
        assertTrue(instruction.contains("Do not guess a value"))
        assertTrue(instruction.contains("operation has succeeded"))
        assertTrue(instruction.contains("label estimates"))
    }
}

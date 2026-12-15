package com.pixel.aicompanion.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PixelCommunicationStyleTest {
    @Test
    fun createsSystemMessage() {
        val message = PixelCommunicationStyle.systemMessage()

        assertEquals(MessageRole.SYSTEM, message.role)
        assertTrue(message.content.contains("ASD-STE100"))
        assertTrue(message.content.contains("Prefer short sentences"))
        assertTrue(message.content.contains("UK English"))
    }
}

package com.pixel.aicompanion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PixelPdfReaderTest {
    @Test
    fun shortPageProducesOneChunkWithPageNumber() {
        val chunks = PixelPdfReader.chunkPage(3, "A short recipe page.")
        assertEquals(1, chunks.size)
        assertEquals(3, chunks.first().pageNumber)
        assertEquals("A short recipe page.", chunks.first().text)
    }

    @Test
    fun longPageIsSplitIntoBoundedOverlappingChunks() {
        val text = (1..180).joinToString(" ") { "ingredient$it" }
        val chunks = PixelPdfReader.chunkPage(7, text)
        assertTrue(chunks.size > 1)
        assertTrue(chunks.all { it.text.length <= 800 })
        assertTrue(chunks.all { it.pageNumber == 7 })
        assertEquals(chunks.indices.toList(), chunks.map { it.chunkIndex })
        assertTrue(chunks.zipWithNext().all { (first, second) ->
            first.text.takeLast(40).split(' ').any { it in second.text.split(' ') }
        })
    }

    @Test
    fun blankPageProducesNoChunks() {
        assertTrue(PixelPdfReader.chunkPage(1, "   ").isEmpty())
    }
}

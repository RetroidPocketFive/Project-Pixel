package com.pixel.aicompanion

import org.junit.Assert.assertEquals
import org.junit.Test

class PixelDataPriorityTest {
    @Test
    fun priorityValuesAreStableForDatabaseStorage() {
        assertEquals(1, PixelDataPriority.ESSENTIAL.value)
        assertEquals(2, PixelDataPriority.REGULAR.value)
        assertEquals(3, PixelDataPriority.ARCHIVE.value)
    }

    @Test
    fun unknownStoredPriorityFallsBackToRegular() {
        assertEquals(PixelDataPriority.REGULAR, PixelDataPriority.fromValue(99))
    }
}

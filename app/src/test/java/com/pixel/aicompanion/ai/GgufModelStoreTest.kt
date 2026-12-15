package com.pixel.aicompanion.ai

import java.io.ByteArrayInputStream
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class GgufModelStoreTest {
    @Test
    fun importsValidGgufIntoPrivateModelDirectory() {
        val directory = Files.createTempDirectory("pixel-model-test").toFile()
        try {
            val bytes = byteArrayOf(0x47, 0x47, 0x55, 0x46, 0x03, 0x00, 0x00, 0x00)
            val imported = GgufModelStore(directory).importModel(
                ByteArrayInputStream(bytes),
                "Small test model"
            )

            assertTrue(imported.file.exists())
            assertTrue(imported.file.name.endsWith(".gguf"))
            assertEquals(ModelFormat.GGUF, imported.descriptor.format)
            assertEquals("Small test model", imported.descriptor.displayName)
            assertEquals(bytes.size.toLong(), imported.file.length())
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test
    fun rejectsNonGgufFileAndRemovesTemporaryFile() {
        val directory = Files.createTempDirectory("pixel-model-test").toFile()
        try {
            try {
                GgufModelStore(directory).importModel(
                    ByteArrayInputStream("not a model".toByteArray()),
                    "Incorrect file"
                )
                fail("Expected invalid GGUF input to be rejected")
            } catch (expected: ModelImportException) {
                assertTrue(expected.message!!.contains("not a valid GGUF"))
            }

            assertEquals(0, directory.listFiles()?.size ?: 0)
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test
    fun rejectsEmptyDisplayName() {
        val directory = Files.createTempDirectory("pixel-model-test").toFile()
        try {
            try {
                GgufModelStore(directory).importModel(
                    ByteArrayInputStream(byteArrayOf(0x47, 0x47, 0x55, 0x46)),
                    " "
                )
                fail("Expected blank name to be rejected")
            } catch (expected: IllegalArgumentException) {
                assertTrue(expected.message!!.contains("name"))
            }
        } finally {
            directory.deleteRecursively()
        }
    }
}

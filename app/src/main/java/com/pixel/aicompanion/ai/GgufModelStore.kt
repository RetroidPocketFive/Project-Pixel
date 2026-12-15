package com.pixel.aicompanion.ai

import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import java.util.UUID

/**
 * Copies a user-selected GGUF file into Pixel's private model directory.
 *
 * The caller owns the source stream (for example, a stream opened from the
 * Android Storage Access Framework). Imports are written to a temporary file,
 * validated, and only then moved into the model directory.
 */
class GgufModelStore(
    private val modelDirectory: File
) {
    data class ImportedModel(
        val file: File,
        val descriptor: PixelModelDescriptor
    )

    fun importModel(input: InputStream, displayName: String): ImportedModel {
        require(displayName.isNotBlank()) { "Choose a model file with a name." }
        if (!modelDirectory.exists() && !modelDirectory.mkdirs()) {
            throw ModelImportException("Pixel could not create its model storage folder.")
        }
        if (!modelDirectory.isDirectory) {
            throw ModelImportException("Pixel's model storage location is not a folder.")
        }

        val temporary = File.createTempFile("pixel-import-", ".part", modelDirectory)
        try {
            input.use { source ->
                temporary.outputStream().buffered().use { destination ->
                    source.copyTo(destination)
                }
            }

            if (temporary.length() < GGUF_MAGIC.size) {
                throw ModelImportException("This file is too small to be a GGUF model.")
            }

            val magic = ByteArray(GGUF_MAGIC.size)
            BufferedInputStream(FileInputStream(temporary)).use { stream ->
                val read = stream.read(magic)
                if (read != GGUF_MAGIC.size || !magic.contentEquals(GGUF_MAGIC)) {
                    throw ModelImportException("This file is not a valid GGUF file.")
                }
            }

            val modelFile = File(modelDirectory, "pixel-model-${UUID.randomUUID()}.gguf")
            if (!temporary.renameTo(modelFile)) {
                throw ModelImportException("Pixel could not finish saving the model.")
            }

            val descriptor = PixelModelDescriptor(
                id = modelFile.name,
                displayName = displayName,
                family = "unknown",
                format = ModelFormat.GGUF,
                source = "Imported from device storage"
            )
            return ImportedModel(modelFile, descriptor)
        } catch (error: ModelImportException) {
            throw error
        } catch (error: Exception) {
            throw ModelImportException("Model import failed: ${error.message ?: "unknown error"}")
        } finally {
            if (temporary.exists()) temporary.delete()
        }
    }

    companion object {
        private val GGUF_MAGIC = byteArrayOf(0x47, 0x47, 0x55, 0x46)
    }
}

class ModelImportException(message: String) : Exception(message)

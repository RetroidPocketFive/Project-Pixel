package com.pixel.aicompanion

import android.content.Context
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import java.io.File

data class PixelPdfChunk(
    val pageNumber: Int,
    val chunkIndex: Int,
    val text: String
)

data class PixelPdfExtraction(
    val pageCount: Int,
    val chunks: List<PixelPdfChunk>,
    val extractedCharacters: Int,
    val pagesWithoutSelectableText: Int
)

/**
 * Extracts selectable PDF text on-device. Scanned pages need OCR and are not
 * converted to text by this reader.
 */
object PixelPdfReader {
    const val MAX_FILE_BYTES = 40L * 1024L * 1024L
    const val MAX_PAGES = 250
    private const val CHUNK_CHARS = 800
    private const val CHUNK_OVERLAP = 100

    fun extract(context: Context, pdfFile: File): PixelPdfExtraction {
        require(pdfFile.isFile && pdfFile.length() > 0L) { "The PDF file is empty or unavailable." }
        require(pdfFile.length() <= MAX_FILE_BYTES) { "This first PDF reader supports files up to 40 MB." }

        PDFBoxResourceLoader.init(context.applicationContext)
        PDDocument.load(pdfFile).use { document ->
            val pageCount = document.numberOfPages
            require(pageCount in 1..MAX_PAGES) {
                "This first PDF reader supports 1 to $MAX_PAGES pages. This PDF has $pageCount pages."
            }

            val stripper = PDFTextStripper()
            val chunks = mutableListOf<PixelPdfChunk>()
            var totalCharacters = 0
            var pagesWithoutSelectableText = 0

            for (page in 1..pageCount) {
                stripper.startPage = page
                stripper.endPage = page
                val pageText = stripper.getText(document)
                    .replace(Regex("[\\t\\r ]+"), " ")
                    .replace(Regex("\\n{3,}"), "\\n\\n")
                    .trim()
                if (pageText.isNotBlank()) {
                    totalCharacters += pageText.length
                    chunkPage(page, pageText).forEach { chunk ->
                        chunks += chunk.copy(chunkIndex = chunks.count { it.pageNumber == page })
                    }
                } else {
                    pagesWithoutSelectableText++
                }
            }
            return PixelPdfExtraction(pageCount, chunks, totalCharacters, pagesWithoutSelectableText)
        }
    }

    internal fun chunkPage(pageNumber: Int, text: String): List<PixelPdfChunk> {
        val clean = text.trim()
        if (clean.isEmpty()) return emptyList()
        val result = mutableListOf<PixelPdfChunk>()
        var start = 0
        while (start < clean.length) {
            var end = minOf(start + CHUNK_CHARS, clean.length)
            if (end < clean.length) {
                val boundary = clean.lastIndexOf(' ', end)
                if (boundary > start + CHUNK_CHARS / 2) end = boundary
            }
            val part = clean.substring(start, end).trim()
            if (part.isNotEmpty()) result += PixelPdfChunk(pageNumber, result.size, part)
            if (end >= clean.length) break
            start = (end - CHUNK_OVERLAP).coerceAtLeast(start + 1)
        }
        return result
    }
}

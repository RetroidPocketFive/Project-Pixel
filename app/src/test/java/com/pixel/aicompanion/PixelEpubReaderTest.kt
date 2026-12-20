package com.pixel.aicompanion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class PixelEpubReaderTest {
    @Test
    fun extractsBookMetadataAndChaptersInSpineOrder() {
        val file = File.createTempFile("pixel-test", ".epub")
        try {
            ZipOutputStream(file.outputStream()).use { zip ->
                zip.addText("META-INF/container.xml", """<?xml version="1.0"?><container><rootfiles><rootfile full-path="OPS/book.opf"/></rootfiles></container>""")
                zip.addText("OPS/book.opf", """<?xml version="1.0"?><package><metadata><dc:title>Test Book</dc:title><dc:creator>Test Author</dc:creator></metadata><manifest><item id="c1" href="chapter1.xhtml" media-type="application/xhtml+xml"/><item id="c2" href="chapter2.xhtml" media-type="application/xhtml+xml"/></manifest><spine><itemref idref="c1"/><itemref idref="c2"/></spine></package>""")
                zip.addText("OPS/chapter1.xhtml", "<html><head><title>First Chapter</title></head><body><h1>First Chapter</h1><p>Alpha content.</p></body></html>")
                zip.addText("OPS/chapter2.xhtml", "<html><body><h1>Second Chapter</h1><p>Beta content.</p></body></html>")
            }
            val result = PixelEpubReader.extract(file)
            assertEquals("Test Book", result.title)
            assertEquals("Test Author", result.author)
            assertEquals(2, result.chapterCount)
            assertTrue(result.chunks.any { it.pageNumber == 1 && it.text.contains("Alpha content") })
            assertTrue(result.chunks.any { it.pageNumber == 2 && it.text.contains("Beta content") })
        } finally {
            file.delete()
        }
    }

    private fun ZipOutputStream.addText(path: String, value: String) {
        putNextEntry(ZipEntry(path))
        write(value.toByteArray(Charsets.UTF_8))
        closeEntry()
    }
}

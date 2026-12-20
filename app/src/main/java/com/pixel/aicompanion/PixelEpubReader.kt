package com.pixel.aicompanion

import org.jsoup.Jsoup
import org.jsoup.parser.Parser
import java.io.File
import java.io.Reader
import java.net.URI
import java.util.zip.ZipFile

data class PixelEpubExtraction(
    val title: String,
    val author: String,
    val chapterCount: Int,
    val chunks: List<PixelPdfChunk>,
    val extractedCharacters: Int
)

/** Offline EPUB 2/3 text extraction. DRM and image-only content are not processed. */
object PixelEpubReader {
    const val MAX_FILE_BYTES = 30L * 1024L * 1024L
    private const val MAX_CHAPTERS = 500
    private const val MAX_EXTRACTED_CHARACTERS = 15_000_000
    private const val MAX_SINGLE_ENTRY_BYTES = 4 * 1024 * 1024

    fun extract(epubFile: File): PixelEpubExtraction {
        require(epubFile.isFile && epubFile.length() > 0L) { "The EPUB file is empty or unavailable." }
        require(epubFile.length() <= MAX_FILE_BYTES) { "This first EPUB reader supports files up to 30 MB." }

        ZipFile(epubFile).use { zip ->
            val containerEntry = zip.getEntry("META-INF/container.xml")
                ?: error("This file is not a valid EPUB: META-INF/container.xml is missing.")
            val containerText = zip.getInputStream(containerEntry).bufferedReader(Charsets.UTF_8)
                .use { it.readTextBounded(256_000) }
            val container = Jsoup.parse(containerText, "", Parser.xmlParser())
            val opfPath = container.getElementsByTag("rootfile").first()?.attr("full-path")
                ?.takeIf { it.isNotBlank() }
                ?: error("Pixel could not find the EPUB package document.")

            val opfEntry = zip.getEntry(opfPath) ?: error("The EPUB package document is missing.")
            val opfText = zip.getInputStream(opfEntry).bufferedReader(Charsets.UTF_8)
                .use { it.readTextBounded(1_000_000) }
            val packageDoc = Jsoup.parse(opfText, "", Parser.xmlParser())
            val title = packageDoc.getElementsByTag("dc:title").first()?.text()?.trim()
                ?.ifBlank { null } ?: epubFile.nameWithoutExtension
            val author = packageDoc.getElementsByTag("dc:creator").first()?.text()?.trim().orEmpty()

            val manifest = packageDoc.getElementsByTag("item").associateBy { it.attr("id") }
            val spine = packageDoc.getElementsByTag("spine").first()
                ?: error("The EPUB package has no reading order.")
            val orderedItems = spine.getElementsByTag("itemref").mapNotNull { itemRef ->
                val item = manifest[itemRef.attr("idref")] ?: return@mapNotNull null
                val mediaType = item.attr("media-type")
                val properties = item.attr("properties").split(Regex("\\s+"))
                if ("nav" in properties) return@mapNotNull null
                if (mediaType !in setOf("application/xhtml+xml", "text/html")) return@mapNotNull null
                val href = item.attr("href")
                if (href.isBlank()) return@mapNotNull null
                resolveEntryPath(opfPath, href)
            }

            require(orderedItems.isNotEmpty()) { "Pixel could not find readable XHTML chapters in this EPUB." }
            require(orderedItems.size <= MAX_CHAPTERS) {
                "This first EPUB reader supports up to $MAX_CHAPTERS chapters. This book has ${orderedItems.size}."
            }

            val chunks = mutableListOf<PixelPdfChunk>()
            var totalCharacters = 0
            var chapterNumber = 0
            orderedItems.forEach { entryPath ->
                val entry = zip.getEntry(entryPath) ?: return@forEach
                require(entry.size < 0L || entry.size <= MAX_SINGLE_ENTRY_BYTES) {
                    "An EPUB chapter is larger than the 4 MB safety limit."
                }
                val html = zip.getInputStream(entry).bufferedReader(Charsets.UTF_8).use {
                    it.readTextBounded(MAX_SINGLE_ENTRY_BYTES)
                }
                val chapterDoc = Jsoup.parse(html)
                chapterDoc.select("script, style, svg, nav, noscript").remove()
                val chapterTitle = chapterDoc.select("h1, h2, title").first()?.text()?.trim()
                    ?.ifBlank { null } ?: "Chapter ${chapterNumber + 1}"
                val bodyText = chapterDoc.body()?.text()?.trim().orEmpty()
                if (bodyText.isBlank()) return@forEach

                chapterNumber++
                val chapterText = "Chapter $chapterNumber: $chapterTitle. $bodyText"
                totalCharacters += chapterText.length
                require(totalCharacters <= MAX_EXTRACTED_CHARACTERS) {
                    "This EPUB contains more than 15 million extracted characters. Split the book into smaller files."
                }
                chunks += PixelPdfReader.chunkPage(chapterNumber, chapterText)
            }

            require(chunks.isNotEmpty()) {
                "Pixel could not extract readable text from this EPUB. It may contain only images or protected content."
            }
            return PixelEpubExtraction(title, author, chapterNumber, chunks, totalCharacters)
        }
    }

    private fun resolveEntryPath(packagePath: String, href: String): String {
        val cleanHref = href.substringBefore('#').substringBefore('?')
        val resolved = URI(packagePath).resolve(URI(cleanHref)).normalize().path
        val safePath = resolved.removePrefix("/")
        require(safePath.isNotBlank() && !safePath.startsWith("../") && !safePath.contains("/../")) {
            "The EPUB contains an unsafe chapter path."
        }
        return safePath
    }

    private fun Reader.readTextBounded(maxChars: Int): String {
        val output = StringBuilder()
        val buffer = CharArray(8192)
        while (true) {
            val count = read(buffer)
            if (count < 0) break
            require(output.length + count <= maxChars) {
                "An EPUB metadata or chapter file exceeds the reader's safety limit."
            }
            output.append(buffer, 0, count)
        }
        return output.toString()
    }
}

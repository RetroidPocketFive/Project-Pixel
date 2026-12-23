package com.pixel.aicompanion

/**
 * Converts a natural-language question into useful document-search terms.
 * Kept independent of Android and SQLite so its behaviour can be unit tested.
 */
internal object PixelDocumentSearchQuery {
    private val stopWords = setOf(
        "a", "an", "and", "are", "as", "at", "be", "but", "by", "can",
        "could", "did", "do", "does", "for", "from", "had", "has", "have",
        "how", "i", "in", "into", "is", "it", "me", "of", "on", "or",
        "please", "show", "tell", "that", "the", "their", "there", "these",
        "this", "those", "to", "was", "we", "were", "what", "when",
        "where", "which", "who", "why", "with", "would", "you", "your", "uses", "using"
    )

    fun terms(query: String, maxTerms: Int = 6): List<String> {
        if (maxTerms <= 0) return emptyList()
        return Regex("[\\p{L}\\p{N}]+")
            .findAll(query.lowercase())
            .map { it.value }
            .filter { it.length >= 2 && it !in stopWords }
            .distinct()
            .take(maxTerms)
            .toList()
    }
}

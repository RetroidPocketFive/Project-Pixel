package com.pixel.aicompanion

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

/** User-controlled storage importance. Lower numbers have higher importance. */
enum class PixelDataPriority(val value: Int, val label: String) {
    ESSENTIAL(1, "Essential"),
    REGULAR(2, "Regular"),
    ARCHIVE(3, "Archive");

    companion object {
        fun fromValue(value: Int): PixelDataPriority =
            entries.firstOrNull { it.value == value } ?: REGULAR
    }
}

data class PixelStoredDocument(
    val id: Long,
    val name: String,
    val pageCount: Int,
    val importedAt: Long,
    val priority: PixelDataPriority,
    val accessCount: Long,
    val lastAccessedAt: Long?
)

data class PixelDocumentSearchResult(
    val documentName: String,
    val pageNumber: Int,
    val text: String
)

/**
 * Local working database for Pixel's extracted document library.
 *
 * The database is deliberately kept in app-private storage. A separate
 * export/backup layer can copy a consistent database snapshot to a location
 * selected by the user or to cloud storage.
 */
class PixelDocumentStore(context: Context) :
    SQLiteOpenHelper(context.applicationContext, "pixel_documents.db", null, DATABASE_VERSION) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE documents (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                name TEXT NOT NULL,
                page_count INTEGER NOT NULL,
                imported_at INTEGER NOT NULL,
                priority INTEGER NOT NULL DEFAULT 2,
                access_count INTEGER NOT NULL DEFAULT 0,
                last_accessed_at INTEGER
            )""".trimIndent()
        )
        db.execSQL(
            """CREATE TABLE chunks (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                document_id INTEGER NOT NULL,
                page_number INTEGER NOT NULL,
                chunk_index INTEGER NOT NULL,
                text TEXT NOT NULL,
                FOREIGN KEY(document_id) REFERENCES documents(id) ON DELETE CASCADE
            )""".trimIndent()
        )
        db.execSQL("CREATE INDEX chunks_document_page ON chunks(document_id, page_number)")
        db.execSQL("CREATE INDEX documents_priority ON documents(priority)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            db.execSQL("ALTER TABLE documents ADD COLUMN priority INTEGER NOT NULL DEFAULT 2")
            db.execSQL("ALTER TABLE documents ADD COLUMN access_count INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE documents ADD COLUMN last_accessed_at INTEGER")
            db.execSQL("CREATE INDEX IF NOT EXISTS documents_priority ON documents(priority)")
        }
    }

    override fun onConfigure(db: SQLiteDatabase) {
        super.onConfigure(db)
        db.setForeignKeyConstraintsEnabled(true)
    }

    fun indexPdf(
        name: String,
        extraction: PixelPdfExtraction,
        priority: PixelDataPriority = PixelDataPriority.REGULAR
    ): Int {
        require(extraction.chunks.isNotEmpty()) {
            "No selectable text was found. This may be a scanned PDF. OCR is not included yet."
        }
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.delete("documents", "name = ?", arrayOf(name))
            val values = ContentValues().apply {
                put("name", name)
                put("page_count", extraction.pageCount)
                put("imported_at", System.currentTimeMillis())
                put("priority", priority.value)
                put("access_count", 0)
                putNull("last_accessed_at")
            }
            val documentId = db.insertOrThrow("documents", null, values)
            extraction.chunks.forEach { chunk ->
                val chunkValues = ContentValues().apply {
                    put("document_id", documentId)
                    put("page_number", chunk.pageNumber)
                    put("chunk_index", chunk.chunkIndex)
                    put("text", chunk.text)
                }
                db.insertOrThrow("chunks", null, chunkValues)
            }
            db.setTransactionSuccessful()
            return extraction.chunks.size
        } finally {
            db.endTransaction()
        }
    }

    /** Return the library catalogue without loading the extracted text. */
    fun listDocuments(): List<PixelStoredDocument> {
        val documents = mutableListOf<PixelStoredDocument>()
        readableDatabase.rawQuery(
            """SELECT id, name, page_count, imported_at, priority, access_count, last_accessed_at
               FROM documents ORDER BY priority ASC, name COLLATE NOCASE ASC""".trimIndent(),
            null
        ).use { cursor ->
            while (cursor.moveToNext()) {
                documents += PixelStoredDocument(
                    id = cursor.getLong(0),
                    name = cursor.getString(1),
                    pageCount = cursor.getInt(2),
                    importedAt = cursor.getLong(3),
                    priority = PixelDataPriority.fromValue(cursor.getInt(4)),
                    accessCount = cursor.getLong(5),
                    lastAccessedAt = if (cursor.isNull(6)) null else cursor.getLong(6)
                )
            }
        }
        return documents
    }

    /** Change a document's priority. This does not move or delete its data. */
    fun setPriority(documentId: Long, priority: PixelDataPriority) {
        val values = ContentValues().apply { put("priority", priority.value) }
        val changed = writableDatabase.update("documents", values, "id = ?", arrayOf(documentId.toString()))
        require(changed == 1) { "Pixel could not find that document in its library." }
    }

    /** Remove a document and its extracted passages. The original PDF is not changed. */
    fun deleteDocument(documentId: Long) {
        val deleted = writableDatabase.delete("documents", "id = ?", arrayOf(documentId.toString()))
        require(deleted == 1) { "Pixel could not find that document in its library." }
    }

    /** All search terms must occur in a passage. Search usage updates the document's access statistics. */
    fun search(query: String, limit: Int = 12): List<PixelDocumentSearchResult> {
        val terms = query.trim().split(Regex("\\s+"))
            .map { it.trim() }
            .filter { it.length >= 2 }
            .distinct()
            .take(6)
        if (terms.isEmpty()) return emptyList()

        val selection = terms.joinToString(" AND ") { "chunks.text LIKE ?" }
        val args = terms.map { "%$it%" }.toTypedArray()
        val results = mutableListOf<PixelDocumentSearchResult>()
        val matchedDocumentIds = linkedSetOf<Long>()
        readableDatabase.rawQuery(
            """SELECT documents.id, documents.name, chunks.page_number, chunks.text
               FROM chunks
               INNER JOIN documents ON documents.id = chunks.document_id
               WHERE $selection
               ORDER BY documents.priority ASC, documents.imported_at DESC,
                        chunks.page_number ASC, chunks.chunk_index ASC
               LIMIT ${limit.coerceIn(1, 30)}""".trimIndent(),
            args
        ).use { cursor ->
            while (cursor.moveToNext()) {
                matchedDocumentIds += cursor.getLong(0)
                results += PixelDocumentSearchResult(
                    documentName = cursor.getString(1),
                    pageNumber = cursor.getInt(2),
                    text = cursor.getString(3)
                )
            }
        }
        if (matchedDocumentIds.isNotEmpty()) {
            val now = System.currentTimeMillis()
            val db = writableDatabase
            db.beginTransaction()
            try {
                matchedDocumentIds.forEach { id ->
                    db.execSQL(
                        "UPDATE documents SET access_count = access_count + 1, last_accessed_at = ? WHERE id = ?",
                        arrayOf(now, id)
                    )
                }
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
        }
        return results
    }

    /** Export extracted passages as portable Markdown, including original PDF page numbers. */
    fun exportDocumentMarkdown(documentId: Long): Pair<String, String> {
        var documentName = "document"
        val body = StringBuilder()
        readableDatabase.rawQuery(
            "SELECT name FROM documents WHERE id = ?",
            arrayOf(documentId.toString())
        ).use { cursor ->
            require(cursor.moveToFirst()) { "Pixel could not find this document." }
            documentName = cursor.getString(0)
        }
        body.append("# ").append(documentName).append("\n\n")
        body.append("Extracted by Project Pixel. Original source document is unchanged.\n\n")
        readableDatabase.rawQuery(
            "SELECT page_number, chunk_index, text FROM chunks WHERE document_id = ? ORDER BY page_number, chunk_index",
            arrayOf(documentId.toString())
        ).use { cursor ->
            while (cursor.moveToNext()) {
                val sectionLabel = if (documentName.endsWith(".epub", ignoreCase = true)) "Chapter" else "Page"
                body.append("## ").append(sectionLabel).append(" ").append(cursor.getInt(0)).append("\n\n")
                body.append(cursor.getString(2)).append("\n\n")
            }
        }
        return documentName to body.toString()
    }

    fun documentCount(): Int {
        readableDatabase.rawQuery("SELECT COUNT(*) FROM documents", null).use { cursor ->
            return if (cursor.moveToFirst()) cursor.getInt(0) else 0
        }
    }

    companion object {
        private const val DATABASE_VERSION = 2
    }
}

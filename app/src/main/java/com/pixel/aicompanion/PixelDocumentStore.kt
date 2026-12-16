package com.pixel.aicompanion

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

data class PixelDocumentSearchResult(
    val documentName: String,
    val pageNumber: Int,
    val text: String
)

/** Small app-private SQLite index. It stores extracted text, not the original PDF. */
class PixelDocumentStore(context: Context) :
    SQLiteOpenHelper(context.applicationContext, "pixel_documents.db", null, 1) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE documents (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                name TEXT NOT NULL,
                page_count INTEGER NOT NULL,
                imported_at INTEGER NOT NULL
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
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // Versioned migrations will be added when the document schema changes.
    }

    override fun onConfigure(db: SQLiteDatabase) {
        super.onConfigure(db)
        db.setForeignKeyConstraintsEnabled(true)
    }

    fun indexPdf(name: String, extraction: PixelPdfExtraction): Int {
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

    /** All search terms must occur in a chunk. Results retain their source page. */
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
        readableDatabase.rawQuery(
            """SELECT documents.name, chunks.page_number, chunks.text
               FROM chunks
               INNER JOIN documents ON documents.id = chunks.document_id
               WHERE $selection
               ORDER BY documents.imported_at DESC, chunks.page_number ASC, chunks.chunk_index ASC
               LIMIT ${limit.coerceIn(1, 30)}""".trimIndent(),
            args
        ).use { cursor ->
            while (cursor.moveToNext()) {
                results += PixelDocumentSearchResult(
                    documentName = cursor.getString(0),
                    pageNumber = cursor.getInt(1),
                    text = cursor.getString(2)
                )
            }
        }
        return results
    }

    fun documentCount(): Int {
        readableDatabase.rawQuery("SELECT COUNT(*) FROM documents", null).use { cursor ->
            return if (cursor.moveToFirst()) cursor.getInt(0) else 0
        }
    }
}

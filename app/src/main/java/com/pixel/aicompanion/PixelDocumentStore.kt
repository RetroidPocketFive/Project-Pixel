package com.pixel.aicompanion

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import java.io.OutputStream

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
    val lastAccessedAt: Long?,
    val extractedAt: Long,
    val sourceFormat: String,
    val sourceUri: String?,
    val title: String?,
    val author: String?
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
    SQLiteOpenHelper(context.applicationContext, DATABASE_NAME, null, DATABASE_VERSION) {

    private val appContext = context.applicationContext

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE documents (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                name TEXT NOT NULL,
                page_count INTEGER NOT NULL,
                imported_at INTEGER NOT NULL,
                priority INTEGER NOT NULL DEFAULT 2,
                access_count INTEGER NOT NULL DEFAULT 0,
                last_accessed_at INTEGER,
                extracted_at INTEGER NOT NULL DEFAULT 0,
                source_format TEXT NOT NULL DEFAULT 'unknown',
                source_uri TEXT,
                title TEXT,
                author TEXT,
                extraction_version INTEGER NOT NULL DEFAULT 1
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
        if (oldVersion < 3) {
            db.execSQL("ALTER TABLE documents ADD COLUMN extracted_at INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE documents ADD COLUMN source_format TEXT NOT NULL DEFAULT 'unknown'")
            db.execSQL("ALTER TABLE documents ADD COLUMN source_uri TEXT")
            db.execSQL("ALTER TABLE documents ADD COLUMN title TEXT")
            db.execSQL("ALTER TABLE documents ADD COLUMN author TEXT")
            db.execSQL("ALTER TABLE documents ADD COLUMN extraction_version INTEGER NOT NULL DEFAULT 1")
            db.execSQL("UPDATE documents SET extracted_at = imported_at WHERE extracted_at = 0")
        }
    }

    override fun onConfigure(db: SQLiteDatabase) {
        super.onConfigure(db)
        db.setForeignKeyConstraintsEnabled(true)
    }

    fun indexPdf(
        name: String,
        extraction: PixelPdfExtraction,
        priority: PixelDataPriority = PixelDataPriority.REGULAR,
        sourceUri: String? = null,
        title: String? = null,
        author: String? = null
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
                put("extracted_at", System.currentTimeMillis())
                put("source_format", when (name.substringAfterLast('.', "").lowercase()) {
                    "pdf" -> "pdf"
                    "epub" -> "epub"
                    else -> "unknown"
                })
                put("source_uri", sourceUri)
                put("title", title)
                put("author", author)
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
            """SELECT id, name, page_count, imported_at, priority, access_count, last_accessed_at,
                      extracted_at, source_format, source_uri, title, author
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
                    lastAccessedAt = if (cursor.isNull(6)) null else cursor.getLong(6),
                    extractedAt = cursor.getLong(7),
                    sourceFormat = cursor.getString(8),
                    sourceUri = if (cursor.isNull(9)) null else cursor.getString(9),
                    title = if (cursor.isNull(10)) null else cursor.getString(10),
                    author = if (cursor.isNull(11)) null else cursor.getString(11)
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

    /**
     * Search for relevant passages. Meaningful query terms are matched with OR,
     * then passages that contain more terms are ranked first. This supports
     * natural questions without requiring every question word to appear in a
     * single passage.
     */
    fun search(query: String, limit: Int = 12): List<PixelDocumentSearchResult> {
        val terms = PixelDocumentSearchQuery.terms(query)
        if (terms.isEmpty()) return emptyList()

        val selection = terms.joinToString(" OR ") { "chunks.text LIKE ?" }
        val score = terms.joinToString(" + ") {
            "(CASE WHEN chunks.text LIKE ? THEN 1 ELSE 0 END)"
        }
        val patterns = terms.map { "%$it%" }
        val args = (patterns + patterns).toTypedArray()
        val results = mutableListOf<PixelDocumentSearchResult>()
        val matchedDocumentIds = linkedSetOf<Long>()
        readableDatabase.rawQuery(
            """SELECT documents.id, documents.name, chunks.page_number, chunks.text
               FROM chunks
               INNER JOIN documents ON documents.id = chunks.document_id
               WHERE $selection
               ORDER BY ($score) DESC, documents.priority ASC,
                        documents.imported_at DESC, chunks.page_number ASC,
                        chunks.chunk_index ASC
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

    /**
     * Write a consistent SQLite snapshot to a user-selected destination.
     * The active database remains app-private; this is a portable backup copy.
     */
    fun exportDatabaseSnapshot(output: OutputStream) {
        val db = writableDatabase
        db.rawQuery("PRAGMA wal_checkpoint(TRUNCATE)", null).use { cursor ->
            if (cursor.moveToFirst()) {
                val busy = cursor.getInt(0)
                val logFrames = cursor.getInt(1)
                val checkpointedFrames = cursor.getInt(2)
                check(busy == 0 && logFrames <= checkpointedFrames) {
                    "Pixel could not checkpoint every database change. Close other library activity and try again."
                }
            }
        }
        close()
        val databaseFile = appContext.getDatabasePath(DATABASE_NAME)
        require(databaseFile.exists() && databaseFile.length() > 0L) {
            "Pixel's library database does not exist or is empty."
        }
        databaseFile.inputStream().buffered().use { input -> input.copyTo(output) }
        output.flush()
    }

    /** Restore only after validating a temporary copy. Keep the current database for rollback. */
    fun restoreDatabase(input: java.io.InputStream) {
        val databaseFile = appContext.getDatabasePath(DATABASE_NAME)
        val parent = databaseFile.parentFile ?: error("Pixel could not locate its database folder.")
        check(parent.exists() || parent.mkdirs()) { "Pixel could not prepare its database folder." }
        val incoming = java.io.File(parent, "$DATABASE_NAME.restore.tmp")
        val rollback = java.io.File(parent, "$DATABASE_NAME.before-restore-${System.currentTimeMillis()}")
        incoming.delete()
        input.buffered().use { source ->
            incoming.outputStream().buffered().use { target -> source.copyTo(target) }
        }
        require(incoming.exists() && incoming.length() > 0L) { "The selected backup is empty." }
        try {
            validateBackup(incoming)
            close()
            java.io.File(parent, "$DATABASE_NAME-wal").delete()
            java.io.File(parent, "$DATABASE_NAME-shm").delete()
            if (databaseFile.exists()) {
                check(databaseFile.renameTo(rollback)) {
                    "Pixel could not protect the current database. No data was replaced."
                }
            }
            if (!incoming.renameTo(databaseFile)) {
                if (rollback.exists()) rollback.renameTo(databaseFile)
                error("Pixel could not install the restored database. The previous database was preserved where possible.")
            }
            rollback.delete()
        } catch (error: Exception) {
            incoming.delete()
            if (!databaseFile.exists() && rollback.exists()) rollback.renameTo(databaseFile)
            throw error
        }
    }

    private fun validateBackup(file: java.io.File) {
        val candidate = SQLiteDatabase.openDatabase(file.absolutePath, null, SQLiteDatabase.OPEN_READONLY)
        candidate.use { db ->
            require(db.version == DATABASE_VERSION) {
                "This backup uses database version " + db.version + ". Pixel requires version " + DATABASE_VERSION + "."
            }
            db.rawQuery("PRAGMA integrity_check", null).use { cursor ->
                require(cursor.moveToFirst() && cursor.getString(0).equals("ok", ignoreCase = true)) {
                    "The selected backup failed SQLite integrity validation."
                }
            }
            val tables = mutableSetOf<String>()
            db.rawQuery("SELECT name FROM sqlite_master WHERE type='table'", null).use { cursor ->
                while (cursor.moveToNext()) tables += cursor.getString(0)
            }
            require(tables.containsAll(setOf("documents", "chunks"))) {
                "The selected file is not a Project Pixel Library database."
            }
            val columns = mutableSetOf<String>()
            db.rawQuery("PRAGMA table_info(documents)", null).use { cursor ->
                while (cursor.moveToNext()) columns += cursor.getString(1)
            }
            require(columns.containsAll(setOf("id", "name", "page_count", "priority", "extracted_at", "source_format"))) {
                "The selected database is missing required Pixel Library fields."
            }
        }
    }

    companion object {
        private const val DATABASE_NAME = "pixel_documents.db"
        private const val DATABASE_VERSION = 3
    }
}

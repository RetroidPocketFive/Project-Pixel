package com.pixel.aicompanion

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns

data class PixelFolderFile(val uri: Uri, val name: String, val mimeType: String)

/** User-selected document tree access. Read and write are limited to this tree. */
class PixelFolderAccess(val context: Context, private val preferenceName: String = "pixel_folder") {
    fun remember(uri: Uri, flags: Int) {
        context.contentResolver.takePersistableUriPermission(
            uri, flags and (android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        )
        context.getSharedPreferences(preferenceName, Context.MODE_PRIVATE)
            .edit().putString("tree_uri", uri.toString()).apply()
    }

    fun savedUri(): Uri? = context.getSharedPreferences(preferenceName, Context.MODE_PRIVATE)
        .getString("tree_uri", null)?.let(Uri::parse)

    fun revoke() {
        savedUri()?.let { uri ->
            runCatching { context.contentResolver.releasePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION) }
        }
        context.getSharedPreferences(preferenceName, Context.MODE_PRIVATE).edit().remove("tree_uri").apply()
    }


    /**
     * Save an extracted text copy in a Pixel Library subfolder of the selected tree.
     * The PDF source is never modified. The caller must reselect the folder to grant write access.
     */
    fun writeLibraryMarkdown(fileName: String, content: String): String {
        val tree = savedUri() ?: error("Choose a folder before saving the Pixel Library.")
        val treeId = DocumentsContract.getTreeDocumentId(tree)
        val root = DocumentsContract.buildDocumentUriUsingTree(tree, treeId)
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(tree, treeId)
        var libraryUri: Uri? = null
        context.contentResolver.query(
            childrenUri,
            arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME, DocumentsContract.Document.COLUMN_MIME_TYPE),
            null, null, null
        )?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
            val nameCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            val mimeCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_MIME_TYPE)
            while (cursor.moveToNext()) {
                if (cursor.getString(nameCol) == "Pixel Library" &&
                    cursor.getString(mimeCol) == DocumentsContract.Document.MIME_TYPE_DIR) {
                    libraryUri = DocumentsContract.buildDocumentUriUsingTree(tree, cursor.getString(idCol))
                    break
                }
            }
        }
        if (libraryUri == null) {
            libraryUri = DocumentsContract.createDocument(
                context.contentResolver, root, DocumentsContract.Document.MIME_TYPE_DIR, "Pixel Library"
            ) ?: error("Android could not create the Pixel Library folder. Check write permission.")
        }
        val safeBase = fileName.substringBeforeLast('.', fileName)
            .replace(Regex("[^A-Za-z0-9._ -]"), "_").take(100).ifBlank { "document" }
        val outputName = "$safeBase.md"
        val libraryChildrenId = DocumentsContract.getDocumentId(libraryUri!!)
        val libraryChildren = DocumentsContract.buildChildDocumentsUriUsingTree(tree, libraryChildrenId)
        var existing: Uri? = null
        context.contentResolver.query(
            libraryChildren,
            arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME),
            null, null, null
        )?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
            val nameCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            while (cursor.moveToNext()) {
                if (cursor.getString(nameCol) == outputName) {
                    existing = DocumentsContract.buildDocumentUriUsingTree(tree, cursor.getString(idCol))
                    break
                }
            }
        }
        existing?.let { DocumentsContract.deleteDocument(context.contentResolver, it) }
        val created = DocumentsContract.createDocument(
            context.contentResolver, libraryUri!!, "text/markdown", outputName
        ) ?: error("Android could not create $outputName in Pixel Library.")
        context.contentResolver.openOutputStream(created, "wt")?.bufferedWriter(Charsets.UTF_8)?.use {
            it.write(content)
        } ?: error("Android could not write the extracted document.")
        return "Pixel Library/$outputName"
    }

    fun listFiles(): List<PixelFolderFile> {
        val tree = savedUri() ?: return emptyList()
        val treeId = DocumentsContract.getTreeDocumentId(tree)
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, treeId)
        val result = mutableListOf<PixelFolderFile>()
        context.contentResolver.query(
            children,
            arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME, DocumentsContract.Document.COLUMN_MIME_TYPE),
            null, null, null
        )?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
            val nameCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            val mimeCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_MIME_TYPE)
            while (cursor.moveToNext() && result.size < 100) {
                val id = cursor.getString(idCol)
                val mime = cursor.getString(mimeCol) ?: ""
                if (mime != DocumentsContract.Document.MIME_TYPE_DIR) {
                    result += PixelFolderFile(
                        DocumentsContract.buildDocumentUriUsingTree(tree, id),
                        cursor.getString(nameCol) ?: "Unnamed file", mime
                    )
                }
            }
        }
        return result
    }

    fun readText(file: PixelFolderFile): String {
        val ext = file.name.substringAfterLast('.', "").lowercase()
        require(ext in setOf("txt", "md", "markdown", "csv")) { "For this test, Pixel can read TXT, Markdown and CSV files." }
        val input = context.contentResolver.openInputStream(file.uri) ?: error("Android could not open this file.")
        return input.bufferedReader().use { reader ->
            val result = StringBuilder()
            val buffer = CharArray(4096)
            while (true) {
                val count = reader.read(buffer)
                if (count < 0) break
                require(result.length + count <= 100_000) {
                    "This file is too large for the first folder test (100 KB limit)."
                }
                result.append(buffer, 0, count)
            }
            result.toString()
        }
    }
}


/** Save a verified database snapshot without deleting the previous good backup first. */
fun PixelFolderAccess.writeLibraryDatabase(writeDatabase: (java.io.OutputStream) -> Unit): String {
    val tree = savedUri() ?: error("Choose a folder before saving the Pixel database.")
    val treeId = DocumentsContract.getTreeDocumentId(tree)
    val root = DocumentsContract.buildDocumentUriUsingTree(tree, treeId)
    val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(tree, treeId)
    var libraryUri: Uri? = null
    context.contentResolver.query(childrenUri,
        arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME, DocumentsContract.Document.COLUMN_MIME_TYPE),
        null, null, null
    )?.use { cursor ->
        val idCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
        val nameCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
        val mimeCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_MIME_TYPE)
        while (cursor.moveToNext()) {
            if (cursor.getString(nameCol) == "Pixel Library" && cursor.getString(mimeCol) == DocumentsContract.Document.MIME_TYPE_DIR) {
                libraryUri = DocumentsContract.buildDocumentUriUsingTree(tree, cursor.getString(idCol))
                break
            }
        }
    }
    if (libraryUri == null) {
        libraryUri = DocumentsContract.createDocument(context.contentResolver, root, DocumentsContract.Document.MIME_TYPE_DIR, "Pixel Library")
            ?: error("Android could not create the Pixel Library folder. Check write permission.")
    }
    val stamp = System.currentTimeMillis()
    val temporaryName = "Pixel_Master_$stamp.db"
    val temporary = DocumentsContract.createDocument(context.contentResolver, libraryUri!!, "application/vnd.sqlite3", temporaryName)
        ?: error("Android could not create a temporary database backup.")
    try {
        context.contentResolver.openOutputStream(temporary, "w")?.use { output ->
            writeDatabase(output)
            output.flush()
        } ?: error("Android could not write the SQLite backup.")
        context.contentResolver.openFileDescriptor(temporary, "r")?.use { descriptor ->
            require(descriptor.statSize != 0L) { "The completed backup file is empty." }
        } ?: error("Pixel could not verify the completed backup file.")

        val libraryId = DocumentsContract.getDocumentId(libraryUri!!)
        val libraryChildren = DocumentsContract.buildChildDocumentsUriUsingTree(tree, libraryId)
        var existingMaster: Uri? = null
        context.contentResolver.query(libraryChildren,
            arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME),
            null, null, null
        )?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
            val nameCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            while (cursor.moveToNext()) {
                if (cursor.getString(nameCol) == "Pixel_Master.db") {
                    existingMaster = DocumentsContract.buildDocumentUriUsingTree(tree, cursor.getString(idCol))
                    break
                }
            }
        }
        if (existingMaster != null) {
            val previousName = "Pixel_Master_previous_$stamp.db"
            val previous = runCatching { DocumentsContract.renameDocument(context.contentResolver, existingMaster!!, previousName) }.getOrNull()
            if (previous != null) {
                val promoted = runCatching { DocumentsContract.renameDocument(context.contentResolver, temporary, "Pixel_Master.db") }.getOrNull()
                if (promoted != null) return "Pixel Library/Pixel_Master.db (previous backup retained as $previousName)"
                val restored = runCatching { DocumentsContract.renameDocument(context.contentResolver, previous, "Pixel_Master.db") }.getOrNull()
                return if (restored != null) "Pixel Library/$temporaryName (previous master restored)" else "Pixel Library/$temporaryName (previous backup preserved as $previousName)"
            }
            return "Pixel Library/$temporaryName (existing master left untouched; provider does not support safe replacement)"
        }
        val promoted = runCatching { DocumentsContract.renameDocument(context.contentResolver, temporary, "Pixel_Master.db") }.getOrNull()
        return if (promoted != null) "Pixel Library/Pixel_Master.db" else "Pixel Library/$temporaryName"
    } catch (error: Exception) {
        runCatching { DocumentsContract.deleteDocument(context.contentResolver, temporary) }
        throw error
    }
}

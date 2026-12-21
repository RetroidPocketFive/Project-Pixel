package com.pixel.aicompanion

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns

data class PixelFolderFile(val uri: Uri, val name: String, val mimeType: String)

/** User-selected document tree access. Read and write are limited to this tree. */
class PixelFolderAccess(val context: Context, private val preferenceName: String = "pixel_folder") {

    private fun findOrCreateDirectory(parent: Uri, name: String): Uri {
        val parentId = DocumentsContract.getDocumentId(parent)
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(parent, parentId)
        context.contentResolver.query(children,
            arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME, DocumentsContract.Document.COLUMN_MIME_TYPE),
            null, null, null
        )?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
            val nameCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            val mimeCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_MIME_TYPE)
            while (cursor.moveToNext()) {
                if (cursor.getString(nameCol) == name && cursor.getString(mimeCol) == DocumentsContract.Document.MIME_TYPE_DIR) {
                    return DocumentsContract.buildDocumentUriUsingTree(parent, cursor.getString(idCol))
                }
            }
        }
        return DocumentsContract.createDocument(context.contentResolver, parent,
            DocumentsContract.Document.MIME_TYPE_DIR, name)
            ?: error("Android could not create the $name folder. Check write permission.")
    }

    /** Create and return Pixel's complete managed folder structure under the one granted root. */
    fun ensurePixelStructure(): Map<String, Uri> {
        val tree = savedUri() ?: error("Choose the Pixel Folder first.")
        val root = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        val result = linkedMapOf<String, Uri>()
        fun add(path: String, vararg parts: String) {
            var parent = root
            parts.forEach { part -> parent = findOrCreateDirectory(parent, part) }
            result[path] = parent
        }
        add("Debug", "Debug")
        add("Debug/Diagnostics", "Debug", "Diagnostics")
        add("Debug/Development Logs", "Debug", "Development Logs")
        add("Debug/Error Reports", "Debug", "Error Reports")
        add("Import", "Import")
        add("Import/PDF", "Import", "PDF")
        add("Import/EPUB", "Import", "EPUB")
        add("Import/Documents", "Import", "Documents")
        add("Import/Processed", "Import", "Processed")
        add("SQLite Backup", "SQLite Backup")
        add("SQLite Backup/Current", "SQLite Backup", "Current")
        add("SQLite Backup/Previous", "SQLite Backup", "Previous")
        add("SQLite Backup/Archive", "SQLite Backup", "Archive")
        add("Extracted Data", "Extracted Data")
        add("Extracted Data/Level 1 - Essential", "Extracted Data", "Level 1 - Essential")
        add("Extracted Data/Level 2 - Regular", "Extracted Data", "Level 2 - Regular")
        add("Extracted Data/Level 3 - Archive", "Extracted Data", "Level 3 - Archive")
        add("Export", "Export")
        add("Pixel", "Pixel")
        add("Pixel/Settings", "Pixel", "Settings")
        add("Pixel/Metadata", "Pixel", "Metadata")
        return result
    }

    internal fun pixelFolder(vararg names: String): Uri {
        val tree = savedUri() ?: error("Choose the Pixel Folder first.")
        val root = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        var current = root
        names.forEach { current = findOrCreateDirectory(current, it) }
        return current
    }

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
    fun writeLibraryMarkdown(fileName: String, content: String, priority: Int = 2): String {
        val priorityFolder = when (priority) {
            1 -> "Level 1 - Essential"
            3 -> "Level 3 - Archive"
            else -> "Level 2 - Regular"
        }
        val libraryUri = pixelFolder("Extracted Data", priorityFolder)
        val safeBase = fileName.substringBeforeLast('.', fileName)
            .replace(Regex("[^A-Za-z0-9._ -]"), "_").take(100).ifBlank { "document" }
        val outputName = "$safeBase.md"
        val tree = savedUri() ?: error("Choose the Pixel Folder first.")
        val libraryChildrenId = DocumentsContract.getDocumentId(libraryUri)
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
        return "Extracted Data/$priorityFolder/$outputName"
    }


    /** Copy a private diagnostic/development log into the matching user-visible Debug folder. */
    fun writeDebugReport(fileName: String, content: String, development: Boolean): String {
        val folder = pixelFolder("Debug", if (development) "Development Logs" else "Diagnostics")
        val stamp = java.text.SimpleDateFormat("yyyyMMdd-HHmmss", java.util.Locale.UK)
            .format(java.util.Date())
        val safeName = fileName.replace(Regex("[^A-Za-z0-9._-]"), "_")
        val outputName = safeName.substringBeforeLast('.') + "-$stamp." + safeName.substringAfterLast('.', "txt")
        val created = DocumentsContract.createDocument(
            context.contentResolver, folder, "text/plain", outputName
        ) ?: error("Android could not create the debug report. Check Pixel Folder write access.")
        context.contentResolver.openOutputStream(created, "w")?.bufferedWriter(Charsets.UTF_8)?.use {
            it.write(content)
        } ?: error("Android could not write the debug report.")
        return "Debug/$outputName"
    }

    fun listFiles(): List<PixelFolderFile> {
        val tree = savedUri() ?: return emptyList()
        val importFolder = pixelFolder("Import")
        val result = mutableListOf<PixelFolderFile>()
        fun collect(parent: Uri, depth: Int) {
            if (depth > 2 || result.size >= 100) return
            val parentId = DocumentsContract.getDocumentId(parent)
            val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, parentId)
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
                    val name = cursor.getString(nameCol) ?: "Unnamed file"
                    val mime = cursor.getString(mimeCol) ?: ""
                    val uri = DocumentsContract.buildDocumentUriUsingTree(tree, id)
                    if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                        if (name != "Processed") collect(uri, depth + 1)
                    } else {
                        result += PixelFolderFile(uri, name, mime)
                    }
                }
            }
        }
        collect(importFolder, 0)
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
    val tree = savedUri() ?: error("Choose the Pixel Folder first.")
    val libraryUri = pixelFolder("SQLite Backup", "Current")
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
                if (promoted != null) return "SQLite Backup/Current/Pixel_Master.db (previous backup retained as $previousName)"
                val restored = runCatching { DocumentsContract.renameDocument(context.contentResolver, previous, "Pixel_Master.db") }.getOrNull()
                return if (restored != null) "SQLite Backup/Current/$temporaryName (previous master restored)" else "SQLite Backup/Current/$temporaryName (previous backup preserved as $previousName)"
            }
            return "SQLite Backup/Current/$temporaryName (existing master left untouched; provider does not support safe replacement)"
        }
        val promoted = runCatching { DocumentsContract.renameDocument(context.contentResolver, temporary, "Pixel_Master.db") }.getOrNull()
        return if (promoted != null) "SQLite Backup/Current/Pixel_Master.db" else "SQLite Backup/Current/$temporaryName"
    } catch (error: Exception) {
        runCatching { DocumentsContract.deleteDocument(context.contentResolver, temporary) }
        throw error
    }
}

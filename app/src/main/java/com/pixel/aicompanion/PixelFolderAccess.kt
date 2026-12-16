package com.pixel.aicompanion

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns

data class PixelFolderFile(val uri: Uri, val name: String, val mimeType: String)

/** Read-only access to the single tree selected by the user through ACTION_OPEN_DOCUMENT_TREE. */
class PixelFolderAccess(private val context: Context) {
    fun remember(uri: Uri, flags: Int) {
        context.contentResolver.takePersistableUriPermission(
            uri, flags and (android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        )
        context.getSharedPreferences("pixel_folder", Context.MODE_PRIVATE)
            .edit().putString("tree_uri", uri.toString()).apply()
    }

    fun savedUri(): Uri? = context.getSharedPreferences("pixel_folder", Context.MODE_PRIVATE)
        .getString("tree_uri", null)?.let(Uri::parse)

    fun revoke() {
        savedUri()?.let { uri ->
            runCatching { context.contentResolver.releasePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        }
        context.getSharedPreferences("pixel_folder", Context.MODE_PRIVATE).edit().remove("tree_uri").apply()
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

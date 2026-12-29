package com.the1ux.wallzy.engine.change

import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.IOException
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Lists the pictures directly inside a folder chosen with Android's folder picker. */
class PhotoFolder @Inject constructor(@ApplicationContext private val context: Context) {

    /** Sorted by name. @throws IOException when the folder is gone or access was withdrawn. */
    suspend fun pictures(folder: Uri): List<Uri> = read(
        DocumentsContract.buildChildDocumentsUriUsingTree(folder, DocumentsContract.getTreeDocumentId(folder)),
        Document.COLUMN_DOCUMENT_ID, Document.COLUMN_MIME_TYPE, Document.COLUMN_DISPLAY_NAME,
    ) { row ->
        val type = row.getString(1).orEmpty()
        if (type.startsWith("image/") && "svg" !in type) row.getString(0) to row.getString(2).orEmpty() else null
    }.sortedBy { it.second.lowercase() }.map { DocumentsContract.buildDocumentUriUsingTree(folder, it.first) }

    suspend fun name(folder: Uri): String? = read(
        DocumentsContract.buildDocumentUriUsingTree(folder, DocumentsContract.getTreeDocumentId(folder)),
        Document.COLUMN_DISPLAY_NAME,
    ) { it.getString(0) }.firstOrNull()

    private suspend fun <T : Any> read(uri: Uri, vararg columns: String, row: (Cursor) -> T?): List<T> =
        withContext(Dispatchers.IO) {
            try {
                val cursor = context.contentResolver.query(uri, columns, null, null, null)
                    ?: throw IOException("Folder is not available")
                cursor.use { buildList { while (it.moveToNext()) row(it)?.let(::add) } }
            } catch (e: SecurityException) {
                throw IOException("No permission to read the folder", e)
            } catch (e: IllegalArgumentException) {
                throw IOException("Folder no longer exists", e) // How providers report a deleted folder.
            }
        }
}

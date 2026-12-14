package app.daybook.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns

/**
 * Reading and writing backup files through Android's own pickers (the
 * Storage Access Framework), so DayBook needs no storage permission.
 */
object BackupFiles {

    /** A picked file's text. Throws if it can't be read. */
    fun readText(context: Context, uri: Uri): String =
        context.contentResolver.openInputStream(uri)?.use { it.readBytes().decodeToString() }
            ?: throw IllegalStateException("Couldn't open that file.")

    /** The name a picked file shows in the file manager. */
    fun displayName(context: Context, uri: Uri): String {
        try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst() && !c.isNull(0)) return c.getString(0)
            }
        } catch (_: Exception) {
            // Fall back to the uri's last part below.
        }
        return uri.lastPathSegment?.substringAfterLast('/') ?: "backup"
    }

    /** Keeps access to a picked folder after the app restarts, so the next backup needs no picking. */
    fun keepFolder(context: Context, tree: Uri) {
        try {
            context.contentResolver.takePersistableUriPermission(
                tree, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
            )
        } catch (_: SecurityException) {
            // Some file managers don't offer lasting access; the backup still saves this time.
        }
    }

    /**
     * Writes text as a new file in the picked folder. Returns the file's
     * name: Android may rename it if one with that name exists ("x (1).json").
     * Throws if the folder is gone or access was taken away.
     */
    fun writeToFolder(context: Context, tree: Uri, fileName: String, text: String): String {
        val resolver = context.contentResolver
        val folder = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        val file = DocumentsContract.createDocument(resolver, folder, "application/json", fileName)
            ?: throw IllegalStateException("The folder didn't accept a new file.")
        try {
            resolver.openOutputStream(file, "w")?.use { it.write(text.toByteArray()) }
                ?: throw IllegalStateException("Couldn't write the file.")
        } catch (e: Exception) {
            runCatching { DocumentsContract.deleteDocument(resolver, file) }
            throw e
        }
        return displayName(context, file).ifEmpty { fileName }
    }
}

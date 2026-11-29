package ir.taghvimkari.app.data

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract

/** Writes the automatic backup into a folder the person picked once (it stays after the app is removed). */
object AutoBackup {
    /** How many automatic backup files are kept in the folder; older ones are deleted. */
    const val KEEP = 3

    /** Creates [fileName] in the picked folder [treeUri] and returns its uri, or null when that failed. */
    fun write(context: Context, treeUri: String, fileName: String, content: String): String? {
        val resolver = context.contentResolver
        val tree = Uri.parse(treeUri)
        val parent = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        val doc = DocumentsContract.createDocument(resolver, parent, "application/json", fileName) ?: return null
        val stream = resolver.openOutputStream(doc, "wt") ?: return null
        stream.use { it.write(content.toByteArray(Charsets.UTF_8)) }
        return doc.toString()
    }

    /** The one file that every change overwrites. */
    const val LATEST_FILE = "taghvim-auto-save.json"

    /** Overwrites [fileName] in the picked folder (creating it the first time) and returns its uri, or null when that failed. */
    fun writeLatest(context: Context, treeUri: String, fileName: String, content: String): String? {
        val resolver = context.contentResolver
        val tree = Uri.parse(treeUri)
        val treeId = DocumentsContract.getTreeDocumentId(tree)
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, treeId)
        var existingId: String? = null
        resolver.query(
            children,
            arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME),
            null, null, null
        )?.use { c ->
            while (c.moveToNext()) {
                if (c.getString(1) == fileName) { existingId = c.getString(0); break }
            }
        }
        val doc = existingId?.let { DocumentsContract.buildDocumentUriUsingTree(tree, it) }
            ?: DocumentsContract.createDocument(resolver, DocumentsContract.buildDocumentUriUsingTree(tree, treeId), "application/json", fileName)
            ?: return null
        val stream = resolver.openOutputStream(doc, "wt") ?: return null
        stream.use { it.write(content.toByteArray(Charsets.UTF_8)) }
        return doc.toString()
    }

    fun delete(context: Context, documentUri: String) {
        runCatching { DocumentsContract.deleteDocument(context.contentResolver, Uri.parse(documentUri)) }
    }
}

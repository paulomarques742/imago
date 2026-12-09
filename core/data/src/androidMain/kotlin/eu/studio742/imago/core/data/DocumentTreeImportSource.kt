package eu.studio742.imago.core.data

import android.content.ContentResolver
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import java.io.FileNotFoundException
import java.io.InputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * A folder chosen in the system's picker: a card in a USB reader, a disk, a camera that shows itself
 * as storage, or a folder of the phone. The permission is kept, so an import picks up where it was
 * when the same card comes back.
 */
class DocumentTreeImportSource(private val resolver: ContentResolver, private val tree: Uri) : ImportSource {
    /**
     * The provider and the tree's document id. For removable storage the id starts with the volume's
     * own id, so it is the same card from one connection to the next and another card is not taken
     * for it.
     */
    override val id: String = "$ID_PREFIX${tree.authority}/${DocumentsContract.getTreeDocumentId(tree)}"

    private val rootId: String get() = DocumentsContract.getTreeDocumentId(tree)

    override suspend fun isAvailable(): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            resolver.query(DocumentsContract.buildDocumentUriUsingTree(tree, rootId), arrayOf(Document.COLUMN_DOCUMENT_ID), null, null, null)
                ?.use { it.moveToFirst() } == true
        }.getOrDefault(false)
    }

    override suspend fun list(): List<ImportSourceFile> = list {}

    override suspend fun list(onFound: (Int) -> Unit): List<ImportSourceFile> = withContext(Dispatchers.IO) {
        walkImportSource(rootId, onFound, ::children)
    }

    override fun open(file: ImportSourceFile): InputStream =
        resolver.openInputStream(DocumentsContract.buildDocumentUriUsingTree(tree, file.key))
            ?: throw FileNotFoundException("The source did not open the file.")

    override fun thumbnailModel(file: ImportSourceFile): Any? =
        file.takeIf { it.mimeType.lowercase() in THUMBNAIL_TYPES }?.let { DocumentsContract.buildDocumentUriUsingTree(tree, it.key) }

    private fun children(documentId: String): List<SourceEntry> {
        val uri = DocumentsContract.buildChildDocumentsUriUsingTree(tree, documentId)
        val entries = mutableListOf<SourceEntry>()
        resolver.query(uri, PROJECTION, null, null, null)?.use { cursor ->
            while (cursor.moveToNext()) {
                val mime = cursor.getString(2)
                entries += SourceEntry(
                    key = cursor.getString(0),
                    name = cursor.getString(1).orEmpty(),
                    mimeType = mime,
                    size = if (cursor.isNull(3)) 0 else cursor.getLong(3),
                    lastModifiedMillis = if (cursor.isNull(4)) 0 else cursor.getLong(4),
                    isDirectory = mime == Document.MIME_TYPE_DIR,
                )
            }
        }
        return entries
    }

    companion object {
        private const val ID_PREFIX = "tree:"
        private val THUMBNAIL_TYPES = setOf("image/jpeg", "image/png", "image/heic", "image/heif", "image/webp")

        /** The source an import was made from, from the id kept in its manifest; null if it is another kind. */
        fun fromId(resolver: ContentResolver, id: String): DocumentTreeImportSource? {
            if (!id.startsWith(ID_PREFIX)) return null
            val authority = id.removePrefix(ID_PREFIX).substringBefore('/')
            val documentId = id.removePrefix(ID_PREFIX).substringAfter('/', "").takeIf { it.isNotEmpty() } ?: return null
            return DocumentTreeImportSource(resolver, DocumentsContract.buildTreeDocumentUri(authority, documentId))
        }

        private val PROJECTION = arrayOf(
            Document.COLUMN_DOCUMENT_ID,
            Document.COLUMN_DISPLAY_NAME,
            Document.COLUMN_MIME_TYPE,
            Document.COLUMN_SIZE,
            Document.COLUMN_LAST_MODIFIED,
        )

        /** Keeps the permission over the chosen folder past this run of the app. */
        fun keepPermission(resolver: ContentResolver, tree: Uri) {
            resolver.takePersistableUriPermission(tree, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }
}

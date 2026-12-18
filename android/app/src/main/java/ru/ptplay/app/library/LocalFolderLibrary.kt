package ru.ptplay.app.library

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.DocumentsContract
import ru.ptplay.app.smb.isAudioName

class LocalFolderLibrary(private val context: Context) {
    fun loadTracks(folderUris: List<String>): List<Track> {
        val tracks = mutableListOf<Track>()
        val seen = HashSet<String>()
        for (raw in folderUris) {
            val tree = Uri.parse(raw)
            val rootId = DocumentsContract.getTreeDocumentId(tree)
            walk(tree, rootId, folderLabel(tree), tracks, seen)
        }
        return tracks.sortedBy { it.title.lowercase() }
    }

    fun folderLabel(tree: Uri): String {
        val doc = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        context.contentResolver.query(
            doc,
            arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME),
            null,
            null,
            null,
        )?.use { cursor ->
            if (cursor.moveToFirst()) return cursor.getString(0).orEmpty().ifBlank { "Папка" }
        }
        return "Папка"
    }

    private fun walk(tree: Uri, parentId: String, prefix: String, out: MutableList<Track>, seen: MutableSet<String>) {
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, parentId)
        context.contentResolver.query(
            children,
            arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_MIME_TYPE,
            ),
            null,
            null,
            null,
        )?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
            val nameCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            val mimeCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_MIME_TYPE)
            while (cursor.moveToNext()) {
                val name = cursor.getString(nameCol).orEmpty()
                if (name.startsWith(".")) continue
                val documentId = cursor.getString(idCol)
                val mime = cursor.getString(mimeCol).orEmpty()
                val path = listOf(prefix, name).filter { it.isNotBlank() }.joinToString("/")
                if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                    walk(tree, documentId, path, out, seen)
                } else if (isAudioName(name)) {
                    val uri = DocumentsContract.buildDocumentUriUsingTree(tree, documentId)
                    if (seen.add(uri.toString())) out += readTrack(uri, name, path, mime)
                }
            }
        }
    }

    private fun readTrack(uri: Uri, name: String, location: String, mime: String): Track {
        val retriever = MediaMetadataRetriever()
        val meta = runCatching {
            retriever.setDataSource(context, uri)
            TrackMeta(
                title = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE),
                artist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST),
                album = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM),
                year = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_YEAR)?.toIntOrNull() ?: 0,
                duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L,
            )
        }.getOrDefault(TrackMeta())
        retriever.release()
        return Track(
            id = uri.toString().hashCode().toLong() and 0x7fffffff,
            title = meta.title?.ifBlank { null } ?: name.substringBeforeLast('.').ifBlank { name },
            artist = meta.artist?.ifBlank { null } ?: "Неизвестный исполнитель",
            album = meta.album.orEmpty(),
            year = meta.year,
            albumId = 0L,
            location = location,
            durationMs = meta.duration,
            uri = uri,
            mime = mime.ifBlank { null },
        )
    }

    private data class TrackMeta(
        val title: String? = null,
        val artist: String? = null,
        val album: String? = null,
        val year: Int = 0,
        val duration: Long = 0L,
    )
}

fun localFolderList(raw: String): List<String> =
    raw.split('\n').map { it.trim() }.filter { it.isNotBlank() }

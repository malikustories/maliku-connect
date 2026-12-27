package com.minicoy.connect.data

import android.content.Context
import android.net.Uri
import androidx.core.net.toFile
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * The post someone was still writing, kept on this phone only until it's posted or thrown away.
 * The photo is copied in, already shrunk: Android takes back access to a picked photo once the app closes.
 */
class PostDrafts(private val context: Context) {
    data class Draft(val body: String, val photo: Uri?)

    @Serializable private data class Saved(val body: String, val photo: String? = null)

    private val dir = File(context.noBackupFilesDir, "post-draft")
    private val note = File(dir, "draft.json")

    @Synchronized fun read(): Draft? = runCatching {
        val s = Json.decodeFromString<Saved>(note.readText())
        val photo = s.photo?.let { File(dir, it) }?.takeIf { it.isFile }
        Draft(s.body, photo?.let(Uri::fromFile)).takeIf { it.body.isNotBlank() || it.photo != null }
    }.getOrNull()

    /** Remembers the text and photo as they are now. A photo that isn't copied in yet is left for later. */
    @Synchronized fun write(body: String, photo: Uri?) {
        val file = photo?.takeIf(::holds)?.toFile()
        if (body.isBlank() && photo == null) return clear()
        runCatching {
            dir.mkdirs()
            val tmp = File(dir, "draft.json.tmp")
            tmp.writeText(Json.encodeToString(Saved(body, file?.name)))
            if (!tmp.renameTo(note)) { note.delete(); tmp.renameTo(note) }
            // Old photos go, but never one that is being copied in right now.
            if (photo == null || file != null) dir.listFiles()?.filter { it.extension == "jpg" && it.name != file?.name }?.forEach { it.delete() }
        }
    }

    /** Copies a picked photo in, small enough to send as it is. */
    suspend fun keep(photo: Uri): Uri {
        val jpeg = ImageCompressor.compress(context, photo, maxSide = 1080)
        return withContext(Dispatchers.IO) {
            dir.mkdirs()
            Uri.fromFile(File(dir, "photo-${System.nanoTime()}.jpg").apply { writeBytes(jpeg) })
        }
    }

    /** The photo ready to upload. */
    suspend fun jpeg(photo: Uri): ByteArray =
        if (holds(photo)) withContext(Dispatchers.IO) { photo.toFile().readBytes() }
        else ImageCompressor.compress(context, photo, maxSide = 1080)

    @Synchronized fun clear() { runCatching { dir.deleteRecursively() } }

    private fun holds(photo: Uri) = photo.scheme == "file" && photo.path?.let(::File)?.parentFile == dir
}

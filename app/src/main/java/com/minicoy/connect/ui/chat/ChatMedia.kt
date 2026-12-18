package com.minicoy.connect.ui.chat

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import com.minicoy.connect.data.ChatRepository
import com.minicoy.connect.data.ImageCompressor
import com.minicoy.connect.data.OutgoingFile
import com.minicoy.connect.data.model.MessageKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

/** Reads a picked file into something we can upload; photos are shrunk like feed photos. */
object ChatFiles {

    class TooBig : Exception("That file is too big. The limit is 25 MB.")

    suspend fun read(context: Context, uri: Uri, forceKind: String? = null): OutgoingFile = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        var name: String? = null
        var size = -1L
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                name = c.getString(0)
                if (!c.isNull(1)) size = c.getLong(1)
            }
        }
        val mime = resolver.getType(uri)
            ?: name?.substringAfterLast('.', "")?.lowercase(Locale.ROOT)?.let { MimeTypeMap.getSingleton().getMimeTypeFromExtension(it) }
            ?: "application/octet-stream"
        val kind = forceKind ?: when {
            mime.startsWith("image/") && mime != "image/gif" -> MessageKind.IMAGE
            mime.startsWith("video/") -> MessageKind.VIDEO
            else -> MessageKind.FILE
        }
        if (kind == MessageKind.IMAGE) {
            val bytes = ImageCompressor.compress(context, uri, maxSide = 1600)
            return@withContext OutgoingFile(bytes, kind, "image/jpeg", name, "jpg")
        }
        if (size > ChatRepository.MAX_FILE_BYTES) throw TooBig()
        val bytes = resolver.openInputStream(uri)?.use { input ->
            val out = java.io.ByteArrayOutputStream()
            val buf = ByteArray(64 * 1024)
            var total = 0L
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                total += n
                if (total > ChatRepository.MAX_FILE_BYTES) throw TooBig()
                out.write(buf, 0, n)
            }
            out.toByteArray()
        } ?: error("Could not read that file")
        val ext = name?.substringAfterLast('.', "")?.lowercase(Locale.ROOT)?.takeIf { it.length in 1..6 && it.all(Char::isLetterOrDigit) }
            ?: MimeTypeMap.getSingleton().getExtensionFromMimeType(mime) ?: "bin"
        val duration = if (kind == MessageKind.VIDEO) runCatching {
            android.media.MediaMetadataRetriever().run {
                try {
                    setDataSource(context, uri)
                    extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)?.toIntOrNull()
                } finally { release() }
            }
        }.getOrNull() else null
        OutgoingFile(bytes, kind, mime, name, ext, duration)
    }

    /** Opens a file link in whatever app handles it (video player, PDF viewer, browser). */
    fun open(context: Context, url: String, mime: String?) {
        val uri = Uri.parse(url)
        val typed = Intent(Intent.ACTION_VIEW).setDataAndType(uri, mime ?: "*/*").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(typed)
        } catch (_: ActivityNotFoundException) {
            context.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    fun sizeLabel(bytes: Long?): String = when {
        bytes == null -> ""
        bytes >= 1024 * 1024 -> String.format(Locale.ENGLISH, "%.1f MB", bytes / 1048576.0)
        bytes >= 1024 -> "${bytes / 1024} KB"
        else -> "$bytes B"
    }
}

/** Records a voice note (AAC in .m4a) into the app's cache. */
class VoiceRecorder(private val context: Context) {
    private var recorder: MediaRecorder? = null
    private var file: File? = null
    private var startedAt = 0L

    val isRecording get() = recorder != null
    val elapsedMs get() = if (recorder != null) System.currentTimeMillis() - startedAt else 0L

    fun start() {
        cancel()
        val f = File(context.cacheDir, "voice-${System.currentTimeMillis()}.m4a")
        @Suppress("DEPRECATION")
        val r = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(context) else MediaRecorder()
        try {
            r.setAudioSource(MediaRecorder.AudioSource.MIC)
            r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            r.setAudioEncodingBitRate(48_000)
            r.setAudioSamplingRate(44_100)
            r.setMaxDuration(15 * 60 * 1000)
            r.setOutputFile(f.absolutePath)
            r.prepare()
            r.start()
        } catch (e: Exception) {
            r.release(); f.delete()
            throw e
        }
        recorder = r; file = f; startedAt = System.currentTimeMillis()
    }

    /** Stops and returns the note, or null if it was too short to keep. */
    fun stop(): OutgoingFile? {
        val r = recorder ?: return null
        val f = file
        val duration = (System.currentTimeMillis() - startedAt).toInt()
        recorder = null; file = null
        val ok = runCatching { r.stop() }.isSuccess
        r.release()
        if (!ok || f == null || duration < 800) { f?.delete(); return null }
        val bytes = f.readBytes()
        f.delete()
        return OutgoingFile(bytes, MessageKind.VOICE, "audio/mp4", "Voice message.m4a", "m4a", duration)
    }

    fun cancel() {
        recorder?.let { runCatching { it.stop() }; it.release() }
        recorder = null
        file?.delete(); file = null
    }
}

/** One voice note plays at a time across the chat; streams straight from the private link. */
class VoicePlayer {
    var playingPath by mutableStateOf<String?>(null)
        private set
    var progress by mutableFloatStateOf(0f)
        private set
    var loading by mutableStateOf(false)
        private set
    private var player: MediaPlayer? = null

    fun toggle(path: String, url: String) {
        if (playingPath == path) {
            player?.let { if (it.isPlaying) it.pause() else it.start() }
            return
        }
        release()
        playingPath = path
        loading = true
        val p = MediaPlayer()
        player = p
        p.setOnPreparedListener { loading = false; it.start() }
        p.setOnCompletionListener { progress = 0f; playingPath = null; release() }
        p.setOnErrorListener { _, _, _ -> loading = false; playingPath = null; release(); true }
        runCatching { p.setDataSource(url); p.prepareAsync() }.onFailure { release(); playingPath = null; loading = false }
    }

    fun isPlaying(path: String) = playingPath == path && player?.isPlaying == true

    /** Called from a frame loop while something plays. */
    fun tick() {
        val p = player ?: return
        runCatching { if (p.duration > 0) progress = p.currentPosition.toFloat() / p.duration }
    }

    fun release() {
        player?.let { runCatching { it.stop() }; it.release() }
        player = null
        progress = 0f
    }
}

val LocalVoicePlayer = staticCompositionLocalOf<VoicePlayer?> { null }

@Composable
fun rememberVoicePlayer(): VoicePlayer {
    val p = remember { VoicePlayer() }
    DisposableEffect(p) { onDispose { p.release() } }
    return p
}

package com.example.data

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.util.Base64
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.net.HttpURLConnection
import java.net.URL

data class PreparedAudioFile(
    val bytes: ByteArray,
    val chunks: List<VideoChunk>,
    val mimeType: String,
    val fileName: String,
    val durationSec: Int,
)

object ChatMediaHelper {

    fun queryDisplayName(context: Context, uri: Uri, fallback: String): String {
        return try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) cursor.getString(idx)?.takeIf { it.isNotBlank() } else null
                } else null
            } ?: fallback
        } catch (_: Exception) {
            fallback
        }
    }

    fun extractDurationSec(context: Context, uri: Uri): Int {
        val mmr = MediaMetadataRetriever()
        return try {
            mmr.setDataSource(context, uri)
            val ms = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            (ms / 1000L).toInt().coerceIn(0, 3600)
        } catch (_: Exception) {
            0
        } finally {
            runCatching { mmr.release() }
        }
    }

    suspend fun extractVideoThumbnail(file: File): Bitmap? = withContext(Dispatchers.IO) {
        if (!file.exists() || file.length() <= 32L) return@withContext null
        val mmr = MediaMetadataRetriever()
        try {
            FileInputStream(file).use { fis ->
                mmr.setDataSource(fis.fd)
            }
            mmr.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?: mmr.frameAtTime
        } catch (_: Exception) {
            null
        } finally {
            runCatching { mmr.release() }
        }
    }

    suspend fun extractVideoThumbnail(context: Context, uri: Uri): Bitmap? = withContext(Dispatchers.IO) {
        val mmr = MediaMetadataRetriever()
        try {
            mmr.setDataSource(context, uri)
            mmr.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?: mmr.frameAtTime
        } catch (_: Exception) {
            null
        } finally {
            runCatching { mmr.release() }
        }
    }

    fun extensionForMime(mimeType: String, fallback: String): String {
        val lower = mimeType.lowercase()
        return when {
            lower.contains("png") -> "png"
            lower.contains("webp") -> "webp"
            lower.contains("gif") -> "gif"
            lower.contains("jpeg") || lower.contains("jpg") -> "jpg"
            lower.contains("mpeg") || lower.contains("mp3") -> "mp3"
            lower.contains("wav") -> "wav"
            lower.contains("ogg") -> "ogg"
            lower.contains("flac") -> "flac"
            lower.contains("aac") -> "aac"
            lower.contains("mp4") || lower.contains("m4a") -> if (lower.startsWith("video/")) "mp4" else "m4a"
            lower.contains("webm") -> "webm"
            else -> fallback
        }
    }

    suspend fun prepareAudioUri(context: Context, uri: Uri): Result<PreparedAudioFile> =
        withContext(Dispatchers.IO) {
            try {
                val resolver = context.contentResolver
                val mimeType = resolver.getType(uri)?.takeIf { it.startsWith("audio/") } ?: "audio/mpeg"
                val ext = extensionForMime(mimeType, "mp3")
                val fileName = queryDisplayName(context, uri, "audio_${System.currentTimeMillis()}.$ext").take(140)
                val hardCap = MAX_CHAT_AUDIO_BYTES
                val readFromStream: (java.io.InputStream) -> ByteArray = { stream ->
                    val out = ByteArrayOutputStream()
                    val buf = ByteArray(32 * 1024)
                    var total = 0
                    while (true) {
                        val read = stream.read(buf)
                        if (read <= 0) break
                        total += read
                        if (total > hardCap) {
                            throw IllegalStateException("Audio file is larger than 10 MB. Please choose a smaller clip.")
                        }
                        out.write(buf, 0, read)
                    }
                    out.toByteArray()
                }
                val bytes = resolver.openInputStream(uri)?.use(readFromStream)
                    ?: resolver.openFileDescriptor(uri, "r")?.use { pfd ->
                        FileInputStream(pfd.fileDescriptor).use(readFromStream)
                    }
                    ?: return@withContext Result.failure(IllegalStateException("Unable to read selected audio file."))

                if (bytes.isEmpty()) {
                    return@withContext Result.failure(IllegalArgumentException("Selected audio file is empty."))
                }

                val durationSec = extractDurationSec(context, uri)
                val chunkSize = MAX_MEDIA_RAW_BYTES
                val chunks = ArrayList<VideoChunk>((bytes.size + chunkSize - 1) / chunkSize)
                var offset = 0
                while (offset < bytes.size) {
                    val end = minOf(offset + chunkSize, bytes.size)
                    val len = end - offset
                    val sliceB64 = Base64.encodeToString(bytes, offset, len, Base64.NO_WRAP)
                    chunks.add(VideoChunk(base64 = sliceB64, rawByteSize = len))
                    offset = end
                }
                Result.success(
                    PreparedAudioFile(
                        bytes = bytes,
                        chunks = chunks,
                        mimeType = mimeType,
                        fileName = fileName,
                        durationSec = durationSec,
                    )
                )
            } catch (e: OutOfMemoryError) {
                Result.failure(IllegalStateException("Audio file is too large for device memory.", e))
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    /**
     * Downloads an image or video chat message to the device Gallery/Downloads using MediaStore
     * (zero storage permission required on Android 10+).
     */
    suspend fun saveChatMediaToDevice(
        context: Context,
        db: FirebaseFirestore,
        message: ChatMessage,
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val isVideo = message.messageType == "VIDEO"
            val updatedMs = message.createdAt?.toDate()?.time ?: 0L
            val bytes: ByteArray
            val mimeType: String

            if (isVideo) {
                mimeType = "video/mp4"
                bytes = when {
                    message.imageUrl.isNotBlank() -> downloadUrlBytes(message.imageUrl)
                    message.mediaDocPath.isNotBlank() -> {
                        val f = MediaCache.loadVideoFile(
                            context = context,
                            db = db,
                            docPath = message.mediaDocPath,
                            mediaVersion = message.mediaVersion,
                            updatedAtMillis = updatedMs,
                        ) ?: error("Could not load video to save.")
                        f.readBytes()
                    }
                    else -> error("No video data available.")
                }
            } else {
                mimeType = "image/jpeg"
                bytes = when {
                    message.localPendingMediaBytes != null -> message.localPendingMediaBytes
                    message.imageUrl.isNotBlank() -> downloadUrlBytes(message.imageUrl)
                    message.mediaDocPath.isNotBlank() -> fetchImageBytesFromFirestore(db, message.mediaDocPath)
                    else -> error("No image data available.")
                }
            }

            require(bytes.isNotEmpty()) { "Media file is empty." }

            val ext = if (isVideo) "mp4" else "jpg"
            val displayName = "NeonChat_${System.currentTimeMillis()}.$ext"
            val resolver = context.contentResolver

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val collection = if (isVideo) {
                    MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                } else {
                    MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                }
                val relativePath = if (isVideo) {
                    "${Environment.DIRECTORY_MOVIES}/NeonChat"
                } else {
                    "${Environment.DIRECTORY_PICTURES}/NeonChat"
                }
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, displayName)
                    put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
                    put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath)
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
                val itemUri = resolver.insert(collection, values)
                    ?: error("Could not create media entry.")
                try {
                    resolver.openOutputStream(itemUri)?.use { out ->
                        out.write(bytes)
                        out.flush()
                    } ?: error("Could not open output stream.")
                    values.clear()
                    values.put(MediaStore.MediaColumns.IS_PENDING, 0)
                    resolver.update(itemUri, values, null, null)
                } catch (e: Exception) {
                    runCatching { resolver.delete(itemUri, null, null) }
                    throw e
                }
                if (isVideo) "Saved video to Gallery" else "Saved photo to Gallery"
            } else {
                val dir = context.getExternalFilesDir(
                    if (isVideo) Environment.DIRECTORY_MOVIES else Environment.DIRECTORY_PICTURES
                ) ?: context.filesDir
                val folder = File(dir, "NeonChat").apply { if (!exists()) mkdirs() }
                val outFile = File(folder, displayName)
                outFile.writeBytes(bytes)
                "Saved to ${outFile.name}"
            }
        }
    }

    private fun downloadUrlBytes(urlStr: String): ByteArray {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 30_000
            instanceFollowRedirects = true
        }
        return try {
            val code = conn.responseCode
            if (code !in 200..299) error("Download failed ($code)")
            conn.inputStream.use { it.readBytes() }
        } finally {
            conn.disconnect()
        }
    }

    private suspend fun fetchImageBytesFromFirestore(
        db: FirebaseFirestore,
        docPath: String,
    ): ByteArray {
        val chunkMatch = Regex("^(.*)${Regex.escape(CHUNKED_MEDIA_MARKER)}(\\d+)$").matchEntire(docPath)
        if (chunkMatch != null) {
            val basePath = chunkMatch.groupValues[1]
            val count = chunkMatch.groupValues[2].toIntOrNull() ?: error("Invalid media chunks")
            val combined = ByteArrayOutputStream()
            for (batch in (0 until count).toList().chunked(4)) {
                val parts = coroutineScope {
                    batch.map { idx ->
                        async {
                            val snap = db.document("${basePath}_$idx").get().await()
                            val b64 = snap.getString("base64Data").orEmpty()
                            if (b64.isBlank()) null else Base64.decode(b64, Base64.NO_WRAP)
                        }
                    }.awaitAll()
                }
                for (p in parts) {
                    if (p == null) error("Image chunk missing")
                    combined.write(p)
                }
            }
            return combined.toByteArray()
        }
        val snap = db.document(docPath).get().await()
        val b64 = snap.getString("base64Data").orEmpty()
        require(b64.isNotBlank()) { "Image data unavailable." }
        return Base64.decode(b64, Base64.NO_WRAP)
    }

    /**
     * Decodes a compressed preview Bitmap from raw bytes, respecting max sample size.
     */
    fun decodePreviewBitmap(bytes: ByteArray, maxDim: Int = 1024): Bitmap? {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            var sample = 1
            while (bounds.outWidth / sample > maxDim || bounds.outHeight / sample > maxDim) {
                sample *= 2
            }
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
        } catch (_: Exception) {
            null
        }
    }
}

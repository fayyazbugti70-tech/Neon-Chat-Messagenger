package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import android.util.LruCache
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File

/**
 * Versioned in-memory + disk Bitmap cache keyed strictly by "<docPath>_v<mediaVersion>_<updatedAt>".
 * Automatically evicts stale versions of the same docPath whenever mediaVersion bumps.
 */
object MediaCache {
    private val maxKb = (Runtime.getRuntime().maxMemory() / 1024L / 8L).toInt().coerceIn(4096, 24576)
    private val memoryCache = object : LruCache<String, Bitmap>(maxKb) {
        override fun sizeOf(key: String, value: Bitmap): Int = (value.byteCount / 1024).coerceAtLeast(1)
    }
    private val latestKeyByPath = mutableMapOf<String, String>()

    @Synchronized
    fun getFromMemory(cacheKey: String): Bitmap? = memoryCache.get(cacheKey)

    @Synchronized
    fun put(context: Context, docPath: String, cacheKey: String, bitmap: Bitmap, rawBytes: ByteArray? = null) {
        val prevKey = latestKeyByPath[docPath]
        if (prevKey != null && prevKey != cacheKey) {
            memoryCache.remove(prevKey)
            diskFile(context, prevKey).delete()
        }
        latestKeyByPath[docPath] = cacheKey
        memoryCache.put(cacheKey, bitmap)
        if (rawBytes != null) {
            try {
                diskFile(context, cacheKey).writeBytes(rawBytes)
            } catch (_: Exception) {
            }
        }
    }

    @Synchronized
    fun evictDocPath(context: Context, docPath: String) {
        latestKeyByPath.remove(docPath)?.let { oldKey ->
            memoryCache.remove(oldKey)
            diskFile(context, oldKey).delete()
        }
    }

    @Synchronized
    fun evictChatCache(context: Context, chatId: String) {
        if (chatId.isBlank()) return
        val pathPrefix = "chats/$chatId/"
        val matchingPaths = latestKeyByPath.keys.filter { it.startsWith(pathPrefix) }.toList()
        matchingPaths.forEach { docPath ->
            latestKeyByPath.remove(docPath)?.let { oldKey ->
                memoryCache.remove(oldKey)
                runCatching { diskFile(context, oldKey).delete() }
                runCatching { videoDiskFile(context, oldKey).delete() }
            }
        }
        val safePrefix = "chats_${chatId}_"
        val dir = File(context.cacheDir, "neon_media")
        if (dir.exists() && dir.isDirectory) {
            dir.listFiles()?.forEach { file ->
                if (file.name.startsWith(safePrefix)) {
                    runCatching { file.delete() }
                }
            }
        }
    }

    suspend fun loadMediaBlob(
        context: Context,
        db: FirebaseFirestore,
        docPath: String,
        mediaVersion: Long,
        updatedAtMillis: Long,
    ): Bitmap? = withContext(Dispatchers.IO) {
        if (docPath.isBlank()) return@withContext null
        val cacheKey = buildMediaCacheKey(docPath, mediaVersion, updatedAtMillis)
        getFromMemory(cacheKey)?.let { return@withContext it }

        val file = diskFile(context, cacheKey)
        if (file.exists() && file.length() > 0L) {
            BitmapFactory.decodeFile(file.absolutePath)?.let { bmp ->
                put(context, docPath, cacheKey, bmp)
                return@withContext bmp
            }
        }

        // Check version-agnostic upload fallback cached locally
        val uploadFallback = diskFile(context, buildMediaCacheKey(docPath, mediaVersion, 0L))
        if (uploadFallback.exists() && uploadFallback.length() > 0L) {
            BitmapFactory.decodeFile(uploadFallback.absolutePath)?.let { bmp ->
                put(context, docPath, cacheKey, bmp)
                return@withContext bmp
            }
        }

        val backoffMs = longArrayOf(350L, 900L, 1800L)
        for (attempt in 0..backoffMs.lastIndex) {
            val loaded = try {
                val snap = db.document(docPath).get().await()
                val b64 = snap.getString("base64Data").orEmpty()
                if (b64.isBlank()) null
                else {
                    val bytes = Base64.decode(b64, Base64.NO_WRAP)
                    val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                    if (bmp != null) {
                        put(context, docPath, cacheKey, bmp, bytes)
                        bmp
                    } else null
                }
            } catch (_: Exception) {
                null
            }
            if (loaded != null) return@withContext loaded
            if (attempt < backoffMs.lastIndex) {
                kotlinx.coroutines.delay(backoffMs[attempt])
            }
        }
        null
    }

    private val chunkedPathRegex = Regex("^(.*)${Regex.escape(CHUNKED_MEDIA_MARKER)}(\\d+)$")

    fun cacheVideoBytes(
        context: Context,
        docPath: String,
        mediaVersion: Long,
        updatedAtMillis: Long,
        bytes: ByteArray,
    ): File? {
        if (docPath.isBlank() || bytes.size <= 32) return null
        return try {
            val cacheKey = buildMediaCacheKey(docPath, mediaVersion, updatedAtMillis)
            val outFile = videoDiskFile(context, cacheKey)
            writeBytesAtomically(outFile, bytes)
        } catch (_: Exception) {
            null
        }
    }

    fun deleteVideoCache(
        context: Context,
        docPath: String,
        mediaVersion: Long,
        updatedAtMillis: Long,
    ) {
        if (docPath.isBlank()) return
        runCatching { videoDiskFile(context, buildMediaCacheKey(docPath, mediaVersion, updatedAtMillis)).delete() }
        runCatching { videoDiskFile(context, buildMediaCacheKey(docPath, mediaVersion, 0L)).delete() }
    }

    private suspend fun fetchBase64DocWithRetry(
        db: FirebaseFirestore,
        docPath: String,
    ): ByteArray? {
        val backoffMs = longArrayOf(400L, 1000L, 2000L)
        for (attempt in 0..backoffMs.lastIndex) {
            val decoded = try {
                val snap = db.document(docPath).get().await()
                val b64 = snap.getString("base64Data").orEmpty()
                if (b64.isBlank()) null else Base64.decode(b64, Base64.NO_WRAP)
            } catch (_: Exception) {
                null
            }
            if (decoded != null && decoded.isNotEmpty()) return decoded
            if (attempt < backoffMs.lastIndex) {
                kotlinx.coroutines.delay(backoffMs[attempt])
            }
        }
        return null
    }

    suspend fun loadVideoFile(
        context: Context,
        db: FirebaseFirestore,
        docPath: String,
        mediaVersion: Long,
        updatedAtMillis: Long,
        forceRefresh: Boolean = false,
    ): File? = withContext(Dispatchers.IO) {
        if (docPath.isBlank()) return@withContext null
        val cacheKey = buildMediaCacheKey(docPath, mediaVersion, updatedAtMillis)
        val outFile = videoDiskFile(context, cacheKey)
        val uploadFallbackFile = videoDiskFile(context, buildMediaCacheKey(docPath, mediaVersion, 0L))

        if (forceRefresh) {
            deleteVideoCache(context, docPath, mediaVersion, updatedAtMillis)
        } else {
            if (isUsableCachedVideo(outFile)) return@withContext outFile
            if (isUsableCachedVideo(uploadFallbackFile)) return@withContext uploadFallbackFile
        }

        return@withContext try {
            val chunkMatch = chunkedPathRegex.matchEntire(docPath)
            val bytes: ByteArray = if (chunkMatch != null) {
                val basePath = chunkMatch.groupValues[1]
                val chunkCount = chunkMatch.groupValues[2].toIntOrNull() ?: return@withContext null
                if (chunkCount <= 0) return@withContext null
                val combined = ByteArrayOutputStream()
                val indices = (0 until chunkCount).toList()
                for (batch in indices.chunked(4)) {
                    val decodedBatch = coroutineScope {
                        batch.map { idx ->
                            async { fetchBase64DocWithRetry(db, "${basePath}_$idx") }
                        }.awaitAll()
                    }
                    for (part in decodedBatch) {
                        if (part == null) return@withContext null
                        combined.write(part)
                    }
                }
                combined.toByteArray()
            } else {
                fetchBase64DocWithRetry(db, docPath) ?: return@withContext null
            }
            if (bytes.size <= 32) return@withContext null
            writeBytesAtomically(outFile, bytes)
        } catch (_: Exception) {
            null
        }
    }

    fun cacheAudioBytes(
        context: Context,
        docPath: String,
        mediaVersion: Long,
        updatedAtMillis: Long,
        bytes: ByteArray,
        extension: String = "m4a",
    ): File? {
        if (docPath.isBlank() || bytes.size <= 32) return null
        return try {
            val cacheKey = buildMediaCacheKey(docPath, mediaVersion, updatedAtMillis)
            val outFile = audioDiskFile(context, cacheKey, extension)
            writeBytesAtomically(outFile, bytes)
        } catch (_: Exception) {
            null
        }
    }

    suspend fun loadAudioFile(
        context: Context,
        db: FirebaseFirestore,
        docPath: String,
        mediaVersion: Long,
        updatedAtMillis: Long,
        extension: String = "m4a",
    ): File? = withContext(Dispatchers.IO) {
        if (docPath.isBlank()) return@withContext null
        val cacheKey = buildMediaCacheKey(docPath, mediaVersion, updatedAtMillis)
        val outFile = audioDiskFile(context, cacheKey, extension)
        val fallbackFile = audioDiskFile(context, buildMediaCacheKey(docPath, mediaVersion, 0L), extension)
        if (isUsableCachedVideo(outFile)) return@withContext outFile
        if (isUsableCachedVideo(fallbackFile)) return@withContext fallbackFile

        return@withContext try {
            val chunkMatch = chunkedPathRegex.matchEntire(docPath)
            val bytes: ByteArray = if (chunkMatch != null) {
                val basePath = chunkMatch.groupValues[1]
                val chunkCount = chunkMatch.groupValues[2].toIntOrNull() ?: return@withContext null
                if (chunkCount <= 0) return@withContext null
                val combined = ByteArrayOutputStream()
                val indices = (0 until chunkCount).toList()
                for (batch in indices.chunked(4)) {
                    val decodedBatch = coroutineScope {
                        batch.map { idx ->
                            async { fetchBase64DocWithRetry(db, "${basePath}_$idx") }
                        }.awaitAll()
                    }
                    for (part in decodedBatch) {
                        if (part == null) return@withContext null
                        combined.write(part)
                    }
                }
                combined.toByteArray()
            } else {
                fetchBase64DocWithRetry(db, docPath) ?: return@withContext null
            }
            if (bytes.size <= 32) return@withContext null
            writeBytesAtomically(outFile, bytes)
        } catch (_: Exception) {
            null
        }
    }

    private fun isUsableCachedVideo(file: File): Boolean =
        file.exists() && file.isFile && file.length() > 32L && file.canRead()

    private fun writeBytesAtomically(outFile: File, bytes: ByteArray): File? {
        val parent = outFile.parentFile ?: return null
        if (!parent.exists()) parent.mkdirs()
        val tmpFile = File(parent, "${outFile.name}.${System.nanoTime()}.tmp")
        return try {
            tmpFile.writeBytes(bytes)
            if (outFile.exists()) outFile.delete()
            if (!tmpFile.renameTo(outFile)) {
                tmpFile.copyTo(outFile, overwrite = true)
                tmpFile.delete()
            }
            if (isUsableCachedVideo(outFile)) outFile else null
        } catch (_: Exception) {
            runCatching { tmpFile.delete() }
            null
        }
    }

    private fun diskFile(context: Context, cacheKey: String): File {
        val dir = File(context.cacheDir, "neon_media").apply { if (!exists()) mkdirs() }
        val safeName = cacheKey.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        return File(dir, "$safeName.img")
    }

    private fun videoDiskFile(context: Context, cacheKey: String): File {
        val dir = File(context.cacheDir, "neon_media").apply { if (!exists()) mkdirs() }
        val safeName = cacheKey.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        return File(dir, "$safeName.mp4")
    }

    private fun audioDiskFile(context: Context, cacheKey: String, extension: String): File {
        val dir = File(context.cacheDir, "neon_media").apply { if (!exists()) mkdirs() }
        val safeName = cacheKey.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val safeExt = extension.replace(Regex("[^a-zA-Z0-9]"), "").ifBlank { "m4a" }
        return File(dir, "$safeName.$safeExt")
    }
}

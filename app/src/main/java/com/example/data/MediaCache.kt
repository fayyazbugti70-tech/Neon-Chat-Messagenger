package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import android.util.LruCache
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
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

        return@withContext try {
            val snap = db.document(docPath).get().await()
            val b64 = snap.getString("base64Data").orEmpty()
            if (b64.isBlank()) return@withContext null
            val bytes = Base64.decode(b64, Base64.NO_WRAP)
            val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return@withContext null
            put(context, docPath, cacheKey, bmp, bytes)
            bmp
        } catch (_: Exception) {
            null
        }
    }

    suspend fun loadVideoFile(
        context: Context,
        db: FirebaseFirestore,
        docPath: String,
        mediaVersion: Long,
        updatedAtMillis: Long,
    ): File? = withContext(Dispatchers.IO) {
        if (docPath.isBlank()) return@withContext null
        val cacheKey = buildMediaCacheKey(docPath, mediaVersion, updatedAtMillis)
        val outFile = videoDiskFile(context, cacheKey)
        if (outFile.exists() && outFile.length() > 0L) return@withContext outFile

        return@withContext try {
            val snap = db.document(docPath).get().await()
            val b64 = snap.getString("base64Data").orEmpty()
            if (b64.isBlank()) return@withContext null
            val bytes = Base64.decode(b64, Base64.NO_WRAP)
            outFile.writeBytes(bytes)
            outFile
        } catch (_: Exception) {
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
}

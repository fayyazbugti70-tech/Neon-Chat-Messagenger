package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.FileInputStream
import java.net.HttpURLConnection
import java.net.URL

data class CompressedImageResult(
    val bytes: ByteArray,
    val base64: String,
    val mimeType: String,
    val width: Int,
    val height: Int,
)

object ImageCompressor {

    /**
     * Reads any small or multi-MB gallery photo from Android Photo Picker in a single pass
     * (with FileDescriptor + ImageDecoder fallbacks for HEIC/cloud URIs), applies EXIF rotation,
     * downscales proportionally, and iteratively compresses to WebP strictly under [maxRawBytes].
     */
    suspend fun compressUri(
        context: Context,
        uri: Uri,
        maxDimension: Int,
        maxRawBytes: Int = MAX_MEDIA_RAW_BYTES,
    ): Result<CompressedImageResult> = withContext(Dispatchers.IO) {
        try {
            val rawBytes = readUriBytesSafely(context, uri)
            var decodedViaImageDecoder = false
            val decoded = if (rawBytes != null && rawBytes.isNotEmpty()) {
                decodeBitmapFromBytes(rawBytes, maxDimension)
            } else {
                null
            } ?: if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                decodedViaImageDecoder = true
                decodeWithImageDecoder(context, uri, maxDimension)
            } else {
                null
            }
            if (decoded == null) {
                return@withContext Result.failure(
                    IllegalStateException("Unable to read selected image. Try picking another photo.")
                )
            }

            var bitmap: Bitmap = decoded

            // Apply EXIF orientation only when decoded via BitmapFactory (ImageDecoder auto-rotates)
            if (!decodedViaImageDecoder && rawBytes != null && rawBytes.isNotEmpty()) {
                val orientation = readExifOrientation(rawBytes)
                bitmap = applyExifRotation(bitmap, orientation)
            }

            // Proportional scale to maxDimension
            val (scaledW, scaledH) = computeScaledDimensions(bitmap.width, bitmap.height, maxDimension)
            if (scaledW != bitmap.width || scaledH != bitmap.height) {
                val scaled = Bitmap.createScaledBitmap(bitmap, scaledW, scaledH, true)
                if (scaled !== bitmap) bitmap.recycle()
                bitmap = scaled
            }

            // Iteratively compress & shrink if needed until strictly under maxRawBytes
            val format = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                Bitmap.CompressFormat.WEBP_LOSSY
            } else {
                @Suppress("DEPRECATION")
                Bitmap.CompressFormat.WEBP
            }
            val mimeType = "image/webp"

            var outputBytes = compressWithinBudget(bitmap, format, maxRawBytes)
            var currentDim = maxOf(bitmap.width, bitmap.height)
            while (outputBytes.size > maxRawBytes && currentDim > 180) {
                currentDim = (currentDim * 0.78f).toInt().coerceAtLeast(180)
                val (nw, nh) = computeScaledDimensions(bitmap.width, bitmap.height, currentDim)
                val resized = Bitmap.createScaledBitmap(bitmap, nw, nh, true)
                if (resized !== bitmap) bitmap.recycle()
                bitmap = resized
                outputBytes = compressWithinBudget(bitmap, format, maxRawBytes)
            }

            val finalW = bitmap.width
            val finalH = bitmap.height
            bitmap.recycle()

            if (outputBytes.size > maxRawBytes) {
                return@withContext Result.failure(
                    IllegalStateException("Image is too complex to compress under ${maxRawBytes / 1024} KB.")
                )
            }

            val base64 = Base64.encodeToString(outputBytes, Base64.NO_WRAP)
            if (base64.length > MAX_MEDIA_BASE64_LEN) {
                return@withContext Result.failure(
                    IllegalStateException("Encoded image exceeds Firestore safe size limit.")
                )
            }

            Result.success(
                CompressedImageResult(
                    bytes = outputBytes,
                    base64 = base64,
                    mimeType = mimeType,
                    width = finalW,
                    height = finalH,
                )
            )
        } catch (e: OutOfMemoryError) {
            Result.failure(IllegalStateException("Image is too large for device memory.", e))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun decodeUriBitmap(
        context: Context,
        uri: Uri,
        maxDimension: Int,
    ): Bitmap? = withContext(Dispatchers.IO) {
        val rawBytes = readUriBytesSafely(context, uri)
        var decodedViaImageDecoder = false
        val decoded = if (rawBytes != null && rawBytes.isNotEmpty()) {
            decodeBitmapFromBytes(rawBytes, maxDimension)
        } else {
            null
        } ?: if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            decodedViaImageDecoder = true
            decodeWithImageDecoder(context, uri, maxDimension)
        } else {
            null
        } ?: return@withContext null

        var bitmap: Bitmap = decoded
        if (!decodedViaImageDecoder && rawBytes != null && rawBytes.isNotEmpty()) {
            val orientation = readExifOrientation(rawBytes)
            bitmap = applyExifRotation(bitmap, orientation)
        }
        val (scaledW, scaledH) = computeScaledDimensions(bitmap.width, bitmap.height, maxDimension)
        if (scaledW != bitmap.width || scaledH != bitmap.height) {
            val scaled = Bitmap.createScaledBitmap(bitmap, scaledW, scaledH, true)
            if (scaled !== bitmap) bitmap.recycle()
            bitmap = scaled
        }
        bitmap
    }

    suspend fun compressBitmap(
        source: Bitmap,
        maxDimension: Int = MAX_DIM_STORY,
        maxRawBytes: Int = MAX_MEDIA_RAW_BYTES,
    ): Result<CompressedImageResult> = withContext(Dispatchers.IO) {
        try {
            var bitmap = source
            val (scaledW, scaledH) = computeScaledDimensions(bitmap.width, bitmap.height, maxDimension)
            if (scaledW != bitmap.width || scaledH != bitmap.height) {
                bitmap = Bitmap.createScaledBitmap(bitmap, scaledW, scaledH, true)
            }
            val format = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                Bitmap.CompressFormat.WEBP_LOSSY
            } else {
                @Suppress("DEPRECATION")
                Bitmap.CompressFormat.WEBP
            }
            val mimeType = "image/webp"

            var outputBytes = compressWithinBudget(bitmap, format, maxRawBytes)
            var currentDim = maxOf(bitmap.width, bitmap.height)
            while (outputBytes.size > maxRawBytes && currentDim > 180) {
                currentDim = (currentDim * 0.78f).toInt().coerceAtLeast(180)
                val (nw, nh) = computeScaledDimensions(bitmap.width, bitmap.height, currentDim)
                val resized = Bitmap.createScaledBitmap(bitmap, nw, nh, true)
                if (resized !== source && resized !== bitmap) bitmap.recycle()
                bitmap = resized
                outputBytes = compressWithinBudget(bitmap, format, maxRawBytes)
            }
            val finalW = bitmap.width
            val finalH = bitmap.height
            if (bitmap !== source) bitmap.recycle()
            runCatching { source.recycle() }

            if (outputBytes.size > maxRawBytes) {
                return@withContext Result.failure(
                    IllegalStateException("Image is too complex to compress under ${maxRawBytes / 1024} KB.")
                )
            }
            val base64 = Base64.encodeToString(outputBytes, Base64.NO_WRAP)
            if (base64.length > MAX_MEDIA_BASE64_LEN) {
                return@withContext Result.failure(
                    IllegalStateException("Encoded image exceeds Firestore safe size limit.")
                )
            }
            Result.success(
                CompressedImageResult(
                    bytes = outputBytes,
                    base64 = base64,
                    mimeType = mimeType,
                    width = finalW,
                    height = finalH,
                )
            )
        } catch (e: OutOfMemoryError) {
            Result.failure(IllegalStateException("Image is too large for device memory.", e))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun readUriBytesSafely(context: Context, uri: Uri): ByteArray? {
        val resolver = context.contentResolver
        val fromStream = runCatching {
            resolver.openInputStream(uri)?.use { it.readBytes() }
        }.getOrNull()
        if (fromStream != null && fromStream.isNotEmpty()) return fromStream

        return runCatching {
            resolver.openFileDescriptor(uri, "r")?.use { pfd ->
                FileInputStream(pfd.fileDescriptor).use { it.readBytes() }
            }
        }.getOrNull()
    }

    private fun decodeBitmapFromBytes(rawBytes: ByteArray, maxDimension: Int): Bitmap? {
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, boundsOpts)
        val rawW = boundsOpts.outWidth
        val rawH = boundsOpts.outHeight
        if (rawW > 0 && rawH > 0) {
            var inSampleSize = 1
            while (maxOf(rawW / inSampleSize, rawH / inSampleSize) > maxDimension * 2) {
                inSampleSize *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply {
                this.inSampleSize = inSampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, decodeOpts)?.let { return it }
        }
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            runCatching {
                val source = ImageDecoder.createSource(java.nio.ByteBuffer.wrap(rawBytes))
                ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    decoder.isMutableRequired = true
                    val (w, h) = computeScaledDimensions(info.size.width, info.size.height, maxDimension * 2)
                    decoder.setTargetSize(w, h)
                }
            }.getOrNull()
        } else {
            null
        }
    }

    private fun decodeWithImageDecoder(context: Context, uri: Uri, maxDimension: Int): Bitmap? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return null
        return runCatching {
            val source = ImageDecoder.createSource(context.contentResolver, uri)
            ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                decoder.isMutableRequired = true
                val (w, h) = computeScaledDimensions(info.size.width, info.size.height, maxDimension * 2)
                decoder.setTargetSize(w, h)
            }
        }.getOrNull()
    }

    private fun compressWithinBudget(
        bitmap: Bitmap,
        format: Bitmap.CompressFormat,
        maxRawBytes: Int,
    ): ByteArray {
        val baos = ByteArrayOutputStream()
        var quality = 86
        while (quality >= 24) {
            baos.reset()
            bitmap.compress(format, quality, baos)
            val data = baos.toByteArray()
            if (data.size <= maxRawBytes) return data
            quality -= 10
        }
        return baos.toByteArray()
    }

    private fun readExifOrientation(rawBytes: ByteArray): Int {
        return try {
            ByteArrayInputStream(rawBytes).use { stream ->
                ExifInterface(stream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL,
                )
            }
        } catch (_: Exception) {
            ExifInterface.ORIENTATION_NORMAL
        }
    }

    private fun applyExifRotation(source: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.preScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.preScale(1f, -1f)
            else -> return source
        }
        return try {
            val rotated = Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
            if (rotated !== source) source.recycle()
            rotated
        } catch (_: Exception) {
            source
        }
    }

    fun isCloudinaryConfigured(): Boolean {
        return readOptionalBuildConfig("CLOUDINARY_CLOUD_NAME").isNotBlank() &&
            readOptionalBuildConfig("CLOUDINARY_UPLOAD_PRESET").isNotBlank()
    }

    /**
     * Optional free Cloudinary unsigned upload. Returns null when unconfigured so caller
     * automatically falls back to compressed Firestore media documents (100% Spark free tier).
     */
    suspend fun uploadToCloudinaryIfConfigured(compressed: CompressedImageResult): Result<String?> =
        withContext(Dispatchers.IO) {
            val cloudName = readOptionalBuildConfig("CLOUDINARY_CLOUD_NAME")
            val preset = readOptionalBuildConfig("CLOUDINARY_UPLOAD_PRESET")
            if (cloudName.isBlank() || preset.isBlank()) {
                return@withContext Result.success(null)
            }
            try {
                val boundary = "----NeonChat${System.currentTimeMillis()}"
                val url = URL("https://api.cloudinary.com/v1_1/$cloudName/image/upload")
                val conn = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    doOutput = true
                    connectTimeout = 15_000
                    readTimeout = 25_000
                    setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
                }
                conn.outputStream.use { out ->
                    fun writePart(name: String, value: String) {
                        out.write("--$boundary\r\n".toByteArray())
                        out.write("Content-Disposition: form-data; name=\"$name\"\r\n\r\n".toByteArray())
                        out.write("$value\r\n".toByteArray())
                    }
                    writePart("upload_preset", preset)
                    out.write("--$boundary\r\n".toByteArray())
                    out.write("Content-Disposition: form-data; name=\"file\"; filename=\"neon.webp\"\r\n".toByteArray())
                    out.write("Content-Type: ${compressed.mimeType}\r\n\r\n".toByteArray())
                    out.write(compressed.bytes)
                    out.write("\r\n--$boundary--\r\n".toByteArray())
                }
                val code = conn.responseCode
                val body = (if (code in 200..299) conn.inputStream else conn.errorStream)
                    ?.bufferedReader()?.use { it.readText() }.orEmpty()
                if (code !in 200..299) {
                    val detail = runCatching {
                        JSONObject(body).optJSONObject("error")?.optString("message").orEmpty()
                    }.getOrDefault("")
                    val msg = if (detail.isNotBlank()) "Cloudinary upload failed ($code): $detail" else "Cloudinary upload failed ($code)"
                    return@withContext Result.failure(IllegalStateException(msg))
                }
                val secureUrl = JSONObject(body).optString("secure_url")
                if (secureUrl.isBlank()) {
                    Result.failure(IllegalStateException("Cloudinary response missing secure_url"))
                } else {
                    Result.success(secureUrl)
                }
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    /**
     * Reads a picked gallery video for story upload (up to MAX_STORY_VIDEO_BYTES = 20 MB).
     * Automatically splits raw bytes into Firestore-safe 220 KB Base64 chunks so videos upload
     * cleanly without hitting any single-document 220 KB wall.
     */
    suspend fun prepareStoryVideo(context: Context, uri: Uri): Result<PreparedVideoResult> =
        withContext(Dispatchers.IO) {
            try {
                val resolver = context.contentResolver
                val mimeType = resolver.getType(uri)?.takeIf { it.startsWith("video/") } ?: "video/mp4"
                val hardCap = MAX_STORY_VIDEO_BYTES
                val readFromStream: (java.io.InputStream) -> ByteArray = { stream ->
                    val out = ByteArrayOutputStream()
                    val buf = ByteArray(32 * 1024)
                    var total = 0
                    while (true) {
                        val read = stream.read(buf)
                        if (read <= 0) break
                        total += read
                        if (total > hardCap) {
                            throw IllegalStateException(
                                "Video is larger than 20 MB. Please trim it slightly or choose a shorter clip."
                            )
                        }
                        out.write(buf, 0, read)
                    }
                    out.toByteArray()
                }
                val bytes = resolver.openInputStream(uri)?.use(readFromStream)
                    ?: resolver.openFileDescriptor(uri, "r")?.use { pfd ->
                        FileInputStream(pfd.fileDescriptor).use(readFromStream)
                    }
                    ?: return@withContext Result.failure(IllegalStateException("Unable to read selected video."))

                if (bytes.isEmpty()) {
                    return@withContext Result.failure(IllegalArgumentException("Selected video file is empty."))
                }

                // Split raw bytes into <= 220 KB chunks so every Firestore media doc stays strictly under rule limits.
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
                    PreparedVideoResult(
                        bytes = bytes,
                        chunks = chunks,
                        mimeType = mimeType,
                    )
                )
            } catch (e: OutOfMemoryError) {
                Result.failure(IllegalStateException("Video is too large for device memory.", e))
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun uploadVideoToCloudinaryIfConfigured(video: PreparedVideoResult): Result<String?> =
        withContext(Dispatchers.IO) {
            val cloudName = readOptionalBuildConfig("CLOUDINARY_CLOUD_NAME")
            val preset = readOptionalBuildConfig("CLOUDINARY_UPLOAD_PRESET")
            if (cloudName.isBlank() || preset.isBlank()) {
                return@withContext Result.success(null)
            }
            try {
                val boundary = "----NeonVid${System.currentTimeMillis()}"
                val url = URL("https://api.cloudinary.com/v1_1/$cloudName/video/upload")
                val conn = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    doOutput = true
                    connectTimeout = 20_000
                    readTimeout = 45_000
                    setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
                }
                conn.outputStream.use { out ->
                    out.write("--$boundary\r\n".toByteArray())
                    out.write("Content-Disposition: form-data; name=\"upload_preset\"\r\n\r\n".toByteArray())
                    out.write("$preset\r\n".toByteArray())
                    out.write("--$boundary\r\n".toByteArray())
                    out.write("Content-Disposition: form-data; name=\"file\"; filename=\"story.mp4\"\r\n".toByteArray())
                    out.write("Content-Type: ${video.mimeType}\r\n\r\n".toByteArray())
                    out.write(video.bytes)
                    out.write("\r\n--$boundary--\r\n".toByteArray())
                }
                val code = conn.responseCode
                val body = (if (code in 200..299) conn.inputStream else conn.errorStream)
                    ?.bufferedReader()?.use { it.readText() }.orEmpty()
                if (code !in 200..299) {
                    val detail = runCatching {
                        JSONObject(body).optJSONObject("error")?.optString("message").orEmpty()
                    }.getOrDefault("")
                    val msg = if (detail.isNotBlank()) "Video upload failed ($code): $detail" else "Video upload failed ($code)"
                    return@withContext Result.failure(IllegalStateException(msg))
                }
                val secureUrl = JSONObject(body).optString("secure_url")
                if (secureUrl.isBlank()) {
                    Result.failure(IllegalStateException("Cloudinary video response missing secure_url"))
                } else {
                    Result.success(secureUrl)
                }
            } catch (e: Exception) {
                Result.failure(e)
            }
        }
}

data class VideoChunk(
    val base64: String,
    val rawByteSize: Int,
)

data class PreparedVideoResult(
    val bytes: ByteArray,
    val chunks: List<VideoChunk>,
    val mimeType: String,
) {
    val base64: String get() = if (chunks.size == 1) chunks.first().base64 else ""
}

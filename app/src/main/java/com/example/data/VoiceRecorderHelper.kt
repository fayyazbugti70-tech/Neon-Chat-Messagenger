package com.example.data

import android.content.Context
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import android.util.Base64
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.File

data class RecordedVoiceResult(
    val bytes: ByteArray,
    val base64: String,
    val durationSec: Int,
    val mimeType: String = "audio/mp4",
)

class VoiceRecorderHelper(private val context: Context) {
    private var recorder: MediaRecorder? = null
    private var outputFile: File? = null
    private var isPaused: Boolean = false

    fun start(): Result<Unit> = runCatching {
        cancel()
        val file = File(context.cacheDir, "voice_${System.currentTimeMillis()}.m4a")
        outputFile = file
        val mr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(context)
        } else {
            @Suppress("DEPRECATION")
            MediaRecorder()
        }
        mr.setAudioSource(MediaRecorder.AudioSource.MIC)
        mr.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
        mr.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
        mr.setAudioChannels(1)
        mr.setAudioSamplingRate(16_000)
        mr.setAudioEncodingBitRate(20_000) // ~2.5 KB/sec -> 60s fits easily under 220 KB
        mr.setOutputFile(file.absolutePath)
        mr.prepare()
        mr.start()
        recorder = mr
        isPaused = false
    }

    fun pause() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && !isPaused) {
            runCatching { recorder?.pause(); isPaused = true }
        }
    }

    fun resume() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && isPaused) {
            runCatching { recorder?.resume(); isPaused = false }
        }
    }

    fun readAmplitudeNormalized(): Float {
        return try {
            val amp = recorder?.maxAmplitude ?: 0
            (amp / 22_000f).coerceIn(0.12f, 1f)
        } catch (_: Exception) {
            0.15f
        }
    }

    fun stopAndRead(durationSec: Int): Result<RecordedVoiceResult> = runCatching {
        val file = outputFile ?: error("No active recording.")
        runCatching { recorder?.stop() }
        runCatching { recorder?.release() }
        recorder = null
        isPaused = false
        val bytes = file.readBytes()
        file.delete()
        outputFile = null
        require(bytes.isNotEmpty()) { "Voice note was empty." }
        require(bytes.size <= MAX_MEDIA_RAW_BYTES) {
            "Voice note is too large for free sync (keep clips under 60 seconds)."
        }
        val b64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
        require(b64.length <= MAX_MEDIA_BASE64_LEN) { "Voice note exceeded safe size limit." }
        RecordedVoiceResult(
            bytes = bytes,
            base64 = b64,
            durationSec = durationSec.coerceIn(1, 120),
        )
    }

    fun cancel() {
        runCatching { recorder?.stop() }
        runCatching { recorder?.release() }
        recorder = null
        isPaused = false
        outputFile?.delete()
        outputFile = null
    }
}

object VoicePlayerHelper {
    private var activePlayer: MediaPlayer? = null
    private var activeKey: String? = null

    suspend fun loadAudioBytes(
        context: Context,
        db: FirebaseFirestore,
        mediaDocPath: String,
    ): Result<Pair<ByteArray, String>> = withContext(Dispatchers.IO) {
        runCatching {
            require(mediaDocPath.isNotBlank()) { "Voice clip unavailable." }
            val cacheFile = File(context.cacheDir, "vplay_${mediaDocPath.hashCode()}.m4a")
            if (cacheFile.exists() && cacheFile.length() > 0L) {
                return@runCatching cacheFile.readBytes() to "audio/mp4"
            }
            val snap = db.document(mediaDocPath).get().await()
            val b64 = snap.getString("base64Data").orEmpty()
            val mime = snap.getString("mimeType").orEmpty().ifBlank { "audio/mp4" }
            require(b64.isNotBlank()) { "Voice clip unavailable." }
            val decoded = Base64.decode(b64, Base64.NO_WRAP)
            runCatching { cacheFile.writeBytes(decoded) }
            decoded to mime
        }
    }

    suspend fun togglePlay(
        context: Context,
        db: FirebaseFirestore,
        mediaDocPath: String,
        onComplete: () -> Unit,
    ): Result<Boolean> = withContext(Dispatchers.IO) {
        runCatching {
            if (activeKey == mediaDocPath && activePlayer?.isPlaying == true) {
                stop()
                return@runCatching false
            }
            stop()
            val cacheFile = File(context.cacheDir, "vplay_${mediaDocPath.hashCode()}.m4a")
            if (!cacheFile.exists() || cacheFile.length() == 0L) {
                val snap = db.document(mediaDocPath).get().await()
                val b64 = snap.getString("base64Data").orEmpty()
                require(b64.isNotBlank()) { "Voice clip unavailable." }
                cacheFile.writeBytes(Base64.decode(b64, Base64.NO_WRAP))
            }
            withContext(Dispatchers.Main) {
                val mp = MediaPlayer().apply {
                    setDataSource(cacheFile.absolutePath)
                    setOnCompletionListener {
                        stop()
                        onComplete()
                    }
                    prepare()
                    start()
                }
                activePlayer = mp
                activeKey = mediaDocPath
            }
            true
        }
    }

    suspend fun togglePlayAudioFile(
        context: Context,
        db: FirebaseFirestore,
        mediaDocPath: String,
        mediaVersion: Long,
        updatedAtMillis: Long,
        onComplete: () -> Unit,
    ): Result<Boolean> = withContext(Dispatchers.IO) {
        runCatching {
            if (activeKey == mediaDocPath && activePlayer?.isPlaying == true) {
                stop()
                return@runCatching false
            }
            stop()
            val file = MediaCache.loadAudioFile(
                context = context,
                db = db,
                docPath = mediaDocPath,
                mediaVersion = mediaVersion,
                updatedAtMillis = updatedAtMillis,
            ) ?: error("Audio clip unavailable.")
            withContext(Dispatchers.Main) {
                val mp = MediaPlayer().apply {
                    setDataSource(file.absolutePath)
                    setOnCompletionListener {
                        stop()
                        onComplete()
                    }
                    prepare()
                    start()
                }
                activePlayer = mp
                activeKey = mediaDocPath
            }
            true
        }
    }

    fun deleteCached(context: Context, mediaDocPath: String) {
        if (mediaDocPath.isBlank()) return
        runCatching {
            File(context.cacheDir, "vplay_${mediaDocPath.hashCode()}.m4a").delete()
        }
    }

    fun stop() {
        runCatching {
            activePlayer?.stop()
            activePlayer?.release()
        }
        activePlayer = null
        activeKey = null
    }
}

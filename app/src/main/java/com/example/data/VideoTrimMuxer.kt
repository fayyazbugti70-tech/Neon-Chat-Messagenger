package com.example.data

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer

/**
 * Trims a video URI to [trimStartMs, trimEndMs], optionally strips audio when [muteVideo],
 * or muxes a replacement AAC/MP4-compatible [customAudioUri] using MediaExtractor + MediaMuxer.
 */
object VideoTrimMuxer {
    suspend fun processStoryVideo(
        context: Context,
        sourceUri: Uri,
        trimStartMs: Long,
        trimEndMs: Long,
        durationMs: Long,
        muteVideo: Boolean,
        customAudioUri: Uri? = null,
    ): Uri = withContext(Dispatchers.IO) {
        val isTrimmed = durationMs > 0L && (trimStartMs > 250L || (durationMs - trimEndMs) > 250L)
        if (!isTrimmed && !muteVideo && customAudioUri == null) {
            return@withContext sourceUri
        }

        val outFile = File(context.cacheDir, "story_trim_${System.currentTimeMillis()}.mp4")
        val videoExtractor = MediaExtractor()
        var audioExtractor: MediaExtractor? = null
        var muxer: MediaMuxer? = null

        try {
            videoExtractor.setDataSource(context, sourceUri, null)
            val trackCount = videoExtractor.trackCount
            var srcVideoTrack = -1
            var srcAudioTrack = -1
            var videoFormat: MediaFormat? = null
            var srcAudioFormat: MediaFormat? = null

            for (i in 0 until trackCount) {
                val fmt = videoExtractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("video/") && srcVideoTrack < 0) {
                    srcVideoTrack = i
                    videoFormat = fmt
                } else if (mime.startsWith("audio/") && srcAudioTrack < 0) {
                    srcAudioTrack = i
                    srcAudioFormat = fmt
                }
            }

            if (srcVideoTrack < 0 || videoFormat == null) {
                return@withContext sourceUri
            }

            // Optional custom audio track (only compatible audio/mp4a-latm etc. muxes cleanly into MP4)
            var extAudioTrack = -1
            var extAudioFormat: MediaFormat? = null
            if (!muteVideo && customAudioUri != null) {
                val ex = MediaExtractor()
                val ok = runCatching {
                    ex.setDataSource(context, customAudioUri, null)
                    for (i in 0 until ex.trackCount) {
                        val fmt = ex.getTrackFormat(i)
                        val mime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
                        if (mime == MediaFormat.MIMETYPE_AUDIO_AAC ||
                            mime.startsWith("audio/mp4") ||
                            mime == MediaFormat.MIMETYPE_AUDIO_AMR_NB ||
                            mime == MediaFormat.MIMETYPE_AUDIO_AMR_WB
                        ) {
                            extAudioTrack = i
                            extAudioFormat = fmt
                            break
                        }
                    }
                }.isSuccess
                if (ok && extAudioTrack >= 0) {
                    audioExtractor = ex
                } else {
                    runCatching { ex.release() }
                }
            }

            muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)

            // Preserve video rotation metadata if available
            val rotation = runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M &&
                    videoFormat.containsKey(MediaFormat.KEY_ROTATION)
                ) {
                    videoFormat.getInteger(MediaFormat.KEY_ROTATION)
                } else {
                    0
                }
            }.getOrDefault(0)
            if (rotation != 0) {
                runCatching { muxer.setOrientationHint(rotation) }
            }

            val dstVideoTrack = muxer.addTrack(videoFormat)
            var dstAudioTrack = -1
            val useExternalAudio = extAudioTrack >= 0 && extAudioFormat != null && !muteVideo
            val useSourceAudio = !muteVideo && !useExternalAudio && customAudioUri == null && srcAudioTrack >= 0 && srcAudioFormat != null

            if (useExternalAudio) {
                dstAudioTrack = muxer.addTrack(extAudioFormat!!)
            } else if (useSourceAudio) {
                dstAudioTrack = muxer.addTrack(srcAudioFormat!!)
            }

            muxer.start()

            val startUs = trimStartMs.coerceAtLeast(0L) * 1000L
            val endUs = if (trimEndMs > trimStartMs) trimEndMs * 1000L else Long.MAX_VALUE
            val bufferSize = 1024 * 1024
            val byteBuf = ByteBuffer.allocate(bufferSize)
            val bufferInfo = MediaCodec.BufferInfo()

            // Copy Video Track
            videoExtractor.selectTrack(srcVideoTrack)
            videoExtractor.seekTo(startUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
            var firstVideoPtsUs = -1L
            while (true) {
                val sampleSize = videoExtractor.readSampleData(byteBuf, 0)
                if (sampleSize < 0) break
                val ptsUs = videoExtractor.sampleTime
                if (ptsUs < 0L) break
                if (ptsUs > endUs) break
                if (ptsUs >= startUs || firstVideoPtsUs < 0L) {
                    if (firstVideoPtsUs < 0L) firstVideoPtsUs = ptsUs
                    bufferInfo.offset = 0
                    bufferInfo.size = sampleSize
                    bufferInfo.presentationTimeUs = (ptsUs - firstVideoPtsUs).coerceAtLeast(0L)
                    bufferInfo.flags = videoExtractor.sampleFlags
                    muxer.writeSampleData(dstVideoTrack, byteBuf, bufferInfo)
                }
                videoExtractor.advance()
            }
            videoExtractor.unselectTrack(srcVideoTrack)

            val clipDurationUs = if (durationMs > 0L) {
                ((if (trimEndMs > trimStartMs && trimEndMs < Long.MAX_VALUE) trimEndMs else durationMs) - trimStartMs)
                    .coerceAtLeast(500L) * 1000L
            } else {
                30_000_000L
            }

            // Copy Original Audio Track if not muted and no custom replacement audio
            if (useSourceAudio && dstAudioTrack >= 0) {
                videoExtractor.selectTrack(srcAudioTrack)
                videoExtractor.seekTo(startUs, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
                var firstAudioPtsUs = -1L
                while (true) {
                    val sampleSize = videoExtractor.readSampleData(byteBuf, 0)
                    if (sampleSize < 0) break
                    val ptsUs = videoExtractor.sampleTime
                    if (ptsUs < 0L || ptsUs > endUs) break
                    if (ptsUs >= startUs) {
                        if (firstAudioPtsUs < 0L) firstAudioPtsUs = ptsUs
                        bufferInfo.offset = 0
                        bufferInfo.size = sampleSize
                        bufferInfo.presentationTimeUs = (ptsUs - firstAudioPtsUs).coerceAtLeast(0L)
                        bufferInfo.flags = videoExtractor.sampleFlags
                        muxer.writeSampleData(dstAudioTrack, byteBuf, bufferInfo)
                    }
                    videoExtractor.advance()
                }
            } else if (useExternalAudio && audioExtractor != null && dstAudioTrack >= 0) {
                audioExtractor.selectTrack(extAudioTrack)
                audioExtractor.seekTo(0L, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
                var firstAudioPtsUs = -1L
                while (true) {
                    val sampleSize = audioExtractor.readSampleData(byteBuf, 0)
                    if (sampleSize < 0) break
                    val ptsUs = audioExtractor.sampleTime
                    if (ptsUs < 0L) break
                    if (firstAudioPtsUs < 0L) firstAudioPtsUs = ptsUs
                    val normPts = (ptsUs - firstAudioPtsUs).coerceAtLeast(0L)
                    if (normPts > clipDurationUs) break
                    bufferInfo.offset = 0
                    bufferInfo.size = sampleSize
                    bufferInfo.presentationTimeUs = normPts
                    bufferInfo.flags = audioExtractor.sampleFlags
                    muxer.writeSampleData(dstAudioTrack, byteBuf, bufferInfo)
                    audioExtractor.advance()
                }
            }

            muxer.stop()
            if (outFile.exists() && outFile.length() > 1024L) {
                Uri.fromFile(outFile)
            } else {
                outFile.delete()
                sourceUri
            }
        } catch (_: Exception) {
            runCatching { outFile.delete() }
            sourceUri
        } finally {
            runCatching { muxer?.release() }
            runCatching { videoExtractor.release() }
            runCatching { audioExtractor?.release() }
        }
    }
}

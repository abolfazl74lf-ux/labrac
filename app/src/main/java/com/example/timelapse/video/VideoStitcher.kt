package com.example.timelapse.video

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.util.Log
import android.view.Surface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

private const val TAG = "VideoStitcher"

object VideoStitcher {

    data class StitchResult(
        val success: Boolean,
        val outputFile: File?,
        val frameCount: Int,
        val logs: String
    )

    fun calculatePresentationTimeUs(frameIndex: Long, frameRate: Int): Long {
        val safeFps = frameRate.coerceIn(1, 120)
        return (frameIndex.coerceAtLeast(0L) * 1_000_000L) / safeFps
    }

    /**
     * Stitches sequentially named JPEG images (img_0001.jpg, ...)
     * inside [sessionDir] into an .mp4 video at [frameRate] fps using native Android MediaCodec & MediaMuxer.
     */
    suspend fun stitchImagesToVideo(
        context: Context,
        sessionDir: File,
        frameRate: Int = 30,
        onProgress: ((String) -> Unit)? = null
    ): StitchResult = withContext(Dispatchers.IO) {
        val safeFps = frameRate.coerceIn(1, 120)
        val imageFiles = sessionDir.listFiles { file ->
            file.name.matches(Regex("img_\\d{4}\\.jpg"))
        }?.sortedBy { it.name } ?: emptyList()

        if (imageFiles.isEmpty()) {
            return@withContext StitchResult(
                success = false,
                outputFile = null,
                frameCount = 0,
                logs = "No sequential images (img_0001.jpg, ...) found in ${sessionDir.absolutePath}"
            )
        }

        val outputVideoFile = File(sessionDir, "timelapse_stitched_${System.currentTimeMillis()}.mp4")
        onProgress?.invoke("Initializing video encoding for ${imageFiles.size} frames at ${safeFps}fps...")

        var encoder: MediaCodec? = null
        var inputSurface: Surface? = null
        var muxer: MediaMuxer? = null
        var muxerStarted = false

        try {
            val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(imageFiles.first().absolutePath, options)
            var width = options.outWidth
            var height = options.outHeight

            if (width <= 0 || height <= 0) {
                return@withContext StitchResult(
                    success = false,
                    outputFile = null,
                    frameCount = imageFiles.size,
                    logs = "Invalid dimensions for first image: ${width}x${height}"
                )
            }

            // Ensure even dimensions for H.264
            width = (width / 2) * 2
            height = (height / 2) * 2

            // Cap dimensions to standard 1080p if oversized to prevent encoder failures on low-end hardware
            if (width > 1920 || height > 1080) {
                val scale = minOf(1920.0 / width, 1080.0 / height)
                width = ((width * scale).toInt() / 2) * 2
                height = ((height * scale).toInt() / 2) * 2
            }

            val bitRate = (width.toLong() * height.toLong() * 4L).coerceIn(500_000L, 12_000_000L).toInt()
            val mimeType = MediaFormat.MIMETYPE_VIDEO_AVC
            val format = MediaFormat.createVideoFormat(mimeType, width, height).apply {
                setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
                setInteger(MediaFormat.KEY_BIT_RATE, bitRate)
                setInteger(MediaFormat.KEY_FRAME_RATE, safeFps)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
            }

            val codec = MediaCodec.createEncoderByType(mimeType)
            encoder = codec
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            val surface: Surface = codec.createInputSurface()
            inputSurface = surface
            codec.start()

            val mp4Muxer = MediaMuxer(outputVideoFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            muxer = mp4Muxer
            var videoTrackIndex = -1
            val bufferInfo = MediaCodec.BufferInfo()
            var outputFrameIndex = 0L

            val paint = Paint(Paint.FILTER_BITMAP_FLAG)

            for ((index, file) in imageFiles.withIndex()) {
                val bitmap = BitmapFactory.decodeFile(file.absolutePath) ?: continue
                val scaledBitmap = if (bitmap.width != width || bitmap.height != height) {
                    Bitmap.createScaledBitmap(bitmap, width, height, true).also {
                        if (it != bitmap) bitmap.recycle()
                    }
                } else {
                    bitmap
                }

                // Render frame to input surface
                val canvas = surface.lockCanvas(null)
                canvas.drawBitmap(scaledBitmap, 0f, 0f, paint)
                surface.unlockCanvasAndPost(canvas)
                scaledBitmap.recycle()

                onProgress?.invoke("Encoding frame ${index + 1}/${imageFiles.size} (${safeFps}fps)...")

                // Drain encoder outputs ready so far, assigning exact monotonic FPS-based PTS
                while (true) {
                    val outputBufferIndex = codec.dequeueOutputBuffer(bufferInfo, 0)
                    if (outputBufferIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        if (muxerStarted) {
                            throw RuntimeException("Output format changed twice")
                        }
                        videoTrackIndex = mp4Muxer.addTrack(codec.outputFormat)
                        mp4Muxer.start()
                        muxerStarted = true
                    } else if (outputBufferIndex >= 0) {
                        val outputBuffer = codec.getOutputBuffer(outputBufferIndex)
                        if (outputBuffer != null && (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
                            if (muxerStarted && bufferInfo.size > 0) {
                                outputBuffer.position(bufferInfo.offset)
                                outputBuffer.limit(bufferInfo.offset + bufferInfo.size)
                                bufferInfo.presentationTimeUs = calculatePresentationTimeUs(outputFrameIndex, safeFps)
                                mp4Muxer.writeSampleData(videoTrackIndex, outputBuffer, bufferInfo)
                                outputFrameIndex++
                            }
                        }
                        codec.releaseOutputBuffer(outputBufferIndex, false)
                    } else {
                        break
                    }
                }
            }

            // Signal end of stream and drain all remaining encoded frames with exact FPS-based PTS
            codec.signalEndOfInputStream()

            var done = false
            var retryCount = 0
            while (!done) {
                val outputBufferIndex = codec.dequeueOutputBuffer(bufferInfo, 10_000)
                if (outputBufferIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    if (!muxerStarted) {
                        videoTrackIndex = mp4Muxer.addTrack(codec.outputFormat)
                        mp4Muxer.start()
                        muxerStarted = true
                    }
                } else if (outputBufferIndex >= 0) {
                    retryCount = 0
                    val outputBuffer = codec.getOutputBuffer(outputBufferIndex)
                    if (outputBuffer != null && (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
                        if (muxerStarted && bufferInfo.size > 0) {
                            outputBuffer.position(bufferInfo.offset)
                            outputBuffer.limit(bufferInfo.offset + bufferInfo.size)
                            bufferInfo.presentationTimeUs = calculatePresentationTimeUs(outputFrameIndex, safeFps)
                            mp4Muxer.writeSampleData(videoTrackIndex, outputBuffer, bufferInfo)
                            outputFrameIndex++
                        }
                    }
                    if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                        done = true
                    }
                    codec.releaseOutputBuffer(outputBufferIndex, false)
                } else if (outputBufferIndex == MediaCodec.INFO_TRY_AGAIN_LATER) {
                    retryCount++
                    if (retryCount >= 100) {
                        done = true
                    }
                }
            }

            Log.i(TAG, "Native video stitching SUCCEEDED! Video saved at: ${outputVideoFile.absolutePath} (${outputFrameIndex} frames at ${safeFps}fps)")
            return@withContext StitchResult(
                success = true,
                outputFile = outputVideoFile,
                frameCount = imageFiles.size,
                logs = "Successfully stitched ${imageFiles.size} frames at ${safeFps}fps."
            )
        } catch (t: Throwable) {
            Log.e(TAG, "Video stitching failed: ${t.message}", t)
            return@withContext StitchResult(
                success = false,
                outputFile = null,
                frameCount = imageFiles.size,
                logs = "Encoding failed: ${t.message}"
            )
        } finally {
            try {
                encoder?.stop()
            } catch (e: Exception) {
                Log.w(TAG, "Error stopping encoder", e)
            }
            try {
                encoder?.release()
            } catch (e: Exception) {
                Log.w(TAG, "Error releasing encoder", e)
            }
            try {
                inputSurface?.release()
            } catch (e: Exception) {
                Log.w(TAG, "Error releasing surface", e)
            }
            try {
                if (muxerStarted) {
                    muxer?.stop()
                }
                muxer?.release()
            } catch (e: Exception) {
                Log.w(TAG, "Error stopping muxer", e)
            }
        }
    }
}

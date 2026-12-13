package com.example.camera

import android.graphics.Bitmap
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.os.Build
import android.util.Log
import android.view.Surface
import android.graphics.Canvas
import android.graphics.Rect
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

class TimeLapseEncoder(
    private val outputFile: File,
    private val width: Int = 1280,
    private val height: Int = 720,
    private val fps: Int = 30
) {
    private var codec: MediaCodec? = null
    private var inputSurface: Surface? = null
    private var muxer: MediaMuxer? = null
    private var trackIndex = -1
    private var muxerStarted = false
    private var frameIndex = 0L
    private val isReleased = AtomicBoolean(false)
    private val bufferInfo = MediaCodec.BufferInfo()

    fun start(): Boolean {
        return try {
            val alignedW = (width / 16) * 16
            val alignedH = (height / 16) * 16
            val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, alignedW, alignedH).apply {
                setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
                setInteger(MediaFormat.KEY_BIT_RATE, 6_000_000)
                setInteger(MediaFormat.KEY_FRAME_RATE, fps)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
            }
            val mc = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
            mc.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            inputSurface = mc.createInputSurface()
            mc.start()
            codec = mc
            muxer = MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start TimeLapseEncoder", e)
            false
        }
    }

    @Synchronized
    fun encodeFrame(bitmap: Bitmap) {
        if (isReleased.get()) return
        val surface = inputSurface ?: return
        val mc = codec ?: return
        try {
            drainEncoder(mc, endOfStream = false)
            val canvas: Canvas = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                surface.lockHardwareCanvas()
            } else {
                surface.lockCanvas(null)
            }
            try {
                canvas.drawBitmap(
                    bitmap,
                    null,
                    Rect(0, 0, canvas.width, canvas.height),
                    null
                )
            } finally {
                surface.unlockCanvasAndPost(canvas)
            }
            frameIndex++
        } catch (e: Exception) {
            Log.w(TAG, "TimeLapse frame encode error", e)
        }
    }

    @Synchronized
    fun finish(): File? {
        if (isReleased.getAndSet(true)) return null
        val mc = codec
        return try {
            if (mc != null) {
                mc.signalEndOfInputStream()
                drainEncoder(mc, endOfStream = true)
            }
            if (muxerStarted) {
                muxer?.stop()
            }
            outputFile
        } catch (e: Exception) {
            Log.e(TAG, "Error finishing TimeLapseEncoder", e)
            null
        } finally {
            runCatching { mc?.stop() }
            runCatching { mc?.release() }
            runCatching { inputSurface?.release() }
            runCatching { muxer?.release() }
            codec = null
            inputSurface = null
            muxer = null
        }
    }

    private fun drainEncoder(mc: MediaCodec, endOfStream: Boolean) {
        val mx = muxer ?: return
        while (true) {
            val outIndex = mc.dequeueOutputBuffer(bufferInfo, if (endOfStream) 10_000L else 0L)
            when {
                outIndex == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                    if (!endOfStream) break
                }
                outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                    if (!muxerStarted) {
                        trackIndex = mx.addTrack(mc.outputFormat)
                        mx.start()
                        muxerStarted = true
                    }
                }
                outIndex >= 0 -> {
                    val encodedData = mc.getOutputBuffer(outIndex) ?: continue
                    if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0) {
                        bufferInfo.size = 0
                    }
                    if (bufferInfo.size != 0 && muxerStarted) {
                        encodedData.position(bufferInfo.offset)
                        encodedData.limit(bufferInfo.offset + bufferInfo.size)
                        bufferInfo.presentationTimeUs = (frameIndex * 1_000_000L) / fps
                        mx.writeSampleData(trackIndex, encodedData, bufferInfo)
                    }
                    mc.releaseOutputBuffer(outIndex, false)
                    if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                        break
                    }
                }
            }
        }
    }

    companion object {
        private const val TAG = "TimeLapseEncoder"
    }
}

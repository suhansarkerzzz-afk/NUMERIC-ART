package com.numericart.app

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaFormat
import android.media.MediaMuxer
import android.media.MediaScannerConnection
import android.os.Build
import android.os.Environment
import android.os.SystemClock
import android.provider.MediaStore
import java.io.File
import java.nio.ByteBuffer
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.pow

/**
 * Encodes a short portrait reveal using the platform AVC encoder.
 * Work is synchronous by design; callers must run it on Dispatchers.IO.
 */
object NumericVideoExporter {
    private const val WIDTH = 540
    private const val HEIGHT = 960
    private const val FPS = 24
    private const val DURATION_SECONDS = 5
    private const val TIMEOUT_US = 10_000L

    fun export(context: Context, portrait: Bitmap, speed: Float, particles: Boolean, zoom: Boolean): String {
        require(!portrait.isRecycled) { "Create a number portrait before exporting video." }
        val output = File(context.cacheDir, "numeric_art_${System.currentTimeMillis()}.mp4")
        encode(portrait, output, speed, particles, zoom)
        try {
            publish(context, output)
            return "MP4 saved to Movies/NUMERIC ART"
        } finally {
            output.delete()
        }
    }

    private fun encode(source: Bitmap, output: File, speed: Float, particles: Boolean, zoom: Boolean) {
        val codecInfo = MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos.firstOrNull { info ->
            info.isEncoder && info.supportedTypes.any { it.equals("video/avc", true) } &&
                info.getCapabilitiesForType("video/avc").colorFormats.any {
                    it == MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420SemiPlanar ||
                        it == MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Planar
                }
        } ?: error("This phone does not expose a compatible H.264 video encoder.")

        val colorFormat = codecInfo.getCapabilitiesForType("video/avc").colorFormats.first {
            it == MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420SemiPlanar ||
                it == MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Planar
        }
        val format = MediaFormat.createVideoFormat("video/avc", WIDTH, HEIGHT).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, colorFormat)
            setInteger(MediaFormat.KEY_BIT_RATE, 2_500_000)
            setInteger(MediaFormat.KEY_FRAME_RATE, FPS)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
        }
        val encoder = MediaCodec.createByCodecName(codecInfo.name)
        var muxer: MediaMuxer? = null
        var muxerStarted = false
        var encoderStarted = false
        try {
            encoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            encoder.start()
            encoderStarted = true
            val activeMuxer = MediaMuxer(output.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            muxer = activeMuxer
            val info = MediaCodec.BufferInfo()
            val muxerState = MuxerState()
            val totalFrames = FPS * DURATION_SECONDS
            val frame = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888)
            val fitScale = min(WIDTH.toFloat() / source.width, HEIGHT.toFloat() / source.height)
            val fitWidth = max(1, (source.width * fitScale).toInt())
            val fitHeight = max(1, (source.height * fitScale).toInt())
            val scaled = Bitmap.createScaledBitmap(source, fitWidth, fitHeight, true)
            val canvas = Canvas(frame)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            val sourceRect = Rect(0, 0, scaled.width, scaled.height)
            val destination = Rect(
                (WIDTH - scaled.width) / 2, (HEIGHT - scaled.height) / 2,
                (WIDTH + scaled.width) / 2, (HEIGHT + scaled.height) / 2
            )
            try {
                for (index in 0 until totalFrames) {
                    val progress = index.toFloat() / (totalFrames - 1).coerceAtLeast(1)
                    drawFrame(canvas, scaled, sourceRect, destination, paint, progress, speed, particles, zoom)
                    val inputIndex = awaitInputBuffer(encoder, activeMuxer, info, muxerState)
                    val input = encoder.getInputBuffer(inputIndex)
                        ?: error("Video encoder did not provide an input buffer.")
                    input.clear()
                    writeYuv(frame, input, colorFormat)
                    val pts = index * 1_000_000L / FPS
                    encoder.queueInputBuffer(inputIndex, 0, input.position(), pts, 0)
                    drain(encoder, activeMuxer, info, false, muxerState)
                }
                val eosIndex = awaitInputBuffer(encoder, activeMuxer, info, muxerState)
                encoder.queueInputBuffer(eosIndex, 0, 0, totalFrames * 1_000_000L / FPS, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                var done = false
                while (!done) {
                    done = drain(encoder, activeMuxer, info, true, muxerState)
                }
                check(muxerState.started && muxerState.trackIndex >= 0) { "The phone could not finalize the MP4 video." }
                muxerStarted = muxerState.started
            } finally {
                if (scaled !== source && !scaled.isRecycled) scaled.recycle()
                frame.recycle()
            }
        } finally {
            if (encoderStarted) runCatching { encoder.stop() }
            runCatching { encoder.release() }
            if (muxerStarted) runCatching { muxer?.stop() }
            runCatching { muxer?.release() }
        }
        check(output.exists() && output.length() > 1024L) { "The MP4 file was not created correctly." }
    }

    private fun drawFrame(
        canvas: Canvas, bitmap: Bitmap, src: Rect, dst: Rect, paint: Paint,
        progress: Float, speed: Float, particles: Boolean, zoom: Boolean
    ) {
        canvas.drawColor(Color.rgb(7, 6, 14))
        val exponent = 1.7f - speed.coerceIn(0f, 1f) * 1.1f
        val reveal = progress.coerceIn(0.02f, 1f).toDouble().pow(exponent.toDouble()).toFloat()
        val scale = if (zoom) 1.12f - 0.12f * progress else 1f
        val w = (dst.width() * scale).toInt()
        val h = (dst.height() * scale).toInt()
        val left = (WIDTH - w) / 2
        val top = (HEIGHT - h) / 2
        val clipBottom = (HEIGHT * reveal).toInt().coerceIn(1, HEIGHT)
        canvas.save()
        canvas.clipRect(0, 0, WIDTH, clipBottom)
        canvas.drawBitmap(bitmap, src, Rect(left, top, left + w, top + h), paint)
        canvas.restore()
        if (particles) {
            val particlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(190, 130, 255); alpha = 170 }
            for (i in 0 until 26) {
                val x = ((i * 73 + progress * (WIDTH * 0.7f)) % WIDTH)
                val y = ((i * 97 + sin(progress * 6.28f + i) * 22 + HEIGHT) % HEIGHT)
                if (y < clipBottom) canvas.drawCircle(x, y, if (i % 4 == 0) 2.2f else 1.1f, particlePaint)
            }
        }
    }

    private fun writeYuv(bitmap: Bitmap, buffer: ByteBuffer, colorFormat: Int) {
        val width = bitmap.width
        val height = bitmap.height
        val pixels = IntArray(width * height)
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
        val frameSize = width * height
        val planar = colorFormat == MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Planar
        val ySize = frameSize
        val chromaSize = frameSize / 4
        val uOffset = ySize
        val vOffset = if (planar) ySize + chromaSize else ySize + 1
        for (row in 0 until height) {
            for (col in 0 until width) {
                val color = pixels[row * width + col]
                val r = Color.red(color)
                val g = Color.green(color)
                val b = Color.blue(color)
                val y = (((66 * r + 129 * g + 25 * b + 128) shr 8) + 16).coerceIn(0, 255)
                buffer.put(y.toByte())
                if (row % 2 == 0 && col % 2 == 0) {
                    val u = (((-38 * r - 74 * g + 112 * b + 128) shr 8) + 128).coerceIn(0, 255)
                    val v = (((112 * r - 94 * g - 18 * b + 128) shr 8) + 128).coerceIn(0, 255)
                    val chromaIndex = (row / 2) * (width / 2) + col / 2
                    if (planar) {
                        buffer.put(uOffset + chromaIndex, u.toByte())
                        buffer.put(vOffset + chromaIndex, v.toByte())
                    } else {
                        buffer.put(uOffset + chromaIndex * 2, u.toByte())
                        buffer.put(uOffset + chromaIndex * 2 + 1, v.toByte())
                    }
                }
            }
        }
        if (planar) {
            buffer.position(frameSize + chromaSize * 2)
        } else {
            buffer.position(frameSize + chromaSize * 2)
        }
    }

    private data class MuxerState(var trackIndex: Int = -1, var started: Boolean = false)

    private fun awaitInputBuffer(
        encoder: MediaCodec, muxer: MediaMuxer, info: MediaCodec.BufferInfo, state: MuxerState
    ): Int {
        val deadline = SystemClock.elapsedRealtime() + 15_000L
        while (SystemClock.elapsedRealtime() < deadline) {
            val index = encoder.dequeueInputBuffer(TIMEOUT_US)
            if (index >= 0) return index
            drain(encoder, muxer, info, false, state)
        }
        error("Video encoder timed out while preparing a frame. Please try again.")
    }

    private fun drain(
        encoder: MediaCodec, muxer: MediaMuxer, info: MediaCodec.BufferInfo,
        waitForEos: Boolean, state: MuxerState
    ): Boolean {
        while (true) {
            when (val status = encoder.dequeueOutputBuffer(info, if (waitForEos) TIMEOUT_US else 0)) {
                MediaCodec.INFO_TRY_AGAIN_LATER -> return false
                MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                    check(state.trackIndex < 0) { "Video encoder changed format more than once." }
                    state.trackIndex = muxer.addTrack(encoder.outputFormat)
                    muxer.start()
                    state.started = true
                }
                MediaCodec.INFO_OUTPUT_BUFFERS_CHANGED -> Unit
                else -> if (status >= 0) {
                    if (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0) info.size = 0
                    val encoded = encoder.getOutputBuffer(status)
                    if (info.size > 0 && encoded != null) {
                        check(state.started && state.trackIndex >= 0) { "Video output started before its format was ready." }
                        encoded.position(info.offset)
                        encoded.limit(info.offset + info.size)
                        muxer.writeSampleData(state.trackIndex, encoded, info)
                    }
                    val eos = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                    encoder.releaseOutputBuffer(status, false)
                    if (eos) return true
                }
            }
        }
    }

    private fun publish(context: Context, file: File) {
        val name = "numeric_art_video_${System.currentTimeMillis()}.mp4"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, name)
                put(MediaStore.MediaColumns.MIME_TYPE, "video/mp4")
                put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/NUMERIC ART")
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val uri = context.contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                ?: error("Could not create an MP4 in Movies/NUMERIC ART.")
            try {
                context.contentResolver.openOutputStream(uri)?.use { output ->
                    file.inputStream().use { input -> input.copyTo(output) }
                } ?: error("Could not open the MP4 destination.")
                ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }.also {
                    context.contentResolver.update(uri, it, null, null)
                }
            } catch (error: Exception) {
                context.contentResolver.delete(uri, null, null)
                throw error
            }
        } else {
            val directory = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES), "NUMERIC ART")
            if (!directory.exists() && !directory.mkdirs()) error("Could not create Movies/NUMERIC ART.")
            val destination = File(directory, name)
            file.copyTo(destination, overwrite = true)
            MediaScannerConnection.scanFile(context, arrayOf(destination.absolutePath), arrayOf("video/mp4"), null)
        }
    }
}

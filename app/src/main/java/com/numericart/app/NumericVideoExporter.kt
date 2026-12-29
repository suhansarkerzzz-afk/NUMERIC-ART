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

    fun export(context: Context, portrait: Bitmap, speed: Float, particles: Boolean, zoom: Boolean, style: NumericArtStyle = NumericArtStyle.BINARY_PORTRAIT): String {
        require(!portrait.isRecycled) { "Create a number portrait before exporting video." }
        val output = File(context.cacheDir, "numeric_art_${System.currentTimeMillis()}.mp4")
        encode(portrait, output, speed, particles, zoom, style)
        try {
            publish(context, output)
            return "MP4 saved to Movies/NUMERIC ART"
        } finally {
            output.delete()
        }
    }

    private fun encode(source: Bitmap, output: File, speed: Float, particles: Boolean, zoom: Boolean, style: NumericArtStyle) {
        val codecInfo = MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos.firstOrNull { info ->
            info.isEncoder && info.supportedTypes.any { it.equals("video/avc", true) } &&
                info.getCapabilitiesForType("video/avc").colorFormats.contains(
                    MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface
                )
        } ?: error("This phone does not expose an H.264 surface video encoder.")

        val format = MediaFormat.createVideoFormat("video/avc", WIDTH, HEIGHT).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
            setInteger(MediaFormat.KEY_BIT_RATE, 2_500_000)
            setInteger(MediaFormat.KEY_FRAME_RATE, FPS)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
        }
        val encoder = MediaCodec.createByCodecName(codecInfo.name)
        var inputSurface: android.view.Surface? = null
        var muxer: MediaMuxer? = null
        var muxerStarted = false
        var encoderStarted = false
        try {
            encoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            inputSurface = encoder.createInputSurface()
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
                    drawFrame(canvas, scaled, sourceRect, destination, paint, progress, speed, particles, zoom, style)
                    val targetCanvas = inputSurface.lockCanvas(null)
                    try {
                        targetCanvas.drawColor(Color.BLACK)
                        targetCanvas.drawBitmap(frame, 0f, 0f, paint)
                    } finally {
                        inputSurface.unlockCanvasAndPost(targetCanvas)
                    }
                    drain(encoder, activeMuxer, info, false, muxerState)
                    val nextFrameAt = (index + 1) * 1_000L / FPS
                    val remaining = nextFrameAt - (index * 1_000L / FPS)
                    if (remaining > 0) SystemClock.sleep(remaining)
                }
                encoder.signalEndOfInputStream()
                var done = false
                val deadline = SystemClock.elapsedRealtime() + 30_000L
                while (!done && SystemClock.elapsedRealtime() < deadline) {
                    done = drain(encoder, activeMuxer, info, true, muxerState)
                }
                check(done) { "The H.264 encoder did not finish the MP4 video in time." }
                check(muxerState.started && muxerState.trackIndex >= 0) {
                    "The phone could not finalize the MP4 video."
                }
                muxerStarted = true
            } finally {
                if (scaled !== source && !scaled.isRecycled) scaled.recycle()
                frame.recycle()
            }
        } finally {
            if (encoderStarted) runCatching { encoder.stop() }
            runCatching { encoder.release() }
            runCatching { inputSurface?.release() }
            if (muxerStarted) runCatching { muxer?.stop() }
            runCatching { muxer?.release() }
        }
        check(output.exists() && output.length() > 1024L) { "The MP4 file was not created correctly." }
    }

    private fun drawFrame(
        canvas: Canvas, bitmap: Bitmap, src: Rect, dst: Rect, paint: Paint,
        progress: Float, speed: Float, particles: Boolean, zoom: Boolean, style: NumericArtStyle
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

        val styleColor = Color.rgb(style.red, style.green, style.blue)
        val scanY = progress * (HEIGHT + 120f) - 60f
        val scanPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = styleColor
            alpha = 115
            strokeWidth = 2.2f
        }
        if (scanY in 0f..HEIGHT.toFloat()) {
            canvas.drawRect(0f, scanY - 9f, WIDTH.toFloat(), scanY + 9f,
                Paint(Paint.ANTI_ALIAS_FLAG).apply { color = styleColor; alpha = 28 })
            canvas.drawLine(0f, scanY, WIDTH.toFloat(), scanY, scanPaint)
        }

        // Style-specific moving glyphs, rain, glitch bands and particles.
        val glyphPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = styleColor
            textSize = if (style.romantic) 17f else 12f
            typeface = android.graphics.Typeface.MONOSPACE
            alpha = 205
        }
        val effectCount = if (particles) 54 else 22
        for (i in 0 until effectCount) {
            val phase = (progress * (0.55f + (i % 5) * 0.13f) + i * 0.173f) % 1f
            val x = ((i * 83 + progress * (WIDTH * (0.35f + (i % 3) * 0.12f))) % WIDTH)
            val y = ((i * 127 + HEIGHT - phase * (HEIGHT + 90f)) % HEIGHT)
            if (y < clipBottom) {
                when (style) {
                    NumericArtStyle.MATRIX_RAIN, NumericArtStyle.ROSE_RAIN -> {
                        glyphPaint.textSize = 13f
                        canvas.drawText(style.glyphs[i % style.glyphs.length].toString(), x, y, glyphPaint)
                    }
                    NumericArtStyle.GLITCH_EFFECT -> {
                        if (i % 3 == 0) canvas.drawRect(0f, y, WIDTH.toFloat(), y + 2f, scanPaint)
                        canvas.drawText(style.glyphs[i % style.glyphs.length].toString(), x, y, glyphPaint)
                    }
                    NumericArtStyle.HEART_PARTICLES, NumericArtStyle.NEON_LOVE,
                    NumericArtStyle.LOVE_GLOW, NumericArtStyle.BINARY_LOVE,
                    NumericArtStyle.ROMANTIC_CINEMA -> {
                        glyphPaint.textSize = 14f + (i % 3) * 3f
                        canvas.drawText(style.glyphs[i % style.glyphs.length].toString(), x, y, glyphPaint)
                    }
                    NumericArtStyle.PARTICLE_FLOW -> canvas.drawCircle(x, y, 1.5f + (i % 3), scanPaint)
                    else -> {
                        glyphPaint.textSize = 11f
                        canvas.drawText(style.glyphs[i % style.glyphs.length].toString(), x, y, glyphPaint)
                    }
                }
            }
        }
    }

    private data class MuxerState(var trackIndex: Int = -1, var started: Boolean = false)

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

package com.numericart.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * Renders a tall, dense binary portrait inspired by the supplied reference.
 * The source bitmap remains owned by the caller.
 */
object NumericPortraitRenderer {
    private const val WIDTH = 540
    private const val HEIGHT = 960
    private const val CELL = 7
    private const val BACKGROUND = 0xFF050510.toInt()

    fun render(source: Bitmap, density: Float = 0.9f, style: NumericArtStyle = NumericArtStyle.BINARY_PORTRAIT): Bitmap {
        require(!source.isRecycled) { "The selected photo is no longer available. Please choose it again." }
        require(source.width > 0 && source.height > 0) { "The selected photo has invalid dimensions." }

        val output = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        canvas.drawColor(BACKGROUND)

        val scale = max(WIDTH.toFloat() / source.width, HEIGHT.toFloat() / source.height)
        val scaledWidth = max(WIDTH, (source.width * scale).toInt())
        val scaledHeight = max(HEIGHT, (source.height * scale).toInt())
        val scaled = Bitmap.createScaledBitmap(source, scaledWidth, scaledHeight, true)
        try {
            val left = (scaledWidth - WIDTH) / 2
            val top = (scaledHeight - HEIGHT) / 2
            val src = Rect(left, top, left + WIDTH, top + HEIGHT)
            val pixels = IntArray(WIDTH * HEIGHT)
            scaled.getPixels(pixels, 0, WIDTH, src.left, src.top, WIDTH, HEIGHT)

            val densityFactor = 0.78f + density.coerceIn(0f, 1f) * 0.44f
            val step = max(4, (CELL / densityFactor).toInt())
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = Typeface.create("monospace", Typeface.NORMAL)
                textSize = step * 0.92f
                textAlign = Paint.Align.CENTER
                color = Color.rgb(104, 75, 190)
            }

            var row = 0
            var y = step.toFloat()
            while (y < HEIGHT) {
                var col = 0
                var x = step / 2f
                while (x < WIDTH) {
                    val px = (y.toInt().coerceIn(0, HEIGHT - 1) * WIDTH +
                        x.toInt().coerceIn(0, WIDTH - 1))
                    val color = pixels[px]
                    val luminance = (Color.red(color) * 0.2126f +
                        Color.green(color) * 0.7152f + Color.blue(color) * 0.0722f) / 255f
                    // Lift shadows and expand mid-tones so ordinary phone photos remain
                    // recognizable after conversion to a dark numeric-art canvas.
                    val normalized = ((luminance - 0.035f) / 0.78f).coerceIn(0f, 1f)
                    val contrast = normalized.toDouble().pow(0.72).toFloat()
                    val grain = (((row * 37 + col * 19 + row * col * 3) % 17) / 16f - 0.5f) * 0.08f
                    val signal = (contrast + grain).coerceIn(0f, 1f)
                    val glyphIndex = (signal * (style.glyphs.length - 1)).toInt().coerceIn(0, style.glyphs.lastIndex)
                    val glyph = style.glyphs[glyphIndex].toString()
                    val glow = (0.62f + signal * 0.38f).coerceIn(0f, 1f)
                    val variation = if (style == NumericArtStyle.GLITCH_EFFECT && (row + col) % 9 == 0) 65 else 0
                    paint.color = Color.rgb(
                        (style.red * glow + variation).toInt().coerceIn(0, 255),
                        (style.green * glow).toInt().coerceIn(0, 255),
                        (style.blue * glow + variation / 2).toInt().coerceIn(0, 255)
                    )
                    paint.alpha = (190 + 65 * signal).toInt().coerceIn(0, 255)
                    canvas.drawText(glyph, x, y, paint)
                    x += step
                    col++
                }
                y += step
                row++
            }
            return output
        } catch (error: Exception) {
            output.recycle()
            throw error
        } finally {
            if (scaled !== source && !scaled.isRecycled) scaled.recycle()
        }
    }
}

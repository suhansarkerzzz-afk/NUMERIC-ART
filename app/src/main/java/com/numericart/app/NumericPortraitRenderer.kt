package com.numericart.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import kotlin.math.max
import kotlin.math.min

/**
 * Renders a tall, dense binary portrait inspired by the supplied reference.
 * The source bitmap remains owned by the caller.
 */
object NumericPortraitRenderer {
    private const val WIDTH = 540
    private const val HEIGHT = 960
    private const val CELL = 7
    private const val BACKGROUND = 0xFF050510.toInt()

    fun render(source: Bitmap, density: Float = 0.9f): Bitmap {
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
                    val contrast = ((luminance - 0.12f) * 1.28f).coerceIn(0f, 1f)
                    val grain = (((row * 37 + col * 19 + row * col * 3) % 17) / 16f - 0.5f) * 0.16f
                    val signal = (contrast + grain).coerceIn(0f, 1f)
                    val digit = if (signal > 0.42f) "1" else "0"
                    val glow = (0.22f + signal * 0.78f).coerceIn(0f, 1f)
                    paint.color = Color.rgb(
                        (45 + 105 * glow).toInt(),
                        (32 + 80 * glow).toInt(),
                        (105 + 145 * glow).toInt()
                    )
                    paint.alpha = (72 + 178 * glow).toInt().coerceIn(0, 255)
                    canvas.drawText(digit, x, y, paint)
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

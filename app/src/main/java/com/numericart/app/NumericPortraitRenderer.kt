package com.numericart.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import kotlin.math.max
import kotlin.math.min

/**
 * Converts a source photo into a monochrome portrait made entirely from digits.
 * The source is sampled at a bounded resolution to keep memory use predictable.
 */
object NumericPortraitRenderer {
    private const val MAX_WIDTH = 720
    private const val MAX_HEIGHT = 900
    private const val DIGITS = " .:-=+*#%@"

    fun render(source: Bitmap, density: Float = 0.78f): Bitmap {
        val scale = min(
            1f,
            min(MAX_WIDTH.toFloat() / source.width, MAX_HEIGHT.toFloat() / source.height)
        )
        val width = max(1, (source.width * scale).toInt())
        val height = max(1, (source.height * scale).toInt())
        val sampled = Bitmap.createScaledBitmap(source, width, height, true)
        val output = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        canvas.drawColor(Color.rgb(7, 6, 14))

        val cell = (12f - density.coerceIn(0f, 1f) * 6f).toInt().coerceAtLeast(5)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = android.graphics.Typeface.MONOSPACE
            textSize = cell * 0.9f
            textAlign = Paint.Align.CENTER
        }

        var row = 0
        var y = cell.toFloat()
        while (y < height) {
            var column = 0
            var x = cell / 2f
            while (x < width) {
                val sx = x.toInt().coerceIn(0, sampled.width - 1)
                val sy = y.toInt().coerceIn(0, sampled.height - 1)
                val pixel = sampled.getPixel(sx, sy)
                val luminance = (Color.red(pixel) * 0.2126f +
                    Color.green(pixel) * 0.7152f +
                    Color.blue(pixel) * 0.0722f) / 255f
                if (luminance > 0.08f) {
                    val index = (luminance * (DIGITS.length - 1)).toInt()
                        .coerceIn(0, DIGITS.lastIndex)
                    paint.color = Color.rgb(
                        (150 + luminance * 105).toInt().coerceIn(0, 255),
                        (105 + luminance * 135).toInt().coerceIn(0, 255),
                        255
                    )
                    paint.alpha = (90 + luminance * 165).toInt().coerceIn(0, 255)
                    canvas.drawText(DIGITS[index].toString(), x, y, paint)
                }
                column++
                x += cell
            }
            row++
            y += cell
        }
        if (sampled !== source && !sampled.isRecycled) sampled.recycle()
        return output
    }
}

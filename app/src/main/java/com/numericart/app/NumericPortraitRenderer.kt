package com.numericart.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import kotlin.math.max
import kotlin.math.min

/**
 * Creates a true digit-based portrait while bounding output dimensions and memory.
 * The caller retains ownership of [source]; this renderer never recycles it.
 */
object NumericPortraitRenderer {
    private const val MAX_WIDTH = 720
    private const val MAX_HEIGHT = 900
    private const val DIGITS = "0123456789"

    fun render(source: Bitmap, density: Float = 0.78f): Bitmap {
        require(!source.isRecycled) { "The selected photo is no longer available. Please choose it again." }
        require(source.width > 0 && source.height > 0) { "The selected photo has invalid dimensions." }

        val scale = min(1f, min(MAX_WIDTH.toFloat() / source.width, MAX_HEIGHT.toFloat() / source.height))
        val width = max(1, (source.width * scale).toInt())
        val height = max(1, (source.height * scale).toInt())
        val sampled = if (width == source.width && height == source.height) source
            else Bitmap.createScaledBitmap(source, width, height, true)

        try {
            val output = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(output)
            canvas.drawColor(Color.rgb(7, 6, 14))

            val cell = (13f - density.coerceIn(0f, 1f) * 7f).toInt().coerceIn(5, 13)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = android.graphics.Typeface.create("monospace", android.graphics.Typeface.BOLD)
                textSize = cell * 0.92f
                textAlign = Paint.Align.CENTER
            }

            var y = cell.toFloat()
            while (y < height) {
                var x = cell / 2f
                while (x < width) {
                    val pixel = sampled.getPixel(
                        x.toInt().coerceIn(0, sampled.width - 1),
                        y.toInt().coerceIn(0, sampled.height - 1)
                    )
                    val luminance = (Color.red(pixel) * 0.2126f +
                        Color.green(pixel) * 0.7152f +
                        Color.blue(pixel) * 0.0722f) / 255f
                    if (luminance > 0.035f) {
                        val index = (luminance * (DIGITS.length - 1)).toInt().coerceIn(0, DIGITS.lastIndex)
                        paint.color = Color.rgb(
                            (112 + luminance * 143).toInt().coerceIn(0, 255),
                            (70 + luminance * 160).toInt().coerceIn(0, 255),
                            255
                        )
                        paint.alpha = (105 + luminance * 150).toInt().coerceIn(0, 255)
                        canvas.drawText(DIGITS[index].toString(), x, y, paint)
                    }
                    x += cell
                }
                y += cell
            }
            return output
        } finally {
            if (sampled !== source && !sampled.isRecycled) sampled.recycle()
        }
    }
}

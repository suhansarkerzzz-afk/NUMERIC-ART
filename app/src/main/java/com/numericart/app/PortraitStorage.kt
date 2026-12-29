package com.numericart.app

import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.graphics.Bitmap
import java.io.File
import java.io.FileOutputStream

object PortraitStorage {
    private const val FOLDER = "NUMERIC ART"

    fun save(context: Context, bitmap: Bitmap): String {
        val name = "numeric_art_${System.currentTimeMillis()}.png"
        val savedCopy = File(savedDirectory(context), name)
        savedCopy.parentFile?.mkdirs()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, name)
                put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/$FOLDER")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: error("Could not create a file in your Pictures folder.")
            try {
                context.contentResolver.openOutputStream(uri)?.use { stream ->
                    if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)) {
                        error("Could not encode the portrait image.")
                    }
                } ?: error("Could not open the image file.")
                ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }.also {
                    context.contentResolver.update(uri, it, null, null)
                }
            } catch (error: Exception) {
                context.contentResolver.delete(uri, null, null)
                throw error
            }
        } else {
            val pictures = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES)
            val directory = File(pictures, FOLDER)
            if (!directory.exists() && !directory.mkdirs()) error("Could not create the Pictures/NUMERIC ART folder.")
            val publicFile = File(directory, name)
            FileOutputStream(publicFile).use { stream ->
                if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)) {
                    error("Could not encode the portrait image.")
                }
            }
            MediaScannerConnection.scanFile(context, arrayOf(publicFile.absolutePath), arrayOf("image/png"), null)
        }

        try {
            FileOutputStream(savedCopy).use { stream ->
                if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)) {
                    error("The portrait was downloaded, but its saved copy could not be created.")
                }
            }
        } catch (error: Exception) {
            savedCopy.delete()
            throw error
        }
        return "Saved to Pictures/$FOLDER"
    }

    fun listSaved(context: Context): List<File> =
        savedDirectory(context).listFiles()
            ?.filter { it.isFile && it.extension.equals("png", ignoreCase = true) }
            ?.sortedByDescending { it.lastModified() }
            .orEmpty()

    private fun savedDirectory(context: Context) = File(context.filesDir, "saved_portraits")
}

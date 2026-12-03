package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

private const val MAX_IMAGE_DIMENSION_PX = 1280
private const val JPEG_QUALITY = 88

data class PreparedPlantImage(
    val bitmap: Bitmap,
    val savedFilePath: String
)

object ImageProcessor {

    suspend fun prepareFromUri(context: Context, uri: Uri): PreparedPlantImage =
        withContext(Dispatchers.IO) {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { input ->
                BitmapFactory.decodeStream(input, null, bounds)
            } ?: throw IllegalStateException("Unable to read selected image.")

            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                throw IllegalStateException("Selected file is not a valid image.")
            }

            val sampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, MAX_IMAGE_DIMENSION_PX)
            val decodeOptions = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val decoded = context.contentResolver.openInputStream(uri)?.use { input ->
                BitmapFactory.decodeStream(input, null, decodeOptions)
            } ?: throw IllegalStateException("Unable to decode selected image.")

            val orientation = runCatching {
                context.contentResolver.openInputStream(uri)?.use { input ->
                    ExifInterface(input).getAttributeInt(
                        ExifInterface.TAG_ORIENTATION,
                        ExifInterface.ORIENTATION_NORMAL
                    )
                }
            }.getOrNull() ?: ExifInterface.ORIENTATION_NORMAL

            val oriented = applyExifOrientation(decoded, orientation)
            val resized = resizeToMaxDimension(oriented, MAX_IMAGE_DIMENSION_PX)
            val outputFile = saveJpegToAppStorage(context, resized)
            PreparedPlantImage(bitmap = resized, savedFilePath = outputFile.absolutePath)
        }

    suspend fun prepareFromFile(context: Context, sourceFile: File): PreparedPlantImage =
        withContext(Dispatchers.IO) {
            if (!sourceFile.exists()) {
                throw IllegalStateException("Captured photo file was not found.")
            }
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(sourceFile.absolutePath, bounds)

            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                throw IllegalStateException("Captured image is invalid.")
            }

            val sampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, MAX_IMAGE_DIMENSION_PX)
            val decodeOptions = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val decoded = BitmapFactory.decodeFile(sourceFile.absolutePath, decodeOptions)
                ?: throw IllegalStateException("Unable to decode captured photo.")

            val orientation = runCatching {
                ExifInterface(sourceFile.absolutePath).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            }.getOrNull() ?: ExifInterface.ORIENTATION_NORMAL

            val oriented = applyExifOrientation(decoded, orientation)
            val resized = resizeToMaxDimension(oriented, MAX_IMAGE_DIMENSION_PX)
            val outputFile = saveJpegToAppStorage(context, resized)
            sourceFile.delete()
            PreparedPlantImage(bitmap = resized, savedFilePath = outputFile.absolutePath)
        }

    suspend fun loadBitmapFromSavedPath(filePath: String): Bitmap =
        withContext(Dispatchers.IO) {
            BitmapFactory.decodeFile(filePath)
                ?: throw IllegalStateException("Saved plant photo could not be loaded.")
        }

    private fun calculateInSampleSize(width: Int, height: Int, maxDim: Int): Int {
        var inSampleSize = 1
        var currentMax = max(width, height)
        while (currentMax / 2 >= maxDim) {
            currentMax /= 2
            inSampleSize *= 2
        }
        return inSampleSize
    }

    private fun applyExifOrientation(bitmap: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.preScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.preScale(1f, -1f)
            else -> return bitmap
        }
        val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        if (rotated != bitmap) {
            bitmap.recycle()
        }
        return rotated
    }

    private fun resizeToMaxDimension(bitmap: Bitmap, maxDim: Int): Bitmap {
        val width = bitmap.width
        val height = bitmap.height
        val longestSide = max(width, height)
        if (longestSide <= maxDim) {
            return bitmap
        }
        val scale = maxDim.toFloat() / longestSide.toFloat()
        val targetWidth = (width * scale).roundToInt().coerceAtLeast(1)
        val targetHeight = (height * scale).roundToInt().coerceAtLeast(1)
        val scaled = Bitmap.createScaledBitmap(bitmap, targetWidth, targetHeight, true)
        if (scaled != bitmap) {
            bitmap.recycle()
        }
        return scaled
    }

    private fun saveJpegToAppStorage(context: Context, bitmap: Bitmap): File {
        val scansDir = File(context.filesDir, "scans").apply { mkdirs() }
        val file = File(scansDir, "plant_scan_${System.currentTimeMillis()}.jpg")
        FileOutputStream(file).use { stream ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, stream)
        }
        return file
    }
}

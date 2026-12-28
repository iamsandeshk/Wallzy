package com.the1ux.wallzy.engine.image

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.IOException
import javax.inject.Inject
import kotlin.math.max
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Loads a user's photo upright and no larger than a phone screen can show. */
class PhotoLoader @Inject constructor(@ApplicationContext private val context: Context) {

    /** @throws IOException when the photo cannot be opened or decoded. */
    suspend fun load(uri: Uri): Bitmap = withContext(Dispatchers.IO) {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        open(uri).use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) throw IOException("Not a supported image")

        val options = BitmapFactory.Options().apply {
            inSampleSize = sampleSize(bounds.outWidth, bounds.outHeight, MAX_LONG_SIDE)
        }
        val decoded = open(uri).use { BitmapFactory.decodeStream(it, null, options) }
            ?: throw IOException("Could not decode image")

        val exif = try {
            open(uri).use { ExifInterface(it) }
        } catch (_: IOException) {
            null // No readable metadata simply means no rotation to undo.
        }
        val (w, h) = fitted(decoded.width, decoded.height, MAX_LONG_SIDE)
        val matrix = Matrix().apply {
            postScale(w.toFloat() / decoded.width, h.toFloat() / decoded.height)
            if (exif?.isFlipped == true) postScale(-1f, 1f)
            postRotate((exif?.rotationDegrees ?: 0).toFloat())
        }
        Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
    }

    private fun open(uri: Uri) = try {
        context.contentResolver.openInputStream(uri) ?: throw IOException("Photo is not available")
    } catch (e: SecurityException) {
        throw IOException("No permission to read photo", e)
    }

    internal companion object {
        const val MAX_LONG_SIDE = 2880

        /** Largest power of two that keeps the decoded long side at or above [target]. */
        fun sampleSize(width: Int, height: Int, target: Int): Int {
            var sample = 1
            while (max(width, height) / (sample * 2) >= target) sample *= 2
            return sample
        }
    }
}

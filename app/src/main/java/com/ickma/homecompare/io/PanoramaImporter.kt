package com.ickma.homecompare.io

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import com.ickma.homecompare.data.HomeRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Copies a 360 photo into app storage. Checks the 2:1 shape and scales it to at most 4096 x 2048. */
object PanoramaImporter {
    const val MAX_WIDTH = 4096
    const val MIN_RATIO = 1.9
    const val MAX_RATIO = 2.1

    class NotPanoramaException(msg: String) : Exception(msg)

    /** Returns the panorama reference for [com.ickma.homecompare.data.Room.panorama]. */
    suspend fun import(context: Context, uri: Uri): String =
        withContext(Dispatchers.IO) {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
                ?: throw NotPanoramaException("Cannot open the file.")
            val w = bounds.outWidth
            val h = bounds.outHeight
            if (w <= 0 || h <= 0) throw NotPanoramaException("This file is not a photo.")
            val ratio = w.toDouble() / h
            if (ratio < MIN_RATIO || ratio > MAX_RATIO) {
                throw NotPanoramaException(
                    "This photo is $w x $h. A 360 photo is 2 times as wide as it is high (2:1)."
                )
            }
            var sample = 1
            while (w / (sample * 2) >= MAX_WIDTH) sample *= 2
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val decoded =
                context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
                    ?: throw NotPanoramaException("Cannot read the photo.")
            val scaled =
                if (decoded.width > MAX_WIDTH) {
                    Bitmap.createScaledBitmap(decoded, MAX_WIDTH, MAX_WIDTH / 2, true).also { decoded.recycle() }
                } else decoded
            val (ref, file) = HomeRepository.newPanoramaRef()
            try {
                file.outputStream().use { out ->
                    if (!scaled.compress(Bitmap.CompressFormat.JPEG, 88, out)) error("JPEG write failed")
                }
            } catch (e: Exception) {
                file.delete()
                throw e
            } finally {
                scaled.recycle()
            }
            ref
        }
}

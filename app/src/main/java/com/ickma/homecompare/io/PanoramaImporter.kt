package com.ickma.homecompare.io

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import com.ickma.homecompare.data.HomeRepository
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.io.InputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Copies a 360 photo into app storage. Checks the 2:1 shape and scales it to at most 4096 x 2048.
 *
 * [import] has 2 steps:
 * 1. Copy the picked file to a private temporary file. The read grant for the URI holds only while
 *    the picker activity is open, so the picker activity calls [import] and closes after it ends.
 * 2. Read the size, check the shape, decode, scale and save as JPEG from the temporary file.
 */
object PanoramaImporter {
    const val MAX_WIDTH = 4096

    /** Largest decoded width before the scale to [MAX_WIDTH]. Limits memory for 5K to 8K photos. */
    const val MAX_DECODE_WIDTH = MAX_WIDTH * 3 / 2
    const val MIN_RATIO = 1.9
    const val MAX_RATIO = 2.1

    /** Largest picked file that we copy. A 16K x 8K JPEG is about 60 MB. */
    const val MAX_FILE_BYTES = 150L * 1024 * 1024

    private const val TEMP_PREFIX = "picked-"

    /** Deletes temporary copies that an earlier import left (for example after a crash). */
    fun deleteOldTempFiles(context: Context, olderThanMs: Long = 10 * 60 * 1000L) {
        val now = System.currentTimeMillis()
        context.cacheDir.listFiles { f -> f.name.startsWith(TEMP_PREFIX) && now - f.lastModified() > olderThanMs }
            ?.forEach { it.delete() }
    }

    internal const val NO_PERMISSION = "Home Compare cannot read this file. Choose it again."
    internal const val READ_FAILED = "Cannot read the file. Choose it again."
    internal const val NO_SPACE = "Not enough storage to add this photo."

    /** An import error with a message for the user. */
    class NotPanoramaException(msg: String) : Exception(msg)

    /** Returns the panorama reference for [com.ickma.homecompare.data.Room.panorama]. */
    suspend fun import(context: Context, uri: Uri): String =
        withContext(Dispatchers.IO) {
            val temp = File.createTempFile(TEMP_PREFIX, ".img", context.cacheDir)
            try {
                copyPicked({ context.contentResolver.openInputStream(uri) }, temp)
                saveFrom(temp)
            } finally {
                temp.delete()
            }
        }

    /**
     * Copies the stream from [open] to [dest]. Returns the number of bytes.
     * Throws [NotPanoramaException] with a clear message when the file cannot be read.
     */
    internal fun copyPicked(open: () -> InputStream?, dest: File, maxBytes: Long = MAX_FILE_BYTES): Long {
        val input =
            try {
                open()
            } catch (e: SecurityException) {
                throw NotPanoramaException(NO_PERMISSION)
            } catch (e: FileNotFoundException) {
                throw NotPanoramaException("Cannot open the file.")
            } ?: throw NotPanoramaException("Cannot open the file.")
        val total =
            try {
                input.use { src ->
                    val out =
                        try {
                            dest.outputStream()
                        } catch (e: IOException) {
                            throw NotPanoramaException(NO_SPACE)
                        }
                    out.use {
                        val buf = ByteArray(64 * 1024)
                        var sum = 0L
                        while (true) {
                            val n =
                                try {
                                    src.read(buf)
                                } catch (e: IOException) {
                                    throw NotPanoramaException(READ_FAILED)
                                } catch (e: SecurityException) {
                                    throw NotPanoramaException(NO_PERMISSION)
                                }
                            if (n < 0) break
                            sum += n
                            if (sum > maxBytes) {
                                throw NotPanoramaException(
                                    "This file is too large (more than ${maxBytes / (1024 * 1024)} MB)."
                                )
                            }
                            try {
                                out.write(buf, 0, n)
                            } catch (e: IOException) {
                                throw NotPanoramaException(NO_SPACE)
                            }
                        }
                        sum
                    }
                }
            } catch (e: NotPanoramaException) {
                dest.delete()
                throw e
            } catch (e: IOException) {
                // For example, the close of the output fails because the disk is full.
                dest.delete()
                throw NotPanoramaException(NO_SPACE)
            }
        if (total == 0L) {
            dest.delete()
            throw NotPanoramaException("The file is empty.")
        }
        return total
    }

    /** Checks the photo size. Returns the decode sample size (1, 2, 4, ...). */
    internal fun planDecode(width: Int, height: Int): Int {
        if (width <= 0 || height <= 0) throw NotPanoramaException("This file is not a photo.")
        val ratio = width.toDouble() / height
        if (ratio < MIN_RATIO || ratio > MAX_RATIO) {
            throw NotPanoramaException(
                "This photo is $width x $height. A 360 photo is 2 times as wide as it is high (2:1)."
            )
        }
        var sample = 1
        while (width / sample > MAX_DECODE_WIDTH) sample *= 2
        return sample
    }

    private fun saveFrom(file: File): String {
        // With inJustDecodeBounds, decodeFile always returns null. The size is in the options.
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        val sample = planDecode(bounds.outWidth, bounds.outHeight)
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val scaled =
            try {
                val decoded = BitmapFactory.decodeFile(file.path, opts) ?: throw NotPanoramaException("Cannot read the photo.")
                if (decoded.width > MAX_WIDTH) {
                    try {
                        Bitmap.createScaledBitmap(decoded, MAX_WIDTH, MAX_WIDTH / 2, true)
                    } finally {
                        decoded.recycle()
                    }
                } else decoded
            } catch (e: OutOfMemoryError) {
                throw NotPanoramaException("This photo is too large to open.")
            }
        var out: File? = null
        try {
            val (ref, file) = HomeRepository.newPanoramaRef()
            out = file
            file.outputStream().use { stream ->
                if (!scaled.compress(Bitmap.CompressFormat.JPEG, 88, stream)) error("JPEG write failed")
            }
            return ref
        } catch (e: Exception) {
            out?.delete()
            throw e
        } finally {
            scaled.recycle()
        }
    }
}

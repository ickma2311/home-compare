package com.ickma.homecompare.io

import com.ickma.homecompare.io.PanoramaImporter.NotPanoramaException
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.io.InputStream
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test

class PanoramaImporterTest {
    private lateinit var dest: File

    @Before
    fun setUp() {
        dest = File.createTempFile("import-test-", ".img")
    }

    @After
    fun tearDown() {
        dest.delete()
    }

    private fun expectError(expected: String, block: () -> Unit) {
        try {
            block()
            fail("No error, expected: $expected")
        } catch (e: NotPanoramaException) {
            assertEquals(expected, e.message)
        }
    }

    @Test
    fun copiesAReadableFile() {
        // A file that opens must copy in full. (The 0.2.0 bug was in the bounds decode, which plain
        // JVM tests cannot run: BitmapFactory needs a device. The emulator test covers it.)
        val bytes = ByteArray(200_000) { (it % 251).toByte() }
        val n = PanoramaImporter.copyPicked({ ByteArrayInputStream(bytes) }, dest)
        assertEquals(bytes.size.toLong(), n)
        assertArrayEquals(bytes, dest.readBytes())
    }

    @Test
    fun noStreamIsCannotOpen() {
        expectError("Cannot open the file.") { PanoramaImporter.copyPicked({ null }, dest) }
        expectError("Cannot open the file.") {
            PanoramaImporter.copyPicked({ throw FileNotFoundException("gone") }, dest)
        }
    }

    @Test
    fun lostPermissionAsksToChooseAgain() {
        expectError(PanoramaImporter.NO_PERMISSION) {
            PanoramaImporter.copyPicked({ throw SecurityException("no grant") }, dest)
        }
        val revoked =
            object : InputStream() {
                override fun read(): Int = throw SecurityException("grant revoked")
            }
        expectError(PanoramaImporter.NO_PERMISSION) { PanoramaImporter.copyPicked({ revoked }, dest) }
        assertFalse(dest.exists())
    }

    @Test
    fun readErrorDeletesThePartialCopy() {
        val broken =
            object : InputStream() {
                var left = 10_000
                override fun read(): Int = if (left-- > 0) 1 else throw IOException("provider died")
            }
        expectError(PanoramaImporter.READ_FAILED) { PanoramaImporter.copyPicked({ broken }, dest) }
        assertFalse(dest.exists())
    }

    @Test
    fun writeErrorSaysStorage() {
        // A folder cannot be opened as a file: the same error as a full or locked disk.
        dest.delete()
        dest.mkdirs()
        try {
            expectError(PanoramaImporter.NO_SPACE) {
                PanoramaImporter.copyPicked({ ByteArrayInputStream(ByteArray(10)) }, dest)
            }
        } finally {
            dest.deleteRecursively()
        }
    }

    @Test
    fun emptyAndTooLargeFilesStop() {
        expectError("The file is empty.") { PanoramaImporter.copyPicked({ ByteArrayInputStream(ByteArray(0)) }, dest) }
        assertFalse(dest.exists())
        dest = File.createTempFile("import-test-", ".img")
        val mb = 1024L * 1024
        expectError("This file is too large (more than 1 MB).") {
            PanoramaImporter.copyPicked({ ByteArrayInputStream(ByteArray((mb + 1).toInt())) }, dest, maxBytes = mb)
        }
        assertFalse(dest.exists())
    }

    @Test
    fun planAcceptsTwoToOnePhotos() {
        assertEquals(1, PanoramaImporter.planDecode(4096, 2048))
        assertEquals(1, PanoramaImporter.planDecode(2000, 1000))
        assertEquals(1, PanoramaImporter.planDecode(6000, 3000)) // decoded full, then scaled to 4096
        assertEquals(1, PanoramaImporter.planDecode(6144, 3072))
        // Wider than 6144: decode smaller, so a 5K to 8K photo does not use too much memory.
        assertEquals(2, PanoramaImporter.planDecode(7680, 3840))
        assertEquals(2, PanoramaImporter.planDecode(8192, 4096))
        assertEquals(4, PanoramaImporter.planDecode(16384, 8192))
        // Near 2:1 is OK (some cameras crop a few pixels). The limits are 1.9 and 2.1.
        assertEquals(1, PanoramaImporter.planDecode(4000, 2050))
        assertEquals(1, PanoramaImporter.planDecode(1900, 1000))
        assertEquals(1, PanoramaImporter.planDecode(2100, 1000))
    }

    @Test
    fun planRefusesOtherShapes() {
        expectError("This file is not a photo.") { PanoramaImporter.planDecode(-1, -1) }
        expectError("This file is not a photo.") { PanoramaImporter.planDecode(0, 0) }
        expectError("This photo is 4000 x 3000. A 360 photo is 2 times as wide as it is high (2:1).") {
            PanoramaImporter.planDecode(4000, 3000)
        }
        expectError("This photo is 3000 x 1000. A 360 photo is 2 times as wide as it is high (2:1).") {
            PanoramaImporter.planDecode(3000, 1000)
        }
        expectError("This photo is 1899 x 1000. A 360 photo is 2 times as wide as it is high (2:1).") {
            PanoramaImporter.planDecode(1899, 1000)
        }
        expectError("This photo is 2101 x 1000. A 360 photo is 2 times as wide as it is high (2:1).") {
            PanoramaImporter.planDecode(2101, 1000)
        }
    }
}

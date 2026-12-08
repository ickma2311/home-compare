package com.ickma.homecompare.io

import android.content.Context
import android.net.Uri
import com.ickma.homecompare.data.AppData
import com.ickma.homecompare.data.HomeRepository
import com.ickma.homecompare.data.JsonCodec
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Backup file: a zip with `home_compare.json` and the imported 360 photos (`panoramas/<name>.jpg`).
 * Import replaces all data in the app.
 */
object BackupManager {
    private const val JSON_ENTRY = "home_compare.json"
    private val SAFE_PHOTO = Regex("^panoramas/[A-Za-z0-9-]{1,64}\\.jpg$")
    private const val MAX_ENTRY_BYTES = 64L * 1024 * 1024

    data class Result(val homes: Int, val photos: Int)

    suspend fun export(context: Context, target: Uri): Result =
        withContext(Dispatchers.IO) {
            val data = HomeRepository.data.value
            var photos = 0
            val out = context.contentResolver.openOutputStream(target, "wt") ?: error("Cannot write the file")
            ZipOutputStream(out.buffered()).use { zip ->
                zip.putNextEntry(ZipEntry(JSON_ENTRY))
                zip.write(JsonCodec.encode(data).toByteArray())
                zip.closeEntry()
                data.homes
                    .flatMap { h -> h.rooms.map { it.panorama } }
                    .distinct()
                    .forEach { ref ->
                        val file = HomeRepository.panoramaFile(ref) ?: return@forEach
                        if (!file.exists()) return@forEach
                        zip.putNextEntry(ZipEntry(ref.removePrefix("file:")))
                        file.inputStream().use { it.copyTo(zip) }
                        zip.closeEntry()
                        photos++
                    }
            }
            Result(data.homes.size, photos)
        }

    suspend fun import(context: Context, source: Uri): Result =
        withContext(Dispatchers.IO) {
            val staging = File(context.cacheDir, "backup-import").apply { deleteRecursively(); mkdirs() }
            var json: String? = null
            val photoNames = mutableListOf<String>()
            try {
                val input = context.contentResolver.openInputStream(source) ?: error("Cannot open the file")
                ZipInputStream(input.buffered()).use { zip ->
                    while (true) {
                        val entry = zip.nextEntry ?: break
                        when {
                            entry.isDirectory -> Unit
                            entry.name == JSON_ENTRY -> json = String(readLimited(zip), Charsets.UTF_8)
                            SAFE_PHOTO.matches(entry.name) -> {
                                val name = entry.name.removePrefix("panoramas/")
                                File(staging, name).writeBytes(readLimited(zip))
                                photoNames += name
                            }
                        }
                        zip.closeEntry()
                    }
                }
                val text = json ?: throw IllegalArgumentException("This is not a Home Compare backup file.")
                val data: AppData = JsonCodec.decode(text)
                val panoDir = File(context.filesDir, HomeRepository.PANORAMA_DIR).apply { mkdirs() }
                photoNames.forEach { File(staging, it).copyTo(File(panoDir, it), overwrite = true) }
                HomeRepository.replaceAll(data)
                Result(data.homes.size, photoNames.size)
            } finally {
                staging.deleteRecursively()
            }
        }

    private fun readLimited(zip: ZipInputStream): ByteArray {
        val buf = java.io.ByteArrayOutputStream()
        val chunk = ByteArray(64 * 1024)
        var total = 0L
        while (true) {
            val n = zip.read(chunk)
            if (n < 0) break
            total += n
            if (total > MAX_ENTRY_BYTES) throw IllegalArgumentException("A file in the backup is too large.")
            buf.write(chunk, 0, n)
        }
        return buf.toByteArray()
    }
}

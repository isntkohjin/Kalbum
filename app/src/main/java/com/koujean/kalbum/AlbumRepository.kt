
package com.koujean.kalbum

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

class AlbumRepository(context: Context) {
    private val app = context.applicationContext
    private val root = File(app.filesDir, "kalbum")
    private val mediaFolder = File(root, "media")
    private val database = File(root, "albums.json")

    init {
        root.mkdirs()
        mediaFolder.mkdirs()
    }

    fun loadAlbums(): MutableList<Album> = try {
        if (database.exists()) AlbumJson.decode(database.readText())
        else mutableListOf()
    } catch (_: Exception) {
        mutableListOf()
    }

    fun saveAlbums(albums: List<Album>) {
        root.mkdirs()
        database.writeText(AlbumJson.encode(albums))
    }

    fun importMedia(uri: Uri, albumId: String): String {
        val folder = File(mediaFolder, albumId).apply { mkdirs() }

        val name = app.contentResolver.query(uri, null, null, null, null)
            ?.use { cursor ->
                val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (index >= 0 && cursor.moveToFirst()) cursor.getString(index)
                else null
            } ?: "media_${System.currentTimeMillis()}"

        val safeName = name.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val destination = File(folder, "${System.currentTimeMillis()}_$safeName")

        app.contentResolver.openInputStream(uri).use { input ->
            requireNotNull(input) { "Không thể đọc tệp đã chọn." }
            destination.outputStream().use { output -> input.copyTo(output) }
        }

        return destination.relativeTo(root).path
    }

    fun mediaFile(path: String): File = File(root, path)

    fun backup(uri: Uri, albums: List<Album>) {
        saveAlbums(albums)

        app.contentResolver.openOutputStream(uri).use { output ->
            requireNotNull(output) { "Không thể tạo tệp sao lưu." }

            ZipOutputStream(output).use { zip ->
                root.walkTopDown()
                    .filter { it.isFile }
                    .forEach { file ->
                        val entryName = file.relativeTo(root).invariantSeparatorsPath
                        zip.putNextEntry(ZipEntry(entryName))
                        file.inputStream().use { it.copyTo(zip) }
                        zip.closeEntry()
                    }
            }
        }
    }

    fun restore(uri: Uri): MutableList<Album> {
        val temp = File(app.cacheDir, "kalbum_restore").apply {
            deleteRecursively()
            mkdirs()
        }

        app.contentResolver.openInputStream(uri).use { input ->
            requireNotNull(input) { "Không thể đọc tệp sao lưu." }

            ZipInputStream(input).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    val target = File(temp, entry.name).canonicalFile
                    require(target.toPath().startsWith(temp.canonicalFile.toPath())) {
                        "Tệp sao lưu không hợp lệ."
                    }

                    if (entry.isDirectory) {
                        target.mkdirs()
                    } else {
                        target.parentFile?.mkdirs()
                        target.outputStream().use { zip.copyTo(it) }
                    }
                    zip.closeEntry()
                }
            }
        }

        val restoredDatabase = File(temp, "albums.json")
        require(restoredDatabase.exists()) { "Không tìm thấy dữ liệu album trong bản sao lưu." }

        val restoredAlbums = AlbumJson.decode(restoredDatabase.readText())

        root.deleteRecursively()
        root.mkdirs()
        temp.copyRecursively(root, overwrite = true)
        temp.deleteRecursively()

        return restoredAlbums
    }
}


package com.koujean.kalbum

import android.content.Context
import android.net.Uri
import java.io.File

class AlbumRepository(context: Context) {

    private val appContext = context.applicationContext

    private val dataFolder = File(appContext.filesDir, "kalbum")
    private val mediaFolder = File(dataFolder, "media")
    private val databaseFile = File(dataFolder, "albums.json")

    init {
        dataFolder.mkdirs()
        mediaFolder.mkdirs()
    }

    fun loadAlbums(): MutableList<Album> {
        return try {
            if (!databaseFile.exists()) {
                mutableListOf()
            } else {
                AlbumJson.decode(databaseFile.readText())
            }
        } catch (e: Exception) {
            mutableListOf()
        }
    }

    fun saveAlbums(albums: List<Album>) {
        dataFolder.mkdirs()
        databaseFile.writeText(AlbumJson.encode(albums))
    }

    fun importMedia(uri: Uri, albumId: String): String {
        val albumFolder = File(mediaFolder, albumId)
        albumFolder.mkdirs()

        val displayName = appContext.contentResolver
            .query(uri, null, null, null, null)
            ?.use { cursor ->
                val index = cursor.getColumnIndex(
                    android.provider.OpenableColumns.DISPLAY_NAME
                )
                if (index >= 0 && cursor.moveToFirst()) {
                    cursor.getString(index)
                } else null
            } ?: "media_${System.currentTimeMillis()}"

        val safeName = displayName
            .replace(Regex("[^a-zA-Z0-9._-]"), "_")

        val destination = File(
            albumFolder,
            "${System.currentTimeMillis()}_$safeName"
        )

        appContext.contentResolver.openInputStream(uri).use { input ->
            requireNotNull(input) { "Cannot open selected file" }
            destination.outputStream().use { output ->
                input.copyTo(output)
            }
        }

        return destination.relativeTo(dataFolder).path
    }

    fun getMediaFile(relativePath: String): File {
        return File(dataFolder, relativePath)
    }
}

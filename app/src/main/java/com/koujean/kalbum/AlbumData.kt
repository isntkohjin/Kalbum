
package com.koujean.kalbum

import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class MediaItem(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val path: String,
    val type: String,
    val addedAt: Long = System.currentTimeMillis()
)

data class TimeSection(
    val id: String = UUID.randomUUID().toString(),
    var title: String,
    var journal: String = "",
    val media: MutableList<MediaItem> = mutableListOf(),
    val createdAt: Long = System.currentTimeMillis()
)

data class Album(
    val id: String = UUID.randomUUID().toString(),
    var name: String,
    var coverPath: String = "",
    var journal: String = "",
    val sections: MutableList<TimeSection> = mutableListOf(),
    val createdAt: Long = System.currentTimeMillis()
)

object AlbumJson {

    fun encode(albums: List<Album>): String {
        val array = JSONArray()

        albums.forEach { album ->
            val sections = JSONArray()

            album.sections.forEach { section ->
                val media = JSONArray()

                section.media.forEach { item ->
                    media.put(JSONObject().apply {
                        put("id", item.id)
                        put("name", item.name)
                        put("path", item.path)
                        put("type", item.type)
                        put("addedAt", item.addedAt)
                    })
                }

                sections.put(JSONObject().apply {
                    put("id", section.id)
                    put("title", section.title)
                    put("journal", section.journal)
                    put("createdAt", section.createdAt)
                    put("media", media)
                })
            }

            array.put(JSONObject().apply {
                put("id", album.id)
                put("name", album.name)
                put("coverPath", album.coverPath)
                put("journal", album.journal)
                put("createdAt", album.createdAt)
                put("sections", sections)
            })
        }

        return array.toString()
    }

    fun decode(json: String): MutableList<Album> {
        val result = mutableListOf<Album>()
        val array = JSONArray(json)

        for (i in 0 until array.length()) {
            val obj = array.getJSONObject(i)
            val sections = mutableListOf<TimeSection>()
            val sectionArray = obj.optJSONArray("sections") ?: JSONArray()

            for (j in 0 until sectionArray.length()) {
                val sectionObj = sectionArray.getJSONObject(j)
                val mediaList = mutableListOf<MediaItem>()
                val mediaArray = sectionObj.optJSONArray("media") ?: JSONArray()

                for (k in 0 until mediaArray.length()) {
                    val item = mediaArray.getJSONObject(k)

                    mediaList.add(
                        MediaItem(
                            id = item.optString("id"),
                            name = item.optString("name"),
                            path = item.optString("path"),
                            type = item.optString("type"),
                            addedAt = item.optLong("addedAt")
                        )
                    )
                }

                sections.add(
                    TimeSection(
                        id = sectionObj.optString("id"),
                        title = sectionObj.optString("title"),
                        journal = sectionObj.optString("journal"),
                        media = mediaList,
                        createdAt = sectionObj.optLong("createdAt")
                    )
                )
            }

            result.add(
                Album(
                    id = obj.optString("id"),
                    name = obj.optString("name"),
                    coverPath = obj.optString("coverPath"),
                    journal = obj.optString("journal"),
                    sections = sections,
                    createdAt = obj.optLong("createdAt")
                )
            )
        }

        return result
    }
}

package com.webblive.app

import android.content.Context
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import android.util.Xml
import java.util.concurrent.TimeUnit

data class WebbImage(
    val title: String,
    val description: String,
    val imageUrl: String,
    val pageUrl: String,
    val date: String
)

object WebbRepository {

    private const val FEED =
        "https://esawebb.org/images/feed/"

    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    fun fetchImages(): List<WebbImage> {

        val request = Request.Builder()
            .url(FEED)
            .header("User-Agent", "WebbLive/1.0")
            .build()

        val images = mutableListOf<WebbImage>()

        client.newCall(request).execute().use { response ->

            if (!response.isSuccessful) {
                throw Exception("HTTP ${response.code}")
            }

            val body = response.body
                ?: throw Exception("Empty response")

            val parser = Xml.newPullParser()
            parser.setFeature(
                XmlPullParser.FEATURE_PROCESS_NAMESPACES,
                true
            )
            parser.setInput(body.byteStream(), null)

            var title = ""
            var description = ""
            var imageUrl = ""
            var pageUrl = ""
            var date = ""
            var insideItem = false

            var event = parser.eventType

            while (event != XmlPullParser.END_DOCUMENT) {

                if (event == XmlPullParser.START_TAG) {

                    when (parser.name) {

                        "item" -> {
                            insideItem = true
                            title = ""
                            description = ""
                            imageUrl = ""
                            pageUrl = ""
                            date = ""
                        }

                        "title" -> {
                            if (insideItem)
                                title = parser.nextText()
                        }

                        "description" -> {
                            if (insideItem)
                                description = parser.nextText()
                        }

                        "link" -> {
                            if (insideItem)
                                pageUrl = parser.nextText()
                        }

                        "pubDate" -> {
                            if (insideItem)
                                date = parser.nextText()
                        }

                        "enclosure", "content", "thumbnail" -> {
                            if (insideItem) {
                                val url = parser.getAttributeValue(
                                    null, "url"
                                )

                                if (!url.isNullOrBlank()) {
                                    val type = parser.getAttributeValue(
                                        null, "type"
                                    ) ?: ""

                                    if (type.startsWith("image/") ||
                                        url.contains(".jpg", true) ||
                                        url.contains(".jpeg", true) ||
                                        url.contains(".png", true)
                                    ) {
                                        if (imageUrl.isBlank() ||
                                            parser.name == "content"
                                        ) {
                                            imageUrl = url
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                if (event == XmlPullParser.END_TAG &&
                    parser.name == "item"
                ) {
                    insideItem = false

                    if (imageUrl.isBlank()) {
                        imageUrl = Regex(
                            """<img[^>]+src=["']([^"']+)["']""",
                            RegexOption.IGNORE_CASE
                        ).find(description)
                            ?.groupValues?.get(1) ?: ""
                    }

                    if (imageUrl.startsWith("//")) {
                        imageUrl = "https:$imageUrl"
                    }

                    if (imageUrl.startsWith("https://")) {
                        images.add(
                            WebbImage(
                                title,
                                description,
                                imageUrl,
                                pageUrl,
                                date
                            )
                        )
                    }
                }

                event = parser.next()
            }
        }

        return images.distinctBy { it.imageUrl }
    }

    fun saveImages(
        context: Context,
        images: List<WebbImage>
    ) {
        val array = JSONArray()

        images.forEach { image ->
            array.put(
                JSONObject().apply {
                    put("title", image.title)
                    put("description", image.description)
                    put("imageUrl", image.imageUrl)
                    put("pageUrl", image.pageUrl)
                    put("date", image.date)
                }
            )
        }

        context.getSharedPreferences(
            "webb_cache", Context.MODE_PRIVATE
        ).edit()
            .putString("images", array.toString())
            .apply()
    }

    fun loadImages(context: Context): List<WebbImage> {

        val raw = context.getSharedPreferences(
            "webb_cache", Context.MODE_PRIVATE
        ).getString("images", "[]") ?: "[]"

        return try {
            val array = JSONArray(raw)

            List(array.length()) { index ->
                val item = array.getJSONObject(index)

                WebbImage(
                    item.optString("title"),
                    item.optString("description"),
                    item.optString("imageUrl"),
                    item.optString("pageUrl"),
                    item.optString("date")
                )
            }
        } catch (e: Exception) {
            emptyList()
        }
    }
}

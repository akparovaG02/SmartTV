package com.example.smarttv.data

import android.net.Uri
import com.example.smarttv.model.VideoItem
import org.json.JSONArray
import org.json.JSONObject
import java.io.InputStream
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets
import java.util.Locale
import kotlin.math.roundToInt

object VkClient {
    private const val CLIENT_ID = "52461373"
    private const val API_VERSION = "5.282"
    private const val TIMEOUT_MS = 10_000
    private const val USER_AGENT =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/150.0.0.0 Safari/537.36"

    @Volatile
    private var anonymousToken: String? = null

    @Volatile
    private var tokenExpiresAt: Long = 0L

    @Synchronized
    private fun getAnonymousToken(): String {
        val now = System.currentTimeMillis() / 1000L
        if (anonymousToken != null && now + 60 < tokenExpiresAt) {
            return anonymousToken!!
        }
        val root = postJson("https://login.vk.com/?act=get_anonym_token", "client_id=$CLIENT_ID")
        if (root.optString("type") != "okay") {
            throw Exception("VK Video: не удалось получить анонимную сессию")
        }
        val data = root.optJSONObject("data")
        val token = data?.optString("access_token", "") ?: ""
        val expires = data?.optLong("expired_at") ?: 0L
        if (token.isEmpty()) {
            throw Exception("VK Video: получен пустой токен")
        }
        anonymousToken = token
        tokenExpiresAt = expires
        return token
    }

    private fun String?.isNull_or_empty(): Boolean = this == null || this.isEmpty()

    @Synchronized
    private fun clearAnonymousToken() {
        anonymousToken = null
        tokenExpiresAt = 0L
    }

    private fun authorizedJson(address: String, body: String? = null): JSONObject {
        var root: JSONObject? = null
        for (attempt in 0..1) {
            val tokenParam = "access_token=" + Uri.encode(getAnonymousToken())
            root = if (body == null) {
                getJson("$address&$tokenParam")
            } else {
                postJson(address, "$body&$tokenParam")
            }
            if (!isAuthorizationError(root) || attempt == 1) return root
            clearAnonymousToken()
        }
        return root ?: JSONObject()
    }

    private fun isAuthorizationError(root: JSONObject?): Boolean {
        val error = root?.optJSONObject("error") ?: return false
        if (error.optInt("error_code") == 5) return true
        return error.optString("error_msg").lowercase(Locale.ROOT).contains("authorization failed")
    }

    fun search(query: String, count: Int = 30, thumbnailWidth: Int = 400): List<VideoItem> {
        val address = "https://api.vkvideo.ru/method/catalog.getVideoSearchWeb2" +
                "?v=$API_VERSION&client_id=$CLIENT_ID" +
                "&count=$count&q=${Uri.encode(query)}&content_type=video"
        val root = authorizedJson(address)
        val response = root.optJSONObject("response") ?: return emptyList()

        return parsePage(response, thumbnailWidth, count)
    }

    fun getVideoById(videoId: String, retryToken: Boolean = true): JSONObject {
        val address = "https://api.vk.com/method/video.getByIds?v=$API_VERSION&client_id=$CLIENT_ID"
        val body = "access_token=" + Uri.encode(getAnonymousToken()) +
                "&videos=" + Uri.encode(videoId) +
                "&video_fields=" + Uri.encode("files")
        val root = postJson(address, body)
        val error = root.optJSONObject("error")
        if (error != null) {
            if (retryToken && isAuthorizationError(root)) {
                clearAnonymousToken()
                return getVideoById(videoId, false)
            }
            throw Exception("VK Video error: " + error.optString("error_msg", "ошибка получения видео"))
        }
        val response = root.optJSONObject("response")
        val items = response?.optJSONArray("items")
        val video = items?.optJSONObject(0) ?: throw Exception("VK Video не отдал данные ролика")
        return video
    }

    private fun parsePage(response: JSONObject, thumbnailWidth: Int, limit: Int): List<VideoItem> {
        val videos = LinkedHashMap<String, JSONObject>()
        val catalogVideos = response.optJSONArray("catalog_videos")
        if (catalogVideos != null) {
            for (i in 0 until catalogVideos.length()) {
                val wrapper = catalogVideos.optJSONObject(i)
                val video = wrapper?.optJSONObject("video")
                if (video != null) {
                    val key = "${video.optLong("owner_id")}_${video.optLong("id")}"
                    videos[key] = video
                }
            }
        }

        val orderedIds = LinkedHashSet<String>()
        val catalog = response.optJSONObject("catalog")
        collectOrderedIds(catalog?.optJSONArray("sections"), orderedIds)
        collectOrderedIds(response.optJSONObject("section"), orderedIds)
        orderedIds.addAll(videos.keys)

        val result = mutableListOf<VideoItem>()
        val seen = mutableSetOf<String>()

        for (id in orderedIds) {
            val video = videos[id] ?: continue
            if (!seen.add(id)) continue
            val ownerId = video.optLong("owner_id")
            val vid = video.optLong("id")
            val page = "https://vkvideo.ru/video${ownerId}_${vid}"
            val title = video.optString("title", "Видео VK")
            val channelName = video.optString("owner_name", "")
            val thumbnail = bestImage(video.optJSONArray("image"), thumbnailWidth)
            val durationMs = video.optLong("duration") * 1000L
            val (width, height) = maxAvailableDimensions(video)

            result.add(
                VideoItem(
                    source = "VK VIDEO",
                    title = title,
                    channelName = channelName,
                    thumbnailUrl = thumbnail,
                    embedUrl = page,
                    pageUrl = page,
                    durationMs = durationMs,
                    maxWidth = width,
                    maxHeight = height
                )
            )
            if (result.size >= limit) break
        }
        return result
    }

    private fun collectOrderedIds(sections: JSONArray?, result: MutableSet<String>) {
        if (sections == null) return
        for (i in 0 until sections.length()) {
            collectOrderedIds(sections.optJSONObject(i), result)
        }
    }

    private fun collectOrderedIds(section: JSONObject?, result: MutableSet<String>) {
        val blocks = section?.optJSONArray("blocks") ?: return
        for (j in 0 until blocks.length()) {
            val block = blocks.optJSONObject(j)
            val ids = block?.optJSONArray("videos_ids") ?: continue
            for (k in 0 until ids.length()) {
                result.add(ids.optString(k))
            }
        }
    }

    private fun bestImage(images: JSONArray?, targetWidth: Int): String {
        if (images == null) return ""
        var smallestSuitable = ""
        var smallestWidth = Int.MAX_VALUE
        var largestFallback = ""
        var largestWidth = 0

        for (i in 0 until images.length()) {
            val image = images.optJSONObject(i) ?: continue
            val width = image.optInt("width")
            val url = image.optString("url")
            if (url.isEmpty() || width <= 0) continue
            if (width > largestWidth) {
                largestWidth = width
                largestFallback = url
            }
            if (width >= targetWidth && width < smallestWidth) {
                smallestWidth = width
                smallestSuitable = url
            }
        }
        return smallestSuitable.ifEmpty { largestFallback }
    }

    private fun maxAvailableDimensions(video: JSONObject): Pair<Int, Int> {
        var bestHeight = 0
        val files = video.optJSONObject("files")
        if (files != null) {
            val keys = files.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val url = files.optString(key)
                if (!key.startsWith("mp4_") || !(url.startsWith("http") || url.startsWith("//"))) continue
                try {
                    val h = key.substring(4).toInt()
                    if (h > bestHeight) bestHeight = h
                } catch (_: Exception) {}
            }
        }
        if (bestHeight > 0) return Pair(standardWidth(bestHeight), bestHeight)
        return Pair(
            maxOf(0, video.optInt("width")),
            maxOf(0, video.optInt("height"))
        )
    }

    private fun standardWidth(height: Int): Int {
        return when (height) {
            144 -> 256
            240 -> 426
            360 -> 640
            480 -> 854
            720 -> 1280
            1080 -> 1920
            1440 -> 2560
            2160 -> 3840
            else -> (height * 16f / 9f).roundToInt()
        }
    }

    private fun getJson(address: String): JSONObject {
        val connection = configure(URL(address).openConnection() as HttpURLConnection)
        return try {
            val code = connection.responseCode
            if (code !in 200..299) throw Exception("VK Video: HTTP $code")
            JSONObject(readText(connection.inputStream))
        } finally {
            connection.disconnect()
        }
    }

    private fun postJson(address: String, body: String): JSONObject {
        val connection = configure(URL(address).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8")
            setRequestProperty("Origin", "https://vkvideo.ru")
            setRequestProperty("Referer", "https://vkvideo.ru/")
        }
        val bytes = body.toByteArray(StandardCharsets.UTF_8)
        connection.setFixedLengthStreamingMode(bytes.size)
        return try {
            connection.outputStream.use { it.write(bytes) }
            val code = connection.responseCode
            if (code !in 200..299) throw Exception("VK Video: HTTP $code")
            JSONObject(readText(connection.inputStream))
        } finally {
            connection.disconnect()
        }
    }

    private fun configure(connection: HttpURLConnection): HttpURLConnection {
        connection.connectTimeout = TIMEOUT_MS
        connection.readTimeout = TIMEOUT_MS
        connection.setRequestProperty("Accept", "application/json,*/*")
        connection.setRequestProperty("Accept-Language", "ru-RU,ru;q=0.9")
        connection.setRequestProperty("User-Agent", USER_AGENT)
        return connection
    }

    private fun readText(stream: InputStream): String {
        return stream.bufferedReader(StandardCharsets.UTF_8).use { it.readText() }
    }
}

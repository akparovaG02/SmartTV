package com.example.smarttv.data

import android.net.Uri
import com.example.smarttv.model.PlaybackInfo
import com.example.smarttv.model.VideoItem
import org.json.JSONArray
import org.json.JSONObject
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets

object StreamResolver {
    private const val TIMEOUT_MS = 10_000

    fun resolve(item: VideoItem): PlaybackInfo {
        return when (item.source) {
            "VK VIDEO" -> resolveVk(item.playUrl)
            "RUTUBE" -> resolveRutube(item.playUrl)
            "ДЗЕН" -> resolveDzen(item.playUrl)
            "OK" -> resolveOk(item.playUrl)
            "PEERTUBE" -> resolvePeerTube(item.playUrl)
            "HDREZKA" -> resolveHdRezka(item.playUrl)
            else -> PlaybackInfo(url = item.playUrl)
        }
    }

    private fun resolveHdRezka(url: String): PlaybackInfo {
        val streamUrl = HdRezkaClient.resolveStream(url)
        val mime = if (streamUrl.contains(".m3u8")) "application/x-mpegURL" else null
        return PlaybackInfo(url = streamUrl, mimeType = mime)
    }

    private fun resolveVk(url: String): PlaybackInfo {
        val videoId = extractVkVideoId(url)
        val videoJson = VkClient.getVideoById(videoId)
        val files = videoJson.optJSONObject("files") ?: throw Exception("VK: файлы роликов не найдены")

        var hls = files.optString("hls", "").ifEmpty { files.optString("hls_fmp4", "") }
        if (hls.isEmpty()) hls = files.optString("hls_streams", "")

        val dash = files.optString("dash_sep", "").ifEmpty { files.optString("dash", "") }

        if (hls.isNotEmpty()) {
            return PlaybackInfo(url = hls, mimeType = "application/x-mpegURL")
        }
        if (dash.isNotEmpty()) {
            return PlaybackInfo(url = dash, mimeType = "application/dash+xml")
        }

        // MP4 fallbacks
        var bestMp4 = ""
        var bestHeight = 0
        val keys = files.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            val streamUrl = files.optString(key, "")
            if (key.startsWith("mp4_") && streamUrl.isNotEmpty()) {
                val h = key.substring(4).toIntOrNull() ?: 0
                if (h > bestHeight) {
                    bestHeight = h
                    bestMp4 = streamUrl
                }
            }
        }
        if (bestMp4.isNotEmpty()) {
            return PlaybackInfo(url = bestMp4)
        }

        throw Exception("VK: подходящий поток не найден")
    }

    private fun extractVkVideoId(url: String): String {
        // e.g. https://vkvideo.ru/video-123456_78901
        val marker = "video"
        val idx = url.indexOf(marker)
        if (idx >= 0) {
            val sub = url.substring(idx + marker.length)
            val endIdx = sub.indexOf('?').let { if (it >= 0) it else sub.length }
            val clean = sub.substring(0, endIdx).trim('/')
            if (clean.isNotEmpty()) return clean
        }
        return url
    }

    private fun resolveRutube(url: String): PlaybackInfo {
        val id = extractRutubeId(url)
        val optionsUrl = "https://rutube.ru/api/play/options/$id/?format=json&no_404=true&mq=all"
        val json = getJson(optionsUrl, url)
        val balancer = json.optJSONObject("video_balancer")
            ?: throw Exception("RUTUBE: поток не доступен")

        var hls: String? = null
        var fallback: String? = null

        val keys = balancer.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            val valUrl = balancer.optString(key, "")
            if (valUrl.contains(".m3u8")) hls = valUrl
            else if (fallback == null && valUrl.startsWith("http")) fallback = valUrl
        }

        val targetUrl = hls ?: fallback ?: throw Exception("RUTUBE: не найден медиа-урл")
        val mime = if (targetUrl.contains(".m3u8")) "application/x-mpegURL" else null
        return PlaybackInfo(url = targetUrl, mimeType = mime)
    }

    private fun extractRutubeId(url: String): String {
        val sb = StringBuilder()
        for (ch in url) {
            if (ch in '0'..'9' || ch in 'a'..'z' || ch in 'A'..'Z') {
                sb.append(ch)
                if (sb.length == 32) return sb.toString()
            } else {
                sb.clear()
            }
        }
        throw Exception("RUTUBE: ID не найден")
    }

    private fun resolveDzen(url: String): PlaybackInfo {
        val page = DzenClient.getPage(url)
        val metaIdx = page.indexOf("\"videoMetaResponse\"")
        val paramsIdx = if (metaIdx >= 0) page.lastIndexOf("var _params", metaIdx) else -1
        val objectStart = if (paramsIdx >= 0) page.indexOf('{', paramsIdx) else -1
        if (objectStart < 0) throw Exception("Дзен: данные ролика не найдены")

        val root = JSONObject(extractJsonObject(page, objectStart))
        val ssrData = root.optJSONObject("ssrData")
        val meta = ssrData?.optJSONObject("videoMetaResponse")
        val video = meta?.optJSONObject("video") ?: throw Exception("Дзен: публичный поток не доступен")

        val direct = video.optString("id", "")
        if (direct.contains(".m3u8")) return PlaybackInfo(url = direct, mimeType = "application/x-mpegURL")
        if (direct.contains(".mpd")) return PlaybackInfo(url = direct, mimeType = "application/dash+xml")

        val streams = video.optJSONArray("streams")
        if (streams != null) {
            for (i in 0 until streams.length()) {
                val s = streams.optString(i, "")
                if (s.contains(".m3u8")) return PlaybackInfo(url = s, mimeType = "application/x-mpegURL")
                if (s.contains(".mpd")) return PlaybackInfo(url = s, mimeType = "application/dash+xml")
            }
        }
        throw Exception("Дзен: поток не найден")
    }

    private fun extractJsonObject(value: String, start: Int): String {
        var depth = 0
        var isString = false
        var escaped = false
        for (i in start until value.length) {
            val c = value[i]
            if (isString) {
                if (escaped) escaped = false
                else if (c == '\\') escaped = true
                else if (c == '"') isString = false
                continue
            }
            if (c == '"') isString = true
            else if (c == '{') depth++
            else if (c == '}' && --depth == 0) return value.substring(start, i + 1)
        }
        throw Exception("Ошибка разбора JSON")
    }

    private fun resolveOk(url: String): PlaybackInfo {
        val playerData = OkClient.loadPlayerData(url)
        if (playerData.externalUrl != null) {
            return PlaybackInfo(url = playerData.externalUrl)
        }
        if (playerData.mobileUrl != null) {
            return PlaybackInfo(url = playerData.mobileUrl)
        }

        val metadata = playerData.metadata ?: throw Exception("OK: метаданные отсутствуют")
        val hls = metadata.optString("hlsManifestUrl", "")
            .ifEmpty { metadata.optString("ondemandHls", "") }

        if (hls.isNotEmpty()) {
            return PlaybackInfo(url = hls, mimeType = "application/x-mpegURL")
        }

        val videos = metadata.optJSONArray("videos")
        if (videos != null && videos.length() > 0) {
            val firstUrl = videos.optJSONObject(0)?.optString("url", "")
            if (!firstUrl.isNullOrEmpty()) return PlaybackInfo(url = firstUrl)
        }
        throw Exception("OK: видео поток не найден")
    }

    private fun resolvePeerTube(url: String): PlaybackInfo {
        val json = getJson(url, "")
        val files = json.optJSONArray("files")
        if (files != null && files.length() > 0) {
            val fileUrl = files.optJSONObject(0)?.optString("fileUrl", "")
            if (!fileUrl.isNullOrEmpty()) return PlaybackInfo(url = fileUrl)
        }
        val playlists = json.optJSONArray("streamingPlaylists")
        if (playlists != null && playlists.length() > 0) {
            val playlistUrl = playlists.optJSONObject(0)?.optString("playlistUrl", "")
            if (!playlistUrl.isNullOrEmpty()) {
                return PlaybackInfo(url = playlistUrl, mimeType = "application/x-mpegURL")
            }
        }
        return PlaybackInfo(url = url)
    }

    private fun getJson(address: String, referer: String): JSONObject {
        val connection = (URL(address).openConnection() as HttpURLConnection).apply {
            connectTimeout = TIMEOUT_MS
            readTimeout = TIMEOUT_MS
            setRequestProperty("Accept", "application/json,*/*")
            setRequestProperty("User-Agent", "SmartTV App")
            if (referer.isNotEmpty()) setRequestProperty("Referer", referer)
        }
        return try {
            val code = connection.responseCode
            if (code !in 200..299) throw Exception("HTTP $code")
            JSONObject(readText(connection.inputStream))
        } finally {
            connection.disconnect()
        }
    }

    private fun readText(stream: InputStream): String {
        return stream.bufferedReader(StandardCharsets.UTF_8).use { it.readText() }
    }
}

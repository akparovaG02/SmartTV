package com.example.smarttv.data

internal object VkVideoId {
    private val videoIdPattern =
        Regex("(?:^|[/=])video(-?\\d+_\\d+)(?:[/&?#%]|$)")
    private val ownerPattern = Regex("[?&]oid=(-?\\d+)(?:&|$)")
    private val idPattern = Regex("[?&]id=(\\d+)(?:&|$)")

    fun fromUrl(url: String): String {
        videoIdPattern.find(url)?.let { return it.groupValues[1] }

        val ownerId = ownerPattern.find(url)?.groupValues?.get(1)
        val videoId = idPattern.find(url)?.groupValues?.get(1)
        if (ownerId != null && videoId != null) return "${ownerId}_$videoId"

        throw IllegalArgumentException("Не удалось определить ID видео VK")
    }
}

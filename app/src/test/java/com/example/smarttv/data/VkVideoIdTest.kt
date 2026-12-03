package com.example.smarttv.data

import org.junit.Assert.assertEquals
import org.junit.Test

class VkVideoIdTest {
    @Test
    fun extractsIdFromVkVideoUrlWithoutMatchingTheHostName() {
        assertEquals("-123456_78901", VkVideoId.fromUrl("https://vkvideo.ru/video-123456_78901"))
    }

    @Test
    fun extractsIdFromEmbeddedVideoUrl() {
        assertEquals(
            "-123456_78901",
            VkVideoId.fromUrl("https://vk.com/video?z=video-123456_78901%2Fclub123")
        )
    }

    @Test
    fun extractsIdFromLegacyVideoUrlParameters() {
        assertEquals(
            "-123456_78901",
            VkVideoId.fromUrl("https://vk.com/video_ext.php?oid=-123456&id=78901&hash=abc")
        )
    }
}

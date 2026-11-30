package com.example.smarttv.model

data class PlaybackInfo(
    val url: String,
    val mimeType: String? = null,
    val maxWidth: Int = 0,
    val maxHeight: Int = 0,
    val fallbackUrl: String? = null
)

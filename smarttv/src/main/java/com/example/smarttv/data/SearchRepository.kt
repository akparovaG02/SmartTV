package com.example.smarttv.data

import com.example.smarttv.model.PlaybackInfo
import com.example.smarttv.model.VideoItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.withContext

class SearchRepository {

    suspend fun searchVideos(
        query: String,
        platform: String = "Все",
        limitPerPlatform: Int = 15
    ): List<VideoItem> = withContext(Dispatchers.IO) {
        val effectiveQuery = query.ifBlank { "новые видео 2025" }

        val searchTasks = mutableListOf<suspend () -> List<VideoItem>>()

        if (platform == "Все" || platform == "VK Video") {
            searchTasks.add {
                try {
                    VkClient.search(effectiveQuery, limitPerPlatform)
                } catch (_: Exception) {
                    emptyList()
                }
            }
        }

        if (platform == "Все" || platform == "Rutube") {
            searchTasks.add {
                try {
                    RutubeClient.search(effectiveQuery, limitPerPlatform)
                } catch (_: Exception) {
                    emptyList()
                }
            }
        }

        if (platform == "Все" || platform == "Дзен") {
            searchTasks.add {
                try {
                    DzenClient.search(effectiveQuery, limitPerPlatform)
                } catch (_: Exception) {
                    emptyList()
                }
            }
        }

        if (platform == "Все" || platform == "OK") {
            searchTasks.add {
                try {
                    OkClient.search(effectiveQuery, limitPerPlatform)
                } catch (_: Exception) {
                    emptyList()
                }
            }
        }

        if (platform == "Все" || platform == "PeerTube") {
            searchTasks.add {
                try {
                    PeerTubeClient.search(effectiveQuery, limitPerPlatform)
                } catch (_: Exception) {
                    emptyList()
                }
            }
        }

        if (platform == "Все" || platform == "HDRezka") {
            searchTasks.add {
                try {
                    HdRezkaClient.search(effectiveQuery, limitPerPlatform)
                } catch (_: Exception) {
                    emptyList()
                }
            }
        }

        val deferredList = searchTasks.map { task -> async { task() } }
        val results = deferredList.flatMap { it.await() }

        // Interleave videos from different platforms for a balanced feed
        interleaveVideos(results)
    }

    suspend fun resolvePlaybackStream(item: VideoItem): PlaybackInfo = withContext(Dispatchers.IO) {
        StreamResolver.resolve(item)
    }

    private fun interleaveVideos(items: List<VideoItem>): List<VideoItem> {
        val groupedBySource = items.groupBy { it.source }
        val iterators = groupedBySource.values.map { it.iterator() }
        val interleaved = mutableListOf<VideoItem>()

        var addedAny = true
        while (addedAny) {
            addedAny = false
            for (iterator in iterators) {
                if (iterator.hasNext()) {
                    interleaved.add(iterator.next())
                    addedAny = true
                }
            }
        }
        return interleaved
    }
}

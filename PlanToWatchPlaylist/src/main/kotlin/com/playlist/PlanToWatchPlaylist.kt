package com.playlist

import com.lagradost.cloudstream3.*
import com.lagradost.cloudstream3.ui.WatchType
import com.lagradost.cloudstream3.utils.DataStoreHelper
import com.lagradost.cloudstream3.utils.ExtractorLink
import java.net.URLDecoder
import java.net.URLEncoder

class PlanToWatchPlaylist : MainAPI() {
    override var mainUrl = "https://localhost"
    override var name = "Plan to Watch Playlist"
    override val hasMainPage = true
    override var lang = "en"
    override val hasQuickSearch = false
    override val hasDownloadSupport = true
    override val supportedTypes = setOf(TvType.NSFW, TvType.Movie, TvType.TvSeries)

    override val mainPage = mainPageOf(
        "playlists" to "My Playlists",
        "by-provider" to "By Extension"
    )

    override suspend fun getMainPage(page: Int, request: MainPageRequest): HomePageResponse {
        val cards = when (request.data) {
            "by-provider" -> {
                getAllBookmarkedItems()
                    .groupBy { it.apiName }
                    .filterKeys { it.isNotBlank() }
                    .entries
                    .sortedByDescending { it.value.size }
                    .map { (providerName, items) ->
                        val encodedName = URLEncoder.encode(providerName, "UTF-8")
                        newTvSeriesSearchResponse(
                            name = "$providerName (${items.size})",
                            url = "$mainUrl/provider/$encodedName",
                            type = TvType.TvSeries
                        ) {
                            this.posterUrl = items.firstOrNull()?.posterUrl
                        }
                    }
            }
            else -> {
                val planToWatch = getItemsByWatchType(WatchType.PLANTOWATCH)
                val watching = getItemsByWatchType(WatchType.WATCHING)
                val completed = getItemsByWatchType(WatchType.COMPLETED)

                listOf(
                    newTvSeriesSearchResponse(
                        name = "Plan to Watch (${planToWatch.size})",
                        url = "$mainUrl/plan-to-watch",
                        type = TvType.TvSeries
                    ) {
                        this.posterUrl = planToWatch.firstOrNull()?.posterUrl
                    },
                    newTvSeriesSearchResponse(
                        name = "Plan to Watch - Shuffled (${planToWatch.size})",
                        url = "$mainUrl/plan-to-watch-shuffled",
                        type = TvType.TvSeries
                    ) {
                        this.posterUrl = planToWatch.randomOrNull()?.posterUrl
                    },
                    newTvSeriesSearchResponse(
                        name = "Watching (${watching.size})",
                        url = "$mainUrl/watching",
                        type = TvType.TvSeries
                    ) {
                        this.posterUrl = watching.firstOrNull()?.posterUrl
                    },
                    newTvSeriesSearchResponse(
                        name = "Completed (${completed.size})",
                        url = "$mainUrl/completed",
                        type = TvType.TvSeries
                    ) {
                        this.posterUrl = completed.firstOrNull()?.posterUrl
                    }
                )
            }
        }

        return newHomePageResponse(
            list = HomePageList(
                name = request.name,
                list = cards,
                isHorizontalImages = true
            ),
            hasNext = false
        )
    }

    override suspend fun load(url: String): LoadResponse {
        val (playlistTitle, items) = when {
            url.contains("/provider/") -> {
                val encoded = url.substringAfter("/provider/")
                val providerName = URLDecoder.decode(encoded, "UTF-8")
                val providerItems = getAllBookmarkedItems()
                    .filter { it.apiName.equals(providerName, ignoreCase = true) }
                "$providerName Playlist" to providerItems
            }
            url.endsWith("/plan-to-watch-shuffled") ->
                "Plan to Watch (Shuffled)" to getItemsByWatchType(WatchType.PLANTOWATCH).shuffled()
            url.endsWith("/watching") ->
                "Watching Playlist" to getItemsByWatchType(WatchType.WATCHING)
            url.endsWith("/completed") ->
                "Completed Playlist" to getItemsByWatchType(WatchType.COMPLETED)
            else ->
                "Plan to Watch Playlist" to getItemsByWatchType(WatchType.PLANTOWATCH)
        }

        val episodes = items.mapIndexed { index, item ->
            val payload = "${item.apiName}|||${item.url}"
            newEpisode(payload) {
                this.name = item.name
                this.episode = index + 1
                this.posterUrl = item.posterUrl
            }
        }

        return newTvSeriesLoadResponse(
            name = playlistTitle,
            url = url,
            type = TvType.TvSeries,
            episodes = episodes
        ) {
            this.posterUrl = items.firstOrNull()?.posterUrl
            this.plot = "Auto-generated playlist (${items.size} videos) from your Cloudstream bookmarks."
        }
    }

    override suspend fun loadLinks(
        data: String,
        isCasting: Boolean,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit
    ): Boolean {
        val cleanData = data.removePrefix("$mainUrl/").removePrefix(mainUrl)
        val parts = cleanData.split("|||", limit = 2)

        val apiName = if (parts.size == 2) parts[0] else ""
        val videoUrl = if (parts.size == 2) parts[1] else cleanData

        val originalApi = APIHolder.getApiFromNameNull(apiName)
            ?: APIHolder.allProviders.firstOrNull { it.name.equals(apiName, ignoreCase = true) }
            ?: APIHolder.allProviders.firstOrNull {
                it.name != this.name &&
                it.mainUrl.isNotBlank() &&
                videoUrl.startsWith(it.mainUrl, ignoreCase = true)
            }
            ?: return false

        val loaded = try {
            originalApi.load(videoUrl)
        } catch (e: Exception) {
            null
        }

        val targetData = when (loaded) {
            is MovieLoadResponse -> loaded.dataUrl
            is TvSeriesLoadResponse -> loaded.episodes.firstOrNull()?.data ?: videoUrl
            else -> videoUrl
        }

        return originalApi.loadLinks(targetData, isCasting, subtitleCallback, callback)
    }

    private fun getAllBookmarkedItems(): List<DataStoreHelper.BookmarkedData> {
        return DataStoreHelper.getAllWatchStateIds()
            ?.filter { id -> DataStoreHelper.getResultWatchState(id) != WatchType.NONE }
            ?.mapNotNull { id -> DataStoreHelper.getBookmarkedData(id) }
            ?.filter { it.apiName != this.name }
            ?: emptyList()
    }

    private fun getItemsByWatchType(watchType: WatchType): List<DataStoreHelper.BookmarkedData> {
        return DataStoreHelper.getAllWatchStateIds()
            ?.filter { id -> DataStoreHelper.getResultWatchState(id) == watchType }
            ?.mapNotNull { id -> DataStoreHelper.getBookmarkedData(id) }
            ?.filter { it.apiName != this.name }
            ?: emptyList()
    }
}

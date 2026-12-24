package com.playlist

import com.lagradost.cloudstream3.*
import com.lagradost.cloudstream3.ui.WatchType
import com.lagradost.cloudstream3.utils.DataStoreHelper
import com.lagradost.cloudstream3.utils.ExtractorLink

class PlanToWatchPlaylist : MainAPI() {
    override var mainUrl = "https://localhost"
    override var name = "Plan to Watch Playlist"
    override val hasMainPage = true
    override var lang = "en"
    override val hasQuickSearch = false
    override val hasDownloadSupport = true
    override val supportedTypes = setOf(TvType.NSFW, TvType.Movie, TvType.TvSeries)

    override val mainPage = mainPageOf(
        "playlist" to "My Playlists"
    )

    override suspend fun getMainPage(page: Int, request: MainPageRequest): HomePageResponse {
        val items = getPlanToWatchItems()
        val firstPoster = items.firstOrNull()?.posterUrl

        val playlistEntry = newTvSeriesSearchResponse(
            name = "Plan to Watch (${items.size} videos)",
            url = "$mainUrl/plan-to-watch",
            type = TvType.TvSeries
        ) {
            this.posterUrl = firstPoster
        }

        return newHomePageResponse(
            list = HomePageList(
                name = request.name,
                list = listOf(playlistEntry),
                isHorizontalImages = true
            ),
            hasNext = false
        )
    }

    override suspend fun load(url: String): LoadResponse {
        val items = getPlanToWatchItems()

        val episodes = items.mapIndexed { index, item ->
            // Bundle the original provider name and video URL together
            val payload = "${item.apiName}|||${item.url}"
            newEpisode(payload) {
                this.name = item.name
                this.episode = index + 1
                this.posterUrl = item.posterUrl
            }
        }

        return newTvSeriesLoadResponse(
            name = "Plan to Watch Playlist",
            url = url,
            type = TvType.TvSeries,
            episodes = episodes
        ) {
            this.posterUrl = items.firstOrNull()?.posterUrl
            this.plot = "Auto-generated playlist from your Cloudstream Plan to Watch bookmarks."
        }
    }

    override suspend fun loadLinks(
        data: String,
        isCasting: Boolean,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit
    ): Boolean {
        // Strip mainUrl in case Cloudstream's fixUrl() prepended it to the payload
        val cleanData = data.removePrefix("$mainUrl/").removePrefix(mainUrl)
        val parts = cleanData.split("|||", limit = 2)

        val apiName = if (parts.size == 2) parts[0] else ""
        val videoUrl = if (parts.size == 2) parts[1] else cleanData

        // Look up by exact name, case-insensitive name, or matching domain
        val originalApi = APIHolder.getApiFromNameNull(apiName)
            ?: APIHolder.allProviders.firstOrNull { it.name.equals(apiName, ignoreCase = true) }
            ?: APIHolder.allProviders.firstOrNull {
                it.name != this.name &&
                it.mainUrl.isNotBlank() &&
                videoUrl.startsWith(it.mainUrl, ignoreCase = true)
            }
            ?: return false

        // Run the original provider's load() first in case it transforms the URL for loadLinks()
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

    private fun getPlanToWatchItems(): List<DataStoreHelper.BookmarkedData> {
        return DataStoreHelper.getAllWatchStateIds()
            ?.filter { id -> DataStoreHelper.getResultWatchState(id) == WatchType.PLANTOWATCH }
            ?.mapNotNull { id -> DataStoreHelper.getBookmarkedData(id) }
            // Prevent the playlist from accidentally adding itself
            ?.filter { it.apiName != this.name }
            ?: emptyList()
    }
}

apply(plugin = "com.android.library")

ext {
    set("extClass", "com.playlist.PlanToWatchPlugin")
    set("extName", "Plan to Watch Playlist")
    set("extVersionCode", 1)
    set("extVersionName", "1.0")
    set("tvTypes", listOf("NSFW", "Movie", "TvSeries"))
}

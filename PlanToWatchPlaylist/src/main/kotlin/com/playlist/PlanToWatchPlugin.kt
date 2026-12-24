package com.playlist

import android.content.Context
import com.lagradost.cloudstream3.plugins.CloudstreamPlugin
import com.lagradost.cloudstream3.plugins.Plugin

@CloudstreamPlugin
class PlanToWatchPlugin : Plugin() {
    override fun load(context: Context) {
        registerMainAPI(PlanToWatchPlaylist())
    }
}

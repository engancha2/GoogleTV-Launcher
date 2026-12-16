package com.mappscreen.tvlauncher.apps

/** Hints for popular TV apps that don't declare a category, and first-run favorites. */
object KnownApps {
    private val CATEGORIES: Map<String, AppCategory> = buildMap {
        listOf(
            "com.google.android.youtube.tv", "com.google.android.youtube.tvkids",
            "com.netflix.ninja", "com.amazon.amazonvideo.livingroom", "com.amazon.avod",
            "com.disney.disneyplus", "com.wbd.stream", "com.hbo.hbonow", "com.apple.atve.androidtv.appletv",
            "com.google.android.videos", "com.plexapp.android", "org.xbmc.kodi", "org.jellyfin.androidtv",
            "tv.twitch.android.app", "com.crunchyroll.crunchyroid", "com.movistarplus.androidtv",
            "es.rtve.rtveplay", "com.atresmedia.atresplayer", "com.mitele.android", "com.dazn",
            "com.skyshowtime.skyshowtime.google", "com.paramount.android.pplus", "com.filmin.filmin",
            "com.mxtech.videoplayer.television", "org.videolan.vlc", "com.vimeo.android.videoapp",
            "com.pluto.tv", "tv.pluto.android", "com.rakuten.tv",
        ).forEach { put(it, AppCategory.VIDEO) }
        listOf(
            "com.spotify.tv.android", "com.google.android.youtube.tvmusic", "deezer.android.tv",
            "com.amazon.music.tv", "com.apple.android.music", "com.soundcloud.android", "tunein.player",
            "com.aspiro.tidal", "com.pandora.android.atv",
        ).forEach { put(it, AppCategory.MUSIC) }
        listOf(
            "com.google.android.apps.photos", "com.amazon.clouddrive.photos",
        ).forEach { put(it, AppCategory.PHOTOS) }
    }

    private val FAVORITE_PRIORITY = listOf(
        "com.google.android.youtube.tv",
        "com.netflix.ninja",
        "com.amazon.amazonvideo.livingroom",
        "com.amazon.avod",
        "com.disney.disneyplus",
        "com.wbd.stream",
        "com.movistarplus.androidtv",
        "com.spotify.tv.android",
        "com.android.vending",
        "com.google.android.videos",
    )

    fun category(pkg: String): AppCategory? = CATEGORIES[pkg]

    fun seedFavorites(apps: List<AppEntry>, count: Int = 5): List<String> {
        val keys = apps.map { it.key }.toSet()
        val picked = FAVORITE_PRIORITY.filter { it in keys }.toMutableList()
        for (a in apps) {
            if (picked.size >= count) break
            if (a.key !in picked && !a.isSystem) picked += a.key
        }
        for (a in apps) {
            if (picked.size >= count) break
            if (a.key !in picked) picked += a.key
        }
        return picked.take(count)
    }
}

package com.junkfood.seal.util

import java.net.URI

/** Rover · nombre de sitio legible para agrupar la Biblioteca. */
object RoverSiteName {
    const val OTHERS = "Otros"

    private val byKey = listOf(
        "youtube" to "YouTube",
        "bilibili" to "Bilibili", "bili" to "Bilibili",
        "tiktok" to "TikTok", "douyin" to "Douyin",
        "twitter" to "X (Twitter)", "x.com" to "X (Twitter)",
        "facebook" to "Facebook", "fb.watch" to "Facebook",
        "instagram" to "Instagram",
        "reddit" to "Reddit", "twitch" to "Twitch", "vimeo" to "Vimeo",
        "dailymotion" to "Dailymotion", "kuaishou" to "Kuaishou",
        "niconico" to "Niconico", "nicovideo" to "Niconico",
        "soundcloud" to "SoundCloud", "pinterest" to "Pinterest",
        "iwara" to "Iwara", "pornhub" to "Pornhub", "xvideos" to "XVideos",
        "xhamster" to "xHamster", "rule34" to "Rule34", "spankbang" to "SpankBang",
    )

    fun of(extractor: String?, url: String?): String {
        val key = extractor.orEmpty().lowercase()
        if (key.isNotEmpty() && key !in setOf("generic", "rover", "unknown", "html5mediaembed")) {
            byKey.firstOrNull { key.startsWith(it.first) || key.contains(it.first) }?.let { return it.second }
        }
        val host = runCatching { URI(url.orEmpty().trim()).host }.getOrNull()?.lowercase()?.removePrefix("www.")?.removePrefix("m.")
        if (!host.isNullOrEmpty()) {
            byKey.firstOrNull { host.contains(it.first) }?.let { return it.second }
            if (host == "b23.tv") return "Bilibili"
            if (host.all { it.isDigit() || it == '.' }) return OTHERS
            return host.substringBeforeLast('.').substringAfterLast('.').replaceFirstChar { it.uppercase() }
        }
        if (key.isNotEmpty() && key !in setOf("generic", "rover", "unknown")) {
            return extractor!!.substringBefore(':').replaceFirstChar { it.uppercase() }
        }
        return OTHERS
    }
}

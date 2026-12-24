package com.junkfood.seal.util

import androidx.compose.ui.graphics.Color

/** Sitios conocidos por Rover: nombre visible, color de marca, dominios y página de inicio de sesión. */
data class RoverSite(
    val name: String,
    val color: Color,
    val domains: List<String>,
    val loginUrl: String,
)

object RoverSites {

    val known: List<RoverSite> = listOf(
        RoverSite("X / Twitter", Color(0xFF8E9AAF), listOf("x.com", "twitter.com"), "https://x.com/i/flow/login"),
        RoverSite("Instagram", Color(0xFFE1306C), listOf("instagram.com"), "https://www.instagram.com/accounts/login/"),
        RoverSite("Facebook", Color(0xFF1877F2), listOf("facebook.com", "fb.watch"), "https://m.facebook.com/login/"),
        RoverSite("TikTok", Color(0xFF25F4EE), listOf("tiktok.com", "tiktokv.com"), "https://www.tiktok.com/login"),
        RoverSite("YouTube", Color(0xFFFF3B30), listOf("youtube.com", "youtu.be"), "https://accounts.google.com/ServiceLogin?service=youtube&continue=https://m.youtube.com"),
        RoverSite("Bilibili.tv", Color(0xFF00B5E5), listOf("bilibili.tv", "bili.im", "biliintl.com"), "https://www.bilibili.tv/en"),
        RoverSite("Bilibili (China)", Color(0xFF00A1D6), listOf("bilibili.com", "b23.tv"), "https://passport.bilibili.com/login"),
        RoverSite("Reddit", Color(0xFFFF4500), listOf("reddit.com", "redd.it"), "https://www.reddit.com/login/"),
        RoverSite("Pinterest", Color(0xFFE60023), listOf("pinterest.com", "pin.it"), "https://www.pinterest.com/login/"),
        RoverSite("Twitch", Color(0xFF9146FF), listOf("twitch.tv"), "https://www.twitch.tv/login"),
        RoverSite("Vimeo", Color(0xFF1AB7EA), listOf("vimeo.com"), "https://vimeo.com/log_in"),
        RoverSite("Douyin", Color(0xFFFE2C55), listOf("douyin.com", "iesdouyin.com"), "https://www.douyin.com/"),
        RoverSite("SoundCloud", Color(0xFFFF7700), listOf("soundcloud.com"), "https://soundcloud.com/signin"),
    )

    /** Sitios que se muestran en la pantalla «Mis cuentas». */
    val accountSites: List<RoverSite> = known.filter {
        it.name in setOf(
            "X / Twitter", "Instagram", "Facebook", "TikTok", "YouTube",
            "Bilibili.tv", "Bilibili (China)", "Reddit", "Pinterest", "Twitch"
        )
    }

    fun hostOf(url: String?): String? =
        url?.trim()?.let {
            Regex("""^[a-zA-Z]+://([^/:?#]+)""").find(it)?.groupValues?.getOrNull(1)?.lowercase()
        }

    private fun matches(host: String, domain: String) = host == domain || host.endsWith(".$domain")

    fun siteOf(url: String?): RoverSite? {
        val host = hostOf(url) ?: return null
        return known.firstOrNull { site -> site.domains.any { matches(host, it) } }
    }

    /** Nombre legible del sitio del enlace (o el dominio si no es conocido). */
    fun displayName(url: String?): String? =
        siteOf(url)?.name ?: hostOf(url)?.removePrefix("www.")?.removePrefix("m.")

    /** Cookie que solo existe con la sesión iniciada (visitar el sitio no basta para tenerla). */
    private val sessionCookies = mapOf(
        "X / Twitter" to setOf("auth_token"),
        "Instagram" to setOf("sessionid"),
        "Facebook" to setOf("c_user"),
        "TikTok" to setOf("sessionid", "sessionid_ss"),
        "YouTube" to setOf("SAPISID", "__Secure-3PAPISID", "LOGIN_INFO"),
        "Bilibili (China)" to setOf("SESSDATA"),
        "Reddit" to setOf("reddit_session"),
        "Twitch" to setOf("auth-token"),
    )

    /** [cookies]: pares dominio → nombre. */
    fun isConnected(site: RoverSite, cookies: Collection<Pair<String, String>>): Boolean {
        val names = sessionCookies[site.name]
        return cookies.any { (raw, name) ->
            val d = raw.trimStart('.').lowercase()
            site.domains.any { matches(d, it) } && (names == null || name in names)
        }
    }

    private val loginHints = listOf(
        "sign in", "log in", "login", "logged-in", "cookies", "authentication",
        "private video", "age-restricted", "age restricted", "confirm your age",
        "nsfw", "sensitive", "not a bot", "members-only", "requires authentication",
    )

    /** En X/Instagram/Facebook «unavailable» suele significar «inicia sesión». */
    private val strictLoginSites = setOf("X / Twitter", "Instagram", "Facebook")

    /** ¿El error parece de sesión/permiso? Entonces Rover ofrece conectar la cuenta. */
    fun looksLikeLoginError(report: String?, url: String?): Boolean {
        val site = siteOf(url) ?: return false
        if (site !in accountSites) return false
        val text = RoverErrors.core(report).lowercase()
        if ("challenge" in text || "javascript runtime" in text) return false
        return loginHints.any { it in text } ||
            (site.name in strictLoginSites && "unavailable" in text)
    }
}

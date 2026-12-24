package com.junkfood.seal

import com.junkfood.seal.util.RoverErrors
import com.junkfood.seal.util.RoverErrors.Kind
import com.junkfood.seal.util.RoverSites
import com.junkfood.seal.util.matchAllUrls
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RoverErrorsTest {
    private val debug = "[debug] Command-line config: ['--cookies', '/data/cache/cookies.txt', '--ffmpeg-location', 'x']\n" +
        "WARNING: [TikTok] The extractor is attempting impersonation, but no impersonate target is available.\n"
    private val tiktok = "https://vt.tiktok.com/ZSGsEvM5c/"

    private fun check(kind: Kind, error: String, url: String = "https://example.com/v") =
        assertEquals(error, kind, RoverErrors.classify(debug + error, url))

    @Test
    fun classifiesRealReports() {
        check(Kind.BLOCKED, "ERROR: [TikTok] 7720846746313608449: Unable to download webpage: HTTP Error 403: Forbidden (caused by <HTTPError 403: Forbidden>)", tiktok)
        check(Kind.BLOCKED, "ERROR: [TikTok] 77: Video not available, status code 10231; please report this issue", tiktok)
        check(Kind.PHOTOS, "ERROR: [TikTok] 77: Unable to download webpage: HTTP Error 403: Forbidden\nRover: fotos", tiktok)
        check(Kind.UNSUPPORTED, "ERROR: Unsupported URL: https://m.bilibili.com/")
        check(Kind.LOGIN, "ERROR: [youtube] abc: Sign in to confirm you're not a bot. Use --cookies-from-browser or --cookies for the authentication.", "https://youtu.be/abc")
        check(Kind.LOGIN, "ERROR: [twitter] 1: NSFW tweet requires authentication. Use --cookies", "https://x.com/a/status/1")
        check(Kind.NETWORK, "ERROR: [generic] Unable to download webpage: <urllib3.connection.HTTPSConnection object>: Failed to resolve 'a.com' ([Errno 7] No address associated with hostname)")
        check(Kind.NETWORK, "ERROR: unable to download video data: HTTP Error 503: Service Unavailable")
        check(Kind.UNAVAILABLE, "ERROR: [youtube] abc: Video unavailable. This video has been removed by the uploader", "https://youtu.be/abc")
        check(Kind.UNAVAILABLE, "ERROR: [generic] Unable to download webpage: HTTP Error 404: Not Found")
        check(Kind.GEO, "ERROR: [youtube] abc: The uploader has not made this video available in your country", "https://youtu.be/abc")
        check(Kind.STORAGE, "ERROR: unable to write data: [Errno 28] No space left on device")
        check(Kind.FORMAT, "ERROR: [youtube] abc: Requested format is not available. Use --list-formats", "https://youtu.be/abc")
        check(Kind.UNKNOWN, "ERROR: algo raro")
    }

    @Test
    fun idsWithDigitsAreNotHttpCodes() =
        check(Kind.UNKNOWN, "ERROR: [TikTok] 7640349516429984615: algo raro", tiktok)

    @Test
    fun timeoutMessageIsNetwork() {
        assertEquals(Kind.NETWORK, RoverErrors.classify("El sitio no respondió en 75 segundos y Rover canceló la búsqueda.", tiktok))
        assertEquals(Kind.NETWORK, RoverErrors.classify("The site did not respond in 75 seconds and Rover cancelled.", tiktok))
    }

    @Test
    fun cookiesOptionIsNotALoginError() =
        assertFalse(RoverSites.looksLikeLoginError(debug + "ERROR: [TikTok] 1: HTTP Error 403: Forbidden", tiktok))

    @Test
    fun visitingASiteIsNotBeingConnected() {
        val site = RoverSites.known.first { it.name == "TikTok" }
        assertFalse(RoverSites.isConnected(site, listOf(".tiktok.com" to "ttwid")))
        assertTrue(RoverSites.isConnected(site, listOf(".tiktok.com" to "sessionid")))
    }

    @Test
    fun findsEveryLink() = assertEquals(
        listOf("https://youtu.be/a?si=1", "https://x.com/b/status/2"),
        matchAllUrls("mira https://youtu.be/a?si=1 y\nhttps://x.com/b/status/2, https://youtu.be/a?si=1")
    )
}

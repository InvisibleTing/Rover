package com.junkfood.seal.util

import android.annotation.SuppressLint
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.View
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import com.junkfood.seal.App
import org.json.JSONObject
import org.json.JSONTokener
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Rover · abre el video de TikTok en un navegador oculto (el WebView de Android).
 * Es un navegador de verdad: ejecuta la página completa y pasa las comprobaciones automáticas
 * de TikTok igual que Chrome. Si TikTok pide resolver un puzle, no se intenta y se devuelve null.
 */
object RoverWebTikTok {

    class Found(val item: JSONObject, val cookies: String, val userAgent: String)

    private const val TAG = "RoverWebTikTok"
    private const val MOBILE_MS = 14_000L
    private const val TOTAL_MS = 26_000L
    private const val DESKTOP_UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

    /** Devuelve el video cuando la página ya lo tiene; si no, texto vacío. */
    private const val PROBE = """(function(){try{
var e=document.getElementById('__UNIVERSAL_DATA_FOR_REHYDRATION__');
var s=(e?JSON.parse(e.textContent):{}).__DEFAULT_SCOPE__||{};
for(var k in s){var i=s[k]&&s[k].itemInfo&&s[k].itemInfo.itemStruct;
if(i&&(i.imagePost||(i.video&&(i.video.playAddr||i.video.bitrateInfo))))
return JSON.stringify({video:i.video,author:i.author,desc:i.desc,createTime:i.createTime,imagePost:i.imagePost?{}:undefined});}
var v=document.querySelector('video');var u=v&&(v.currentSrc||v.src);
if(u&&u.indexOf('http')===0){var d=document.querySelector('meta[property="og:description"]');
return JSON.stringify({video:{playAddr:u,width:v.videoWidth||0,height:v.videoHeight||0,duration:Math.round(v.duration||0)},desc:d?d.content:document.title});}
}catch(x){}return '';})()"""

    /** Bloquea hasta tener respuesta: no llamar desde el hilo principal. */
    @SuppressLint("SetJavaScriptEnabled")
    fun fetch(id: String): Found? {
        check(Looper.myLooper() != Looper.getMainLooper())
        val main = Handler(Looper.getMainLooper())
        val latch = CountDownLatch(1)
        val url = "https://www.tiktok.com/@_/video/$id"
        var found: Found? = null
        var web: WebView? = null
        var finished = false

        fun finish() {
            if (finished) return
            finished = true
            main.removeCallbacksAndMessages(null)
            val old = web
            web = null
            // Fuera de su propia respuesta: destruirlo desde ahí puede cerrar la app
            main.post { runCatching { old?.stopLoading(); old?.destroy() } }
            latch.countDown()
        }

        main.post {
            runCatching {
                val view = WebView(App.context.applicationContext)
                web = view
                view.settings.apply {
                    javaScriptEnabled = true
                    domStorageEnabled = true
                    mediaPlaybackRequiresUserGesture = true
                    loadsImagesAutomatically = false
                    // Mismo Chrome del teléfono, sin la marca de «navegador incrustado»
                    userAgentString = userAgentString.replace("; wv", "").replace("Version/4.0 ", "")
                }
                view.webViewClient = object : WebViewClient() {
                    // La página intenta abrir la app de TikTok (snssdk://): ignorarlo
                    override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?) =
                        request?.url?.scheme?.startsWith("http") != true
                }
                view.layout(0, 0, 1080, 1920)
                view.visibility = View.VISIBLE
                view.loadUrl(url)

                val started = System.currentTimeMillis()
                var desktop = false
                val poll = object : Runnable {
                    override fun run() {
                        val w = web ?: return
                        w.evaluateJavascript(PROBE) { raw ->
                            if (finished) return@evaluateJavascript
                            val text = runCatching { JSONTokener(raw).nextValue() as? String }.getOrNull()
                            if (!text.isNullOrEmpty()) {
                                found = runCatching {
                                    Found(
                                        JSONObject(text),
                                        CookieManager.getInstance().getCookie(url).orEmpty(),
                                        w.settings.userAgentString
                                    )
                                }.getOrNull()
                                finish()
                                return@evaluateJavascript
                            }
                            val spent = System.currentTimeMillis() - started
                            if (!desktop && spent > MOBILE_MS) {
                                desktop = true
                                w.settings.userAgentString = DESKTOP_UA
                                w.loadUrl(url)
                            }
                            main.postDelayed(this, 600)
                        }
                    }
                }
                main.postDelayed(poll, 1200)
                main.postDelayed({ finish() }, TOTAL_MS)
            }.onFailure {
                Log.w(TAG, "WebView", it)
                finish()
            }
        }
        if (!latch.await(TOTAL_MS + 4000, TimeUnit.MILLISECONDS)) main.post { finish() }
        return found
    }
}

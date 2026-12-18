package com.junkfood.seal.bubble

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import com.junkfood.seal.QuickDownloadActivity
import com.junkfood.seal.R
import com.junkfood.seal.util.PreferenceUtil.getString
import com.junkfood.seal.util.PreferenceUtil.updateString
import com.junkfood.seal.util.matchUrlFromString

const val EXTRA_FORCE_DIALOG = "io.github.invisibleting.rover.FORCE_DIALOG"
private const val LAST_BUBBLE_URL = "rover_bubble_last_url"

/**
 * Actividad invisible que abre la burbuja. Android solo deja leer el portapapeles a la app
 * que tiene el foco, por eso se lee aquí (al recibir el foco) y no desde el servicio.
 */
class BubbleLauncherActivity : ComponentActivity() {

    private var handled = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        @Suppress("DEPRECATION")
        overridePendingTransition(0, 0)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (!hasFocus || handled) return
        handled = true

        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val text = runCatching {
            clipboard.primaryClip?.getItemAt(0)?.coerceToText(this)?.toString()
        }.getOrNull().orEmpty()
        val url = matchUrlFromString(text)

        val lastUrl = LAST_BUBBLE_URL.getString("")
        if (url.isNotEmpty() && url == lastUrl) {
            // El portapapeles todavía tiene el enlace del video anterior
            Toast.makeText(
                this,
                if (RoverAccessibilityService.instance != null) R.string.rover_bubble_same_link_auto
                else R.string.rover_bubble_same_link,
                Toast.LENGTH_LONG
            ).show()
        } else if (url.isNotEmpty()) {
            LAST_BUBBLE_URL.updateString(url)
            startActivity(
                Intent(this, QuickDownloadActivity::class.java)
                    .setAction(Intent.ACTION_SEND)
                    .setType("text/plain")
                    .putExtra(Intent.EXTRA_TEXT, url)
                    .putExtra(EXTRA_FORCE_DIALOG, true)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        } else {
            Toast.makeText(this, R.string.rover_bubble_no_link, Toast.LENGTH_LONG).show()
        }
        finish()
        @Suppress("DEPRECATION")
        overridePendingTransition(0, 0)
    }
}

package com.junkfood.seal.bubble

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.Intent
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

/**
 * Rover · detección automática.
 * Al tocar la burbuja, pulsa «Compartir» y luego «Copiar enlace» en la app que estás viendo
 * (TikTok, YouTube, Instagram, X, Facebook…). No lee ni guarda nada más de la pantalla.
 */
class RoverAccessibilityService : AccessibilityService() {

    companion object {
        @Volatile
        var instance: RoverAccessibilityService? = null
            private set

        fun isEnabled(context: Context): Boolean {
            val enabled = Settings.Secure.getString(
                context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            ) ?: return false
            return enabled.contains(context.packageName, ignoreCase = true) &&
                enabled.contains("RoverAccessibilityService", ignoreCase = true)
        }

        fun settingsIntent(): Intent =
            Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        private val SHARE_WORDS = listOf(
            "compartir", "share", "compartilhar", "partager", "teilen", "condividi",
            "分享", "共有", "공유", "поделиться"
        )

        /** Menú de navegadores (Chrome, Samsung Internet, Edge, Brave, Firefox…). */
        private val MENU_WORDS = listOf(
            "más opciones", "more options", "personalizar y controlar", "customize and control",
            "menú principal", "main menu", "menú", "menu", "opciones", "options"
        )

        /** En orden de preferencia: lo más específico primero. */
        private val COPY_WORDS = listOf(
            "copiar enlace", "copy link", "copiar link", "copiar vínculo", "copiar vinculo",
            "copiar url", "copy url", "copier le lien", "link kopieren", "copia link",
            "复制链接", "リンクをコピー", "링크 복사", "копировать ссылку",
            "copiar", "copy"
        )
    }

    private val handler = Handler(Looper.getMainLooper())
    private var busy = false

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onUnbind(intent: Intent?): Boolean {
        instance = null
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        instance = null
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() = Unit

    private fun appRoots(): List<AccessibilityNodeInfo> {
        val fromWindows = runCatching {
            windows.mapNotNull { it.root }
        }.getOrDefault(emptyList())
        val roots = fromWindows.ifEmpty { listOfNotNull(rootInActiveWindow) }
        return roots.filter { it.packageName?.toString() != packageName }
    }

    private fun label(node: AccessibilityNodeInfo): String =
        (node.contentDescription ?: node.text)?.toString()?.trim()?.lowercase().orEmpty()

    private fun isOnScreen(node: AccessibilityNodeInfo): Boolean {
        if (!node.isVisibleToUser) return false
        val r = Rect()
        node.getBoundsInScreen(r)
        return r.width() > 0 && r.height() > 0
    }

    private fun find(
        roots: List<AccessibilityNodeInfo>,
        words: List<String>,
        startsWith: Boolean,
    ): AccessibilityNodeInfo? {
        for (word in words) {
            for (root in roots) {
                val queue = ArrayDeque<AccessibilityNodeInfo>()
                queue.add(root)
                var visited = 0
                while (queue.isNotEmpty() && visited < 3000) {
                    val node = queue.removeFirst()
                    visited++
                    val text = label(node)
                    if (text.isNotEmpty() && text.length <= 48 && isOnScreen(node)) {
                        val hit = if (startsWith) text.startsWith(word) else
                            (text == word || (word.contains(' ') && text.contains(word)) || text.startsWith("$word "))
                        if (hit) return node
                    }
                    for (i in 0 until node.childCount) node.getChild(i)?.let { queue.add(it) }
                }
            }
        }
        return null
    }

    private fun click(node: AccessibilityNodeInfo): Boolean {
        var target: AccessibilityNodeInfo? = node
        while (target != null && !target.isClickable) target = target.parent
        return (target ?: node).performAction(AccessibilityNodeInfo.ACTION_CLICK)
    }

    private data class Step(val words: List<String>, val startsWith: Boolean)

    private val appPlan = listOf(Step(SHARE_WORDS, true), Step(COPY_WORDS, false))
    private val browserPlan =
        listOf(Step(MENU_WORDS, true), Step(SHARE_WORDS, true), Step(COPY_WORDS, false))

    /**
     * En apps: Compartir → Copiar enlace. En navegadores: Menú → Compartir → Copiar.
     * Llama a [onDone] con true si llegó a pulsar «Copiar».
     */
    fun captureLink(onDone: (Boolean) -> Unit) {
        if (busy) return
        val roots = appRoots()
        val plan = when {
            find(roots, SHARE_WORDS, startsWith = true) != null -> appPlan
            find(roots, MENU_WORDS, startsWith = true) != null -> browserPlan
            else -> null
        }
        if (plan == null) {
            onDone(false)
            return
        }
        busy = true
        runStep(plan, 0, System.currentTimeMillis(), opened = 0, onDone = onDone)
    }

    private fun runStep(
        plan: List<Step>,
        index: Int,
        start: Long,
        opened: Int,
        onDone: (Boolean) -> Unit,
    ) {
        val step = plan[index]
        val node = find(appRoots(), step.words, step.startsWith)
        if (node != null && click(node)) {
            if (index == plan.lastIndex) {
                handler.postDelayed({
                    busy = false
                    onDone(true)
                }, 500)
            } else {
                handler.postDelayed({
                    runStep(plan, index + 1, System.currentTimeMillis(), opened + 1, onDone)
                }, 300)
            }
            return
        }
        if (System.currentTimeMillis() - start < 3000) {
            handler.postDelayed({ runStep(plan, index, start, opened, onDone) }, 250)
        } else {
            repeat(opened) { performGlobalAction(GLOBAL_ACTION_BACK) }
            busy = false
            onDone(false)
        }
    }
}

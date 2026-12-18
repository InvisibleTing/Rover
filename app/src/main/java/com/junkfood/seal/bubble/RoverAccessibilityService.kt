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
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Rover · detección automática.
 * Al tocar la burbuja, pulsa «Compartir» y luego «Copiar enlace» en la app que estás viendo.
 * Si falla, guarda un diagnóstico (solo nombres de botones visibles) para poder corregirlo.
 */
class RoverAccessibilityService : AccessibilityService() {

    enum class Result { COPIED, NO_SHARE, NO_COPY, BUSY }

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

        fun diagnosticFile(context: Context) = File(context.filesDir, "rover_bubble_diagnostico.txt")

        private val SHARE_WORDS = listOf(
            "compartir", "share", "compartilhar", "partager", "teilen", "condividi",
            "分享", "共有", "공유", "поделиться", "enviar a", "send to"
        )
        private val SHARE_IDS = listOf("share", "forward")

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
        private val COPY_IDS = listOf("copy_link", "copylink", "copy")
    }

    private val handler = Handler(Looper.getMainLooper())

    @Volatile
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
        val fromWindows = runCatching { windows.mapNotNull { it.root } }.getOrDefault(emptyList())
        val roots = (fromWindows + listOfNotNull(rootInActiveWindow)).distinct()
        return roots.filter { it.packageName?.toString() != packageName }
    }

    private fun labels(node: AccessibilityNodeInfo): List<String> = listOfNotNull(
        node.contentDescription?.toString(),
        node.text?.toString(),
    ).map { it.trim().lowercase() }.filter { it.isNotEmpty() && it.length <= 64 }

    private fun viewId(node: AccessibilityNodeInfo): String =
        node.viewIdResourceName?.substringAfter(":id/")?.lowercase().orEmpty()

    private fun isOnScreen(node: AccessibilityNodeInfo): Boolean {
        if (!node.isVisibleToUser) return false
        val r = Rect()
        node.getBoundsInScreen(r)
        return r.width() > 0 && r.height() > 0
    }

    private fun walk(roots: List<AccessibilityNodeInfo>, visit: (AccessibilityNodeInfo) -> Unit) {
        for (root in roots) {
            val queue = ArrayDeque<AccessibilityNodeInfo>()
            queue.add(root)
            var visited = 0
            while (queue.isNotEmpty() && visited < 4000) {
                val node = queue.removeFirst()
                visited++
                visit(node)
                for (i in 0 until node.childCount) node.getChild(i)?.let { queue.add(it) }
            }
        }
    }

    private fun matchesWord(text: String, word: String, loose: Boolean): Boolean = when {
        text == word -> true
        loose -> text.startsWith(word) ||
            Regex("""(^|[\s,.:;(])${Regex.escape(word)}($|[\s,.:;)])""").containsMatchIn(text)
        word.contains(' ') -> text.contains(word)
        else -> text.startsWith("$word ")
    }

    /** Busca por texto/descripción (en orden de palabras) y, si no, por el id de la vista. */
    private fun find(
        roots: List<AccessibilityNodeInfo>,
        words: List<String>,
        ids: List<String>,
        loose: Boolean,
    ): AccessibilityNodeInfo? {
        for (word in words) {
            var hit: AccessibilityNodeInfo? = null
            walk(roots) { node ->
                if (hit == null && isOnScreen(node) &&
                    labels(node).any { matchesWord(it, word, loose) }
                ) hit = node
            }
            hit?.let { return it }
        }
        if (ids.isNotEmpty()) {
            var hit: AccessibilityNodeInfo? = null
            walk(roots) { node ->
                if (hit == null && isOnScreen(node)) {
                    val id = viewId(node)
                    if (id.isNotEmpty() && ids.any { id.contains(it) }) hit = node
                }
            }
            hit?.let { return it }
        }
        return null
    }

    private fun click(node: AccessibilityNodeInfo): Boolean {
        var target: AccessibilityNodeInfo? = node
        while (target != null && !target.isClickable) target = target.parent
        return (target ?: node).performAction(AccessibilityNodeInfo.ACTION_CLICK)
    }

    private class Step(val words: List<String>, val ids: List<String>, val loose: Boolean)

    private val shareStep = Step(SHARE_WORDS, SHARE_IDS, true)
    private val copyStep = Step(COPY_WORDS, COPY_IDS, false)
    private val appPlan = listOf(shareStep, copyStep)
    private val browserPlan = listOf(Step(MENU_WORDS, emptyList(), true), shareStep, copyStep)

    /** En apps: Compartir → Copiar enlace. En navegadores: Menú → Compartir → Copiar. */
    fun captureLink(onDone: (Result) -> Unit) {
        if (busy) {
            onDone(Result.BUSY)
            return
        }
        val roots = appRoots()
        val plan = when {
            find(roots, SHARE_WORDS, SHARE_IDS, loose = true) != null -> appPlan
            find(roots, MENU_WORDS, emptyList(), loose = true) != null -> browserPlan
            else -> null
        }
        if (plan == null) {
            saveDiagnostic("No encontré el botón Compartir", roots)
            onDone(Result.NO_SHARE)
            return
        }
        busy = true
        handler.postDelayed({ busy = false }, 6000) // seguro por si algo se traba
        runStep(plan, 0, System.currentTimeMillis(), opened = 0, onDone = onDone)
    }

    private fun runStep(
        plan: List<Step>,
        index: Int,
        start: Long,
        opened: Int,
        onDone: (Result) -> Unit,
    ) {
        val step = plan[index]
        val roots = appRoots()
        val node = runCatching { find(roots, step.words, step.ids, step.loose) }.getOrNull()
        if (node != null && click(node)) {
            if (index == plan.lastIndex) {
                handler.postDelayed({
                    busy = false
                    onDone(Result.COPIED)
                }, 550)
            } else {
                handler.postDelayed({
                    runStep(plan, index + 1, System.currentTimeMillis(), opened + 1, onDone)
                }, 350)
            }
            return
        }
        if (System.currentTimeMillis() - start < 3000) {
            handler.postDelayed({ runStep(plan, index, start, opened, onDone) }, 250)
        } else {
            val noCopy = step === copyStep
            saveDiagnostic(
                if (noCopy) "Abrí Compartir pero no encontré Copiar enlace"
                else "No encontré el paso ${index + 1} del menú", roots
            )
            repeat(opened) { performGlobalAction(GLOBAL_ACTION_BACK) }
            busy = false
            onDone(if (noCopy) Result.NO_COPY else Result.NO_SHARE)
        }
    }

    /** Guarda qué botones había en pantalla (solo etiquetas cortas e ids de botones). */
    private fun saveDiagnostic(reason: String, roots: List<AccessibilityNodeInfo>) {
        runCatching {
            val sb = StringBuilder()
            val pkgs = roots.mapNotNull { it.packageName?.toString() }.distinct()
            sb.appendLine("Rover · diagnóstico de la burbuja")
            sb.appendLine(SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date()))
            sb.appendLine("Motivo: $reason")
            sb.appendLine("Apps en pantalla: ${pkgs.joinToString()}")
            sb.appendLine("Botones visibles (descripción | texto | id):")
            var count = 0
            walk(roots) { node ->
                if (count >= 120 || !isOnScreen(node)) return@walk
                val clickable = node.isClickable || node.parent?.isClickable == true
                if (!clickable) return@walk
                val d = node.contentDescription?.toString()?.take(50).orEmpty()
                val t = node.text?.toString()?.take(30).orEmpty()
                val id = viewId(node)
                if (d.isEmpty() && t.isEmpty() && id.isEmpty()) return@walk
                sb.appendLine("· $d | $t | $id")
                count++
            }
            diagnosticFile(this).writeText(sb.toString())
        }
    }
}

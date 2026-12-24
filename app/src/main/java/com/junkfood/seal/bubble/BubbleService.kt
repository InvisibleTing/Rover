package com.junkfood.seal.bubble

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.widget.ImageView
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.junkfood.seal.MainActivity
import com.junkfood.seal.R
import com.junkfood.seal.util.PreferenceUtil.getBoolean
import com.junkfood.seal.util.PreferenceUtil.getInt
import com.junkfood.seal.util.PreferenceUtil.updateBoolean
import com.junkfood.seal.util.PreferenceUtil.updateInt
import kotlin.math.abs

const val FLOATING_BUBBLE = "rover_floating_bubble"
private const val BUBBLE_X = "rover_bubble_x"
private const val BUBBLE_Y = "rover_bubble_y"
private const val CHANNEL_ID = "rover_bubble"
private const val NOTIFICATION_ID = 0x0B0B

/**
 * Rover · burbuja flotante.
 * Toque: abre la hoja de descarga con el enlace copiado. Arrastre: se mueve y se pega al borde.
 * Mantener presionado: se oculta.
 */
class BubbleService : Service() {

    companion object {
        const val ACTION_STOP = "io.github.invisibleting.rover.BUBBLE_STOP"

        fun canDrawOverlays(context: Context): Boolean =
            Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Settings.canDrawOverlays(context)

        fun overlayPermissionIntent(context: Context): Intent =
            Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:${context.packageName}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        fun start(context: Context) {
            if (!canDrawOverlays(context)) return
            runCatching {
                ContextCompat.startForegroundService(
                    context, Intent(context, BubbleService::class.java)
                )
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, BubbleService::class.java))
        }

        /** Arranca la burbuja si el usuario la dejó activada. */
        fun restoreIfEnabled(context: Context) {
            if (FLOATING_BUBBLE.getBoolean(false) && canDrawOverlays(context)) start(context)
        }
    }

    private var windowManager: WindowManager? = null
    private var bubble: View? = null
    private lateinit var params: WindowManager.LayoutParams
    private val handler = Handler(Looper.getMainLooper())

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        startAsForeground()
        if (!canDrawOverlays(this)) {
            stopSelf()
            return
        }
        addBubble()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            FLOATING_BUBBLE.updateBoolean(false)
            stopSelf()
            return START_NOT_STICKY
        }
        return START_STICKY
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        bubble?.let { runCatching { windowManager?.removeView(it) } }
        bubble = null
        super.onDestroy()
    }

    private fun startAsForeground() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            nm.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    getString(R.string.rover_bubble_title),
                    NotificationManager.IMPORTANCE_MIN
                )
            )
        }
        val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        val stopIntent = PendingIntent.getService(
            this, 1, Intent(this, BubbleService::class.java).setAction(ACTION_STOP), flags
        )
        val openIntent = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), flags
        )
        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_seal)
            .setContentTitle(getString(R.string.rover_bubble_title))
            .setContentText(getString(R.string.rover_bubble_notification))
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setContentIntent(openIntent)
            .addAction(0, getString(R.string.rover_bubble_hide), stopIntent)
            .build()
        ServiceCompat.startForeground(
            this,
            NOTIFICATION_ID,
            notification,
            if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        )
    }

    private fun screenWidth() = resources.displayMetrics.widthPixels
    private fun screenHeight() = resources.displayMetrics.heightPixels

    /** Al girar el teléfono, la burbuja podía quedar fuera de la pantalla. */
    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        val view = bubble ?: return
        val size = dp(56)
        params.y = params.y.coerceIn(0, (screenHeight() - size).coerceAtLeast(0))
        params.x = if (params.x > size) screenWidth() - size else 0
        runCatching { windowManager?.updateViewLayout(view, params) }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    @SuppressLint("ClickableViewAccessibility")
    private fun addBubble() {
        val wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        windowManager = wm
        val size = dp(56)
        val screenW = resources.displayMetrics.widthPixels
        val screenH = resources.displayMetrics.heightPixels

        val view = ImageView(this).apply {
            setImageResource(R.mipmap.ic_launcher_round)
            scaleType = ImageView.ScaleType.FIT_CENTER
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(0xFF0A0824.toInt())
            }
            elevation = dp(8).toFloat()
            alpha = 0.95f
            contentDescription = getString(R.string.rover_bubble_title)
        }

        @Suppress("DEPRECATION")
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        else WindowManager.LayoutParams.TYPE_PHONE

        params = WindowManager.LayoutParams(
            size, size, type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = BUBBLE_X.getInt(screenW - size).coerceIn(0, (screenW - size).coerceAtLeast(0))
            y = BUBBLE_Y.getInt(screenH / 3).coerceIn(0, (screenH - size).coerceAtLeast(0))
        }

        val slop = ViewConfiguration.get(this).scaledTouchSlop
        view.setOnTouchListener(object : View.OnTouchListener {
            var startX = 0
            var startY = 0
            var touchX = 0f
            var touchY = 0f
            var moved = false
            var longPressed = false
            val longPress = Runnable {
                longPressed = true
                view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                hideByUser()
            }

            override fun onTouch(v: View, e: MotionEvent): Boolean {
                when (e.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        startX = params.x
                        startY = params.y
                        touchX = e.rawX
                        touchY = e.rawY
                        moved = false
                        longPressed = false
                        v.animate().scaleX(0.88f).scaleY(0.88f).setDuration(90).start()
                        handler.postDelayed(longPress, 700)
                    }

                    MotionEvent.ACTION_MOVE -> {
                        val dx = e.rawX - touchX
                        val dy = e.rawY - touchY
                        if (!moved && (abs(dx) > slop || abs(dy) > slop)) {
                            moved = true
                            handler.removeCallbacks(longPress)
                        }
                        if (moved && bubble != null) {
                            params.x = startX + dx.toInt()
                            params.y = (startY + dy.toInt()).coerceIn(0, (screenHeight() - size).coerceAtLeast(0))
                            runCatching { wm.updateViewLayout(v, params) }
                        }
                    }

                    MotionEvent.ACTION_UP -> {
                        handler.removeCallbacks(longPress)
                        v.animate().scaleX(1f).scaleY(1f).setDuration(90).start()
                        if (longPressed) return true
                        if (moved) snapToEdge(v, size, screenWidth())
                        else {
                            v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                            openDownloadSheet()
                        }
                    }

                    MotionEvent.ACTION_CANCEL -> {
                        handler.removeCallbacks(longPress)
                        v.animate().scaleX(1f).scaleY(1f).setDuration(90).start()
                    }
                }
                return true
            }
        })

        runCatching { wm.addView(view, params) }
            .onSuccess { bubble = view }
            .onFailure { stopSelf() }
    }

    private fun snapToEdge(v: View, size: Int, screenW: Int) {
        val target = if (params.x + size / 2 < screenW / 2) 0 else screenW - size
        ValueAnimator.ofInt(params.x, target).apply {
            duration = 180
            addUpdateListener {
                if (bubble == null) return@addUpdateListener
                params.x = it.animatedValue as Int
                runCatching { windowManager?.updateViewLayout(v, params) }
            }
            start()
        }
        BUBBLE_X.updateInt(target)
        BUBBLE_Y.updateInt(params.y)
    }

    private fun openDownloadSheet() {
        val a11y = RoverAccessibilityService.instance
        if (a11y == null) {
            launchSheet()
            return
        }
        bubble?.alpha = 0.45f
        a11y.captureLink { result ->
            bubble?.alpha = 0.95f
            when (result) {
                RoverAccessibilityService.Result.NO_SHARE -> Toast.makeText(
                    this, R.string.rover_a11y_fail_share, Toast.LENGTH_LONG
                ).show()

                RoverAccessibilityService.Result.NO_COPY -> Toast.makeText(
                    this, R.string.rover_a11y_fail_copy, Toast.LENGTH_LONG
                ).show()

                else -> Unit
            }
            if (result != RoverAccessibilityService.Result.BUSY) launchSheet()
        }
    }

    private fun launchSheet() {
        runCatching {
            startActivity(
                Intent(this, BubbleLauncherActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
            )
        }
    }

    private fun hideByUser() {
        FLOATING_BUBBLE.updateBoolean(false)
        Toast.makeText(this, R.string.rover_bubble_hidden, Toast.LENGTH_LONG).show()
        stopSelf()
    }
}

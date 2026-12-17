package com.baryal.invention.perf

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Typeface
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.animation.OvershootInterpolator
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import com.baryal.invention.R
import com.baryal.invention.core.Notifications
import com.baryal.invention.core.Perms
import com.baryal.invention.core.Prefs
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.text.DateFormat
import java.util.Date

/**
 * iPhone-style Dynamic Island: a black pill around the front camera that springs open
 * for charging, low battery and the time when you tap it.
 */
class IslandService : Service() {

    companion object {
        private val _running = MutableStateFlow(false)
        val running: StateFlow<Boolean> = _running
        const val ACTION_PREVIEW = "com.baryal.invention.ISLAND_PREVIEW"
        const val ACTION_UPDATE = "com.baryal.invention.ISLAND_UPDATE"

        fun start(context: Context, action: String? = null) {
            val i = Intent(context, IslandService::class.java)
            if (action != null) i.action = action
            ContextCompat.startForegroundService(context, i)
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, IslandService::class.java))
        }
    }

    private var wm: WindowManager? = null
    private var island: IslandView? = null
    private var lp: WindowManager.LayoutParams? = null
    private var lowShown = false

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            val v = island ?: return
            when (i.action) {
                Intent.ACTION_POWER_CONNECTED -> if (Prefs.islandCharge.value) v.show(IslandView.Mode.CHARGING, batteryLevel())
                Intent.ACTION_POWER_DISCONNECTED -> if (Prefs.islandCharge.value) v.show(IslandView.Mode.UNPLUGGED, batteryLevel())
                Intent.ACTION_BATTERY_CHANGED -> {
                    val level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) * 100 / i.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
                    val plugged = i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
                    if (Prefs.islandBattery.value && level <= 20 && !plugged && !lowShown) {
                        lowShown = true
                        v.show(IslandView.Mode.LOW, level)
                    }
                    if (level > 25 || plugged) lowShown = false
                }
            }
        }
    }

    private fun batteryLevel(): Int {
        val b = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) ?: return 0
        return b.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) * 100 / b.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        Prefs.init(this)
        val n = NotificationCompat.Builder(this, Notifications.CH_OVERLAY)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Dynamic Island is on")
            .setContentText("Tap to open Heros")
            .setOngoing(true)
            .setContentIntent(Notifications.openAppIntent(this))
            .build()
        ServiceCompat.startForeground(this, 78, n, if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0)
        if (!Perms.canOverlay(this)) {
            stopSelf()
            return
        }
        addIsland()
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_POWER_CONNECTED)
            addAction(Intent.ACTION_POWER_DISCONNECTED)
            addAction(Intent.ACTION_BATTERY_CHANGED)
        }
        ContextCompat.registerReceiver(this, receiver, filter, ContextCompat.RECEIVER_EXPORTED)
        _running.value = true
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_PREVIEW -> island?.show(IslandView.Mode.CHARGING, batteryLevel())
            ACTION_UPDATE -> applyPrefs()
        }
        return START_STICKY
    }

    private fun dp(v: Float) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, resources.displayMetrics)

    /** Where the front camera is, so the island sits right on it. */
    private fun cutout(): android.graphics.Rect? {
        if (Build.VERSION.SDK_INT < 30 || !Prefs.islandAutoAlign.value) return null
        return try {
            val m = getSystemService(WindowManager::class.java)?.currentWindowMetrics ?: return null
            val c = m.windowInsets.displayCutout ?: return null
            c.boundingRects.firstOrNull { it.top < dp(80f) && it.width() < m.bounds.width() / 2 }
        } catch (_: Exception) { null }
    }

    private fun place(p: WindowManager.LayoutParams, v: IslandView) {
        val cam = cutout()
        val screenW = resources.displayMetrics.widthPixels
        if (cam != null) {
            v.idleHeight = maxOf(dp(30f), cam.height() + dp(8f))
            v.idleWidth = maxOf(dp(Prefs.islandWidth.value.toFloat()), cam.width() + dp(40f))
            v.centerX = cam.centerX().toFloat()
            p.y = (cam.centerY() - v.idleHeight / 2).toInt().coerceAtLeast(0) + dp(Prefs.islandY.value.toFloat() - 10f).toInt()
        } else {
            v.idleHeight = dp(34f)
            v.idleWidth = dp(Prefs.islandWidth.value.toFloat())
            v.centerX = screenW / 2f
            p.y = dp(Prefs.islandY.value.toFloat()).toInt()
        }
        v.screenWidth = screenW
        v.relayout()
    }

    private fun applyPrefs() {
        val v = island ?: return
        val p = lp ?: return
        place(p, v)
    }

    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        val v = island ?: return
        // Hide in landscape (videos, games), like the iPhone island stays out of the way
        v.visibility = if (newConfig.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE) View.GONE else View.VISIBLE
        applyPrefs()
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun addIsland() {
        val manager = getSystemService(WindowManager::class.java) ?: return
        wm = manager
        val params = WindowManager.LayoutParams(
            dp(Prefs.islandWidth.value.toFloat()).toInt(),
            dp(34f).toInt(),
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            y = dp(Prefs.islandY.value.toFloat()).toInt()
            if (Build.VERSION.SDK_INT >= 28) {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        val view = IslandView(this) { w, h, left ->
            params.width = w
            params.height = h
            params.x = left
            island?.let { v -> try { manager.updateViewLayout(v, params) } catch (_: Exception) {} }
        }
        view.setOnTouchListener { _, e ->
            if (e.action == MotionEvent.ACTION_UP) view.show(IslandView.Mode.INFO, batteryLevel())
            true
        }
        try {
            manager.addView(view, params)
            island = view
            lp = params
            place(params, view)
        } catch (_: Exception) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        try { unregisterReceiver(receiver) } catch (_: Exception) {}
        island?.let { v -> try { wm?.removeView(v) } catch (_: Exception) {} }
        island = null
        _running.value = false
        super.onDestroy()
    }
}

/** The pill itself. Width and height spring between states, like the iPhone. */
@SuppressLint("ViewConstructor")
class IslandView(context: Context, private val onSize: (Int, Int, Int) -> Unit) : View(context) {
    enum class Mode { IDLE, CHARGING, UNPLUGGED, LOW, INFO }

    private fun dp(v: Float) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, resources.displayMetrics)

    var idleWidth = dp(118f)
    var idleHeight = dp(34f)
    var centerX = 0f
    var screenWidth = 0
    private var mode = Mode.IDLE
    private var level = 0
    private var curW = idleWidth
    private var curH = idleHeight
    private var contentAlpha = 0f
    private var fill = 0f
    private var animator: ValueAnimator? = null
    private val uiHandler = Handler(Looper.getMainLooper())
    private val collapse = Runnable { animateTo(Mode.IDLE) }

    private val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK }
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        typeface = try { ResourcesCompat.getFont(context, R.font.inter_semibold) } catch (_: Exception) { Typeface.DEFAULT_BOLD }
    }
    private val bar = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()

    private fun leftFor(w: Float): Int {
        val sw = if (screenWidth > 0) screenWidth else resources.displayMetrics.widthPixels
        val cx = if (centerX > 0f) centerX else sw / 2f
        return (cx - w / 2).toInt().coerceIn(0, (sw - w.toInt()).coerceAtLeast(0))
    }

    fun relayout() {
        if (mode == Mode.IDLE) {
            curW = idleWidth
            curH = idleHeight
            onSize(curW.toInt(), curH.toInt(), leftFor(curW))
            invalidate()
        }
    }

    fun show(m: Mode, batteryLevel: Int) {
        level = batteryLevel
        animateTo(m)
        uiHandler.removeCallbacks(collapse)
        uiHandler.postDelayed(collapse, if (m == Mode.INFO) 3500L else 3000L)
    }

    private fun target(m: Mode): Pair<Float, Float> = when (m) {
        Mode.IDLE -> idleWidth to idleHeight
        Mode.CHARGING, Mode.UNPLUGGED, Mode.LOW -> dp(250f) to maxOf(dp(38f), idleHeight)
        Mode.INFO -> dp(300f) to dp(76f)
    }

    private fun animateTo(m: Mode) {
        val (tw, th) = target(m)
        val sw = curW
        val sh = curH
        val sa = contentAlpha
        val ta = if (m == Mode.IDLE) 0f else 1f
        if (m != Mode.IDLE) mode = m
        animator?.cancel()
        animator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = if (m == Mode.IDLE) 380L else 520L
            interpolator = OvershootInterpolator(if (m == Mode.IDLE) 0.6f else 1.1f)
            addUpdateListener { a ->
                val t = a.animatedValue as Float
                curW = sw + (tw - sw) * t
                curH = sh + (th - sh) * t
                contentAlpha = (sa + (ta - sa) * t.coerceIn(0f, 1f)).coerceIn(0f, 1f)
                fill = if (mode == Mode.CHARGING) (level / 100f) * t.coerceIn(0f, 1f) else level / 100f
                onSize(curW.toInt().coerceAtLeast(1), curH.toInt().coerceAtLeast(1), leftFor(curW))
                invalidate()
            }
            addListener(object : android.animation.AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: android.animation.Animator) {
                    if (m == Mode.IDLE) mode = Mode.IDLE
                }
            })
            start()
        }
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        rect.set(0f, 0f, w, h)
        val r = if (mode == Mode.INFO) dp(26f).coerceAtMost(h / 2) else h / 2
        canvas.drawRoundRect(rect, r, r, bg)
        if (contentAlpha <= 0.02f || mode == Mode.IDLE) return
        val a = (contentAlpha * 255).toInt()
        val pad = dp(16f)
        when (mode) {
            Mode.CHARGING, Mode.UNPLUGGED, Mode.LOW -> {
                val accent = when (mode) {
                    Mode.CHARGING -> Color.rgb(48, 209, 88)
                    Mode.LOW -> Color.rgb(255, 69, 58)
                    else -> Color.rgb(235, 235, 245)
                }
                text.textSize = dp(13f)
                text.color = Color.WHITE
                text.alpha = a
                val label = when (mode) { Mode.CHARGING -> "Charging"; Mode.LOW -> "Low Battery"; else -> "Not charging" }
                canvas.drawText(label, pad, h / 2 - (text.descent() + text.ascent()) / 2, text)
                // battery glyph
                val bw = dp(26f)
                val bh = dp(13f)
                val bx = w - pad - bw
                val by = (h - bh) / 2
                bar.style = Paint.Style.STROKE
                bar.strokeWidth = dp(1.2f)
                bar.color = Color.argb((a * 0.6f).toInt(), 255, 255, 255)
                rect.set(bx, by, bx + bw, by + bh)
                canvas.drawRoundRect(rect, dp(3.5f), dp(3.5f), bar)
                bar.style = Paint.Style.FILL
                bar.color = accent
                bar.alpha = a
                rect.set(bx + dp(2f), by + dp(2f), bx + dp(2f) + (bw - dp(4f)) * fill.coerceIn(0.04f, 1f), by + bh - dp(2f))
                canvas.drawRoundRect(rect, dp(2f), dp(2f), bar)
                text.color = accent
                text.alpha = a
                val pct = "$level%"
                canvas.drawText(pct, bx - dp(8f) - text.measureText(pct), h / 2 - (text.descent() + text.ascent()) / 2, text)
            }
            Mode.INFO -> {
                text.color = Color.WHITE
                text.alpha = a
                text.textSize = dp(26f)
                val time = DateFormat.getTimeInstance(DateFormat.SHORT).format(Date())
                canvas.drawText(time, pad + dp(4f), h / 2 - (text.descent() + text.ascent()) / 2, text)
                text.textSize = dp(13f)
                text.color = Color.argb(a, 160, 160, 170)
                val pct = "Battery $level%"
                canvas.drawText(pct, w - pad - dp(4f) - text.measureText(pct), h / 2 - (text.descent() + text.ascent()) / 2, text)
            }
            Mode.IDLE -> Unit
        }
    }

    override fun onDetachedFromWindow() {
        uiHandler.removeCallbacksAndMessages(null)
        animator?.cancel()
        super.onDetachedFromWindow()
    }
}

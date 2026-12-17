package com.baryal.invention.perf

import android.annotation.SuppressLint
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowManager
import android.widget.TextView
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.baryal.invention.R
import com.baryal.invention.core.Notifications
import com.baryal.invention.core.Perms
import com.baryal.invention.core.Prefs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/** Floating glass pill that shows FPS, temperature and CPU speed over any app or game. */
class FpsOverlayService : Service() {

    companion object {
        private val _running = MutableStateFlow(false)
        val running: StateFlow<Boolean> = _running

        fun start(context: Context) {
            ContextCompat.startForegroundService(context, Intent(context, FpsOverlayService::class.java))
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, FpsOverlayService::class.java))
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var wm: WindowManager? = null
    private var pill: TextView? = null
    private var params: WindowManager.LayoutParams? = null
    private var monitoring = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        val notification = NotificationCompat.Builder(this, Notifications.CH_OVERLAY)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("FPS meter is on")
            .setContentText("Tap to open Baryals Invention")
            .setOngoing(true)
            .setContentIntent(Notifications.openAppIntent(this))
            .build()
        val type = if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        ServiceCompat.startForeground(this, 77, notification, type)

        if (!Perms.canOverlay(this)) {
            stopSelf()
            return
        }
        addPill()
        FpsMonitor.acquire()
        monitoring = true
        _running.value = true
        scope.launch {
            while (isActive) {
                render()
                delay(1000)
            }
        }
    }

    private fun dp(v: Float): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, resources.displayMetrics).roundToInt()

    @SuppressLint("ClickableViewAccessibility")
    private fun addPill() {
        val manager = getSystemService(WindowManager::class.java) ?: return
        wm = manager
        val view = TextView(this).apply {
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setPadding(dp(14f), dp(7f), dp(14f), dp(7f))
            background = GradientDrawable().apply {
                cornerRadius = dp(40f).toFloat()
                setColor(Color.argb(170, 12, 12, 22))
                setStroke(dp(1f), Color.argb(90, 255, 255, 255))
            }
            text = "FPS …"
        }
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = Prefs.overlayX.value
            y = Prefs.overlayY.value
        }

        var downX = 0f
        var downY = 0f
        var startX = 0
        var startY = 0
        view.setOnTouchListener { v, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = e.rawX; downY = e.rawY; startX = lp.x; startY = lp.y
                    v.animate().scaleX(1.08f).scaleY(1.08f).setDuration(120).start()
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    lp.x = startX + (e.rawX - downX).toInt()
                    lp.y = startY + (e.rawY - downY).toInt()
                    try { manager.updateViewLayout(v, lp) } catch (_: Exception) {}
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    v.animate().scaleX(1f).scaleY(1f).setDuration(160).start()
                    Prefs.overlayX.value = lp.x
                    Prefs.overlayY.value = lp.y
                    if (abs(e.rawX - downX) < 8 && abs(e.rawY - downY) < 8) v.performClick()
                    true
                }
                else -> false
            }
        }
        try {
            manager.addView(view, lp)
            pill = view
            params = lp
        } catch (_: Exception) {
            stopSelf()
        }
    }

    private suspend fun render() {
        val view = pill ?: return
        val stats = DeviceStats.read(this)
        val fps = FpsMonitor.fps.value
        val sb = SpannableStringBuilder()
        val dotColor = when {
            fps == null -> Color.GRAY
            fps >= 50 -> Color.rgb(48, 209, 88)
            fps >= 30 -> Color.rgb(255, 214, 10)
            else -> Color.rgb(255, 69, 58)
        }
        sb.append("● ")
        sb.setSpan(ForegroundColorSpan(dotColor), 0, 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        sb.append(
            when {
                fps != null -> "${fps.roundToInt()} FPS"
                !com.baryal.invention.core.Shell.isReady -> "FPS needs Shizuku"
                else -> "FPS …"
            }
        )
        sb.append("  ·  ${"%.1f".format(stats.batteryTempC)}°C")
        val maxMhz = stats.cpuMhz.maxOrNull()
        if (maxMhz != null) sb.append("  ·  ${"%.1f".format(maxMhz / 1000f)} GHz")
        view.text = sb
    }

    override fun onDestroy() {
        scope.cancel()
        pill?.let { v -> try { wm?.removeView(v) } catch (_: Exception) {} }
        pill = null
        if (monitoring) FpsMonitor.release()
        monitoring = false
        _running.value = false
        super.onDestroy()
    }
}

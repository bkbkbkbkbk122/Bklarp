package com.baryal.invention.clicker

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
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.baryal.invention.MainActivity
import com.baryal.invention.R
import com.baryal.invention.core.Notifications
import com.baryal.invention.core.Perms
import com.baryal.invention.core.Prefs
import com.baryal.invention.core.Shell
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Floating auto clicker + macro runner. Taps are sent with ADB's `input` command through Shizuku,
 * so no accessibility permission is needed.
 */
class ClickerService : Service() {

    companion object {
        const val ACTION_PANEL = "panel"
        const val ACTION_MACRO = "macro"
        const val ACTION_PICK = "pick"
        const val ACTION_PICK_SWIPE = "pick_swipe"
        const val EXTRA_INDEX = "index"

        private val _running = MutableStateFlow(false)
        val running: StateFlow<Boolean> = _running
        /** Last picked point(s): x,y or x,y,x2,y2 */
        val picked = MutableStateFlow<IntArray?>(null)

        fun start(ctx: Context, action: String, index: Int = -1) {
            ContextCompat.startForegroundService(ctx, Intent(ctx, ClickerService::class.java).setAction(action).putExtra(EXTRA_INDEX, index))
        }

        fun stop(ctx: Context) = ctx.stopService(Intent(ctx, ClickerService::class.java))
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var wm: WindowManager? = null
    private var panel: View? = null
    private var playBtn: TextView? = null
    private val targets = mutableListOf<Pair<TextView, WindowManager.LayoutParams>>()
    private var picker: View? = null
    private var job: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    private fun dp(v: Float) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, resources.displayMetrics).roundToInt()

    override fun onCreate() {
        super.onCreate()
        Prefs.init(this)
        val n = NotificationCompat.Builder(this, Notifications.CH_OVERLAY)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Auto clicker ready")
            .setContentText("Tap to open Heros")
            .setOngoing(true)
            .setContentIntent(Notifications.openAppIntent(this))
            .build()
        ServiceCompat.startForeground(this, 79, n, if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0)
        wm = getSystemService(WindowManager::class.java)
        _running.value = true
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!Perms.canOverlay(this)) {
            Toast.makeText(this, "Allow \"Display over other apps\" for Heros first", Toast.LENGTH_LONG).show()
            stopSelf()
            return START_NOT_STICKY
        }
        when (intent?.action) {
            ACTION_PANEL -> showPanel()
            ACTION_MACRO -> runMacro(intent.getIntExtra(EXTRA_INDEX, -1))
            ACTION_PICK -> showPicker(swipe = false)
            ACTION_PICK_SWIPE -> showPicker(swipe = true)
        }
        return START_NOT_STICKY
    }

    private fun overlayParams(w: Int, h: Int, touchable: Boolean = true) = WindowManager.LayoutParams(
        w, h,
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
            (if (touchable) 0 else WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE),
        PixelFormat.TRANSLUCENT,
    ).apply { gravity = Gravity.TOP or Gravity.START }

    private fun pill(color: Int, radius: Float) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = radius
        setStroke(dp(1f), Color.argb(70, 255, 255, 255))
    }

    // ------------------------------------------------------------ auto clicker panel
    @SuppressLint("ClickableViewAccessibility", "SetTextI18n")
    private fun showPanel() {
        if (panel != null) return
        val m = wm ?: return
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            background = pill(Color.argb(235, 18, 18, 20), dp(28f).toFloat())
            setPadding(dp(6f), dp(6f), dp(6f), dp(6f))
        }
        fun btn(label: String, onClick: () -> Unit) = TextView(this).apply {
            text = label
            setTextColor(Color.WHITE)
            textSize = 18f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(dp(44f), dp(44f))
            setOnClickListener { onClick() }
        }
        bar.addView(TextView(this).apply {
            text = "⠿"
            setTextColor(Color.argb(150, 255, 255, 255))
            textSize = 18f
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(dp(28f), dp(44f))
        })
        val play = btn("▶") { if (job?.isActive == true) stopClicking() else startClicking() }
        playBtn = play
        bar.addView(play)
        bar.addView(btn("+") { addTarget(null) })
        bar.addView(btn("−") { removeTarget() })
        bar.addView(btn("✕") { stopSelf() })

        val lp = overlayParams(WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT).apply { x = dp(16f); y = dp(220f) }
        draggable(bar, lp)
        m.addView(bar, lp)
        panel = bar

        // restore saved points, or add one in the middle
        val saved = try { JSONArray(Prefs.clickPoints.value.ifBlank { "[]" }) } catch (_: Exception) { JSONArray() }
        if (saved.length() == 0) addTarget(null)
        else for (i in 0 until saved.length()) saved.getJSONObject(i).let { addTarget(it.getInt("x") to it.getInt("y")) }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun draggable(v: View, lp: WindowManager.LayoutParams, onMoved: (() -> Unit)? = null) {
        var dx = 0f; var dy = 0f; var sx = 0; var sy = 0; var moved = false
        v.setOnTouchListener { view, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> { dx = e.rawX; dy = e.rawY; sx = lp.x; sy = lp.y; moved = false; true }
                MotionEvent.ACTION_MOVE -> {
                    if (abs(e.rawX - dx) > 6 || abs(e.rawY - dy) > 6) moved = true
                    if (moved) {
                        lp.x = sx + (e.rawX - dx).toInt()
                        lp.y = sy + (e.rawY - dy).toInt()
                        try { wm?.updateViewLayout(view, lp) } catch (_: Exception) {}
                    }
                    moved
                }
                MotionEvent.ACTION_UP -> { if (moved) onMoved?.invoke(); moved }
                else -> false
            }
        }
    }

    private fun targetSize() = dp(48f)

    @SuppressLint("SetTextI18n")
    private fun addTarget(at: Pair<Int, Int>?) {
        val m = wm ?: return
        val size = targetSize()
        val dm = resources.displayMetrics
        val (cx, cy) = at ?: ((dm.widthPixels / 2 + targets.size * dp(30f)) to (dm.heightPixels / 2))
        val t = TextView(this).apply {
            text = "${targets.size + 1}"
            setTextColor(Color.WHITE)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.argb(110, 10, 132, 255))
                setStroke(dp(2f), Color.WHITE)
            }
        }
        val lp = overlayParams(size, size).apply { x = cx - size / 2; y = cy - size / 2 }
        draggable(t, lp) { savePoints() }
        m.addView(t, lp)
        targets += t to lp
        savePoints()
    }

    private fun removeTarget() {
        val last = targets.removeLastOrNull() ?: return
        try { wm?.removeView(last.first) } catch (_: Exception) {}
        savePoints()
    }

    private fun points(): List<Pair<Int, Int>> = targets.map { (_, lp) -> (lp.x + targetSize() / 2) to (lp.y + targetSize() / 2) }

    private fun savePoints() {
        Prefs.clickPoints.value = JSONArray().apply { points().forEach { (x, y) -> put(JSONObject().put("x", x).put("y", y)) } }.toString()
    }

    private fun setTargetsTouchable(touchable: Boolean) {
        targets.forEach { (v, lp) ->
            lp.flags = if (touchable) lp.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv() else lp.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
            v.alpha = if (touchable) 1f else 0.45f
            try { wm?.updateViewLayout(v, lp) } catch (_: Exception) {}
        }
    }

    private fun noEngine(): Boolean {
        if (Shell.isReady || TapService.enabled) return false
        Toast.makeText(this, "Connect Shizuku, or turn on Accessibility mode in Heros → Auto Clicker", Toast.LENGTH_LONG).show()
        return true
    }

    /**
     * Accessibility mode taps directly (fastest). Shizuku mode runs the taps in one background
     * shell loop, and falls back to one command per tap if that loop can't start.
     */
    private fun startClicking() {
        if (noEngine()) return
        val pts = points()
        if (pts.isEmpty()) return
        setTargetsTouchable(false)
        playBtn?.text = "■"
        val interval = Prefs.clickInterval.value.coerceAtLeast(0).toLong()
        val limit = Prefs.clickRepeat.value
        job = scope.launch {
            val a11y = TapService.instance
            if (a11y != null) {
                var rounds = 0
                while (isActive && (limit == 0 || rounds < limit)) {
                    for ((x, y) in pts) {
                        if (!isActive) break
                        TapService.instance?.tap(x, y) ?: break
                        if (interval > 0) delay(interval) else kotlinx.coroutines.yield()
                    }
                    rounds++
                }
            } else {
                val pause = if (interval > 0) "; sleep " + String.format(java.util.Locale.US, "%.3f", interval / 1000.0) else ""
                val taps = pts.joinToString("; ") { (x, y) -> "input tap $x $y$pause" }
                val body = if (limit == 0) "while true; do $taps; done" else "i=0; while [ \$i -lt $limit ]; do $taps; i=\$((i+1)); done"
                val lanes = if (interval == 0L && limit == 0) 3 else 1
                // Kill old loops in a separate command (doing both at once made the command kill itself)
                Shell.exec("pkill -f '[h]erosclick'")
                Shell.exec((1..lanes).joinToString(" ") { "sh -c ${com.baryal.invention.core.ShellCmd.q(body)} herosclick >/dev/null 2>&1 &" })
                delay(800)
                val started = Shell.exec("pgrep -f '[h]erosclick'").orEmpty().isNotBlank()
                if (started) {
                    while (isActive && Shell.exec("pgrep -f '[h]erosclick'").orEmpty().isNotBlank()) delay(1000)
                } else {
                    // Fallback: one tap command at a time
                    var rounds = 0
                    while (isActive && (limit == 0 || rounds < limit)) {
                        for ((x, y) in pts) {
                            if (!isActive) break
                            Shell.exec("input tap $x $y")
                            if (interval > 0) delay(interval)
                        }
                        rounds++
                    }
                }
            }
            playBtn?.text = "▶"
            setTargetsTouchable(true)
            job = null
        }
    }

    private fun stopClicking() {
        job?.cancel()
        job = null
        scope.launch { Shell.exec("pkill -f '[h]erosclick'") }
        playBtn?.text = "▶"
        setTargetsTouchable(true)
    }

    // ------------------------------------------------------------ point picker
    @SuppressLint("ClickableViewAccessibility", "SetTextI18n")
    private fun showPicker(swipe: Boolean) {
        val m = wm ?: return
        picker?.let { try { m.removeView(it) } catch (_: Exception) {} }
        val root = FrameLayout(this).apply { setBackgroundColor(Color.argb(60, 0, 0, 0)) }
        val hint = TextView(this).apply {
            text = if (swipe) "Drag from the start to the end of the swipe" else "Tap the spot to record"
            setTextColor(Color.WHITE)
            textSize = 16f
            gravity = Gravity.CENTER
            background = pill(Color.argb(220, 18, 18, 20), dp(20f).toFloat())
            setPadding(dp(18f), dp(10f), dp(18f), dp(10f))
        }
        root.addView(hint, FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.CENTER_HORIZONTAL).apply { topMargin = dp(80f) })
        var sx = 0; var sy = 0
        root.setOnTouchListener { _, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> { sx = e.rawX.toInt(); sy = e.rawY.toInt() }
                MotionEvent.ACTION_UP -> {
                    val ex = e.rawX.toInt(); val ey = e.rawY.toInt()
                    picked.value = if (swipe) intArrayOf(sx, sy, ex, ey) else intArrayOf(ex, ey)
                    try { m.removeView(root) } catch (_: Exception) {}
                    picker = null
                    startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT))
                    if (panel == null && job == null) stopSelf()
                }
            }
            true
        }
        m.addView(root, overlayParams(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT))
        picker = root
    }

    // ------------------------------------------------------------ macros
    @SuppressLint("SetTextI18n")
    private fun runMacro(index: Int) {
        val macro = Macros.load().getOrNull(index) ?: run { stopSelf(); return }
        if (noEngine()) { stopSelf(); return }
        val m = wm ?: return
        val stopPill = TextView(this).apply {
            text = "■  Stop \"${macro.name}\""
            setTextColor(Color.WHITE)
            textSize = 14f
            typeface = Typeface.DEFAULT_BOLD
            background = pill(Color.argb(235, 200, 40, 40), dp(22f).toFloat())
            setPadding(dp(18f), dp(10f), dp(18f), dp(10f))
        }
        val lp = overlayParams(WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT).apply { x = dp(16f); y = dp(120f) }
        stopPill.setOnClickListener { job?.cancel(); stopSelf() }
        draggable(stopPill, lp)
        m.addView(stopPill, lp)
        panel = stopPill
        job?.cancel()
        job = scope.launch {
            Toast.makeText(this@ClickerService, "Starting in 3 seconds…", Toast.LENGTH_SHORT).show()
            delay(3000)
            var round = 0
            while (isActive && (macro.repeat == 0 || round < macro.repeat)) {
                for (step in macro.steps) {
                    if (!isActive) break
                    runStep(step)
                    delay(macro.gapMs.toLong())
                }
                round++
            }
            Toast.makeText(this@ClickerService, "Macro finished", Toast.LENGTH_SHORT).show()
            stopSelf()
        }
    }

    private suspend fun runStep(step: Step) {
        if (step.type == StepType.WAIT) { delay(step.ms.toLong()); return }
        if (step.type == StepType.APP) {
            packageManager.getLaunchIntentForPackage(step.text)?.let { startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); return }
        }
        val a = TapService.instance
        if (a != null) {
            when (step.type) {
                StepType.TAP -> { a.tap(step.x, step.y); return }
                StepType.SWIPE -> { a.swipe(step.x, step.y, step.x2, step.y2, step.ms); return }
                StepType.BACK -> { a.back(); return }
                StepType.HOME -> { a.home(); return }
                StepType.RECENTS -> { a.recents(); return }
                StepType.TEXT -> if (a.typeText(step.text)) return
                else -> Unit
            }
        }
        step.command()?.let { Shell.exec(it) }
    }

    override fun onDestroy() {
        job?.cancel()
        Thread { Shell.execBlocking("pkill -f '[h]erosclick'") }.start()
        scope.cancel()
        val m = wm
        listOfNotNull(panel, picker).forEach { v -> try { m?.removeView(v) } catch (_: Exception) {} }
        targets.forEach { (v, _) -> try { m?.removeView(v) } catch (_: Exception) {} }
        targets.clear()
        _running.value = false
        super.onDestroy()
    }
}

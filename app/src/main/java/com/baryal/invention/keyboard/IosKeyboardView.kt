package com.baryal.invention.keyboard

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.util.SparseArray
import android.util.TypedValue
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.WindowInsets
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Canvas-drawn keyboard styled after the iPhone keyboard:
 * rounded white keys on a soft gray deck, gray function keys, balloon key previews.
 */
@SuppressLint("ViewConstructor")
class IosKeyboardView(context: Context) : View(context) {

    interface Listener {
        fun onText(text: String)
        fun onDelete()
        fun onSpace()
        fun onReturn()
        fun onGlobe()
        fun onPaste()
        fun onCursor(right: Boolean)
        fun onKeyFeedback(type: KeyType)
    }

    var listener: Listener? = null

    // ---------- state ----------
    var mode = KbMode.ABC
        private set
    var shifted = false
        private set
    var capsLock = false
        private set
    private var lastShiftTap = 0L
    var returnLabel = "return"
    var returnIsAction = false
    var hapticsOn = true

    // ---------- theme ----------
    private var dark = false
    private var deckColor = 0
    private var keyColor = 0
    private var fnKeyColor = 0
    private var shadowColor = 0
    private var textColor = 0
    private val accentBlue = Color.rgb(0, 122, 255)

    fun setDarkTheme(isDark: Boolean) {
        dark = isDark
        if (isDark) {
            deckColor = Color.rgb(30, 30, 32)
            keyColor = Color.rgb(108, 108, 112)
            fnKeyColor = Color.rgb(66, 66, 70)
            shadowColor = Color.argb(160, 0, 0, 0)
            textColor = Color.WHITE
        } else {
            deckColor = Color.rgb(209, 211, 217)
            keyColor = Color.WHITE
            fnKeyColor = Color.rgb(171, 176, 186)
            shadowColor = Color.rgb(137, 138, 141)
            textColor = Color.BLACK
        }
        invalidate()
    }

    // ---------- metrics ----------
    private fun dp(v: Float) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, resources.displayMetrics)
    private fun sp(v: Float) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, v, resources.displayMetrics)

    private val toolbarH = dp(40f)
    private val topPad = dp(6f)
    private val keyH = dp(43f)
    private val rowGap = dp(11f)
    private val keyGap = dp(6f)
    private val sidePad = dp(3f)
    private val radius = dp(5.5f)
    private var bottomInset = 0
    private val bottomPad get() = dp(6f) + bottomInset

    private data class KeyRect(val key: Key, val rect: RectF, val row: Int)

    private val rects = mutableListOf<KeyRect>()
    private val rowBands = mutableListOf<Pair<Float, Float>>()

    // ---------- paints ----------
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val tmpRect = RectF()
    private val path = Path()

    // ---------- touch ----------
    private val pressed = SparseArray<KeyRect>()
    private val repeatHandler = Handler(Looper.getMainLooper())
    private var deleteRepeats = 0
    private val deleteRepeat = object : Runnable {
        override fun run() {
            listener?.onDelete()
            deleteRepeats++
            repeatHandler.postDelayed(this, if (deleteRepeats > 12) 40L else 85L)
        }
    }

    init {
        setDarkTheme(false)
        isHapticFeedbackEnabled = true
    }

    fun setMode(m: KbMode) {
        mode = m
        layoutKeys()
        invalidate()
    }

    fun setAutoShift(on: Boolean) {
        if (capsLock) return
        if (shifted != on) {
            shifted = on
            invalidate()
        }
    }

    override fun onApplyWindowInsets(insets: WindowInsets): WindowInsets {
        val b = if (android.os.Build.VERSION.SDK_INT >= 30) {
            insets.getInsets(WindowInsets.Type.navigationBars()).bottom
        } else {
            @Suppress("DEPRECATION") insets.systemWindowInsetBottom
        }
        if (b != bottomInset) {
            bottomInset = b
            requestLayout()
        }
        return insets
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = View.MeasureSpec.getSize(widthMeasureSpec)
        val h = toolbarH + topPad + 4 * keyH + 3 * rowGap + bottomPad + dp(4f)
        setMeasuredDimension(w, h.toInt())
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        layoutKeys()
    }

    private fun layoutKeys() {
        rects.clear()
        rowBands.clear()
        val w = width.toFloat()
        if (w <= 0f) return

        // toolbar row (row index -1)
        val tbTotal = KeyLayouts.toolbar.sumOf { it.weight.toDouble() }.toFloat()
        var x = sidePad
        val tbUnit = (w - 2 * sidePad) / tbTotal
        for (k in KeyLayouts.toolbar) {
            val kw = tbUnit * k.weight
            rects += KeyRect(k, RectF(x, 0f, x + kw, toolbarH), -1)
            x += kw
        }
        rowBands += Pair(0f, toolbarH)

        val unit = (w - 2 * sidePad) / 10f
        var y = toolbarH + topPad
        KeyLayouts.rows(mode).forEachIndexed { r, row ->
            x = sidePad
            for (k in row) {
                val kw = unit * k.weight
                if (k.type != KeyType.SPACER) {
                    rects += KeyRect(k, RectF(x + keyGap / 2, y, x + kw - keyGap / 2, y + keyH), r)
                }
                x += kw
            }
            rowBands += Pair(y - rowGap / 2, y + keyH + rowGap / 2)
            y += keyH + rowGap
        }
    }

    private fun keyAt(px: Float, py: Float): KeyRect? {
        if (rects.isEmpty()) return null
        // find row by vertical band (toolbar is row -1, others 0..3)
        var rowIndex = -2
        for ((i, band) in rowBands.withIndex()) {
            if (py >= band.first && py < band.second) { rowIndex = i - 1; break }
        }
        if (rowIndex == -2) rowIndex = if (py < toolbarH) -1 else 3
        val candidates = rects.filter { it.row == rowIndex }
        if (candidates.isEmpty()) return null
        return candidates.minByOrNull { kr ->
            when {
                px < kr.rect.left -> kr.rect.left - px
                px > kr.rect.right -> px - kr.rect.right
                else -> 0f
            }
        }
    }

    // ---------- drawing ----------
    override fun onDraw(canvas: Canvas) {
        canvas.drawColor(deckColor)
        // hairline under toolbar
        fill.color = if (dark) Color.argb(40, 255, 255, 255) else Color.argb(40, 0, 0, 0)
        canvas.drawRect(0f, toolbarH - dp(0.5f), width.toFloat(), toolbarH, fill)

        val pressedSet = HashSet<Key>()
        for (i in 0 until pressed.size()) pressed.valueAt(i)?.let { pressedSet += it.key }

        for (kr in rects) {
            if (kr.row == -1) drawToolbarKey(canvas, kr, kr.key in pressedSet)
            else drawKey(canvas, kr, kr.key in pressedSet)
        }
        // balloon previews on top
        for (i in 0 until pressed.size()) {
            val kr = pressed.valueAt(i) ?: continue
            if (kr.key.type == KeyType.CHAR) drawBalloon(canvas, kr)
        }
    }

    private fun isFn(k: Key) = k.type != KeyType.CHAR && k.type != KeyType.SPACE

    private fun drawKey(canvas: Canvas, kr: KeyRect, isPressed: Boolean) {
        val k = kr.key
        val r = kr.rect
        var color = if (isFn(k)) fnKeyColor else keyColor
        if (k.type == KeyType.RETURN && returnIsAction) color = accentBlue
        if (k.type == KeyType.SHIFT && (shifted || capsLock)) color = keyColor
        if (isPressed) {
            color = when {
                k.type == KeyType.CHAR || k.type == KeyType.SPACE -> fnKeyColor
                else -> keyColor
            }
        }
        // shadow
        fill.color = shadowColor
        tmpRect.set(r.left, r.top + dp(1f), r.right, r.bottom + dp(1f))
        canvas.drawRoundRect(tmpRect, radius, radius, fill)
        fill.color = color
        canvas.drawRoundRect(r, radius, radius, fill)

        val fg = if (k.type == KeyType.RETURN && returnIsAction) Color.WHITE else textColor
        val cx = r.centerX()
        val cy = r.centerY()
        when (k.type) {
            KeyType.CHAR -> {
                val label = if (mode == KbMode.ABC && (shifted || capsLock)) k.label.uppercase() else k.label
                text.color = fg
                text.typeface = Typeface.create("sans-serif", Typeface.NORMAL)
                text.textSize = if (mode == KbMode.ABC) sp(23f) else sp(21f)
                drawCentered(canvas, label, cx, cy - dp(1f))
            }
            KeyType.SHIFT -> drawShift(canvas, cx, cy, fg)
            KeyType.DELETE -> drawDelete(canvas, cx, cy, fg)
            KeyType.GLOBE -> drawGlobe(canvas, cx, cy, fg)
            KeyType.SPACE -> {
                text.color = fg
                text.typeface = Typeface.create("sans-serif", Typeface.NORMAL)
                text.textSize = sp(16f)
                drawCentered(canvas, "space", cx, cy)
            }
            KeyType.RETURN -> {
                text.color = fg
                text.typeface = Typeface.create("sans-serif", Typeface.NORMAL)
                text.textSize = sp(16f)
                drawCentered(canvas, returnLabel, cx, cy)
            }
            else -> {
                text.color = fg
                text.typeface = Typeface.create("sans-serif", Typeface.NORMAL)
                text.textSize = sp(16f)
                drawCentered(canvas, k.label, cx, cy)
            }
        }
    }

    private fun drawToolbarKey(canvas: Canvas, kr: KeyRect, isPressed: Boolean) {
        val r = kr.rect
        if (isPressed) {
            fill.color = if (dark) Color.argb(50, 255, 255, 255) else Color.argb(35, 0, 0, 0)
            tmpRect.set(r.left + dp(2f), r.top + dp(5f), r.right - dp(2f), r.bottom - dp(5f))
            canvas.drawRoundRect(tmpRect, dp(8f), dp(8f), fill)
        }
        text.color = textColor
        text.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        text.textSize = when (kr.key.type) {
            KeyType.EMOJI -> sp(20f)
            KeyType.PASTE -> sp(14f)
            else -> sp(13f)
        }
        drawCentered(canvas, kr.key.label, r.centerX(), r.centerY())
    }

    private fun drawCentered(canvas: Canvas, s: String, cx: Float, cy: Float) {
        val fm = text.fontMetrics
        canvas.drawText(s, cx, cy - (fm.ascent + fm.descent) / 2f, text)
    }

    private fun drawBalloon(canvas: Canvas, kr: KeyRect) {
        val r = kr.rect
        val headW = r.width() * 1.55f
        val headH = keyH * 1.05f
        var left = r.centerX() - headW / 2
        left = max(dp(2f), min(left, width - dp(2f) - headW))
        val top = r.top - headH - dp(4f)
        val head = RectF(left, top, left + headW, top + headH)

        fill.color = shadowColor
        canvas.drawRoundRect(RectF(head.left, head.top + dp(1f), head.right, head.bottom + dp(1f)), dp(10f), dp(10f), fill)
        fill.color = keyColor
        canvas.drawRoundRect(head, dp(10f), dp(10f), fill)
        // neck connecting balloon to key
        canvas.drawRect(r.left, head.bottom - dp(8f), r.right, r.bottom, fill)
        canvas.drawRoundRect(r, radius, radius, fill)

        val label = if (mode == KbMode.ABC && (shifted || capsLock)) kr.key.label.uppercase() else kr.key.label
        text.color = textColor
        text.typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
        text.textSize = sp(34f)
        drawCentered(canvas, label, head.centerX(), head.centerY())
    }

    private fun drawShift(canvas: Canvas, cx: Float, cy: Float, color: Int) {
        val s = dp(20f)
        path.reset()
        path.moveTo(cx, cy - s * 0.5f)
        path.lineTo(cx + s * 0.5f, cy + s * 0.05f)
        path.lineTo(cx + s * 0.22f, cy + s * 0.05f)
        path.lineTo(cx + s * 0.22f, cy + s * 0.42f)
        path.lineTo(cx - s * 0.22f, cy + s * 0.42f)
        path.lineTo(cx - s * 0.22f, cy + s * 0.05f)
        path.lineTo(cx - s * 0.5f, cy + s * 0.05f)
        path.close()
        if (shifted || capsLock) {
            fill.color = color
            canvas.drawPath(path, fill)
        } else {
            stroke.color = color
            stroke.strokeWidth = dp(1.6f)
            canvas.drawPath(path, stroke)
        }
        if (capsLock) {
            fill.color = color
            canvas.drawRect(cx - s * 0.22f, cy + s * 0.55f, cx + s * 0.22f, cy + s * 0.68f, fill)
        }
    }

    private fun drawDelete(canvas: Canvas, cx: Float, cy: Float, color: Int) {
        val s = dp(22f)
        path.reset()
        path.moveTo(cx - s * 0.55f, cy)
        path.lineTo(cx - s * 0.22f, cy - s * 0.36f)
        path.lineTo(cx + s * 0.5f, cy - s * 0.36f)
        path.lineTo(cx + s * 0.5f, cy + s * 0.36f)
        path.lineTo(cx - s * 0.22f, cy + s * 0.36f)
        path.close()
        stroke.color = color
        stroke.strokeWidth = dp(1.6f)
        canvas.drawPath(path, stroke)
        val xc = cx + s * 0.12f
        val d = s * 0.14f
        canvas.drawLine(xc - d, cy - d, xc + d, cy + d, stroke)
        canvas.drawLine(xc - d, cy + d, xc + d, cy - d, stroke)
    }

    private fun drawGlobe(canvas: Canvas, cx: Float, cy: Float, color: Int) {
        val rr = dp(9.5f)
        stroke.color = color
        stroke.strokeWidth = dp(1.4f)
        canvas.drawCircle(cx, cy, rr, stroke)
        canvas.drawOval(RectF(cx - rr * 0.45f, cy - rr, cx + rr * 0.45f, cy + rr), stroke)
        canvas.drawLine(cx - rr, cy, cx + rr, cy, stroke)
        canvas.drawLine(cx - rr * 0.85f, cy - rr * 0.5f, cx + rr * 0.85f, cy - rr * 0.5f, stroke)
        canvas.drawLine(cx - rr * 0.85f, cy + rr * 0.5f, cx + rr * 0.85f, cy + rr * 0.5f, stroke)
    }

    // ---------- input ----------
    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                val i = e.actionIndex
                val kr = keyAt(e.getX(i), e.getY(i))
                if (kr != null) {
                    pressed.put(e.getPointerId(i), kr)
                    onPress(kr.key)
                }
            }
            MotionEvent.ACTION_MOVE -> {
                for (i in 0 until e.pointerCount) {
                    val id = e.getPointerId(i)
                    val cur = pressed.get(id) ?: continue
                    // slide between letter keys like on iPhone; function keys stay put
                    if (cur.key.type == KeyType.CHAR) {
                        val kr = keyAt(e.getX(i), e.getY(i))
                        if (kr != null && kr.key.type == KeyType.CHAR && kr != cur) pressed.put(id, kr)
                    } else if (cur.key.type == KeyType.DELETE) {
                        val out = e.getY(i) < cur.rect.top - keyH || abs(e.getX(i) - cur.rect.centerX()) > cur.rect.width() * 2
                        if (out) repeatHandler.removeCallbacks(deleteRepeat)
                    }
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> {
                val id = e.getPointerId(e.actionIndex)
                val kr = pressed.get(id)
                pressed.remove(id)
                if (kr != null) onRelease(kr.key)
            }
            MotionEvent.ACTION_CANCEL -> {
                pressed.clear()
                repeatHandler.removeCallbacks(deleteRepeat)
            }
        }
        invalidate()
        return true
    }

    private fun feedback(type: KeyType) {
        if (hapticsOn) performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
        listener?.onKeyFeedback(type)
    }

    private fun onPress(k: Key) {
        if (k.type == KeyType.SPACER) return
        feedback(k.type)
        when (k.type) {
            KeyType.DELETE -> {
                listener?.onDelete()
                deleteRepeats = 0
                repeatHandler.postDelayed(deleteRepeat, 420L)
            }
            KeyType.SHIFT -> {
                val now = System.currentTimeMillis()
                if (now - lastShiftTap < 320) {
                    capsLock = true
                    shifted = true
                } else if (capsLock) {
                    capsLock = false
                    shifted = false
                } else {
                    shifted = !shifted
                }
                lastShiftTap = now
            }
            else -> Unit
        }
    }

    private fun onRelease(k: Key) {
        val l = listener ?: return
        when (k.type) {
            KeyType.CHAR -> {
                val out = if (mode == KbMode.ABC && (shifted || capsLock)) k.label.uppercase() else k.label
                l.onText(out)
                if (shifted && !capsLock) shifted = false
                if (mode != KbMode.ABC && k.label == "'") setMode(KbMode.ABC)
            }
            KeyType.SPACE -> {
                l.onSpace()
                if (mode != KbMode.ABC) setMode(KbMode.ABC)
            }
            KeyType.RETURN -> l.onReturn()
            KeyType.DELETE -> repeatHandler.removeCallbacks(deleteRepeat)
            KeyType.TO_NUM -> setMode(KbMode.NUM)
            KeyType.TO_SYM -> setMode(KbMode.SYM)
            KeyType.TO_ABC -> setMode(KbMode.ABC)
            KeyType.GLOBE -> l.onGlobe()
            KeyType.PASTE -> l.onPaste()
            KeyType.LEFT -> l.onCursor(false)
            KeyType.RIGHT -> l.onCursor(true)
            KeyType.EMOJI -> l.onText(k.label)
            KeyType.SHIFT, KeyType.SPACER -> Unit
        }
    }

    override fun onDetachedFromWindow() {
        repeatHandler.removeCallbacksAndMessages(null)
        super.onDetachedFromWindow()
    }
}

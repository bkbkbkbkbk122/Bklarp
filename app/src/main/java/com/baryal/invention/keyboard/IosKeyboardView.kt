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
import androidx.core.content.res.ResourcesCompat
import com.baryal.invention.R
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Canvas-drawn keyboard matching the iPhone keyboard: suggestion bar, key balloons,
 * space-bar cursor (hold space and slide), emoji panel and globe/hide strip.
 */
@SuppressLint("ViewConstructor")
class IosKeyboardView(context: Context) : View(context) {

    interface Listener {
        fun onText(text: String)
        fun onDelete()
        fun onSpace()
        fun onReturn()
        fun onGlobe()
        fun onHide()
        fun onPaste()
        fun onCursor(right: Boolean)
        fun onSuggestion(index: Int)
        fun onKeyFeedback(type: KeyType)
    }

    var listener: Listener? = null

    var mode = KbMode.ABC
        private set
    var shifted = false
        private set
    var capsLock = false
        private set
    private var lastShiftTap = 0L
    private var emojiPage = 0
    var returnLabel = "return"
    var returnIsAction = false
    var hapticsOn = true
    /** Three slots shown in the suggestion bar ("" = empty). */
    var suggestions: List<String> = listOf("", "", "")
        set(v) { field = v; invalidate() }
    var highlightSlot = 1

    // ---------- theme (iOS 17 colours) ----------
    private var dark = false
    private var deckColor = 0
    private var keyColor = 0
    private var fnKeyColor = 0
    private var shadowColor = 0
    private var textColor = 0
    private var dividerColor = 0
    private val accentBlue = Color.rgb(0, 122, 255)

    fun setDarkTheme(isDark: Boolean) {
        dark = isDark
        if (isDark) {
            deckColor = Color.rgb(43, 43, 45)
            keyColor = Color.rgb(108, 108, 110)
            fnKeyColor = Color.rgb(70, 70, 72)
            shadowColor = Color.argb(200, 0, 0, 0)
            textColor = Color.WHITE
            dividerColor = Color.rgb(72, 72, 74)
        } else {
            deckColor = Color.rgb(209, 211, 217)
            keyColor = Color.WHITE
            fnKeyColor = Color.rgb(172, 177, 187)
            shadowColor = Color.rgb(137, 138, 141)
            textColor = Color.BLACK
            dividerColor = Color.rgb(184, 188, 196)
        }
        invalidate()
    }

    // ---------- metrics ----------
    private fun dp(v: Float) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, resources.displayMetrics)
    private fun sp(v: Float) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, v, resources.displayMetrics)

    private val barH = dp(46f)
    private val topPad = dp(4f)
    private val keyH = dp(42f)
    private val rowGap = dp(12f)
    private val keyGap = dp(6f)
    private val sidePad = dp(3f)
    private val radius = dp(5f)
    private val stripH = dp(44f)
    private var bottomInset = 0

    private data class KeyRect(val key: Key, val rect: RectF, val row: Int)

    private val rects = mutableListOf<KeyRect>()
    private val rowBands = mutableListOf<Triple<Int, Float, Float>>()

    // ---------- paints ----------
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val tmp = RectF()
    private val path = Path()
    private val fontRegular: Typeface = try { ResourcesCompat.getFont(context, R.font.inter_regular) ?: Typeface.DEFAULT } catch (_: Exception) { Typeface.DEFAULT }
    private val fontMedium: Typeface = try { ResourcesCompat.getFont(context, R.font.inter_medium) ?: Typeface.DEFAULT } catch (_: Exception) { Typeface.DEFAULT }

    // ---------- touch ----------
    private val pressed = SparseArray<KeyRect>()
    private val repeatHandler = Handler(Looper.getMainLooper())
    private var deleteRepeats = 0
    private val deleteRepeat = object : Runnable {
        override fun run() {
            listener?.onDelete()
            deleteRepeats++
            repeatHandler.postDelayed(this, if (deleteRepeats > 12) 45L else 90L)
        }
    }
    private var trackpad = false
    private var trackpadX = 0f
    private var spacePointer = -1
    private val startTrackpad = Runnable {
        trackpad = true
        if (hapticsOn) performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        invalidate()
    }

    init {
        setDarkTheme(false)
    }

    fun setMode(m: KbMode) {
        mode = m
        if (m == KbMode.EMOJI) emojiPage = emojiPage.coerceIn(0, KeyLayouts.emojiPages - 1)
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
        val h = barH + topPad + 4 * keyH + 3 * rowGap + dp(6f) + stripH + bottomInset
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

        // suggestion bar: 3 equal slots (row -1)
        val slotW = w / 3f
        for (i in 0..2) rects += KeyRect(Key("", KeyType.SUGGEST, 1f, i), RectF(i * slotW, 0f, (i + 1) * slotW, barH), -1)
        rowBands += Triple(-1, 0f, barH)

        val unit = (w - 2 * sidePad) / 10f
        var y = barH + topPad
        KeyLayouts.rows(mode, emojiPage).forEachIndexed { r, row ->
            var x = sidePad
            for (k in row) {
                val kw = unit * k.weight
                if (k.type != KeyType.SPACER) rects += KeyRect(k, RectF(x + keyGap / 2, y, x + kw - keyGap / 2, y + keyH), r)
                x += kw
            }
            rowBands += Triple(r, y - rowGap / 2, y + keyH + rowGap / 2)
            y += keyH + rowGap
        }
        // globe / hide strip (row 4)
        val stripTop = y - rowGap + dp(6f)
        rects += KeyRect(Key("globe", KeyType.GLOBE), RectF(dp(8f), stripTop, dp(64f), stripTop + stripH), 4)
        rects += KeyRect(Key("hide", KeyType.HIDE), RectF(w - dp(64f), stripTop, w - dp(8f), stripTop + stripH), 4)
        rowBands += Triple(4, stripTop, stripTop + stripH + bottomInset)
    }

    private fun keyAt(px: Float, py: Float): KeyRect? {
        if (rects.isEmpty()) return null
        val band = rowBands.firstOrNull { py >= it.second && py < it.third }?.first
            ?: if (py < barH) -1 else 3
        val candidates = rects.filter { it.row == band }
        if (candidates.isEmpty()) return null
        if (band == 4) return candidates.firstOrNull { px >= it.rect.left - dp(20f) && px <= it.rect.right + dp(20f) }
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
        val pressedKeys = HashSet<KeyRect>()
        for (i in 0 until pressed.size()) pressed.valueAt(i)?.let { pressedKeys += it }

        drawSuggestionBar(canvas, pressedKeys)
        for (kr in rects) {
            when (kr.row) {
                -1 -> Unit
                4 -> drawStripIcon(canvas, kr, kr in pressedKeys)
                else -> drawKey(canvas, kr, kr in pressedKeys)
            }
        }
        if (!trackpad) {
            for (i in 0 until pressed.size()) {
                val kr = pressed.valueAt(i) ?: continue
                if (kr.key.type == KeyType.CHAR) drawBalloon(canvas, kr)
            }
        }
    }

    private fun drawSuggestionBar(canvas: Canvas, pressedKeys: Set<KeyRect>) {
        val slotW = width / 3f
        fill.color = dividerColor
        for (i in 1..2) {
            if (suggestions.getOrNull(i - 1).isNullOrEmpty() && suggestions.getOrNull(i).isNullOrEmpty()) continue
            canvas.drawRect(i * slotW - dp(0.5f), barH * 0.28f, i * slotW + dp(0.5f), barH * 0.72f, fill)
        }
        for (kr in rects) {
            if (kr.row != -1) continue
            val s = suggestions.getOrNull(kr.key.index).orEmpty()
            if (s.isEmpty()) continue
            if (kr in pressedKeys) {
                fill.color = if (dark) Color.argb(60, 255, 255, 255) else Color.argb(150, 255, 255, 255)
                tmp.set(kr.rect.left + dp(4f), dp(5f), kr.rect.right - dp(4f), barH - dp(5f))
                canvas.drawRoundRect(tmp, dp(8f), dp(8f), fill)
            }
            text.color = textColor
            text.typeface = if (kr.key.index == highlightSlot) fontMedium else fontRegular
            text.textSize = sp(16f)
            var label = s
            while (label.length > 3 && text.measureText(label) > slotW - dp(14f)) label = label.dropLast(2) + "…"
            drawCentered(canvas, label, kr.rect.centerX(), barH / 2)
        }
    }

    private fun isFn(k: Key) = k.type != KeyType.CHAR && k.type != KeyType.SPACE && k.type != KeyType.EMOJI

    private fun drawKey(canvas: Canvas, kr: KeyRect, isPressed: Boolean) {
        val k = kr.key
        val r = kr.rect
        if (k.type == KeyType.EMOJI) {
            if (isPressed) {
                fill.color = if (dark) Color.argb(50, 255, 255, 255) else Color.argb(60, 0, 0, 0)
                canvas.drawRoundRect(r, dp(8f), dp(8f), fill)
            }
            text.textSize = sp(27f)
            text.typeface = Typeface.DEFAULT
            text.color = textColor
            drawCentered(canvas, k.label, r.centerX(), r.centerY())
            return
        }
        var color = if (isFn(k)) fnKeyColor else keyColor
        if (k.type == KeyType.RETURN && returnIsAction) color = accentBlue
        if (k.type == KeyType.SHIFT && (shifted || capsLock)) color = keyColor
        if (isPressed) color = if (k.type == KeyType.CHAR || k.type == KeyType.SPACE) fnKeyColor else keyColor
        if (trackpad) color = if (k.type == KeyType.SPACE) fnKeyColor else color

        fill.color = shadowColor
        tmp.set(r.left, r.top + dp(1f), r.right, r.bottom + dp(1f))
        canvas.drawRoundRect(tmp, radius, radius, fill)
        fill.color = color
        canvas.drawRoundRect(r, radius, radius, fill)
        if (trackpad) return // iOS hides labels while the space bar works as a trackpad

        val fg = if (k.type == KeyType.RETURN && returnIsAction) Color.WHITE else textColor
        val cx = r.centerX()
        val cy = r.centerY()
        text.color = fg
        when (k.type) {
            KeyType.CHAR -> {
                val label = if (mode == KbMode.ABC && (shifted || capsLock)) k.label.uppercase() else k.label
                text.typeface = fontRegular
                text.textSize = if (mode == KbMode.ABC) sp(24f) else sp(22f)
                drawCentered(canvas, label, cx, cy - dp(1.5f))
            }
            KeyType.SHIFT -> drawShift(canvas, cx, cy, fg)
            KeyType.DELETE -> drawDelete(canvas, cx, cy, fg)
            KeyType.TO_EMOJI -> drawSmiley(canvas, cx, cy, fg)
            else -> {
                text.typeface = fontRegular
                text.textSize = sp(16f)
                drawCentered(canvas, if (k.type == KeyType.RETURN) returnLabel else k.label, cx, cy)
            }
        }
    }

    private fun drawStripIcon(canvas: Canvas, kr: KeyRect, isPressed: Boolean) {
        val r = kr.rect
        val color = if (isPressed) (if (dark) Color.WHITE else Color.BLACK) else (if (dark) Color.rgb(200, 200, 205) else Color.rgb(80, 82, 88))
        val cx = r.centerX()
        val cy = r.top + dp(20f)
        if (kr.key.type == KeyType.GLOBE) drawGlobe(canvas, cx, cy, color) else drawChevron(canvas, cx, cy, color)
    }

    private fun drawCentered(canvas: Canvas, s: String, cx: Float, cy: Float) {
        val fm = text.fontMetrics
        canvas.drawText(s, cx, cy - (fm.ascent + fm.descent) / 2f, text)
    }

    /** iPhone key preview: rounded head joined to the key by a curved neck. */
    private fun drawBalloon(canvas: Canvas, kr: KeyRect) {
        val r = kr.rect
        val headW = r.width() + dp(22f)
        val headH = keyH + dp(4f)
        var left = r.centerX() - headW / 2
        left = max(dp(1f), min(left, width - dp(1f) - headW))
        val headTop = (r.top - headH - dp(4f)).coerceAtLeast(0f)
        val headBottom = headTop + headH
        val neck = dp(10f)

        fun shape(dy: Float) {
            path.reset()
            path.addRoundRect(RectF(left, headTop + dy, left + headW, headBottom + dy), dp(11f), dp(11f), Path.Direction.CW)
            val n = Path()
            n.moveTo(left, headBottom - dp(6f) + dy)
            n.cubicTo(left, headBottom + neck * 0.4f + dy, r.left, r.top - neck * 0.4f + dy, r.left, r.top + dp(4f) + dy)
            n.lineTo(r.right, r.top + dp(4f) + dy)
            n.cubicTo(r.right, r.top - neck * 0.4f + dy, left + headW, headBottom + neck * 0.4f + dy, left + headW, headBottom - dp(6f) + dy)
            n.close()
            path.addPath(n)
            path.addRoundRect(RectF(r.left, r.top + dy, r.right, r.bottom + dy), radius, radius, Path.Direction.CW)
        }
        fill.color = shadowColor
        shape(dp(1f))
        canvas.drawPath(path, fill)
        fill.color = keyColor
        shape(0f)
        canvas.drawPath(path, fill)

        val label = if (mode == KbMode.ABC && (shifted || capsLock)) kr.key.label.uppercase() else kr.key.label
        text.color = textColor
        text.typeface = fontRegular
        text.textSize = sp(36f)
        drawCentered(canvas, label, left + headW / 2, headTop + headH / 2)
    }

    private fun drawShift(canvas: Canvas, cx: Float, cy: Float, color: Int) {
        val s = dp(19f)
        path.reset()
        path.moveTo(cx, cy - s * 0.52f)
        path.lineTo(cx + s * 0.5f, cy + s * 0.02f)
        path.lineTo(cx + s * 0.22f, cy + s * 0.02f)
        path.lineTo(cx + s * 0.22f, cy + s * 0.4f)
        path.lineTo(cx - s * 0.22f, cy + s * 0.4f)
        path.lineTo(cx - s * 0.22f, cy + s * 0.02f)
        path.lineTo(cx - s * 0.5f, cy + s * 0.02f)
        path.close()
        if (shifted || capsLock) {
            fill.color = color
            canvas.drawPath(path, fill)
        } else {
            stroke.color = color
            stroke.strokeWidth = dp(1.5f)
            canvas.drawPath(path, stroke)
        }
        if (capsLock) {
            fill.color = color
            tmp.set(cx - s * 0.22f, cy + s * 0.52f, cx + s * 0.22f, cy + s * 0.64f)
            canvas.drawRoundRect(tmp, dp(1f), dp(1f), fill)
        }
    }

    private fun drawDelete(canvas: Canvas, cx: Float, cy: Float, color: Int) {
        val s = dp(21f)
        path.reset()
        path.moveTo(cx - s * 0.55f, cy)
        path.lineTo(cx - s * 0.22f, cy - s * 0.34f)
        path.lineTo(cx + s * 0.5f, cy - s * 0.34f)
        path.quadTo(cx + s * 0.56f, cy - s * 0.34f, cx + s * 0.56f, cy - s * 0.26f)
        path.lineTo(cx + s * 0.56f, cy + s * 0.26f)
        path.quadTo(cx + s * 0.56f, cy + s * 0.34f, cx + s * 0.5f, cy + s * 0.34f)
        path.lineTo(cx - s * 0.22f, cy + s * 0.34f)
        path.close()
        stroke.color = color
        stroke.strokeWidth = dp(1.5f)
        canvas.drawPath(path, stroke)
        val xc = cx + s * 0.14f
        val d = s * 0.13f
        canvas.drawLine(xc - d, cy - d, xc + d, cy + d, stroke)
        canvas.drawLine(xc - d, cy + d, xc + d, cy - d, stroke)
    }

    private fun drawSmiley(canvas: Canvas, cx: Float, cy: Float, color: Int) {
        val rr = dp(10f)
        stroke.color = color
        stroke.strokeWidth = dp(1.5f)
        canvas.drawCircle(cx, cy, rr, stroke)
        fill.color = color
        canvas.drawCircle(cx - rr * 0.35f, cy - rr * 0.25f, dp(1.4f), fill)
        canvas.drawCircle(cx + rr * 0.35f, cy - rr * 0.25f, dp(1.4f), fill)
        canvas.drawArc(RectF(cx - rr * 0.5f, cy - rr * 0.25f, cx + rr * 0.5f, cy + rr * 0.55f), 20f, 140f, false, stroke)
    }

    private fun drawGlobe(canvas: Canvas, cx: Float, cy: Float, color: Int) {
        val rr = dp(11f)
        stroke.color = color
        stroke.strokeWidth = dp(1.5f)
        canvas.drawCircle(cx, cy, rr, stroke)
        canvas.drawOval(RectF(cx - rr * 0.45f, cy - rr, cx + rr * 0.45f, cy + rr), stroke)
        canvas.drawLine(cx - rr, cy, cx + rr, cy, stroke)
        canvas.drawLine(cx - rr * 0.86f, cy - rr * 0.5f, cx + rr * 0.86f, cy - rr * 0.5f, stroke)
        canvas.drawLine(cx - rr * 0.86f, cy + rr * 0.5f, cx + rr * 0.86f, cy + rr * 0.5f, stroke)
    }

    private fun drawChevron(canvas: Canvas, cx: Float, cy: Float, color: Int) {
        stroke.color = color
        stroke.strokeWidth = dp(1.8f)
        val s = dp(7f)
        canvas.drawLine(cx - s, cy - s * 0.4f, cx, cy + s * 0.5f, stroke)
        canvas.drawLine(cx, cy + s * 0.5f, cx + s, cy - s * 0.4f, stroke)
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
                    onPress(kr, e.getX(i), e.getPointerId(i))
                }
            }
            MotionEvent.ACTION_MOVE -> {
                for (i in 0 until e.pointerCount) {
                    val id = e.getPointerId(i)
                    val cur = pressed.get(id) ?: continue
                    if (trackpad && id == spacePointer) {
                        val step = dp(9f)
                        while (abs(e.getX(i) - trackpadX) >= step) {
                            val right = e.getX(i) > trackpadX
                            listener?.onCursor(right)
                            trackpadX += if (right) step else -step
                        }
                        continue
                    }
                    if (cur.key.type == KeyType.CHAR) {
                        val kr = keyAt(e.getX(i), e.getY(i))
                        if (kr != null && kr.key.type == KeyType.CHAR && kr != cur) pressed.put(id, kr)
                    } else if (cur.key.type == KeyType.DELETE) {
                        if (e.getY(i) < cur.rect.top - keyH || abs(e.getX(i) - cur.rect.centerX()) > cur.rect.width() * 2) {
                            repeatHandler.removeCallbacks(deleteRepeat)
                        }
                    } else if (cur.key.type == KeyType.SPACE && abs(e.getX(i) - trackpadX) > dp(18f) && !trackpad) {
                        repeatHandler.removeCallbacks(startTrackpad)
                        startTrackpad.run()
                    }
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> {
                val id = e.getPointerId(e.actionIndex)
                val kr = pressed.get(id)
                pressed.remove(id)
                if (kr != null) onRelease(kr, id)
            }
            MotionEvent.ACTION_CANCEL -> {
                pressed.clear()
                repeatHandler.removeCallbacks(deleteRepeat)
                repeatHandler.removeCallbacks(startTrackpad)
                trackpad = false
            }
        }
        invalidate()
        return true
    }

    private fun feedback(type: KeyType) {
        if (hapticsOn) performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
        listener?.onKeyFeedback(type)
    }

    private fun onPress(kr: KeyRect, x: Float, pointer: Int) {
        val k = kr.key
        if (k.type == KeyType.SPACER) return
        if (k.type == KeyType.SUGGEST && suggestions.getOrNull(k.index).isNullOrEmpty()) return
        feedback(k.type)
        when (k.type) {
            KeyType.DELETE -> {
                listener?.onDelete()
                deleteRepeats = 0
                repeatHandler.postDelayed(deleteRepeat, 420L)
            }
            KeyType.SHIFT -> {
                val now = System.currentTimeMillis()
                when {
                    now - lastShiftTap < 320 -> { capsLock = true; shifted = true }
                    capsLock -> { capsLock = false; shifted = false }
                    else -> shifted = !shifted
                }
                lastShiftTap = now
            }
            KeyType.SPACE -> {
                spacePointer = pointer
                trackpadX = x
                repeatHandler.postDelayed(startTrackpad, 380L)
            }
            else -> Unit
        }
    }

    private fun onRelease(kr: KeyRect, pointer: Int) {
        val k = kr.key
        val l = listener ?: return
        when (k.type) {
            KeyType.CHAR -> {
                val out = if (mode == KbMode.ABC && (shifted || capsLock)) k.label.uppercase() else k.label
                l.onText(out)
                if (shifted && !capsLock) shifted = false
                if (mode != KbMode.ABC && k.label == "'") setMode(KbMode.ABC)
            }
            KeyType.SPACE -> {
                repeatHandler.removeCallbacks(startTrackpad)
                if (trackpad && pointer == spacePointer) {
                    trackpad = false
                } else {
                    l.onSpace()
                    if (mode == KbMode.NUM || mode == KbMode.SYM) setMode(KbMode.ABC)
                }
                spacePointer = -1
            }
            KeyType.EMOJI -> l.onText(k.label)
            KeyType.RETURN -> l.onReturn()
            KeyType.DELETE -> repeatHandler.removeCallbacks(deleteRepeat)
            KeyType.TO_NUM -> setMode(KbMode.NUM)
            KeyType.TO_SYM -> setMode(KbMode.SYM)
            KeyType.TO_ABC -> setMode(KbMode.ABC)
            KeyType.TO_EMOJI -> setMode(KbMode.EMOJI)
            KeyType.PAGE_PREV -> { emojiPage = if (emojiPage == 0) KeyLayouts.emojiPages - 1 else emojiPage - 1; layoutKeys() }
            KeyType.PAGE_NEXT -> { emojiPage = (emojiPage + 1) % KeyLayouts.emojiPages; layoutKeys() }
            KeyType.GLOBE -> l.onGlobe()
            KeyType.HIDE -> l.onHide()
            KeyType.SUGGEST -> if (!suggestions.getOrNull(k.index).isNullOrEmpty()) l.onSuggestion(k.index)
            KeyType.PASTE -> l.onPaste()
            KeyType.LEFT -> l.onCursor(false)
            KeyType.RIGHT -> l.onCursor(true)
            KeyType.SHIFT, KeyType.SPACER -> Unit
        }
    }

    override fun onDetachedFromWindow() {
        repeatHandler.removeCallbacksAndMessages(null)
        super.onDetachedFromWindow()
    }
}

package com.aibokey.keyboard.keyboard

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.os.Bundle
import android.util.TypedValue
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import androidx.customview.widget.ExploreByTouchHelper
import com.aibokey.keyboard.R

/**
 * Lightweight canvas-drawn key grid. Key geometry is computed once per layout/size change; touch and draw
 * paths allocate nothing per event.
 */
class KeyboardView(context: Context) : View(context) {

    fun interface Listener {
        fun onKey(key: Key)

        /** A key was held instead of tapped. Only keys with a long-press action report this (see [longPressEnabled]). */
        fun onLongPress(key: Key) {}

        /** Space-bar cursor gesture: move the cursor [dx] characters and [dy] lines (negative = left / up). */
        fun onCursorMove(dx: Int, dy: Int) {}

        /**
         * Backspace slide gesture: select the [words] words before the cursor, ready to delete (0 = select nothing).
         * Called again whenever the finger moves further or back.
         */
        fun onDeleteWords(words: Int) {}

        /** Backspace slide gesture ended: delete what [onDeleteWords] selected. */
        fun onDeleteCommit() {}

        /** Backspace tapped while Shift is held down: delete the character after the cursor. */
        fun onForwardDelete() {}
    }

    var listener: Listener? = null
    var hapticsEnabled = true

    /** Letters offered when a key is held (shown text); empty for keys without variants. */
    var variants: (Key) -> List<String> = { emptyList() }

    /** Called with the key and the index into [variants] the user picked by long-press. */
    var onVariant: ((Key, Int) -> Unit)? = null

    /** Draw the Sinhala letter hint in the corner of QWERTY keys while typing Singlish. */
    var showHints = true
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }

    private var layout: KeyboardLayout? = null
    private var model: KeyboardModel? = null
    private var enterAction = EditorInfo.IME_ACTION_NONE
    private var boundShift: ShiftState? = null
    private var boundScript: Script? = null

    private var keyRects: Array<RectF> = emptyArray()
    private var keys: Array<Key> = emptyArray()
    private var rowCount = 0

    private val dp = context.resources.displayMetrics.density
    private var keyHeightPx = 52 * dp
    private val gapPx = 6 * dp
    private val radiusPx = 14 * dp
    private val labelInsetPx = 3 * dp
    private val shadowOffsetPx = 2.5f * dp

    private val keyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = color(R.color.kb_key) }
    private val modifierPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = color(R.color.kb_key_modifier) }
    private val pressedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = color(R.color.kb_key_pressed) }
    private val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = color(R.color.kb_accent) }
    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = color(R.color.kb_key_shadow) }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = color(R.color.kb_key_text)
        textAlign = Paint.Align.CENTER
        textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 22f, resources.displayMetrics)
    }
    private val smallTextPaint = Paint(textPaint).apply {
        textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 14f, resources.displayMetrics)
    }
    private val spaceTextPaint = Paint(textPaint).apply {
        color = color(R.color.kb_secondary_text)
        textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 13f, resources.displayMetrics)
    }
    private val hintPaint = Paint(textPaint).apply {
        color = color(R.color.kb_secondary_text)
        textAlign = Paint.Align.RIGHT
        textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 11f, resources.displayMetrics)
    }
    private val tmpRect = RectF()
    private val iconBounds = Rect()

    private val textColor = color(R.color.kb_key_text)
    private val onAccentColor = color(R.color.kb_on_accent)
    private val icBackspace = icon(R.drawable.ic_backspace)
    private val icShift = icon(R.drawable.ic_shift)
    private val icShiftOn = icon(R.drawable.ic_shift_filled)
    private val icEmoji = icon(R.drawable.ic_emoji)
    private val icEnter = icon(R.drawable.ic_enter)
    private val icSearch = icon(R.drawable.ic_search)
    private val icSend = icon(R.drawable.ic_send)
    private val icNext = icon(R.drawable.ic_next)
    private val icPrevious = icon(R.drawable.ic_previous)
    private val icDone = icon(R.drawable.ic_done)

    // The space bar names the script being typed, so it is not confused with the translation languages.
    private val spaceLatin = context.getString(R.string.kb_space_latin)
    private val spaceSinglish = context.getString(R.string.kb_space_singlish)
    private val spaceSinglishLatin = context.getString(R.string.kb_space_singlish_latin)

    // Up to 4 simultaneous pointers is plenty for typing.
    private val pointerKey = IntArray(MAX_POINTERS) { -1 }
    private val pointerIds = IntArray(MAX_POINTERS) { -1 }
    // Latest finger position per pointer slot, so a key press can report where on the key it landed.
    private val pointerX = FloatArray(MAX_POINTERS)
    private val pointerY = FloatArray(MAX_POINTERS)

    /**
     * Where the last fired key was touched, relative to its centre in key widths/heights (0, 0 = dead centre).
     * Read by the listener during onKey; used by autocorrect to tell a near-miss from a deliberate key.
     */
    var lastTapDx = 0f
        private set
    var lastTapDy = 0f
        private set

    // Long-press variant bar: drawn on this canvas above the held key (no popup window).
    private var variantSlot = -1
    private var variantKey = -1
    private var variantLabels: List<String> = emptyList()
    private var variantSelected = 0
    private var variantCell = 0f
    private val variantBar = RectF()
    private val openVariants = Runnable { showVariants() }
    private val isShowingVariants: Boolean get() = variantKey >= 0

    private val repeatBackspace = object : Runnable {
        override fun run() {
            val index = keys.indexOfFirst { it.type == KeyType.BACKSPACE }
            if (index >= 0 && pointerKey.contains(index)) {
                if (forwardDelete) listener?.onForwardDelete() else fire(index, haptic = false)
                postDelayed(this, REPEAT_INTERVAL_MS)
            }
        }
    }

    // ---- Gestures (all on the finger that pressed the key; other fingers keep typing normally) ----

    /** Space bar: the slot holding it, where the finger started, and whether it now moves the cursor. */
    private var spaceSlot = -1
    private var cursorMode = false
    private var anchorX = 0f
    private var anchorY = 0f
    private val enterCursorMode = Runnable { startCursorMode() }

    /** Backspace: the slot holding it, where it started, and how many words the slide has selected. */
    private var backspaceSlot = -1
    private var backspaceStartX = 0f
    private var deleting = false
    private var deleteWords = 0

    /** Backspace pressed while another finger holds Shift: deletes forward; Shift is then a modifier, not a tap. */
    private var forwardDelete = false
    private var shiftModifierSlot = -1

    private val slidePx get() = SLIDE_START_DP * dp
    private val cursorStepPx get() = CURSOR_STEP_DP * dp
    private val wordStepPx get() = WORD_STEP_DP * dp

    private var longPressSlot = -1
    private val longPress = Runnable {
        val slot = longPressSlot
        longPressSlot = -1
        val index = if (slot >= 0) pointerKey[slot] else -1
        if (index >= 0) {
            // The key is done: lifting the finger must not also count as a tap.
            pointerKey[slot] = -1
            pointerIds[slot] = -1
            if (hapticsEnabled) performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            listener?.onLongPress(keys[index])
            invalidate()
        }
    }

    private val a11y = KeyAccessibilityHelper()

    /**
     * Whether holding the script key reports [Listener.onLongPress] (used to switch to another keyboard).
     * While off, holding the key is an ordinary tap.
     */
    var longPressEnabled = false
        set(value) {
            if (field == value) return
            field = value
            a11y.invalidateRoot()
        }

    init {
        ViewCompat.setAccessibilityDelegate(this, a11y)
        isFocusable = false
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES
    }

    fun setKeyHeightDp(heightDp: Int) {
        keyHeightPx = heightDp * dp
        requestLayout()
    }

    /**
     * How many rows of keys tall the keyboard is (5 with the number row). A layout with fewer rows (the symbols)
     * gets taller keys in the same height, so switching layouts never changes the keyboard's size.
     */
    var heightInRows: Int = 4
        set(value) {
            if (field == value) return
            field = value
            computeGeometry(width)
            requestLayout()
        }

    /** The height this view asks for. Other panels shown in its place use the same, so the keyboard never jumps. */
    fun desiredHeightPx(): Int =
        (rowCount.coerceAtLeast(heightInRows) * keyHeightPx + gapPx).toInt() + paddingTop + paddingBottom

    /** The height of one row in the current layout. */
    private fun rowHeightPx(): Float {
        val rows = (layout?.rows?.size ?: 4).coerceAtLeast(1)
        return keyHeightPx * rows.coerceAtLeast(heightInRows) / rows
    }

    fun bind(layout: KeyboardLayout, model: KeyboardModel, enterAction: Int) {
        val layoutChanged = this.layout !== layout
        val labelsChanged = layoutChanged || model.shift != boundShift || enterAction != this.enterAction ||
            model.script != boundScript
        boundScript = model.script
        this.layout = layout
        this.model = model
        this.enterAction = enterAction
        boundShift = model.shift
        if (layoutChanged) {
            keys = layout.rows.flatten().toTypedArray()
            val rowsChanged = rowCount != layout.rows.size
            rowCount = layout.rows.size
            computeGeometry(width)
            if (rowsChanged) requestLayout()
        }
        // Key descriptions depend on shift state and the editor action, not just the layout.
        if (labelsChanged) a11y.invalidateRoot()
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), desiredHeightPx())
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        computeGeometry(w)
    }

    private fun computeGeometry(width: Int) {
        val layout = layout ?: return
        if (width <= 0) return
        val rects = ArrayList<RectF>(keys.size)
        var y = paddingTop + gapPx / 2
        val usable = width - paddingLeft - paddingRight
        // Rows narrower than the widest row (e.g. the 9-key home row) are centred.
        val maxWeight = layout.rows.maxOf { row -> row.sumOf { it.width.toDouble() } }.toFloat()
        val unit = usable / maxWeight
        val rowHeight = rowHeightPx()
        for (row in layout.rows) {
            val rowWeight = row.sumOf { it.width.toDouble() }.toFloat()
            var x = paddingLeft + (usable - rowWeight * unit) / 2
            for (key in row) {
                val w = key.width * unit
                rects += RectF(x, y, x + w, y + rowHeight)
                x += w
            }
            y += rowHeight
        }
        keyRects = rects.toTypedArray()
    }

    override fun onDraw(canvas: Canvas) {
        val model = model ?: return
        for (i in keys.indices) {
            val key = keys[i]
            val r = keyRects.getOrNull(i) ?: continue
            tmpRect.set(r.left + gapPx / 2, r.top + gapPx / 2, r.right - gapPx / 2, r.bottom - gapPx / 2)
            val pressed = pointerKey.contains(i)
            val accent = key.type == KeyType.ENTER || (key.type == KeyType.SHIFT && model.shift == ShiftState.LOCKED)
            val paint = when {
                pressed -> pressedPaint
                accent -> accentPaint
                key.isModifier -> modifierPaint
                else -> keyPaint
            }
            tmpRect.offset(0f, shadowOffsetPx)
            canvas.drawRoundRect(tmpRect, radiusPx, radiusPx, shadowPaint)
            tmpRect.offset(0f, -shadowOffsetPx)
            canvas.drawRoundRect(tmpRect, radiusPx, radiusPx, paint)
            val tint = if (accent && !pressed) onAccentColor else textColor

            val icon = when (key.type) {
                KeyType.BACKSPACE -> icBackspace
                KeyType.SHIFT -> if (model.shift == ShiftState.OFF) icShift else icShiftOn
                KeyType.ENTER -> enterIcon()
                KeyType.EMOJI -> icEmoji
                else -> null
            }
            if (icon != null) {
                val size = (24 * dp).toInt()
                val cx = tmpRect.centerX().toInt()
                val cy = tmpRect.centerY().toInt()
                iconBounds.set(cx - size / 2, cy - size / 2, cx + size / 2, cy + size / 2)
                icon.bounds = iconBounds
                icon.setTint(tint)
                icon.draw(canvas)
            } else if (key.type == KeyType.SPACE) {
                val spaceLabel = when (model.script) {
                    Script.LATIN -> spaceLatin
                    Script.SINGLISH -> spaceSinglish
                    Script.SINGLISH_LATIN -> spaceSinglishLatin
                }
                drawLabel(canvas, spaceLabel, spaceTextPaint)
            } else {
                val label = model.label(key)
                val p = if (label.length > 2 || key.isModifier) smallTextPaint else textPaint
                p.color = tint
                drawLabel(canvas, label, p)
                run {
                    // Sinhala letter in Singlish (if hints are on), otherwise the digit a top-row key types when held.
                    val hint = (if (showHints) model.hint(key) else null) ?: model.digitHint(key)
                    if (hint != null) {
                        canvas.drawText(hint, tmpRect.right - 5 * dp, tmpRect.top - hintPaint.ascent() + 3 * dp, hintPaint)
                    }
                }
            }
        }
        drawVariants(canvas)
    }

    private fun drawVariants(canvas: Canvas) {
        if (!isShowingVariants) return
        tmpRect.set(variantBar)
        tmpRect.offset(0f, shadowOffsetPx)
        canvas.drawRoundRect(tmpRect, radiusPx, radiusPx, shadowPaint)
        canvas.drawRoundRect(variantBar, radiusPx, radiusPx, keyPaint)
        for (i in variantLabels.indices) {
            val left = variantBar.left + i * variantCell
            tmpRect.set(left + gapPx / 2, variantBar.top + gapPx / 2, left + variantCell - gapPx / 2, variantBar.bottom - gapPx / 2)
            val selected = i == variantSelected
            if (selected) canvas.drawRoundRect(tmpRect, radiusPx, radiusPx, accentPaint)
            textPaint.color = if (selected) onAccentColor else textColor
            val baseline = tmpRect.centerY() - (textPaint.descent() + textPaint.ascent()) / 2
            canvas.drawText(variantLabels[i], tmpRect.centerX(), baseline, textPaint)
        }
        textPaint.color = textColor
    }

    /** Opens the variant bar for the key held by [variantSlot], if it has variants. */
    private fun showVariants() {
        val slot = variantSlot
        variantSlot = -1
        if (slot < 0) return
        val index = pointerKey[slot]
        if (index < 0) return
        val labels = variants(keys[index])
        if (labels.size < 2) return
        val keyRect = keyRects[index]
        variantKey = index
        variantLabels = labels
        variantSelected = 0
        variantCell = keyRect.width().coerceAtLeast(40 * dp)
        val total = variantCell * labels.size
        val maxLeft = (width - paddingRight - total).coerceAtLeast(paddingLeft.toFloat())
        val left = (keyRect.centerX() - total / 2).coerceIn(paddingLeft.toFloat(), maxLeft)
        val top = (keyRect.top - keyHeightPx).coerceAtLeast(0f)
        variantBar.set(left, top, left + total, top + keyHeightPx)
        if (hapticsEnabled) performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        invalidate()
    }

    private fun closeVariants() {
        variantKey = -1
        variantLabels = emptyList()
        invalidate()
    }

    private fun cancelVariantTimer() {
        removeCallbacks(openVariants)
        variantSlot = -1
    }

    /** While the variant bar is open, the holding finger picks a letter; other fingers are ignored. */
    private fun onVariantTouch(event: MotionEvent): Boolean {
        val slot = pointerKey.indexOf(variantKey)
        val pointerIndex = if (slot >= 0) event.findPointerIndex(pointerIds[slot]) else -1
        when (event.actionMasked) {
            MotionEvent.ACTION_MOVE -> if (pointerIndex >= 0) {
                val picked = ((event.getX(pointerIndex) - variantBar.left) / variantCell).toInt()
                    .coerceIn(0, variantLabels.size - 1)
                if (picked != variantSelected) {
                    variantSelected = picked
                    invalidate()
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> {
                if (event.actionMasked == MotionEvent.ACTION_UP || event.actionIndex == pointerIndex) {
                    val key = keys[variantKey]
                    val choice = variantSelected
                    closeVariants()
                    clearPointers()
                    onVariant?.invoke(key, choice)
                }
            }
            MotionEvent.ACTION_CANCEL -> {
                closeVariants()
                clearPointers()
            }
        }
        return true
    }

    /** Draws [label] centred in [tmpRect]. A label wider than its key (narrow screen, large font) is scaled to fit. */
    private fun drawLabel(canvas: Canvas, label: String, paint: Paint) {
        val size = paint.textSize
        val available = tmpRect.width() - 2 * labelInsetPx
        val width = paint.measureText(label)
        if (available > 0 && width > available) paint.textSize = size * available / width
        val baseline = tmpRect.centerY() - (paint.descent() + paint.ascent()) / 2
        canvas.drawText(label, tmpRect.centerX(), baseline, paint)
        paint.textSize = size
    }

    /** The Enter key shows what it will do in this field, not always a return arrow. */
    private fun enterIcon(): Drawable = when (enterAction) {
        EditorInfo.IME_ACTION_SEARCH -> icSearch
        EditorInfo.IME_ACTION_SEND -> icSend
        EditorInfo.IME_ACTION_GO, EditorInfo.IME_ACTION_NEXT -> icNext
        EditorInfo.IME_ACTION_PREVIOUS -> icPrevious
        EditorInfo.IME_ACTION_DONE -> icDone
        else -> icEnter
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (isShowingVariants) return onVariantTouch(event)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                disarmLongPress()
                cancelVariantTimer()
                val idx = event.actionIndex
                val keyIndex = keyAt(event.getX(idx), event.getY(idx))
                // Shift held by another finger + Backspace = forward delete (Shift stays held, as a modifier).
                val heldShift = if (keyIndex >= 0 && keys[keyIndex].type == KeyType.BACKSPACE) {
                    (0 until MAX_POINTERS).firstOrNull { pointerKey[it] >= 0 && keys[pointerKey[it]].type == KeyType.SHIFT }
                } else {
                    null
                }
                if (heldShift != null) shiftModifierSlot = heldShift
                // Rolling typing: a new finger commits any key still held by another finger, except a gesture in
                // progress and a Shift used as a modifier.
                for (slot in 0 until MAX_POINTERS) {
                    val k = pointerKey[slot]
                    if (k < 0 || keys[k].type == KeyType.BACKSPACE || slot == shiftModifierSlot) continue
                    if (slot == spaceSlot && cursorMode) continue
                    if (slot == spaceSlot) endSpaceGesture()
                    fire(k, slot = slot)
                    pointerKey[slot] = -1
                    pointerIds[slot] = -1
                }
                val slot = pointerIds.indexOf(-1)
                if (keyIndex >= 0 && slot >= 0) {
                    pointerIds[slot] = event.getPointerId(idx)
                    pointerKey[slot] = keyIndex
                    pointerX[slot] = event.getX(idx)
                    pointerY[slot] = event.getY(idx)
                    val type = keys[keyIndex].type
                    if (type == KeyType.BACKSPACE) {
                        backspaceSlot = slot
                        backspaceStartX = event.getX(idx)
                        forwardDelete = heldShift != null
                        if (forwardDelete) {
                            if (hapticsEnabled) performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                            listener?.onForwardDelete()
                        } else {
                            fire(keyIndex)
                        }
                        postDelayed(repeatBackspace, REPEAT_START_MS)
                    } else if (type == KeyType.SPACE && spaceSlot < 0) {
                        spaceSlot = slot
                        anchorX = event.getX(idx)
                        anchorY = event.getY(idx)
                        postDelayed(enterCursorMode, CURSOR_HOLD_MS)
                    } else if (hasLongPress(keys[keyIndex])) {
                        longPressSlot = slot
                        postDelayed(longPress, LONG_PRESS_MS)
                    } else if ((type == KeyType.CHAR || type == KeyType.SCRIPT) && variants(keys[keyIndex]).size > 1) {
                        variantSlot = slot
                        postDelayed(openVariants, VARIANT_PRESS_MS)
                    }
                }
                invalidate()
            }
            MotionEvent.ACTION_MOVE -> {
                for (i in 0 until event.pointerCount) {
                    val slot = pointerIds.indexOf(event.getPointerId(i))
                    if (slot < 0) continue
                    val current = pointerKey[slot]
                    if (slot == spaceSlot) {
                        onSpaceMove(event.getX(i), event.getY(i))
                        continue
                    }
                    if (slot == backspaceSlot) {
                        if (!forwardDelete) onBackspaceMove(event.getX(i))
                        continue
                    }
                    if (slot == shiftModifierSlot) continue
                    if (current >= 0 && keys[current].type == KeyType.BACKSPACE) continue
                    pointerX[slot] = event.getX(i)
                    pointerY[slot] = event.getY(i)
                    val k = keyAt(event.getX(i), event.getY(i))
                    if (k >= 0 && k != current) {
                        if (slot == longPressSlot) disarmLongPress()
                        if (slot == variantSlot) cancelVariantTimer()
                        pointerKey[slot] = k
                        invalidate()
                    }
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> {
                val slot = pointerIds.indexOf(event.getPointerId(event.actionIndex))
                if (slot >= 0) {
                    if (slot == longPressSlot) disarmLongPress()
                    if (slot == variantSlot) cancelVariantTimer()
                    pointerX[slot] = event.getX(event.actionIndex)
                    pointerY[slot] = event.getY(event.actionIndex)
                    val k = pointerKey[slot]
                    val gesture = (slot == spaceSlot && cursorMode) || slot == shiftModifierSlot
                    if (slot == spaceSlot) endSpaceGesture()
                    if (slot == shiftModifierSlot) shiftModifierSlot = -1
                    if (slot == backspaceSlot) endBackspaceGesture(commit = true)
                    if (!gesture && k >= 0 && keys[k].type != KeyType.BACKSPACE) fire(k, slot = slot)
                    pointerKey[slot] = -1
                    pointerIds[slot] = -1
                }
                if (event.actionMasked == MotionEvent.ACTION_UP) clearPointers()
                invalidate()
            }
            MotionEvent.ACTION_CANCEL -> {
                if (deleting) listener?.onDeleteWords(0)
                clearPointers()
                invalidate()
            }
        }
        return true
    }

    /** Space held without moving: the keyboard becomes a trackpad (the tap is cancelled). */
    private fun startCursorMode() {
        if (spaceSlot < 0 || cursorMode) return
        cursorMode = true
        anchorX = pointerX[spaceSlot]
        anchorY = pointerY[spaceSlot]
        if (hapticsEnabled) performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        invalidate()
    }

    /** Sliding from the space bar moves the cursor: one character per step sideways, one line per key height. */
    private fun onSpaceMove(x: Float, y: Float) {
        pointerX[spaceSlot] = x
        pointerY[spaceSlot] = y
        if (!cursorMode) {
            if (kotlin.math.abs(x - anchorX) < slidePx) return
            removeCallbacks(enterCursorMode)
            cursorMode = true
            anchorX += if (x > anchorX) slidePx else -slidePx
            invalidate()
        }
        val dx = ((x - anchorX) / cursorStepPx).toInt()
        val lineStep = keyHeightPx * LINE_STEP_KEYS
        val dy = ((y - anchorY) / lineStep).toInt()
        if (dx != 0 || dy != 0) {
            anchorX += dx * cursorStepPx
            anchorY += dy * lineStep
            listener?.onCursorMove(dx, dy)
        }
    }

    private fun endSpaceGesture() {
        removeCallbacks(enterCursorMode)
        spaceSlot = -1
        cursorMode = false
    }

    /** Sliding left from Backspace selects whole words to delete; sliding back selects fewer. */
    private fun onBackspaceMove(x: Float) {
        val distance = backspaceStartX - x
        if (!deleting) {
            if (distance < slidePx) return
            deleting = true
            removeCallbacks(repeatBackspace)
        }
        val words = if (distance < slidePx) 0 else 1 + ((distance - slidePx) / wordStepPx).toInt()
        if (words != deleteWords) {
            deleteWords = words
            if (hapticsEnabled) performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            listener?.onDeleteWords(words)
        }
    }

    private fun endBackspaceGesture(commit: Boolean) {
        removeCallbacks(repeatBackspace)
        if (deleting) {
            if (commit && deleteWords > 0) listener?.onDeleteCommit() else listener?.onDeleteWords(0)
        }
        backspaceSlot = -1
        deleting = false
        deleteWords = 0
        forwardDelete = false
    }

    override fun dispatchHoverEvent(event: MotionEvent): Boolean =
        a11y.dispatchHoverEvent(event) || super.dispatchHoverEvent(event)

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        clearPointers()
    }

    private fun clearPointers() {
        cancelVariantTimer()
        if (isShowingVariants) closeVariants()
        removeCallbacks(repeatBackspace)
        disarmLongPress()
        endSpaceGesture()
        backspaceSlot = -1
        deleting = false
        deleteWords = 0
        forwardDelete = false
        shiftModifierSlot = -1
        pointerKey.fill(-1)
        pointerIds.fill(-1)
    }

    private fun hasLongPress(key: Key): Boolean = longPressEnabled && key.type == KeyType.SCRIPT

    private fun disarmLongPress() {
        removeCallbacks(longPress)
        longPressSlot = -1
    }

    /** Fires key [index]; [slot] is the pointer that pressed it (-1 for repeats and accessibility: centre). */
    private fun fire(index: Int, haptic: Boolean = true, slot: Int = -1) {
        if (haptic && hapticsEnabled) performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
        val r = keyRects.getOrNull(index)
        if (slot >= 0 && r != null && r.width() > 0 && r.height() > 0) {
            lastTapDx = ((pointerX[slot] - r.centerX()) / r.width()).coerceIn(-1f, 1f)
            lastTapDy = ((pointerY[slot] - r.centerY()) / r.height()).coerceIn(-1f, 1f)
        } else {
            lastTapDx = 0f
            lastTapDy = 0f
        }
        listener?.onKey(keys[index])
    }

    private fun keyAt(x: Float, y: Float): Int {
        for (i in keyRects.indices) if (keyRects[i].contains(x, y)) return i
        // Touches in gaps/edges go to the nearest key in that row.
        var best = -1
        var bestDistance = Float.MAX_VALUE
        for (i in keyRects.indices) {
            val r = keyRects[i]
            if (y < r.top || y > r.bottom) continue
            val d = if (x < r.left) r.left - x else x - r.right
            if (d < bestDistance) {
                bestDistance = d
                best = i
            }
        }
        return best
    }

    fun describe(key: Key): String {
        val res = context.resources
        return when (key.type) {
            KeyType.CHAR -> model?.output(key) ?: key.label
            KeyType.SHIFT -> when (model?.shift) {
                ShiftState.ONCE -> res.getString(R.string.kb_key_shift_on)
                ShiftState.LOCKED -> res.getString(R.string.kb_key_caps_lock)
                else -> res.getString(R.string.kb_key_shift)
            }
            KeyType.BACKSPACE -> res.getString(R.string.kb_key_backspace)
            KeyType.SPACE -> res.getString(R.string.kb_key_space)
            KeyType.ENTER -> enterDescription()
            KeyType.SYMBOLS -> res.getString(R.string.kb_key_symbols)
            KeyType.MORE_SYMBOLS -> res.getString(R.string.kb_key_more_symbols)
            KeyType.LETTERS -> res.getString(R.string.kb_key_letters)
            KeyType.SCRIPT -> res.getString(R.string.kb_key_script)
            KeyType.EMOJI -> res.getString(R.string.kb_key_emoji)
        }
    }

    private fun enterDescription(): String = context.getString(
        when (enterAction) {
            EditorInfo.IME_ACTION_SEND -> R.string.kb_key_send
            EditorInfo.IME_ACTION_SEARCH -> R.string.kb_key_search
            EditorInfo.IME_ACTION_GO -> R.string.kb_key_go
            EditorInfo.IME_ACTION_NEXT -> R.string.kb_key_next
            EditorInfo.IME_ACTION_DONE -> R.string.kb_key_done
            EditorInfo.IME_ACTION_PREVIOUS -> R.string.kb_key_previous
            else -> R.string.kb_key_enter
        },
    )

    private fun color(id: Int) = ContextCompat.getColor(context, id)
    private fun icon(id: Int): Drawable = ContextCompat.getDrawable(context, id)!!.mutate()

    private inner class KeyAccessibilityHelper : ExploreByTouchHelper(this@KeyboardView) {
        override fun getVirtualViewAt(x: Float, y: Float): Int {
            val k = keyAt(x, y)
            return if (k >= 0) k else INVALID_ID
        }

        override fun getVisibleVirtualViews(virtualViewIds: MutableList<Int>) {
            for (i in keys.indices) virtualViewIds.add(i)
        }

        // ExploreByTouchHelper throws unless bounds-in-parent are set, despite the deprecation.
        @Suppress("DEPRECATION")
        override fun onPopulateNodeForVirtualView(virtualViewId: Int, node: AccessibilityNodeInfoCompat) {
            val key = keys.getOrNull(virtualViewId)
            val r = keyRects.getOrNull(virtualViewId)
            node.contentDescription = key?.let { describe(it) } ?: ""
            node.className = "android.inputmethodservice.Keyboard\$Key"
            if (r != null) {
                node.setBoundsInParent(Rect(r.left.toInt(), r.top.toInt(), r.right.toInt(), r.bottom.toInt()))
            } else {
                node.setBoundsInParent(Rect(0, 0, 1, 1))
            }
            node.addAction(AccessibilityNodeInfoCompat.ACTION_CLICK)
            node.isClickable = true
            if (key != null && hasLongPress(key)) {
                node.addAction(
                    AccessibilityNodeInfoCompat.AccessibilityActionCompat(
                        AccessibilityNodeInfoCompat.ACTION_LONG_CLICK,
                        context.getString(R.string.kb_key_switch_ime),
                    ),
                )
                node.isLongClickable = true
            }
            if (key != null) {
                variants(key).drop(1).take(VARIANT_ACTIONS.size).forEachIndexed { i, label ->
                    node.addAction(
                        AccessibilityNodeInfoCompat.AccessibilityActionCompat(
                            VARIANT_ACTIONS[i],
                            context.getString(R.string.kb_type_variant, label),
                        ),
                    )
                }
            }
        }

        override fun onPerformActionForVirtualView(virtualViewId: Int, action: Int, arguments: Bundle?): Boolean {
            val key = keys.getOrNull(virtualViewId) ?: return false
            return when {
                action == AccessibilityNodeInfoCompat.ACTION_CLICK -> {
                    fire(virtualViewId)
                    true
                }
                action == AccessibilityNodeInfoCompat.ACTION_LONG_CLICK && hasLongPress(key) -> {
                    listener?.onLongPress(key)
                    true
                }
                action in VARIANT_ACTIONS -> {
                    onVariant?.invoke(key, VARIANT_ACTIONS.indexOf(action) + 1)
                    true
                }
                else -> false
            }
        }
    }

    companion object {
        private const val MAX_POINTERS = 4
        private const val REPEAT_START_MS = 400L
        private const val REPEAT_INTERVAL_MS = 50L
        private const val LONG_PRESS_MS = 450L
        private const val VARIANT_PRESS_MS = 350L
        /** Holding the space bar this long without moving turns the keyboard into a trackpad. */
        private const val CURSOR_HOLD_MS = 400L
        /** A slide this far from where Space or Backspace was pressed starts the gesture (a tap may wobble less). */
        private const val SLIDE_START_DP = 14f
        /** Cursor moves one character per this much sideways movement. */
        private const val CURSOR_STEP_DP = 9f
        /** Cursor moves one line per this many key heights of vertical movement. */
        private const val LINE_STEP_KEYS = 0.8f
        /** Backspace slide selects one more word per this much movement. */
        private const val WORD_STEP_DP = 26f
        private val VARIANT_ACTIONS = intArrayOf(
            R.id.kb_variant_action_1, R.id.kb_variant_action_2, R.id.kb_variant_action_3,
            R.id.kb_variant_action_4, R.id.kb_variant_action_5, R.id.kb_variant_action_6,
        )
    }
}

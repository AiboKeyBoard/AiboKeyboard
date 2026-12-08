package com.aibokey.keyboard.keyboard

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.graphics.drawable.RippleDrawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.aibokey.keyboard.R

/**
 * Clipboard history shown in place of the keys: recent copies (newest first), then pinned ones. Tap a copy to paste
 * it; each has a pin and a delete button. The bar below holds the way back to the letters, Clear (forgets the recent
 * copies, keeps the pinned) and backspace. It takes exactly the height of the keys, like [EmojiPanel].
 */
@SuppressLint("ViewConstructor")
class ClipboardPanel(context: Context, private val heightPx: () -> Int) : LinearLayout(context) {

    interface Listener {
        fun onPaste(text: String)
        fun onPin(text: String, pinned: Boolean)
        fun onDelete(text: String)
        fun onClearRecent()
        fun onBackspace()
        fun onClose()
    }

    var listener: Listener? = null
    var hapticsEnabled = true

    private val dp = resources.displayMetrics.density
    private val gapPx = (KEY_GAP_DP * dp).toInt()

    private val list = LinearLayout(context).apply {
        orientation = VERTICAL
        setPadding(gapPx / 2, 0, gapPx / 2, gapPx)
    }
    private val scroll = ScrollView(context).apply {
        addView(list, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    }
    private val bar = LinearLayout(context).apply { orientation = HORIZONTAL }

    private val letters = barText("").apply {
        contentDescription = context.getString(R.string.kb_key_letters)
        setOnClickListener {
            tick(it)
            listener?.onClose()
        }
    }

    private val clear = barText(context.getString(R.string.kb_clip_clear)).apply {
        setOnClickListener {
            tick(it)
            listener?.onClearRecent()
        }
    }

    private val repeatBackspace = object : Runnable {
        override fun run() {
            listener?.onBackspace()
            postDelayed(this, REPEAT_INTERVAL_MS)
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private val backspace = ImageView(context).apply {
        setImageResource(R.drawable.ic_backspace)
        imageTintList = ColorStateList.valueOf(color(R.color.kb_key_text))
        scaleType = ImageView.ScaleType.CENTER
        background = keyBackground(R.color.kb_key_modifier)
        contentDescription = context.getString(R.string.kb_key_backspace)
        setOnClickListener {
            tick(it)
            listener?.onBackspace()
        }
        setOnLongClickListener {
            repeatBackspace.run()
            true
        }
        setOnTouchListener { _, event ->
            if (event.actionMasked == MotionEvent.ACTION_UP || event.actionMasked == MotionEvent.ACTION_CANCEL) {
                this@ClipboardPanel.removeCallbacks(repeatBackspace)
            }
            false
        }
    }

    init {
        orientation = VERTICAL
        addView(scroll, LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))
        bar.addView(letters, LayoutParams(0, LayoutParams.MATCH_PARENT, EDGE_KEY_UNITS))
        bar.addView(View(context), LayoutParams(0, LayoutParams.MATCH_PARENT, KeyboardLayouts.ROW_UNITS - 3 * EDGE_KEY_UNITS - CLEAR_UNITS))
        bar.addView(clear, LayoutParams(0, LayoutParams.MATCH_PARENT, CLEAR_UNITS + EDGE_KEY_UNITS))
        bar.addView(backspace, LayoutParams(0, LayoutParams.MATCH_PARENT, EDGE_KEY_UNITS))
        addView(bar, LayoutParams(LayoutParams.MATCH_PARENT, 0).apply { bottomMargin = gapPx / 2 })
    }

    fun setKeyHeightDp(heightDp: Int) {
        bar.layoutParams = (bar.layoutParams as LayoutParams).apply { height = (heightDp * dp).toInt() }
    }

    /** Shows [recent] and [pinned] copies. [lettersLabel] names the letters the "back" key returns to. */
    fun show(recent: List<String>, pinned: List<String>, lettersLabel: String) {
        letters.text = lettersLabel
        clear.isEnabled = recent.isNotEmpty()
        clear.alpha = if (recent.isNotEmpty()) 1f else DISABLED_ALPHA
        list.removeAllViews()
        if (recent.isEmpty() && pinned.isEmpty()) {
            list.addView(
                TextView(context).apply {
                    text = context.getString(R.string.kb_clip_empty)
                    gravity = Gravity.CENTER
                    setTextColor(color(R.color.kb_secondary_text))
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                    val pad = (24 * dp).toInt()
                    setPadding(pad, pad, pad, pad)
                },
                LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT),
            )
        }
        if (recent.isNotEmpty()) {
            list.addView(header(R.string.kb_clip_recent))
            recent.forEach { list.addView(row(it, pinned = false)) }
        }
        if (pinned.isNotEmpty()) {
            list.addView(header(R.string.kb_clip_pinned))
            pinned.forEach { list.addView(row(it, pinned = true)) }
        }
        scroll.scrollTo(0, 0)
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(heightPx(), MeasureSpec.EXACTLY))
    }

    override fun onVisibilityChanged(changedView: View, visibility: Int) {
        super.onVisibilityChanged(changedView, visibility)
        if (visibility != VISIBLE) removeCallbacks(repeatBackspace)
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        removeCallbacks(repeatBackspace)
    }

    private fun header(textRes: Int): View = TextView(context).apply {
        text = context.getString(textRes)
        setTextColor(color(R.color.kb_secondary_text))
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        isAllCaps = true
        setPadding((8 * dp).toInt(), (8 * dp).toInt(), 0, (2 * dp).toInt())
    }

    private fun row(text: String, pinned: Boolean): View {
        val row = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = keyBackground(R.color.kb_key)
            minimumHeight = (ROW_MIN_HEIGHT_DP * dp).toInt()
        }
        val label = TextView(context).apply {
            this.text = text.trim().replace(WHITESPACE_RUN, " ")
            setTextColor(color(R.color.kb_key_text))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
            val pad = (12 * dp).toInt()
            setPadding(pad, (8 * dp).toInt(), (4 * dp).toInt(), (8 * dp).toInt())
            contentDescription = context.getString(R.string.kb_clip_paste, text.take(DESCRIPTION_CHARS))
            setOnClickListener {
                tick(it)
                listener?.onPaste(text)
            }
        }
        row.addView(label, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        row.addView(
            iconButton(R.drawable.ic_pin, if (pinned) R.string.kb_clip_unpin else R.string.kb_clip_pin, active = pinned) {
                listener?.onPin(text, !pinned)
            },
        )
        row.addView(iconButton(R.drawable.ic_close, R.string.kb_clip_delete, active = false) { listener?.onDelete(text) })
        return row
    }

    private fun iconButton(icon: Int, description: Int, active: Boolean, onClick: () -> Unit): View =
        ImageView(context).apply {
            setImageResource(icon)
            imageTintList = ColorStateList.valueOf(color(if (active) R.color.kb_accent else R.color.kb_secondary_text))
            scaleType = ImageView.ScaleType.CENTER
            contentDescription = context.getString(description)
            val size = (ICON_TOUCH_DP * dp).toInt()
            layoutParams = LayoutParams(size, size)
            val mask = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(color(R.color.kb_key_pressed))
            }
            background = RippleDrawable(ColorStateList.valueOf(color(R.color.kb_key_pressed)), null, mask)
            setOnClickListener {
                tick(it)
                onClick()
            }
        }

    private fun barText(label: String): TextView = TextView(context).apply {
        text = label
        gravity = Gravity.CENTER
        setTextColor(color(R.color.kb_key_text))
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        maxLines = 1
        background = keyBackground(R.color.kb_key_modifier)
    }

    private fun tick(view: View) {
        if (hapticsEnabled) view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
    }

    private fun keyBackground(colorRes: Int): Drawable {
        val shape = GradientDrawable().apply {
            cornerRadius = KEY_RADIUS_DP * dp
            setColor(color(colorRes))
        }
        val ripple = RippleDrawable(ColorStateList.valueOf(color(R.color.kb_key_pressed)), shape, null)
        return InsetDrawable(ripple, gapPx / 2)
    }

    private fun color(id: Int) = ContextCompat.getColor(context, id)

    private companion object {
        // Key metrics shared with KeyboardView's look.
        const val KEY_GAP_DP = 5
        const val KEY_RADIUS_DP = 7
        const val EDGE_KEY_UNITS = 1.25f
        const val CLEAR_UNITS = 0.75f
        const val ROW_MIN_HEIGHT_DP = 52
        const val ICON_TOUCH_DP = 44
        const val DISABLED_ALPHA = 0.4f
        const val REPEAT_INTERVAL_MS = 50L
        const val DESCRIPTION_CHARS = 200
        val WHITESPACE_RUN = Regex("\\s+")
    }
}

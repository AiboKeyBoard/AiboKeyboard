package com.aibokey.keyboard.keyboard

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Paint
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.graphics.drawable.RippleDrawable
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
 * Emoji picker shown in place of the keys: a scrolling grid above one bar holding the way back to the letters,
 * the category tabs and backspace. It takes exactly the height of the keys ([heightPx]) so the keyboard window
 * does not jump. Emoji the device's font cannot draw are left out.
 */
@SuppressLint("ViewConstructor")
class EmojiPanel(context: Context, private val heightPx: () -> Int) : LinearLayout(context) {

    interface Listener {
        fun onEmoji(emoji: String)
        fun onBackspace()
        fun onClose()
    }

    var listener: Listener? = null
    var hapticsEnabled = true

    private val dp = resources.displayMetrics.density
    private val gapPx = (KEY_GAP_DP * dp).toInt()
    private val cellHeightPx = (CELL_HEIGHT_DP * dp).toInt()
    private val columns = (resources.configuration.screenWidthDp / CELL_MIN_WIDTH_DP).coerceIn(6, 18)
    private val glyphs = Paint()
    private val drawableEmoji = HashMap<Int, List<String>>()
    private var selected = 0
    private var loaded = false

    private val grid = LinearLayout(context).apply { orientation = VERTICAL }
    private val scroll = ScrollView(context).apply {
        addView(grid, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    }
    private val bar = LinearLayout(context).apply { orientation = HORIZONTAL }

    private val letters = TextView(context).apply {
        gravity = Gravity.CENTER
        setTextColor(color(R.color.kb_key_text))
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        maxLines = 1
        background = keyBackground(R.color.kb_key_modifier)
        contentDescription = context.getString(R.string.kb_key_letters)
        setOnClickListener {
            tick(it)
            listener?.onClose()
        }
    }

    private val tabs: List<TextView> = EmojiData.categories.mapIndexed { index, category ->
        TextView(context).apply {
            text = category.icon
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            maxLines = 1
            contentDescription = context.getString(category.nameRes)
            setOnClickListener {
                tick(it)
                showCategory(index)
            }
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
        // Holding the key keeps deleting until the finger lifts.
        setOnLongClickListener {
            repeatBackspace.run()
            true
        }
        setOnTouchListener { _, event ->
            if (event.actionMasked == MotionEvent.ACTION_UP || event.actionMasked == MotionEvent.ACTION_CANCEL) {
                this@EmojiPanel.removeCallbacks(repeatBackspace)
            }
            false
        }
    }

    init {
        orientation = VERTICAL
        addView(scroll, LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))
        // Same widths as the keyboard's bottom row, so "back to letters" and backspace sit under the same thumbs.
        bar.addView(letters, LayoutParams(0, LayoutParams.MATCH_PARENT, EDGE_KEY_UNITS))
        val tabUnits = (KeyboardLayouts.ROW_UNITS - 2 * EDGE_KEY_UNITS) / tabs.size
        tabs.forEach { bar.addView(it, LayoutParams(0, LayoutParams.MATCH_PARENT, tabUnits)) }
        bar.addView(backspace, LayoutParams(0, LayoutParams.MATCH_PARENT, EDGE_KEY_UNITS))
        addView(bar, LayoutParams(LayoutParams.MATCH_PARENT, 0).apply { bottomMargin = gapPx / 2 })
    }

    fun setKeyHeightDp(heightDp: Int) {
        bar.layoutParams = (bar.layoutParams as LayoutParams).apply { height = (heightDp * dp).toInt() }
    }

    /** Call before showing the panel. [lettersLabel] names the letters the "back" key returns to. */
    fun prepare(lettersLabel: String) {
        letters.text = lettersLabel
        if (!loaded) showCategory(selected)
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

    private fun showCategory(index: Int) {
        selected = index
        loaded = true
        tabs.forEachIndexed { i, tab ->
            tab.isSelected = i == index
            tab.background = if (i == index) keyBackground(R.color.kb_key) else null
            tab.alpha = if (i == index) 1f else UNSELECTED_TAB_ALPHA
        }
        grid.removeAllViews()
        for (row in emojiFor(index).chunked(columns)) {
            val line = LinearLayout(context)
            row.forEach { line.addView(cell(it), LayoutParams(0, cellHeightPx, 1f)) }
            // Keep the cells of a short last row as wide as the others.
            repeat(columns - row.size) { line.addView(View(context), LayoutParams(0, cellHeightPx, 1f)) }
            grid.addView(line, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        }
        scroll.scrollTo(0, 0)
    }

    private fun cell(emoji: String): View = TextView(context).apply {
        text = emoji
        gravity = Gravity.CENTER
        setTextColor(color(R.color.kb_key_text))
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 24f)
        maxLines = 1
        val mask = GradientDrawable().apply {
            cornerRadius = KEY_RADIUS_DP * dp
            setColor(color(R.color.kb_key_pressed))
        }
        background = RippleDrawable(ColorStateList.valueOf(color(R.color.kb_key_pressed)), null, mask)
        setOnClickListener {
            tick(it)
            listener?.onEmoji(emoji)
        }
    }

    private fun emojiFor(index: Int): List<String> =
        drawableEmoji.getOrPut(index) { EmojiData.categories[index].emoji.filter(::canDraw) }

    private fun canDraw(emoji: String): Boolean =
        glyphs.hasGlyph(emoji) ||
            // Some fonts have the pictograph but no entry for "pictograph + emoji presentation selector".
            (emoji.endsWith(VARIATION_SELECTOR_16) && glyphs.hasGlyph(emoji.dropLast(1)))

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
        const val CELL_MIN_WIDTH_DP = 44
        const val CELL_HEIGHT_DP = 46
        const val UNSELECTED_TAB_ALPHA = 0.55f
        const val REPEAT_INTERVAL_MS = 50L
        const val VARIATION_SELECTOR_16 = "\uFE0F"
    }
}

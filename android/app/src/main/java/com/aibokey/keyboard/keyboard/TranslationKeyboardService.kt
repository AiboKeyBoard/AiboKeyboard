package com.aibokey.keyboard.keyboard

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Typeface
import android.inputmethodservice.InputMethodService
import android.os.Build
import android.text.TextUtils
import android.view.ContextThemeWrapper
import android.view.Gravity
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.view.inputmethod.InputMethodManager
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import com.aibokey.keyboard.MainActivity
import com.aibokey.keyboard.R
import com.aibokey.keyboard.appContainer
import com.aibokey.keyboard.keyboard.engine.DirectEngine
import com.aibokey.keyboard.keyboard.engine.InputEngine
import com.aibokey.keyboard.keyboard.engine.SinhalaPhoneticEngine
import com.aibokey.keyboard.keyboard.sinhala.SinhalaPhonetic
import com.aibokey.keyboard.keyboard.suggest.AutoCorrect
import com.aibokey.keyboard.keyboard.suggest.LastCorrection
import com.aibokey.keyboard.keyboard.suggest.NextWords
import com.aibokey.keyboard.keyboard.suggest.QwertyGeometry
import com.aibokey.keyboard.keyboard.suggest.SinglishSuggester
import com.aibokey.keyboard.keyboard.suggest.SuggestLanguage
import com.aibokey.keyboard.keyboard.suggest.SuggestionRunner
import com.aibokey.keyboard.keyboard.suggest.Suggestions
import com.aibokey.keyboard.keyboard.suggest.Tap
import com.aibokey.keyboard.languages.Language
import com.aibokey.keyboard.languages.LanguageSection
import com.aibokey.keyboard.languages.LanguageSelection
import com.aibokey.keyboard.languages.Languages
import com.aibokey.keyboard.languages.Quality
import com.aibokey.keyboard.settings.AfterTranslate
import com.aibokey.keyboard.settings.ThemePreference
import com.aibokey.keyboard.settings.UserSettings
import com.aibokey.keyboard.translation.DefaultTranslationRepository
import com.aibokey.keyboard.translation.TranslationError
import com.aibokey.keyboard.translation.TranslationMode
import com.aibokey.keyboard.translation.TranslationRequest
import com.aibokey.keyboard.translation.translationErrorMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class TranslationKeyboardService : InputMethodService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var controller: TranslationController
    private val model = KeyboardModel()
    private val layoutCache = HashMap<LayoutId, KeyboardLayout>()

    /** Singlish: Latin keys composed into Sinhala with phonetic scheme v2 (docs/sinhala-phonetic-spec.md). */
    private val phonetic = SinhalaPhoneticEngine()

    /** Singlish composes (never in password fields); every other page commits keys directly. */
    private val engine: InputEngine
        get() = if (isSinglishTyping) phonetic else DirectEngine

    private val isSinglishTyping: Boolean
        get() = model.singlishEnabled && model.layoutId == LayoutId.LATIN && !policy.sensitive

    /** True when the word being composed belongs to the translation preview (edit mode), not the editor. */
    private var composingInPreview = false
    private lateinit var suggestions: SuggestionRunner
    /** The user tapped the tools button: show the toolbar instead of suggestions until the current word ends. */
    private var toolsPinned = false
    /** Where each letter of the English word being typed was touched (for fat-finger correction). */
    private val wordTaps = ArrayList<Tap>()
    private val loadingDictionaries = HashSet<SuggestLanguage>()
    /** The last autocorrection, undone by an immediate Backspace. */
    private var lastCorrection: LastCorrection? = null
    /** Words whose correction the user undid in this input session: never corrected again. */
    private val rejectedCorrections = HashSet<String>()

    private val clipboard: ClipboardManager? by lazy { getSystemService(ClipboardManager::class.java) }
    /** The copied text already translated (or skipped), so reopening the keyboard does not repeat it. */
    private var handledClipKey: String? = null
    private val clipListener = ClipboardManager.OnPrimaryClipChangedListener { translateCopiedMessage() }
    /** Records copies for the clipboard history while the keyboard service runs, not only while it is shown. */
    private val historyListener = ClipboardManager.OnPrimaryClipChangedListener { recordClip() }

    private var settings = UserSettings()
    private var policy = InputFieldPolicy.from(0, 0)
    private var views: Views? = null
    private var pickerTarget: PickerTarget? = null
    private var emojiOpen = false
    private var clipboardOpen = false

    /** Only dims the Translate button; "unknown" counts as not empty. */
    private var fieldEmpty = false

    private enum class PickerTarget { SOURCE, TARGET }

    private val keyListener = object : KeyboardView.Listener {
        override fun onKey(key: Key) = this@TranslationKeyboardService.onKey(key)

        override fun onLongPress(key: Key) {
            if (key.type == KeyType.SCRIPT) {
                finishComposing()
                switchToNextIme()
            }
        }

        override fun onCursorMove(dx: Int, dy: Int) = moveCursor(dx, dy)

        override fun onDeleteWords(words: Int) = selectWordsToDelete(words)

        override fun onDeleteCommit() = deleteSelectedWords()

        override fun onForwardDelete() = deleteForward()
    }

    /** Where the editor's selection is, from the latest selection update (-1 when unknown). */
    private var selectionStart = -1
    private var selectionEnd = -1

    /** Backspace slide in progress: the cursor it started from (-1 if unknown) and the text before it, read once. */
    private var deleteActive = false
    private var deleteAnchor = -1
    private var deleteText = ""
    private var deleteLength = 0

    private val emojiListener = object : EmojiPanel.Listener {
        override fun onEmoji(emoji: String) {
            finishComposing()
            type(emoji)
        }

        override fun onBackspace() {
            if (controller.isEditing) controller.backspaceEdit() else deleteBackward()
        }

        override fun onClose() {
            emojiOpen = false
            showContent()
            updateAutoCaps()
            bindKeyboard()
        }
    }

    private val clipboardListener = object : ClipboardPanel.Listener {
        override fun onPaste(text: String) = pasteText(text)

        override fun onPin(text: String, pinned: Boolean) = editHistory { it.setPinned(text, pinned, System.currentTimeMillis()) }

        override fun onDelete(text: String) = editHistory { it.remove(text) }

        override fun onClearRecent() = editHistory { it.clearRecent() }

        override fun onBackspace() {
            if (controller.isEditing) controller.backspaceEdit() else deleteBackward()
        }

        override fun onClose() = closeClipboard()
    }

    private class Views(
        val root: View,
        val source: TextView,
        val target: TextView,
        val swap: ImageButton,
        val mode: View,
        val modeLabel: TextView,
        val translate: View,
        val settings: ImageButton,
        val panel: View,
        val progress: ProgressBar,
        val status: TextView,
        val result: TextView,
        val note: TextView,
        val actionDismiss: TextView,
        val actionAltMode: TextView,
        val actionEdit: TextView,
        val actionRetry: TextView,
        val actionPrimary: TextView,
        val picker: ScrollView,
        val pickerList: LinearLayout,
        val keyboard: KeyboardView,
        val emoji: EmojiPanel,
        val clipboard: ClipboardPanel,
        val tools: View,
        val candidatesRow: View,
        val showTools: ImageButton,
        val candidates: List<TextView>,
    )

    override fun onCreate() {
        super.onCreate()
        val container = appContainer
        controller = TranslationController(container.translationRepository, scope)
        suggestions = SuggestionRunner(scope)
        scope.launch {
            container.settingsRepository.settings.collectLatest { new ->
                val themeChanged = new.theme != settings.theme
                val numberRowChanged = new.numberRow != model.numberRow
                settings = new
                if (!new.clipboardHistory) forgetClipboardHistory()
                if (numberRowChanged) {
                    model.numberRow = new.numberRow
                    layoutCache.clear()
                    bindKeyboard()
                }
                if (themeChanged && views != null) setInputView(onCreateInputView()) else renderToolbar()
                applyKeySettings()
                updateSuggestions()
            }
        }
        scope.launch { controller.state.collectLatest { render(it) } }
        scope.launch { suggestions.state.collectLatest { renderCandidates(it) } }
        scope.launch { container.languageRepository.catalog.collectLatest { renderToolbar() } }
        clipboard?.addPrimaryClipChangedListener(historyListener)
    }

    override fun onDestroy() {
        clipboard?.removePrimaryClipChangedListener(historyListener)
        scope.cancel()
        super.onDestroy()
    }

    // ---- view creation ------------------------------------------------------------------------

    override fun onCreateInputView(): View {
        val themed = themedContext()
        val root = LayoutInflater.from(themed).inflate(R.layout.keyboard_input_view, null)
        // Room under the bottom row, so its keys do not touch the system's hide-keyboard and switcher buttons.
        val bottomGap = (BOTTOM_GAP_DP * resources.displayMetrics.density).toInt()
        val keyboard = KeyboardView(themed).apply {
            setPadding(0, 0, 0, bottomGap)
            listener = keyListener
            variants = { key -> keyVariants(key) }
            onVariant = { key, index -> pickVariant(key, index) }
        }
        val emoji = EmojiPanel(themed) { keyboard.desiredHeightPx() }.apply {
            setPadding(0, 0, 0, bottomGap)
            listener = emojiListener
            visibility = View.GONE
        }
        val clipboardPanel = ClipboardPanel(themed) { keyboard.desiredHeightPx() }.apply {
            setPadding(0, 0, 0, bottomGap)
            listener = clipboardListener
            visibility = View.GONE
        }
        val content = root.findViewById<FrameLayout>(R.id.kb_content)
        val wrap = { FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT) }
        content.addView(keyboard, 0, wrap())
        content.addView(emoji, 1, wrap())
        content.addView(clipboardPanel, 2, wrap())
        val v = Views(
            root = root,
            source = root.findViewById(R.id.kb_source),
            target = root.findViewById(R.id.kb_target),
            swap = root.findViewById(R.id.kb_swap),
            mode = root.findViewById(R.id.kb_mode),
            modeLabel = root.findViewById(R.id.kb_mode_label),
            translate = root.findViewById(R.id.kb_translate),
            settings = root.findViewById(R.id.kb_settings),
            panel = root.findViewById(R.id.kb_panel),
            progress = root.findViewById(R.id.kb_progress),
            status = root.findViewById(R.id.kb_status),
            result = root.findViewById(R.id.kb_result),
            note = root.findViewById(R.id.kb_note),
            actionDismiss = root.findViewById(R.id.kb_action_dismiss),
            actionAltMode = root.findViewById(R.id.kb_action_alt_mode),
            actionEdit = root.findViewById(R.id.kb_action_edit),
            actionRetry = root.findViewById(R.id.kb_action_retry),
            actionPrimary = root.findViewById(R.id.kb_action_primary),
            picker = root.findViewById(R.id.kb_picker),
            pickerList = root.findViewById(R.id.kb_picker_list),
            keyboard = keyboard,
            emoji = emoji,
            clipboard = clipboardPanel,
            tools = root.findViewById(R.id.kb_tools),
            candidatesRow = root.findViewById(R.id.kb_candidates),
            showTools = root.findViewById(R.id.kb_show_tools),
            candidates = listOf(
                root.findViewById(R.id.kb_candidate_0),
                root.findViewById(R.id.kb_candidate_1),
                root.findViewById(R.id.kb_candidate_2),
            ),
        )
        views = v
        applyKeySettings()
        applySystemBarInsets(root)
        compactToolbarWhenCrowded(root)
        wireToolbar(v)
        bindKeyboard()
        showContent()
        renderToolbar()
        render(controller.state.value)
        renderCandidates(suggestions.state.value)
        return root
    }

    private fun applyKeySettings() {
        val v = views ?: return
        val keyHeight = keyHeightDp()
        v.keyboard.setKeyHeightDp(keyHeight)
        v.keyboard.hapticsEnabled = settings.keyHaptics
        v.keyboard.showHints = settings.showKeyHints
        v.keyboard.heightInRows = if (settings.numberRow) 5 else 4
        v.emoji.setKeyHeightDp(keyHeight)
        v.emoji.hapticsEnabled = settings.keyHaptics
        v.clipboard.setKeyHeightDp(keyHeight)
        v.clipboard.hapticsEnabled = settings.keyHaptics
    }

    private fun themedContext(): ContextThemeWrapper {
        val dark = when (settings.theme) {
            ThemePreference.SYSTEM -> (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
            ThemePreference.LIGHT -> false
            ThemePreference.DARK -> true
        }
        val config = Configuration(resources.configuration).apply {
            uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or
                if (dark) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
        }
        return ContextThemeWrapper(createConfigurationContext(config), R.style.Theme_AIbokey)
    }

    /** Narrow screens / large fonts: hide the mode label so circular actions stay reachable. */
    private fun compactToolbarWhenCrowded(root: View) {
        val toolbar = root.findViewById<ViewGroup>(R.id.kb_toolbar)
        val modeLabel = root.findViewById<TextView>(R.id.kb_mode_label)
        toolbar.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
            val last = toolbar.getChildAt(toolbar.childCount - 1) ?: return@addOnLayoutChangeListener
            val clipped = last.right > toolbar.width - toolbar.paddingRight
            if (clipped && modeLabel.visibility == View.VISIBLE) {
                toolbar.post { modeLabel.visibility = View.GONE }
            }
        }
    }

    /**
     * IME windows are edge-to-edge on Android 15+: without this the bottom key row sits under the navigation
     * bar's hide-keyboard / switcher buttons and taps there dismiss the keyboard.
     */
    private fun applySystemBarInsets(root: View) {
        val base = intArrayOf(root.paddingLeft, root.paddingRight, root.paddingBottom)
        ViewCompat.setOnApplyWindowInsetsListener(root) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.navigationBars() or WindowInsetsCompat.Type.displayCutout())
            view.updatePadding(left = base[0] + bars.left, right = base[1] + bars.right, bottom = base[2] + bars.bottom)
            insets
        }
        ViewCompat.requestApplyInsets(root)
    }

    private fun keyHeightDp(): Int {
        val landscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        val base = settings.keyboardHeight.keyHeightDp
        return if (landscape) (base * 0.78f).toInt().coerceAtLeast(38) else base
    }

    // The translation panel and toolbar need room; never switch to the fullscreen extract UI.
    override fun onEvaluateFullscreenMode(): Boolean = false

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        applyKeySettings()
    }

    // ---- input lifecycle ------------------------------------------------------------------------

    override fun onStartInputView(info: EditorInfo, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        // A new or restarted input session has no composing region of ours any more.
        phonetic.reset()
        composingInPreview = false
        policy = InputFieldPolicy.from(info.inputType, info.imeOptions)
        if (!restarting) {
            model.reset(policy.startWithSymbols)
            emojiOpen = false
            clipboardOpen = false
            hidePicker()
        }
        if (policy.sensitive) {
            controller.markSensitive()
        } else if (controller.state.value is PanelState.Sensitive || !restarting) {
            controller.cancel()
        }
        fieldEmpty = isFieldEmpty(info.initialSelStart, info.initialSelEnd)
        selectionStart = info.initialSelStart
        selectionEnd = info.initialSelEnd
        resetDelete()
        updateAutoCaps()
        bindKeyboard()
        renderToolbar()
        toolsPinned = false
        lastCorrection = null
        rejectedCorrections.clear()
        suggestions.clear()
        updateSuggestions()
        // Load both dictionaries now, so the very first word (and the first word after switching script) already
        // gets suggestions and autocorrect instead of waiting for the background load.
        if (settings.suggestions && policy.allowSuggestions) preloadDictionaries()
        clipboard?.removePrimaryClipChangedListener(clipListener)
        clipboard?.addPrimaryClipChangedListener(clipListener)
        // A copy made while the keyboard service was not running.
        recordClip()
        translateCopiedMessage()
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        super.onFinishInputView(finishingInput)
        finishComposing()
        emojiOpen = false
        clipboardOpen = false
        hidePicker()
        controller.endSession()
        suggestions.clear()
        saveLearnedWords()
        clipboard?.removePrimaryClipChangedListener(clipListener)
    }

    override fun onFinishInput() {
        super.onFinishInput()
        phonetic.reset()
        composingInPreview = false
        controller.endSession()
        suggestions.clear()
    }

    override fun onUpdateSelection(
        oldSelStart: Int, oldSelEnd: Int, newSelStart: Int, newSelEnd: Int, candidatesStart: Int, candidatesEnd: Int,
    ) {
        super.onUpdateSelection(oldSelStart, oldSelEnd, newSelStart, newSelEnd, candidatesStart, candidatesEnd)
        if (!composingInPreview && phonetic.composing.isNotEmpty() &&
            composingLost(newSelStart, newSelEnd, candidatesStart, candidatesEnd)
        ) {
            // The user moved the cursor or the app changed the text: keep what is written, start a new word.
            phonetic.reset()
            currentInputConnection?.finishComposingText()
        }
        selectionStart = newSelStart
        selectionEnd = newSelEnd
        setFieldEmpty(isFieldEmpty(newSelStart, newSelEnd))
        if (updateAutoCaps()) bindKeyboard()
        if (newSelStart != oldSelStart || newSelEnd != oldSelEnd) updateSuggestions()
    }

    /**
     * Whether our composing word is no longer where we left it. Updates can arrive late, so an update without a
     * composing region is only trusted if the text before the cursor no longer ends with our word.
     */
    private fun composingLost(selStart: Int, selEnd: Int, candidatesStart: Int, candidatesEnd: Int): Boolean {
        if (candidatesStart >= 0) return selStart != selEnd || selEnd != candidatesEnd
        val word = phonetic.composing
        val before = currentInputConnection?.getTextBeforeCursor(word.length, 0)?.toString() ?: return true
        return before != word
    }

    /**
     * Whether the field has no text at all, judged from the cursor position and, only when the cursor is at the
     * very start, one character after it. Sensitive fields are never read.
     */
    private fun isFieldEmpty(selStart: Int, selEnd: Int): Boolean {
        if (policy.sensitive || selStart != 0 || selEnd != 0) return false
        return currentInputConnection?.getTextAfterCursor(1, 0)?.isEmpty() == true
    }

    private fun setFieldEmpty(empty: Boolean) {
        if (fieldEmpty == empty) return
        fieldEmpty = empty
        renderToolbar()
    }

    // ---- keys -------------------------------------------------------------------------------------

    private fun onKey(key: Key) {
        val editing = controller.isEditing
        val undoable = lastCorrection
        lastCorrection = null
        if (key.type == KeyType.BACKSPACE && !editing && undoable != null && undoAutoCorrection(undoable)) {
            bindKeyboard()
            updateSuggestions()
            return
        }
        when (key.type) {
            KeyType.CHAR -> {
                val text = model.output(key)
                val active = engine
                if (active.accepts(text)) {
                    if (phonetic.composing.isEmpty()) composingInPreview = editing
                    active.type(text)
                    showComposing()
                    if (phonetic.isFull) finishComposing()
                } else {
                    // Punctuation ends the word being typed.
                    if (!editing && text.firstOrNull()?.isLetterOrDigit() == false && text != "'") noteFinishedWord()
                    finishComposing()
                    type(text)
                    recordTap(text, editing)
                }
                model.afterCharacter()
                if (!editing) updateAutoCaps()
            }
            KeyType.SPACE -> {
                if (editing) {
                    finishComposing()
                    controller.appendToEdit(" ")
                } else {
                    if (!autoCorrectAtSpace()) {
                        noteFinishedWord()
                        finishComposing()
                        type(" ")
                    }
                    updateAutoCaps()
                }
            }
            KeyType.BACKSPACE -> when {
                phonetic.backspace() -> showComposing()
                editing -> controller.backspaceEdit()
                else -> {
                    deleteBackward()
                    if (wordTaps.isNotEmpty()) wordTaps.removeAt(wordTaps.size - 1)
                }
            }
            KeyType.ENTER -> {
                if (!editing) noteFinishedWord()
                finishComposing()
                if (editing) controller.stopEditing() else sendKeyChar('\n')
            }
            KeyType.SHIFT -> model.onShift()
            KeyType.SYMBOLS -> {
                finishComposing()
                model.onSymbols()
            }
            KeyType.MORE_SYMBOLS -> {
                finishComposing()
                model.onMoreSymbols()
            }
            KeyType.LETTERS -> {
                finishComposing()
                model.onLetters()
                updateAutoCaps()
            }
            KeyType.SCRIPT -> {
                finishComposing()
                model.onScriptToggle()
            }
            KeyType.EMOJI -> {
                finishComposing()
                clipboardOpen = false
                emojiOpen = true
                showContent()
            }
        }
        bindKeyboard()
        updateSuggestions()
    }

    /** Types into the preview while the user is editing a translation, otherwise into the app's field. */
    private fun type(text: String) {
        if (controller.isEditing) {
            controller.appendToEdit(text)
        } else {
            currentInputConnection?.commitText(text, 1)
            setFieldEmpty(false)
        }
    }

    // ---- suggestions ------------------------------------------------------------------------------

    /** The dictionary for what the current page types, or null when suggestions don't apply here. */
    private fun suggestLanguage(): SuggestLanguage? = when {
        !settings.suggestions || !policy.allowSuggestions || controller.isEditing -> null
        model.layoutId != LayoutId.LATIN -> null
        isSinglishTyping -> SuggestLanguage.SINHALA
        model.script == Script.LATIN -> SuggestLanguage.ENGLISH
        model.script == Script.SINGLISH_LATIN -> SuggestLanguage.SINGLISH
        else -> null
    }

    /** The word being typed: raw Latin keys for Sinhala, or the Latin-letter word just before the cursor. */
    private fun currentWord(language: SuggestLanguage): String = when (language) {
        SuggestLanguage.SINHALA -> phonetic.keystrokes
        SuggestLanguage.ENGLISH, SuggestLanguage.SINGLISH -> englishWordBeforeCursor()
    }

    private fun englishWordBeforeCursor(): String {
        val ic = currentInputConnection ?: return ""
        if (!ic.getSelectedText(0).isNullOrEmpty()) return ""
        // In the middle of a word: no suggestions (replacing half a word would surprise the user).
        val after = ic.getTextAfterCursor(1, 0)
        if (!after.isNullOrEmpty() && isWordChar(after[0])) return ""
        val before = ic.getTextBeforeCursor(MAX_WORD_LENGTH, 0)?.toString() ?: return ""
        var start = before.length
        while (start > 0 && isWordChar(before[start - 1])) start--
        val word = before.substring(start)
        return if (word.any { it.isLetter() }) word else ""
    }

    private fun isWordChar(c: Char) = c in 'a'..'z' || c in 'A'..'Z' || c == '\''

    /** Remembers where an English letter was touched; anything that is not a letter or apostrophe ends the word. */
    private fun recordTap(text: String, editing: Boolean) {
        val c = text.singleOrNull()?.lowercaseChar()
        when {
            editing || model.layoutId != LayoutId.LATIN || model.script == Script.SINGLISH -> wordTaps.clear()
            c != null && QwertyGeometry.isLetter(c) -> {
                val view = views?.keyboard
                wordTaps += QwertyGeometry.tap(c, view?.lastTapDx ?: 0f, view?.lastTapDy ?: 0f)
            }
            c == '\'' -> Unit
            else -> wordTaps.clear()
        }
    }

    /** Touch positions for [word] if they still match it letter for letter, else null (key centres are used). */
    private fun tapsFor(language: SuggestLanguage, word: String): List<Tap>? {
        if (language == SuggestLanguage.SINHALA) return null
        val letters = word.lowercase().filter(QwertyGeometry::isLetter)
        if (wordTaps.size != letters.length || wordTaps.indices.any { wordTaps[it].letter != letters[it] }) {
            wordTaps.clear()
            return null
        }
        return wordTaps.toList()
    }

    /** The text just before the word being typed (its previous word helps decide the word's language). */
    private fun textBeforeWord(language: SuggestLanguage, word: String): String {
        val ic = currentInputConnection ?: return ""
        val typedLength = when (language) {
            SuggestLanguage.SINHALA -> phonetic.composing.length
            SuggestLanguage.ENGLISH, SuggestLanguage.SINGLISH -> word.length
        }
        val before = ic.getTextBeforeCursor(CONTEXT_LENGTH + typedLength, 0)?.toString() ?: return ""
        return before.dropLast(typedLength)
    }

    /**
     * Asks for suggestions for the current word (in the background). With no word being typed, right after a finished
     * word and a space, asks for next-word predictions instead; otherwise hides the strip.
     */
    private fun updateSuggestions() {
        if (!::suggestions.isInitialized) return
        val language = suggestLanguage()
        val word = language?.let(::currentWord).orEmpty()
        if (language == null || word.isEmpty()) {
            toolsPinned = false
            wordTaps.clear()
            val before = language?.let { textBeforeCursor() }
            val suggester = language?.let { appContainer.dictionaries.get(it) }
            if (before != null && suggester != null && NextWords.previousWord(before) != null) {
                suggestions.predict(suggester, before)
            } else {
                suggestions.clear()
            }
            return
        }
        val suggester = appContainer.dictionaries.get(language)
        if (suggester == null) {
            loadDictionary(language)
            return
        }
        suggestions.request(suggester, word, taps = tapsFor(language, word), before = textBeforeWord(language, word))
    }

    /** The text just before the cursor, or "" when there is a selection or the field cannot be read. */
    private fun textBeforeCursor(): String {
        val ic = currentInputConnection ?: return ""
        if (!ic.getSelectedText(0).isNullOrEmpty()) return ""
        return ic.getTextBeforeCursor(CONTEXT_LENGTH, 0)?.toString().orEmpty()
    }

    /**
     * Loads every dictionary one after another, the one the keyboard is typing in first. Loading in parallel made
     * English wait behind Singlish (the slowest to build), so English had no suggestions or autocorrect for the
     * first seconds after the keyboard started.
     */
    private fun preloadDictionaries() {
        val order = (listOfNotNull(suggestLanguage()) + PRELOAD_ORDER).distinct()
            .filter { appContainer.dictionaries.get(it) == null && it !in loadingDictionaries }
        if (order.isEmpty()) return
        loadingDictionaries += order
        scope.launch {
            for (language in order) {
                withContext(Dispatchers.Default) { appContainer.dictionaries.load(language) }
                loadingDictionaries.remove(language)
                updateSuggestions()
            }
        }
    }

    private fun loadDictionary(language: SuggestLanguage) {
        if (!loadingDictionaries.add(language)) return
        scope.launch {
            withContext(Dispatchers.Default) { appContainer.dictionaries.load(language) }
            loadingDictionaries.remove(language)
            updateSuggestions()
        }
    }

    private fun renderCandidates(state: Suggestions?) {
        val v = views ?: return
        // A word being typed shows the strip once there is an alternative; predictions show from the first one.
        val predicting = state != null && state.typed.isEmpty()
        val show = state != null && !toolsPinned && state.candidates.size > (if (predicting) 0 else 1)
        v.candidatesRow.visibility = if (show) View.VISIBLE else View.GONE
        v.tools.visibility = if (show) View.INVISIBLE else View.VISIBLE
        if (!show) return
        // Bold marks what Space would commit; after a prediction Space types a plain space, so nothing is bold.
        val spaceCommits = if (predicting) null else state.autoCorrection?.takeIf { settings.autoCorrect } ?: state.candidates.first().text
        v.candidates.forEachIndexed { i, view ->
            val text = state.candidates.getOrNull(i)?.text
            view.text = text.orEmpty()
            view.isEnabled = text != null
            view.contentDescription = text?.let { getString(R.string.kb_suggestion, it) }
            view.setTypeface(null, if (text == spaceCommits) Typeface.BOLD else Typeface.NORMAL)
        }
    }

    /** Replaces the word being typed with the tapped suggestion, followed by a space. */
    private fun pickCandidate(index: Int) {
        val state = suggestions.state.value ?: return
        val choice = state.candidates.getOrNull(index)?.text ?: return
        val language = suggestLanguage() ?: return
        if (state.typed.isEmpty()) {
            insertPrediction(language, choice)
            return
        }
        val before = textBeforeWord(language, state.typed)
        if (!replaceCurrentWord(language, state.typed, choice)) return
        learnPicked(wordsLanguage(language, state, choice), choice)
        learnPair(language, before, choice)
        updateAutoCaps()
        bindKeyboard()
    }

    /** Types a predicted next word plus a space, and learns that the user chose it there. */
    private fun insertPrediction(language: SuggestLanguage, word: String) {
        val ic = currentInputConnection ?: return
        val before = textBeforeCursor()
        if (NextWords.previousWord(before) == null) return
        ic.beginBatchEdit()
        ic.commitText(word, 1)
        ic.commitText(" ", 1)
        ic.endBatchEdit()
        setFieldEmpty(false)
        toolsPinned = false
        learnPicked(language, word)
        learnPair(language, before, word)
        updateAutoCaps()
        bindKeyboard()
    }

    /**
     * Replaces the current word (which must still be [typed]) with [replacement] plus a space.
     * Returns false, changing nothing, if the word changed in the meantime.
     */
    private fun replaceCurrentWord(language: SuggestLanguage, typed: String, replacement: String): Boolean {
        val ic = currentInputConnection ?: return false
        ic.beginBatchEdit()
        try {
            when (language) {
                SuggestLanguage.SINHALA -> {
                    if (phonetic.composing.isEmpty() || phonetic.composing != typed) return false
                    ic.setComposingText(replacement, 1)
                    ic.finishComposingText()
                    phonetic.reset()
                    composingInPreview = false
                }
                SuggestLanguage.ENGLISH, SuggestLanguage.SINGLISH -> {
                    if (englishWordBeforeCursor() != typed) return false
                    ic.deleteSurroundingText(typed.length, 0)
                    ic.commitText(replacement, 1)
                }
            }
            ic.commitText(" ", 1)
        } finally {
            ic.endBatchEdit()
        }
        setFieldEmpty(false)
        toolsPinned = false
        suggestions.clear()
        return true
    }

    /**
     * Gentle autocorrect at Space: replaces the word only when the suggester proposes a correction (an unknown word
     * with a close, common alternative) and the safety rules allow it. Returns true when it replaced the word and
     * added the space.
     */
    private fun autoCorrectAtSpace(): Boolean {
        if (!settings.autoCorrect) return false
        val language = suggestLanguage() ?: return false
        val typed = when (language) {
            SuggestLanguage.SINHALA -> phonetic.composing
            SuggestLanguage.ENGLISH, SuggestLanguage.SINGLISH -> englishWordBeforeCursor()
        }
        if (typed.isEmpty() || AutoCorrect.rejectionKey(typed) in rejectedCorrections) return false
        // Use the strip's result if it is for this word; otherwise compute it now (fast typists press Space early).
        val state = suggestions.state.value?.takeIf { it.typed == typed }
            ?: currentWord(language).let { word ->
                appContainer.dictionaries.get(language)?.suggest(
                    word, taps = tapsFor(language, word), before = textBeforeWord(language, word),
                )
            }
            ?: return false
        val correction = state.autoCorrection?.takeIf { state.typed == typed } ?: return false
        if (language == SuggestLanguage.ENGLISH) {
            val before = currentInputConnection?.getTextBeforeCursor(typed.length + CONTEXT_LENGTH, 0)?.toString() ?: return false
            if (!AutoCorrect.allowedForEnglish(typed, before.dropLast(typed.length))) return false
        }
        val before = textBeforeWord(language, typed)
        if (!replaceCurrentWord(language, typed, correction)) return false
        lastCorrection = LastCorrection(original = typed, replacement = correction)
        learnPair(language, before, correction)
        return true
    }

    /** Backspace right after an autocorrection: puts back what the user typed and stops correcting that word. */
    private fun undoAutoCorrection(last: LastCorrection): Boolean {
        val ic = currentInputConnection ?: return false
        val corrected = last.replacement + " "
        if (ic.getTextBeforeCursor(corrected.length, 0)?.toString() != corrected) return false
        ic.beginBatchEdit()
        ic.deleteSurroundingText(corrected.length, 0)
        ic.commitText(last.original, 1)
        ic.endBatchEdit()
        rejectedCorrections += AutoCorrect.rejectionKey(last.original)
        // Undoing a correction is a vote for the typed spelling; a few votes make it a learned word.
        if (settings.learnWords && policy.allowLearning) {
            suggestLanguage()?.let { appContainer.userWords.get(it).noteTyped(learnKey(it, last.original)) }
        }
        return true
    }

    /** A word the user finished without picking anything: learn it if it is unknown and typed often. */
    private fun noteFinishedWord() {
        if (!settings.learnWords || !policy.allowLearning) return
        val language = suggestLanguage() ?: return
        val word = when (language) {
            SuggestLanguage.SINHALA -> phonetic.composing
            SuggestLanguage.ENGLISH, SuggestLanguage.SINGLISH -> englishWordBeforeCursor()
        }
        if (word.isEmpty()) return
        // Which word follows which is learned for every finished word, known or not.
        learnPair(language, textBeforeWord(language, word), word)
        val state = suggestions.state.value?.takeIf { it.typed == word } ?: return
        // Learn by repetition only words the keyboard had no correction for (a new name or slang word). Repeating
        // a typo that has an obvious fix (dknt → don't) is not the user choosing that spelling.
        if (!state.typedIsKnown && state.autoCorrection == null) {
            val learnAs = wordsLanguage(language, state, word)
            appContainer.userWords.get(learnAs).noteTyped(learnKey(learnAs, word))
        }
    }

    private fun learnPicked(language: SuggestLanguage, word: String) {
        if (settings.learnWords && policy.allowLearning) appContainer.userWords.get(language).notePicked(learnKey(language, word))
    }

    /** Remembers that [word] followed the last word of [before] (context and next-word prediction). */
    private fun learnPair(language: SuggestLanguage, before: String, word: String) {
        if (!settings.learnWords || !policy.allowLearning) return
        val previous = NextWords.previousWord(before) ?: return
        appContainer.userWords.pairs(language).note(previous, word)
    }

    /** Latin-letter words are learned in lower case (the speller restores the user's capitalisation). */
    private fun learnKey(language: SuggestLanguage, word: String) =
        if (language != SuggestLanguage.SINHALA) word.lowercase(java.util.Locale.ROOT) else word

    /**
     * Which language's learned words [word] belongs to: a word typed in English that read as Singlish is learned as
     * Singlish (so it keeps being recognised), and a Sinhala-script word picked in Singlish is learned as Sinhala.
     */
    private fun wordsLanguage(language: SuggestLanguage, state: Suggestions?, word: String): SuggestLanguage = when {
        SinglishSuggester.isSinhala(word) -> SuggestLanguage.SINHALA
        language == SuggestLanguage.ENGLISH && state?.singlish == true -> SuggestLanguage.SINGLISH
        else -> language
    }

    private fun saveLearnedWords() {
        val store = appContainer.userWords
        scope.launch { withContext(Dispatchers.IO) { store.saveChanged() } }
    }

    /** A letter picked by long-press in Singlish: typed as one unit into the word being composed. */
    // ---- Long-press menus and gestures ---------------------------------------------------------------

    /**
     * What holding the script key offers: the two other scripts (the one a tap goes to first) and, if there is one,
     * the next keyboard (null).
     */
    private fun scriptChoices(): List<Script?> {
        val scripts = listOf(model.nextScript) + Script.entries.filter { it != model.script && it != model.nextScript }
        return scripts + if (shouldOfferSwitchingToNextInputMethod()) listOf(null) else emptyList()
    }

    /**
     * Options shown when [key] is held. Letters: the Singlish letter variants (in Singlish) or the letter itself,
     * plus the digit for top-row keys (q → 1). The script key: a small keyboard menu.
     */
    private fun keyVariants(key: Key): List<String> = when (key.type) {
        KeyType.SCRIPT -> scriptChoices().map { it?.let(KeyboardModel::labelOf) ?: NEXT_KEYBOARD_LABEL }
        KeyType.CHAR -> {
            val digit = model.digitHint(key)
            val letters = if (isSinglishTyping) {
                SinhalaPhonetic.variants(key.output).map(SinhalaPhonetic::display)
            } else {
                listOf(model.output(key))
            }
            when {
                digit != null -> letters + digit
                isSinglishTyping -> letters
                else -> emptyList()
            }
        }
        else -> emptyList()
    }

    private fun pickVariant(key: Key, index: Int) {
        when (key.type) {
            KeyType.SCRIPT -> {
                val target = scriptChoices().getOrElse(index) { return }
                finishComposing()
                if (target == null) {
                    switchToNextIme()
                } else {
                    model.selectScript(target)
                    bindKeyboard()
                    updateSuggestions()
                }
            }
            KeyType.CHAR -> {
                val digit = model.digitHint(key)
                when {
                    digit != null && index == keyVariants(key).lastIndex -> onKey(Key(KeyType.CHAR, digit))
                    isSinglishTyping -> typeVariant(key, index)
                    else -> onKey(key)
                }
            }
            else -> Unit
        }
    }

    /** Space-bar gesture: moves the cursor like arrow keys (characters sideways, lines up and down). */
    private fun moveCursor(dx: Int, dy: Int) {
        if (controller.isEditing) return
        finishComposing()
        lastCorrection = null
        val ic = currentInputConnection ?: return
        ic.beginBatchEdit()
        repeat(kotlin.math.abs(dx)) {
            sendDownUpKeyEvents(if (dx < 0) KeyEvent.KEYCODE_DPAD_LEFT else KeyEvent.KEYCODE_DPAD_RIGHT)
        }
        repeat(kotlin.math.abs(dy)) {
            sendDownUpKeyEvents(if (dy < 0) KeyEvent.KEYCODE_DPAD_UP else KeyEvent.KEYCODE_DPAD_DOWN)
        }
        ic.endBatchEdit()
    }

    /**
     * Backspace-slide gesture: selects the last [words] words before the cursor so the user sees what will go
     * (0 puts the cursor back). Sensitive fields are never read, so the gesture does nothing there.
     */
    private fun selectWordsToDelete(words: Int) {
        if (controller.isEditing || policy.sensitive) return
        val ic = currentInputConnection ?: return
        if (!deleteActive) {
            if (words == 0) return
            finishComposing()
            lastCorrection = null
            deleteText = ic.getTextBeforeCursor(DELETE_LOOKBACK, 0)?.toString().orEmpty()
            deleteAnchor = if (selectionStart == selectionEnd) selectionEnd else -1
            deleteActive = deleteText.isNotEmpty()
            if (!deleteActive) return
        }
        deleteLength = deleteText.length - TextEdits.wordStart(deleteText, words)
        // With a known cursor, show the selection; otherwise delete blind when the finger lifts.
        if (deleteAnchor >= 0) ic.setSelection(deleteAnchor - deleteLength, deleteAnchor)
        if (words == 0) resetDelete()
    }

    private fun deleteSelectedWords() {
        val ic = currentInputConnection
        if (ic != null && deleteLength > 0) {
            if (deleteAnchor >= 0) {
                ic.beginBatchEdit()
                ic.setSelection(deleteAnchor - deleteLength, deleteAnchor)
                ic.commitText("", 1)
                ic.endBatchEdit()
            } else {
                ic.deleteSurroundingText(deleteLength, 0)
            }
        }
        resetDelete()
        updateAutoCaps()
        bindKeyboard()
        updateSuggestions()
    }

    private fun resetDelete() {
        deleteActive = false
        deleteAnchor = -1
        deleteText = ""
        deleteLength = 0
    }

    /** Shift held + Backspace: deletes the character after the cursor. */
    private fun deleteForward() {
        if (controller.isEditing) return
        finishComposing()
        lastCorrection = null
        val ic = currentInputConnection ?: return
        if (!ic.getSelectedText(0).isNullOrEmpty()) {
            ic.commitText("", 1)
        } else if (!ic.deleteSurroundingTextInCodePoints(0, 1)) {
            sendDownUpKeyEvents(KeyEvent.KEYCODE_FORWARD_DEL)
        }
        updateSuggestions()
    }

    private fun typeVariant(key: Key, index: Int) {
        if (!isSinglishTyping) return
        val keys = SinhalaPhonetic.variants(key.output).getOrNull(index) ?: return
        lastCorrection = null
        if (phonetic.composing.isEmpty()) composingInPreview = controller.isEditing
        // The key's own letter (index 0) behaves exactly like a tap; other letters must not merge with earlier keys.
        if (index == 0) phonetic.type(keys) else phonetic.typeVariant(keys)
        showComposing()
        if (phonetic.isFull) finishComposing()
        model.afterCharacter()
        bindKeyboard()
        updateSuggestions()
    }

    /** Shows the Singlish word being typed: underlined in the editor, or in the translation preview. */
    private fun showComposing() {
        val text = phonetic.composing
        if (composingInPreview) {
            controller.setEditComposing(text)
        } else {
            currentInputConnection?.setComposingText(text, 1)
            if (text.isNotEmpty()) setFieldEmpty(false)
        }
    }

    /** Ends the Singlish word, keeping its Sinhala text where it was being typed. */
    private fun finishComposing() {
        if (phonetic.composing.isEmpty()) return
        val text = phonetic.finish()
        if (composingInPreview) {
            controller.setEditComposing("")
            controller.appendToEdit(text)
        } else {
            currentInputConnection?.finishComposingText()
        }
        composingInPreview = false
    }

    private fun deleteBackward() {
        val ic = currentInputConnection ?: return
        val selected = ic.getSelectedText(0)
        when {
            !selected.isNullOrEmpty() -> ic.commitText("", 1)
            deleteEmojiBeforeCursor(ic) -> Unit
            // Code points, so surrogate pairs are deleted whole.
            ic.deleteSurroundingTextInCodePoints(1, 0) -> Unit
            // Some editors reject surrounding-text deletion; a key event is their fallback.
            else -> sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL)
        }
        updateAutoCaps()
    }

    /**
     * A flag, a skin-toned hand or a joined emoji is several code points; this removes it in one press instead
     * of leaving half of it. Returns false when the text before the cursor does not end in such an emoji, and
     * in sensitive fields, whose text is never read.
     */
    private fun deleteEmojiBeforeCursor(ic: InputConnection): Boolean {
        if (policy.sensitive) return false
        val before = ic.getTextBeforeCursor(BackspaceUnit.LOOKBEHIND_CHARS, 0) ?: return false
        val length = BackspaceUnit.emojiSequenceLength(before)
        return length > 0 && ic.deleteSurroundingText(length, 0)
    }

    private fun switchToNextIme() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            switchToNextInputMethod(false)
        } else {
            @Suppress("DEPRECATION")
            getSystemService(InputMethodManager::class.java)
                ?.switchToNextInputMethod(window?.window?.attributes?.token, false)
        }
    }

    /** Returns true if the shift state changed. */
    private fun updateAutoCaps(): Boolean {
        val before = model.shift
        val info = currentInputEditorInfo
        val caps = policy.autoCapitalize && info != null &&
            (currentInputConnection?.getCursorCapsMode(info.inputType) ?: 0) != 0
        model.applyAutoCaps(caps)
        return before != model.shift
    }

    private fun bindKeyboard() {
        val v = views ?: return
        val layout = layoutCache.getOrPut(model.layoutId) { KeyboardLayouts.layout(model.layoutId, model.numberRow) }
        // Holding the script key opens its menu (see keyVariants), which includes switching keyboards.
        v.keyboard.longPressEnabled = false
        v.keyboard.bind(layout, model, policy.enterAction)
    }

    /**
     * Exactly one of the keys, the emoji panel, the clipboard history and the language picker shows; the keys always
     * keep their space.
     */
    private fun showContent() {
        val v = views ?: return
        val picking = pickerTarget != null
        val emoji = emojiOpen && !picking
        val clips = clipboardOpen && !picking && !emojiOpen
        if (emoji) v.emoji.prepare(model.lettersLabel)
        if (clips) renderClipboard()
        v.picker.visibility = if (picking) View.VISIBLE else View.GONE
        v.emoji.visibility = if (emoji) View.VISIBLE else View.GONE
        v.clipboard.visibility = if (clips) View.VISIBLE else View.GONE
        v.keyboard.visibility = if (picking || emoji || clips) View.INVISIBLE else View.VISIBLE
    }

    // ---- toolbar & picker ---------------------------------------------------------------------

    private fun wireToolbar(v: Views) {
        v.source.setOnClickListener { togglePicker(PickerTarget.SOURCE) }
        v.target.setOnClickListener { togglePicker(PickerTarget.TARGET) }
        v.swap.setOnClickListener { scope.launch { appContainer.settingsRepository.swapLanguages() } }
        v.mode.setOnClickListener {
            val newMode = settings.mode.toggled()
            scope.launch { appContainer.settingsRepository.setMode(newMode) }
            controller.switchMode(newMode)
        }
        v.translate.setOnClickListener { startTranslation() }
        v.settings.setOnClickListener { openApp() }
        v.root.findViewById<View>(R.id.kb_clipboard).setOnClickListener { onClipboardButton() }
        v.actionDismiss.setOnClickListener { controller.cancel() }
        v.actionRetry.setOnClickListener {
            if (controller.state.value is PanelState.Message) startTranslation() else controller.retry()
        }
        v.actionAltMode.setOnClickListener {
            val ready = controller.state.value as? PanelState.Ready ?: return@setOnClickListener
            controller.switchMode(ready.request.mode.toggled())
        }
        v.actionEdit.setOnClickListener {
            finishComposing()
            if (controller.isEditing) controller.stopEditing() else controller.startEditing()
        }
        v.candidates.forEachIndexed { i, view -> view.setOnClickListener { pickCandidate(i) } }
        v.showTools.setOnClickListener {
            toolsPinned = true
            renderCandidates(suggestions.state.value)
        }
    }

    private fun renderToolbar() {
        val v = views ?: return
        val catalog = appContainer.languageRepository.catalog.value
        val sourceName = if (settings.autoDetect) getString(R.string.kb_auto) else nameOf(settings.sourceLanguage)
        v.source.text = if (settings.autoDetect) getString(R.string.kb_auto) else shortLabel(settings.sourceLanguage)
        v.source.contentDescription = getString(R.string.kb_source_language, sourceName)
        v.target.text = shortLabel(settings.targetLanguage)
        v.target.contentDescription = getString(R.string.kb_target_language, nameOf(settings.targetLanguage))
        val modeLabel = getString(if (settings.mode == TranslationMode.NATURAL) R.string.kb_mode_natural else R.string.kb_mode_direct)
        v.modeLabel.text = modeLabel
        v.mode.contentDescription = getString(R.string.kb_mode_toggle_desc, modeLabel)
        val enabled = !policy.sensitive
        v.translate.isEnabled = enabled
        // Dimmed while there is nothing to translate; a tap still explains what to do.
        v.translate.alpha = when {
            !enabled -> 0.4f
            fieldEmpty -> 0.55f
            else -> 1f
        }
        if (pickerTarget != null) renderPicker()
        if (catalog.languages.isEmpty()) v.translate.isEnabled = false
    }

    private fun shortLabel(code: String): String = appContainer.languageRepository.find(code)?.shortLabel ?: code.uppercase()
    private fun nameOf(code: String): String = appContainer.languageRepository.find(code)?.name ?: code

    private fun togglePicker(target: PickerTarget) {
        if (pickerTarget == target) hidePicker() else {
            pickerTarget = target
            renderPicker()
        }
    }

    private fun hidePicker() {
        pickerTarget = null
        showContent()
    }

    private fun renderPicker() {
        val v = views ?: return
        val target = pickerTarget ?: return
        val ctx = v.root.context
        // Match the keyboard's height so the IME window doesn't jump.
        v.picker.layoutParams = v.picker.layoutParams.apply { height = v.keyboard.height.takeIf { it > 0 } ?: ViewGroup.LayoutParams.WRAP_CONTENT }
        showContent()
        val list = v.pickerList
        list.removeAllViews()
        list.addView(pickerHeader(ctx, getString(if (target == PickerTarget.SOURCE) R.string.kb_choose_source else R.string.kb_choose_target), back = true))
        val catalog = appContainer.languageRepository.catalog.value
        if (target == PickerTarget.SOURCE && catalog.autoDetection) {
            list.addView(pickerRow(ctx, getString(R.string.kb_auto), null, selected = settings.autoDetect) {
                scope.launch { appContainer.settingsRepository.setAutoDetect(true) }
                hidePicker()
            })
        }
        val current = if (target == PickerTarget.SOURCE) settings.sourceLanguage.takeUnless { settings.autoDetect } else settings.targetLanguage
        for (group in LanguageSelection.groups(catalog.languages, settings.favorites, settings.recents)) {
            val title = when (group.section) {
                LanguageSection.FAVORITES -> R.string.kb_favorites
                LanguageSection.RECENT -> R.string.kb_recent
                LanguageSection.ALL -> R.string.kb_all_languages
            }
            list.addView(pickerHeader(ctx, getString(title), back = false))
            for (lang in group.languages) {
                list.addView(pickerRow(ctx, lang.name, lang, selected = lang.code == current) {
                    scope.launch {
                        if (target == PickerTarget.SOURCE) appContainer.settingsRepository.setSourceLanguage(lang.code)
                        else appContainer.settingsRepository.setTargetLanguage(lang.code)
                    }
                    hidePicker()
                })
            }
        }
    }

    private fun pickerHeader(ctx: android.content.Context, text: String, back: Boolean): View {
        val density = resources.displayMetrics.density
        return TextView(ctx).apply {
            this.text = if (back) "‹  $text" else text
            setTextColor(ContextCompat.getColor(ctx, if (back) R.color.kb_key_text else R.color.kb_secondary_text))
            textSize = if (back) 15f else 12f
            gravity = Gravity.CENTER_VERTICAL
            minHeight = ((if (back) 48 else 32) * density).toInt()
            setPadding((16 * density).toInt(), 0, (16 * density).toInt(), 0)
            if (back) {
                contentDescription = getString(R.string.kb_back_to_keyboard)
                isClickable = true
                setOnClickListener { hidePicker() }
            }
        }
    }

    private fun pickerRow(ctx: android.content.Context, title: String, lang: Language?, selected: Boolean, onClick: () -> Unit): View {
        val density = resources.displayMetrics.density
        return TextView(ctx).apply {
            val native = lang?.nativeName?.takeIf { it != lang.name }
            val limited = if (lang?.quality == Quality.LIMITED) " · limited" else ""
            text = buildString {
                if (selected) append("✓ ")
                append(title)
                if (native != null) append("  ").append(native)
                append(limited)
            }
            setTextColor(ContextCompat.getColor(ctx, R.color.kb_key_text))
            textSize = 16f
            gravity = Gravity.CENTER_VERTICAL
            minHeight = (48 * density).toInt()
            setPadding((16 * density).toInt(), 0, (16 * density).toInt(), 0)
            isClickable = true
            isFocusable = true
            setBackgroundResource(android.R.drawable.list_selector_background)
            setOnClickListener { onClick() }
        }
    }

    // ---- clipboard history ----------------------------------------------------------------------

    /** Opens (or closes) the clipboard history; with history off, pastes the current copy as before. */
    private fun onClipboardButton() {
        if (!settings.clipboardHistory) {
            pasteFromClipboard()
            return
        }
        if (policy.sensitive) {
            controller.markSensitive()
            return
        }
        if (clipboardOpen) {
            closeClipboard()
            return
        }
        finishComposing()
        hidePicker()
        recordClip()
        emojiOpen = false
        clipboardOpen = true
        showContent()
    }

    private fun closeClipboard() {
        clipboardOpen = false
        showContent()
        updateAutoCaps()
        bindKeyboard()
    }

    private fun renderClipboard() {
        val v = views ?: return
        val history = appContainer.clipboardHistory.history
        val now = System.currentTimeMillis()
        v.clipboard.show(history.recent(now).map { it.text }, history.pinned().map { it.text }, model.lettersLabel)
        saveClipboardHistory()
    }

    /** Pastes a copy from the history and goes back to the keys. */
    private fun pasteText(text: String) {
        if (policy.sensitive) {
            controller.markSensitive()
            return
        }
        finishComposing()
        val ic = currentInputConnection ?: return
        ic.commitText(text, 1)
        setFieldEmpty(false)
        closeClipboard()
        updateSuggestions()
    }

    private fun editHistory(change: (ClipboardHistory) -> Unit) {
        change(appContainer.clipboardHistory.history)
        if (clipboardOpen) renderClipboard() else saveClipboardHistory()
    }

    /**
     * Adds the current system copy to the history, unless history is off or the copy looks private (see
     * [ClipboardHistory.add]). Reading the clipboard is allowed because this is the default keyboard.
     */
    private fun recordClip() {
        if (!settings.clipboardHistory) return
        val clip = runCatching { clipboard?.primaryClip }.getOrNull() ?: return
        if (clip.itemCount == 0) return
        val description = clip.description
        val text = clip.getItemAt(0).text?.toString() ?: return
        val sensitive = description.extras?.getBoolean(SENSITIVE_CLIP_EXTRA) == true
        val history = appContainer.clipboardHistory.history
        history.add(text, System.currentTimeMillis(), sensitive, clipKey = "${description.timestamp}:${text.hashCode()}")
        if (clipboardOpen) renderClipboard() else saveClipboardHistory()
    }

    private fun saveClipboardHistory() {
        val store = appContainer.clipboardHistory
        if (!store.history.isDirty) return
        val text = store.history.serialize()
        scope.launch { withContext(Dispatchers.IO) { store.write(text) } }
    }

    /** History was turned off: forget every copy, pinned ones too. */
    private fun forgetClipboardHistory() {
        val store = appContainer.clipboardHistory
        store.history.clearAll()
        saveClipboardHistory()
        if (clipboardOpen) closeClipboard()
    }

    /** Reads the clipboard on this explicit tap, then pastes into the focused field. */
    private fun pasteFromClipboard() {
        if (policy.sensitive) {
            controller.markSensitive()
            return
        }
        finishComposing()
        hidePicker()
        val text = readClipboardText()
        if (text.isNullOrBlank()) {
            controller.showMessage(PanelMessage.CLIPBOARD_EMPTY)
            return
        }
        val ic = currentInputConnection ?: return
        ic.commitText(text, 1)
        setFieldEmpty(false)
        controller.showMessage(PanelMessage.CLIPBOARD_PASTED)
        views?.root?.postDelayed({
            if ((controller.state.value as? PanelState.Message)?.message == PanelMessage.CLIPBOARD_PASTED) controller.cancel()
        }, 1800)
        updateAutoCaps()
        bindKeyboard()
    }

    private fun readClipboardText(): String? {
        val clip = runCatching { clipboard?.primaryClip }.getOrNull() ?: return null
        if (clip.itemCount == 0) return null
        return clip.getItemAt(0).coerceToText(this)?.toString()?.take(DefaultTranslationRepository.MAX_TEXT_CHARS)
    }

    private fun openApp(destination: String = MainActivity.DEST_SETTINGS) {
        startActivity(
            Intent(this, MainActivity::class.java)
                .putExtra(MainActivity.EXTRA_DESTINATION, destination)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        )
    }

    // ---- translation ----------------------------------------------------------------------------

    private fun startTranslation() {
        finishComposing()
        if (policy.sensitive) {
            controller.markSensitive()
            return
        }
        hidePicker()
        val ic = currentInputConnection ?: return
        val snapshot = SourceCapture.capture(InputConnectionField(ic), DefaultTranslationRepository.MAX_TEXT_CHARS)
        if (snapshot == null || snapshot.text.isBlank()) {
            controller.showMessage(PanelMessage.NOTHING_TO_TRANSLATE)
            return
        }
        controller.translate(
            snapshot,
            TranslationRequest(
                text = snapshot.text,
                sourceLanguage = settings.effectiveSource,
                targetLanguage = settings.targetLanguage,
                mode = settings.mode,
                politeness = settings.politeness,
            ),
        )
    }

    /**
     * Replaces the typed message with the translation. With [send], also presses the app's Send action when the
     * field has one (many chat apps, such as WhatsApp, keep Send as their own button, which a keyboard cannot press).
     */
    private fun insertTranslation(send: Boolean = false) {
        finishComposing()
        val ready = controller.state.value as? PanelState.Ready ?: return
        if (ready.origin != Origin.FIELD) return
        val ic = currentInputConnection ?: return
        val ok = SourceCapture.replace(InputConnectionField(ic), ready.snapshot, ready.finalText)
        if (!ok) {
            controller.showMessage(PanelMessage.TEXT_CHANGED)
            return
        }
        val message = when {
            !send -> PanelMessage.INSERTED
            policy.enterAction == EditorInfo.IME_ACTION_SEND && ic.performEditorAction(EditorInfo.IME_ACTION_SEND) -> PanelMessage.SENT
            else -> PanelMessage.INSERTED_TAP_SEND
        }
        controller.showMessage(message)
        views?.root?.postDelayed({
            if ((controller.state.value as? PanelState.Message)?.message == message) controller.cancel()
        }, 2500)
        updateAutoCaps()
        bindKeyboard()
    }

    /**
     * A message the user just copied is translated into their own language, unless it looks private, is old, or
     * is already in that language (see [CopiedText]). Never replaces a translation that is already showing.
     */
    private fun translateCopiedMessage() {
        if (!settings.translateCopied || policy.sensitive) return
        val current = controller.state.value
        if (current != PanelState.Hidden && current !is PanelState.Message) return
        val clip = runCatching { clipboard?.primaryClip }.getOrNull() ?: return
        if (clip.itemCount == 0) return
        val description = clip.description
        val text = clip.getItemAt(0).text?.toString()
        val key = "${description.timestamp}:${text.hashCode()}"
        if (key == handledClipKey) return
        handledClipKey = key
        val sensitive = description.extras?.getBoolean(SENSITIVE_CLIP_EXTRA) == true
        val copied = CopiedText.Clip(
            text = text,
            // ClipDescription timestamps use the wall clock (System.currentTimeMillis), not time since boot.
            ageMs = System.currentTimeMillis() - description.timestamp,
            sensitive = sensitive,
            label = description.label,
        )
        val own = settings.sourceLanguage
        if (text == null || !CopiedText.shouldTranslate(copied, own, DefaultTranslationRepository.MAX_TEXT_CHARS)) return
        val trimmed = text.trim()
        controller.translate(
            SourceSnapshot(text = trimmed, before = "", after = "", fromSelection = false),
            TranslationRequest(
                text = trimmed,
                sourceLanguage = Languages.AUTO,
                targetLanguage = own,
                mode = settings.mode,
                politeness = settings.politeness,
            ),
            Origin.CLIPBOARD,
        )
    }

    /** Copies the translation of a copied message (labelled so it is not translated again). */
    private fun copyTranslation() {
        val ready = controller.state.value as? PanelState.Ready ?: return
        val clip = ClipData.newPlainText(CopiedText.OWN_LABEL, ready.finalText)
        runCatching { clipboard?.setPrimaryClip(clip) }
        controller.showMessage(PanelMessage.COPIED)
        views?.root?.postDelayed({
            if ((controller.state.value as? PanelState.Message)?.message == PanelMessage.COPIED) controller.cancel()
        }, 2000)
    }

    // ---- panel rendering ------------------------------------------------------------------------

    private fun render(state: PanelState) {
        if (composingInPreview && !(state is PanelState.Ready && state.editing)) {
            // The preview being edited went away (dismissed, retried...): drop its unfinished word.
            phonetic.reset()
            composingInPreview = false
        }
        if (state is PanelState.Ready && state.editing) suggestions.clear()
        val v = views ?: return
        v.panel.visibility = if (state == PanelState.Hidden) View.GONE else View.VISIBLE
        v.progress.visibility = View.GONE
        v.result.visibility = View.GONE
        v.note.visibility = View.GONE
        listOf(v.actionDismiss, v.actionAltMode, v.actionEdit, v.actionRetry, v.actionPrimary).forEach { it.visibility = View.GONE }
        v.actionRetry.text = getString(R.string.kb_retry)

        when (state) {
            PanelState.Hidden -> Unit
            PanelState.Sensitive -> v.status.text = getString(R.string.kb_sensitive_field)
            is PanelState.Message -> {
                v.status.text = getString(
                    when (state.message) {
                        PanelMessage.NOTHING_TO_TRANSLATE -> R.string.kb_nothing_to_translate
                        PanelMessage.TEXT_CHANGED -> R.string.kb_text_changed
                        PanelMessage.INSERTED -> R.string.kb_inserted
                        PanelMessage.SENT -> R.string.kb_sent
                        PanelMessage.INSERTED_TAP_SEND -> R.string.kb_inserted_tap_send
                        PanelMessage.COPIED -> R.string.kb_copied
                        PanelMessage.CLIPBOARD_EMPTY -> R.string.kb_clipboard_empty
                        PanelMessage.CLIPBOARD_PASTED -> R.string.kb_clipboard_pasted
                    },
                )
                v.actionDismiss.visibility = View.VISIBLE
                if (state.message == PanelMessage.TEXT_CHANGED) {
                    v.actionRetry.text = getString(R.string.kb_retranslate)
                    v.actionRetry.visibility = View.VISIBLE
                }
            }
            is PanelState.Loading -> {
                v.progress.visibility = View.VISIBLE
                v.status.text = getString(if (state.origin == Origin.CLIPBOARD) R.string.kb_translating_copied else R.string.kb_translating)
                v.actionDismiss.text = getString(R.string.kb_cancel)
                v.actionDismiss.visibility = View.VISIBLE
            }
            is PanelState.Ready -> renderReady(v, state)
            is PanelState.Failed -> {
                v.status.text = translationErrorMessage(state.error)
                v.actionDismiss.text = getString(R.string.kb_dismiss)
                v.actionDismiss.visibility = View.VISIBLE
                when (state.error) {
                    TranslationError.Unauthenticated -> {
                        v.actionPrimary.text = getString(R.string.kb_sign_in)
                        v.actionPrimary.visibility = View.VISIBLE
                        v.actionPrimary.setOnClickListener { openApp(MainActivity.DEST_SIGN_IN) }
                    }
                    TranslationError.QuotaExceeded,
                    TranslationError.FeatureRequiresPlus,
                    -> {
                        v.actionPrimary.text = getString(R.string.kb_upgrade)
                        v.actionPrimary.visibility = View.VISIBLE
                        v.actionPrimary.setOnClickListener { openApp(MainActivity.DEST_SUBSCRIPTION) }
                    }
                    else -> if (state.error.retryable) v.actionRetry.visibility = View.VISIBLE
                }
            }
        }
        if (state !is PanelState.Loading) v.actionDismiss.text = getString(R.string.kb_dismiss)
    }

    private fun renderReady(v: Views, state: PanelState.Ready) {
        if (state.origin == Origin.CLIPBOARD) {
            renderCopied(v, state)
            return
        }
        val t = state.translation
        val modeName = getString(if (state.request.mode == TranslationMode.NATURAL) R.string.kb_mode_natural else R.string.kb_mode_direct)
        val detected = t.detectedSourceLanguage?.takeIf { state.request.sourceLanguage == Languages.AUTO }
            ?.let { " · " + getString(R.string.kb_detected, nameOf(it)) } ?: ""
        v.status.text = if (state.editing) getString(R.string.kb_editing_hint) else "$modeName → ${nameOf(state.request.targetLanguage)}$detected"
        v.result.visibility = View.VISIBLE
        v.result.text = if (state.editing) state.finalText + state.composing + "▏" else state.finalText

        val notes = buildList {
            if (t.isMock) add(getString(R.string.kb_mock_warning))
            if (t.uncertain) add(getString(R.string.kb_uncertain))
            listOf(state.request.sourceLanguage, state.request.targetLanguage, t.detectedSourceLanguage)
                .mapNotNull { code -> code?.let { appContainer.languageRepository.find(it) } }
                .filter { it.quality == Quality.LIMITED }
                .distinctBy { it.code }
                .forEach { add(getString(R.string.kb_limited_quality, it.name)) }
        }
        if (notes.isNotEmpty()) {
            v.note.text = TextUtils.join("\n", notes)
            v.note.visibility = View.VISIBLE
        }

        v.actionEdit.text = getString(if (state.editing) R.string.kb_done_editing else R.string.kb_edit)
        v.actionEdit.visibility = View.VISIBLE
        if (!state.editing) {
            v.actionDismiss.visibility = View.VISIBLE
            v.actionAltMode.text = getString(if (state.request.mode == TranslationMode.NATURAL) R.string.kb_mode_direct else R.string.kb_mode_natural)
            v.actionAltMode.visibility = View.VISIBLE
        }
        v.actionPrimary.text = getString(R.string.kb_insert)
        v.actionPrimary.visibility = View.VISIBLE
        v.actionPrimary.setOnClickListener { insertTranslation() }

        // After Translate: insert (and send) straight away, unless the translation needs a look first.
        val automatic = settings.afterTranslate != AfterTranslate.REVIEW && !state.editing && state.editedText == null
        if (automatic && !t.uncertain && !t.isMock) insertTranslation(send = settings.afterTranslate == AfterTranslate.SEND)
    }

    /** A copied message: its translation, the original underneath, and Copy instead of Insert. */
    private fun renderCopied(v: Views, state: PanelState.Ready) {
        val t = state.translation
        val from = t.detectedSourceLanguage?.let(::nameOf) ?: getString(R.string.kb_auto)
        v.status.text = getString(R.string.kb_copied_status, from, nameOf(state.request.targetLanguage))
        v.result.visibility = View.VISIBLE
        v.result.text = state.finalText
        val original = state.request.text.let { if (it.length > ORIGINAL_PREVIEW) it.take(ORIGINAL_PREVIEW) + "…" else it }
        val notes = buildList {
            add(getString(R.string.kb_original, original))
            if (t.isMock) add(getString(R.string.kb_mock_warning))
            if (t.uncertain) add(getString(R.string.kb_uncertain))
        }
        v.note.text = TextUtils.join("\n", notes)
        v.note.visibility = View.VISIBLE
        v.actionDismiss.visibility = View.VISIBLE
        v.actionAltMode.text = getString(if (state.request.mode == TranslationMode.NATURAL) R.string.kb_mode_direct else R.string.kb_mode_natural)
        v.actionAltMode.visibility = View.VISIBLE
        v.actionPrimary.text = getString(R.string.kb_copy)
        v.actionPrimary.visibility = View.VISIBLE
        v.actionPrimary.setOnClickListener { copyTranslation() }
    }

    private companion object {
        const val BOTTOM_GAP_DP = 10
        const val MAX_WORD_LENGTH = 48
        /** ClipDescription.EXTRA_IS_SENSITIVE (Android 13+); the same key is honoured on older versions. */
        const val SENSITIVE_CLIP_EXTRA = "android.content.extra.IS_SENSITIVE"
        /** English first (most typing), then Sinhala; Singlish is built from both and takes longest. */
        private val PRELOAD_ORDER = listOf(SuggestLanguage.ENGLISH, SuggestLanguage.SINHALA, SuggestLanguage.SINGLISH)
        const val ORIGINAL_PREVIEW = 200
        /** Characters before a word read to decide whether autocorrect may touch it. */
        const val CONTEXT_LENGTH = 64
        /** How much text before the cursor the Backspace slide can select. */
        const val DELETE_LOOKBACK = 1000
        const val NEXT_KEYBOARD_LABEL = "⌨"

    }
}

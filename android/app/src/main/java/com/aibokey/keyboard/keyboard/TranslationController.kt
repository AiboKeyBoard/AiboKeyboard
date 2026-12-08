package com.aibokey.keyboard.keyboard

import com.aibokey.keyboard.translation.Translation
import com.aibokey.keyboard.translation.TranslationError
import com.aibokey.keyboard.translation.TranslationMode
import com.aibokey.keyboard.translation.TranslationRepository
import com.aibokey.keyboard.translation.TranslationRequest
import com.aibokey.keyboard.translation.TranslationResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

enum class PanelMessage {
    NOTHING_TO_TRANSLATE, TEXT_CHANGED, INSERTED, SENT, INSERTED_TAP_SEND, COPIED, CLIPBOARD_EMPTY, CLIPBOARD_PASTED,
}

/** Where the text being translated came from. */
enum class Origin {
    /** The text in the field the user is typing in (outgoing): can be inserted (and sent). */
    FIELD,
    /** A message the user just copied (incoming): shown with its original, can be copied, never inserted. */
    CLIPBOARD,
}

/** Keyboard translation panel state. The field itself is never modified except by an explicit insert. */
sealed interface PanelState {
    data object Hidden : PanelState
    data object Sensitive : PanelState
    data class Message(val message: PanelMessage) : PanelState
    data class Loading(
        val snapshot: SourceSnapshot,
        val request: TranslationRequest,
        val origin: Origin = Origin.FIELD,
    ) : PanelState
    data class Ready(
        val snapshot: SourceSnapshot,
        val request: TranslationRequest,
        val translation: Translation,
        val editedText: String? = null,
        val editing: Boolean = false,
        /** A Sinhala phonetic word still being typed into the preview (not yet part of [finalText]). */
        val composing: String = "",
        val origin: Origin = Origin.FIELD,
    ) : PanelState {
        val finalText: String get() = editedText ?: translation.text
    }
    data class Failed(
        val snapshot: SourceSnapshot,
        val request: TranslationRequest,
        val error: TranslationError,
        val origin: Origin = Origin.FIELD,
    ) : PanelState
}

/**
 * Runs translations for the keyboard. Each request gets a generation number; results from an older
 * generation are discarded so a slow response can never replace a newer one.
 */
class TranslationController(
    private val repository: TranslationRepository,
    private val scope: CoroutineScope,
) {
    private val _state = MutableStateFlow<PanelState>(PanelState.Hidden)
    val state: StateFlow<PanelState> = _state.asStateFlow()

    private var job: Job? = null
    private var generation = 0L

    // Session-only cache so toggling natural/direct for the same text is instant. Cleared when input ends.
    private val cache = LinkedHashMap<TranslationRequest, Translation>()

    fun translate(snapshot: SourceSnapshot, request: TranslationRequest, origin: Origin = Origin.FIELD) {
        if (_state.value is PanelState.Sensitive) return
        job?.cancel()
        val myGeneration = ++generation
        cache[request]?.let {
            _state.value = PanelState.Ready(snapshot, request, it, origin = origin)
            return
        }
        _state.value = PanelState.Loading(snapshot, request, origin)
        job = scope.launch {
            val result = repository.translate(request)
            if (myGeneration != generation) return@launch
            _state.value = when (result) {
                is TranslationResult.Success -> {
                    remember(request, result.translation)
                    PanelState.Ready(snapshot, request, result.translation, origin = origin)
                }
                is TranslationResult.Failure -> PanelState.Failed(snapshot, request, result.error, origin)
            }
        }
    }

    fun retry() {
        when (val s = _state.value) {
            is PanelState.Failed -> translate(s.snapshot, s.request, s.origin)
            is PanelState.Ready -> translate(s.snapshot, s.request, s.origin)
            else -> Unit
        }
    }

    /** Re-translates the current text in another mode (e.g. to inspect the direct translation). */
    fun switchMode(mode: TranslationMode) {
        val (snapshot, request, origin) = when (val s = _state.value) {
            is PanelState.Ready -> Triple(s.snapshot, s.request, s.origin)
            is PanelState.Failed -> Triple(s.snapshot, s.request, s.origin)
            is PanelState.Loading -> Triple(s.snapshot, s.request, s.origin)
            else -> return
        }
        if (request.mode != mode) translate(snapshot, request.copy(mode = mode), origin)
    }

    fun startEditing() = updateReady { it.copy(editing = true, editedText = it.finalText) }
    fun stopEditing() = updateReady { it.copy(editing = false, composing = "") }
    fun setEditComposing(text: String) = updateReady { if (it.editing) it.copy(composing = text) else it }
    fun appendToEdit(text: String) = updateReady { if (it.editing) it.copy(editedText = it.finalText + text) else it }

    fun backspaceEdit() = updateReady { ready ->
        if (!ready.editing || ready.finalText.isEmpty()) return@updateReady ready
        val current = ready.finalText
        ready.copy(editedText = current.dropLast(BackspaceUnit.length(current)))
    }

    val isEditing: Boolean get() = (_state.value as? PanelState.Ready)?.editing == true

    fun showMessage(message: PanelMessage) {
        cancelJob()
        _state.value = PanelState.Message(message)
    }

    fun markSensitive() {
        cancelJob()
        _state.value = PanelState.Sensitive
    }

    /** Dismisses the panel and drops any in-flight request. Typed text in the field is untouched. */
    fun cancel() {
        cancelJob()
        _state.value = PanelState.Hidden
    }

    /** Called when the input session ends: also forgets cached translations of the user's text. */
    fun endSession() {
        cancel()
        cache.clear()
    }

    private fun cancelJob() {
        job?.cancel()
        job = null
        generation++
    }

    private fun remember(request: TranslationRequest, translation: Translation) {
        cache[request] = translation
        if (cache.size > CACHE_SIZE) cache.remove(cache.keys.first())
    }

    private inline fun updateReady(transform: (PanelState.Ready) -> PanelState.Ready) {
        val s = _state.value
        if (s is PanelState.Ready) _state.value = transform(s)
    }

    companion object {
        private const val CACHE_SIZE = 8
    }
}

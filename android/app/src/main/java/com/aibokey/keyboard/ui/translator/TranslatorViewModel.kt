package com.aibokey.keyboard.ui.translator

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aibokey.keyboard.languages.Languages
import com.aibokey.keyboard.settings.SettingsRepository
import com.aibokey.keyboard.translation.Translation
import com.aibokey.keyboard.translation.TranslationError
import com.aibokey.keyboard.translation.TranslationMode
import com.aibokey.keyboard.translation.TranslationRepository
import com.aibokey.keyboard.translation.TranslationRequest
import com.aibokey.keyboard.translation.TranslationResult
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class TranslatorUiState(
    val input: String = "",
    val source: String = Languages.AUTO,
    val target: String = "en",
    val mode: TranslationMode = TranslationMode.NATURAL,
    val loading: Boolean = false,
    /** Text the current [result]/[error] belongs to, shown as the original in the comparison view. */
    val translatedInput: String? = null,
    val result: Translation? = null,
    val error: TranslationError? = null,
)

/**
 * Translator screen logic for both the test screen and incoming-message translation.
 * Languages chosen here are local to the screen and don't change the keyboard defaults.
 */
class TranslatorViewModel(
    private val repository: TranslationRepository,
    private val settingsRepository: SettingsRepository,
    private val incoming: Boolean,
    initialText: String?,
) : ViewModel() {

    private val _state = MutableStateFlow(TranslatorUiState(input = initialText.orEmpty()))
    val state: StateFlow<TranslatorUiState> = _state.asStateFlow()

    private var job: Job? = null
    private var generation = 0L

    init {
        viewModelScope.launch {
            val s = settingsRepository.current()
            _state.update {
                if (incoming) {
                    // Incoming messages are in someone else's language: detect it, translate into the user's own.
                    it.copy(source = Languages.AUTO, target = s.sourceLanguage, mode = s.mode)
                } else {
                    it.copy(source = s.effectiveSource, target = s.targetLanguage, mode = s.mode)
                }
            }
            if (incoming && !initialText.isNullOrBlank()) translate()
        }
    }

    fun onInputChange(text: String) = _state.update { it.copy(input = text) }

    fun setSource(code: String) = _state.update {
        if (code == it.target) it.copy(source = code, target = it.source.takeUnless { s -> s == Languages.AUTO } ?: it.target)
        else it.copy(source = code)
    }

    fun setTarget(code: String) = _state.update {
        if (code == it.source) it.copy(target = code, source = it.target) else it.copy(target = code)
    }

    fun swap() = _state.update { s ->
        val newTarget = if (s.source == Languages.AUTO) s.result?.detectedSourceLanguage ?: return@update s else s.source
        s.copy(source = s.target, target = newTarget, input = s.result?.text ?: s.input, result = null, error = null)
    }

    fun setMode(mode: TranslationMode) {
        val changed = _state.value.mode != mode
        _state.update { it.copy(mode = mode) }
        if (changed && (_state.value.result != null || _state.value.error != null)) translate()
    }

    fun translate() {
        val s = _state.value
        val request = TranslationRequest(s.input.trim(), s.source, s.target, s.mode)
        job?.cancel()
        val mine = ++generation
        _state.update { it.copy(loading = true, error = null, translatedInput = request.text) }
        job = viewModelScope.launch {
            val result = repository.translate(request)
            if (mine != generation) return@launch
            _state.update {
                when (result) {
                    is TranslationResult.Success -> it.copy(loading = false, result = result.translation, error = null)
                    is TranslationResult.Failure -> it.copy(loading = false, result = null, error = result.error)
                }
            }
        }
    }

    fun cancel() {
        job?.cancel()
        generation++
        _state.update { it.copy(loading = false) }
    }

    fun clear() {
        cancel()
        _state.update { it.copy(input = "", result = null, error = null, translatedInput = null) }
    }
}

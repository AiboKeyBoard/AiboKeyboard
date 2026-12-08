package com.aibokey.keyboard.ui.screentranslation

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aibokey.keyboard.languages.Languages
import com.aibokey.keyboard.screen.CaptureOutcome
import com.aibokey.keyboard.screen.OcrEngine
import com.aibokey.keyboard.screen.OcrScript
import com.aibokey.keyboard.screen.OcrSegment
import com.aibokey.keyboard.screen.ScreenCaptureBus
import com.aibokey.keyboard.screen.ScreenCaptureService
import com.aibokey.keyboard.screen.ScreenSegmentBuilder
import com.aibokey.keyboard.screen.ScreenTranslation
import com.aibokey.keyboard.screen.ScreenTranslationRepository
import com.aibokey.keyboard.screen.ScreenTranslationResult
import com.aibokey.keyboard.settings.SettingsRepository
import com.aibokey.keyboard.translation.TranslationError
import com.aibokey.keyboard.translation.TranslationMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

sealed interface ScreenUiState {
    /** Nothing is drawn in these states so the capture shows the app underneath, not AIbokey. */
    data object AwaitingConsent : ScreenUiState
    data object Capturing : ScreenUiState

    data object Reading : ScreenUiState
    data object NoText : ScreenUiState
    data class Translating(val segments: List<OcrSegment>) : ScreenUiState
    data class Done(val translation: ScreenTranslation, val droppedForLimits: Int) : ScreenUiState
    data class TranslationFailed(val error: TranslationError) : ScreenUiState
    data class CaptureFailed(val reason: CaptureOutcome.Reason) : ScreenUiState
    data class OcrFailed(val script: OcrScript) : ScreenUiState
    data object Cancelled : ScreenUiState

    val drawsNothing: Boolean get() = this == AwaitingConsent || this == Capturing
}

class ScreenTranslationViewModel(
    private val appContext: Context,
    private val ocr: OcrEngine,
    private val repository: ScreenTranslationRepository,
    private val settings: SettingsRepository,
) : ViewModel() {

    private val _state = MutableStateFlow<ScreenUiState>(ScreenUiState.AwaitingConsent)
    val state: StateFlow<ScreenUiState> = _state.asStateFlow()

    private val _target = MutableStateFlow<String?>(null)
    val target: StateFlow<String?> = _target.asStateFlow()

    private val _script = MutableStateFlow(OcrScript.LATIN)
    val script: StateFlow<OcrScript> = _script.asStateFlow()

    /** Set by the activity once the system consent dialog has been launched for the current attempt. */
    var consentLaunched = false

    // Held in memory only while this screen is open, so the user can switch OCR script without re-capturing.
    private var bitmap: Bitmap? = null
    private var statusBarPx = 0
    private var segments: List<OcrSegment> = emptyList()
    private var droppedForLimits = 0
    private var job: Job? = null

    init {
        viewModelScope.launch {
            val s = settings.current()
            if (_target.value == null) _target.value = s.sourceLanguage
            _script.value = s.screenScript
        }
    }

    fun onConsentResult(resultCode: Int, data: Intent?) {
        if (resultCode != Activity.RESULT_OK || data == null) {
            _state.value = ScreenUiState.Cancelled
            return
        }
        _state.value = ScreenUiState.Capturing
        val session = SystemClock.elapsedRealtimeNanos()
        job?.cancel()
        job = viewModelScope.launch {
            ScreenCaptureService.start(appContext, session, resultCode, data)
            val outcome = withTimeoutOrNull(CAPTURE_TIMEOUT_MS) {
                ScreenCaptureBus.outcome.filterNotNull().first { it.session == session }
            }
            ScreenCaptureBus.consume(session)
            when (outcome) {
                is CaptureOutcome.Captured -> {
                    releaseBitmap()
                    bitmap = outcome.bitmap
                    statusBarPx = outcome.statusBarPx
                    readAndTranslate()
                }
                is CaptureOutcome.Failed -> _state.value = ScreenUiState.CaptureFailed(outcome.reason)
                null -> _state.value = ScreenUiState.CaptureFailed(CaptureOutcome.Reason.NO_FRAME)
            }
        }
    }

    fun setScript(script: OcrScript) {
        if (script == _script.value) return
        _script.value = script
        viewModelScope.launch { settings.setScreenScript(script) }
        if (bitmap != null) restart { readAndTranslate() }
    }

    fun setTarget(code: String) {
        if (code == _target.value) return
        _target.value = code
        if (segments.isNotEmpty()) restart { translate() }
    }

    fun retry() {
        when {
            segments.isNotEmpty() -> restart { translate() }
            bitmap != null -> restart { readAndTranslate() }
        }
    }

    /** Starts a new capture. Android requires fresh consent for every capture session. */
    fun captureAgain() {
        job?.cancel()
        releaseBitmap()
        segments = emptyList()
        consentLaunched = false
        _state.value = ScreenUiState.AwaitingConsent
    }

    private fun restart(block: suspend () -> Unit) {
        job?.cancel()
        job = viewModelScope.launch { block() }
    }

    private suspend fun readAndTranslate() {
        val image = bitmap ?: return
        _state.value = ScreenUiState.Reading
        val script = _script.value
        val blocks = try {
            withContext(Dispatchers.Default) { ocr.recognize(image, script) }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            _state.value = ScreenUiState.OcrFailed(script)
            return
        }
        val built = ScreenSegmentBuilder.build(blocks, ignoreAboveY = statusBarPx)
        segments = built.segments
        droppedForLimits = built.droppedForLimits
        if (segments.isEmpty()) {
            _state.value = ScreenUiState.NoText
            return
        }
        translate()
    }

    private suspend fun translate() {
        val target = _target.value ?: settings.current().sourceLanguage.also { _target.value = it }
        _state.value = ScreenUiState.Translating(segments)
        _state.value = when (val result = repository.translate(segments, Languages.AUTO, target, TranslationMode.NATURAL)) {
            is ScreenTranslationResult.Success -> ScreenUiState.Done(result.translation, droppedForLimits)
            is ScreenTranslationResult.Failure -> ScreenUiState.TranslationFailed(result.error)
        }
    }

    // Not recycle(): ML Kit may still be reading a cancelled job's bitmap on its own thread.
    private fun releaseBitmap() {
        bitmap = null
    }

    override fun onCleared() {
        job?.cancel()
        releaseBitmap()
        segments = emptyList()
    }

    private companion object {
        const val CAPTURE_TIMEOUT_MS = 10_000L
    }
}

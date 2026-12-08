package com.aibokey.keyboard.keyboard.suggest

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Computes suggestions off the main thread. Every request gets a generation number and replaces the previous one,
 * so a slow result for an older keystroke can never overwrite the suggestions for the current word.
 */
class SuggestionRunner(
    private val scope: CoroutineScope,
    private val worker: CoroutineDispatcher = Dispatchers.Default,
) {
    private val _state = MutableStateFlow<Suggestions?>(null)

    /** Suggestions for the current word, or null when there is no word or no suggester. */
    val state: StateFlow<Suggestions?> = _state.asStateFlow()

    private var job: Job? = null
    private var generation = 0L

    fun request(
        suggester: WordSuggester?,
        typed: String,
        max: Int = WordSuggester.DEFAULT_MAX,
        taps: List<Tap>? = null,
        before: String = "",
    ) {
        job?.cancel()
        val mine = ++generation
        if (suggester == null || typed.isEmpty()) {
            _state.value = null
            return
        }
        job = scope.launch {
            val result = withContext(worker) { suggester.suggest(typed, max, taps, before) }
            if (mine == generation) _state.value = result
        }
    }

    /** Next-word predictions after a finished word (see [WordSuggester.predict]); null state when there are none. */
    fun predict(suggester: WordSuggester?, before: String, max: Int = WordSuggester.DEFAULT_MAX) {
        job?.cancel()
        val mine = ++generation
        if (suggester == null) {
            _state.value = null
            return
        }
        job = scope.launch {
            val result = withContext(worker) { suggester.predict(before, max) }
            if (mine == generation) _state.value = result.takeIf { it.candidates.isNotEmpty() }
        }
    }

    fun clear() {
        job?.cancel()
        job = null
        generation++
        _state.value = null
    }
}

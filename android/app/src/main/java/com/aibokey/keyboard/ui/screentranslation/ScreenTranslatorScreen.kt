package com.aibokey.keyboard.ui.screentranslation

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aibokey.keyboard.appContainer
import com.aibokey.keyboard.screen.CaptureOutcome
import com.aibokey.keyboard.screen.OcrScript
import com.aibokey.keyboard.screen.ScreenItem
import com.aibokey.keyboard.settings.UserSettings
import com.aibokey.keyboard.translation.translationErrorMessage
import com.aibokey.keyboard.ui.components.AppScaffold
import com.aibokey.keyboard.ui.languages.LanguagePickerContent
import kotlinx.coroutines.launch

/** In-app entry: explains the feature and starts a capture. */
@Composable
fun ScreenTranslatorScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    AppScaffold(title = "Translate my screen", onBack = onBack) { padding ->
        Column(
            Modifier.padding(padding).padding(16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Read a whole screen in your language", style = MaterialTheme.typography.titleMedium)
            Text(
                "AIbokey takes one picture of your screen after you allow it, reads the text on your phone, " +
                    "and translates only that text. The picture never leaves your phone and is not saved.",
            )
            Text("Fastest way: in any chat, tap the screen icon on the AIbokey keyboard toolbar. " +
                "You can also add the \"Translate screen\" tile to Quick Settings.")
            Text(
                "Each time, Android asks for permission to capture the screen. Choose the app you want to read, " +
                    "or the entire screen.",
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(
                "Text recognition supports Latin-script languages, Japanese, Korean, Chinese and Hindi. It cannot " +
                    "read Sinhala or Tamil script yet. Apps that block screenshots (banking, some private chats) " +
                    "appear blank and nothing is read.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(onClick = { context.startActivity(ScreenTranslationActivity.intent(context)) }) {
                Text("Translate this screen")
            }
        }
    }
}

private val scriptLabels = listOf(
    OcrScript.LATIN to "Latin (A–Z)",
    OcrScript.JAPANESE to "日本語",
    OcrScript.KOREAN to "한국어",
    OcrScript.CHINESE to "中文",
    OcrScript.DEVANAGARI to "हिन्दी",
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScreenTranslationContent(vm: ScreenTranslationViewModel, onClose: () -> Unit) {
    val state by vm.state.collectAsStateWithLifecycle()
    if (state.drawsNothing || state == ScreenUiState.Cancelled) {
        Box(Modifier.fillMaxSize())
        return
    }
    val context = LocalContext.current
    val container = context.appContainer
    val target by vm.target.collectAsStateWithLifecycle()
    val script by vm.script.collectAsStateWithLifecycle()
    val catalog by container.languageRepository.catalog.collectAsStateWithLifecycle()
    val settings by container.settingsRepository.settings.collectAsStateWithLifecycle(UserSettings())
    val scope = rememberCoroutineScope()
    var picking by remember { mutableStateOf(false) }
    val targetName = target?.let { container.languageRepository.find(it)?.name ?: it } ?: ""

    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        AppScaffold(title = "Screen translation", onBack = onClose) { padding ->
            Column(Modifier.padding(padding).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Into", style = MaterialTheme.typography.labelLarge)
                    AssistChip(onClick = { picking = true }, label = { Text(targetName) })
                }
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Text on screen:", style = MaterialTheme.typography.labelMedium, modifier = Modifier.align(Alignment.CenterVertically))
                    scriptLabels.forEach { (value, label) ->
                        FilterChip(selected = script == value, onClick = { vm.setScript(value) }, label = { Text(label) })
                    }
                }
                StateBody(state, vm, context, Modifier.weight(1f))
                Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = vm::captureAgain) { Text("Capture again") }
                    val done = state as? ScreenUiState.Done
                    if (done != null) {
                        Button(onClick = { copyAll(context, done.translation.items) }) { Text("Copy all") }
                    }
                }
            }
        }
    }

    if (picking) {
        ModalBottomSheet(onDismissRequest = { picking = false }) {
            LanguagePickerContent(
                languages = catalog.languages,
                favorites = settings.favorites,
                recents = settings.recents,
                selected = target,
                includeAuto = false,
                onSelect = { code -> vm.setTarget(code); picking = false },
                onToggleFavorite = { code -> scope.launch { container.settingsRepository.toggleFavorite(code) } },
                modifier = Modifier.heightIn(max = 560.dp),
            )
        }
    }
}

@Composable
private fun StateBody(state: ScreenUiState, vm: ScreenTranslationViewModel, context: Context, modifier: Modifier) {
    Box(modifier.fillMaxWidth()) {
        when (state) {
            ScreenUiState.Reading -> Progress("Reading text on your phone…")
            is ScreenUiState.Translating -> Progress("Translating ${state.segments.size} pieces of text…")
            ScreenUiState.NoText -> Message(
                "No readable text found. The app may block screen capture, or the text may be in a script that " +
                    "can't be read yet (for example Sinhala or Tamil). Try another \"Text on screen\" option.",
            )
            is ScreenUiState.OcrFailed -> Message("Text recognition failed on this device. Try again.", onRetry = vm::retry)
            is ScreenUiState.CaptureFailed -> Message(
                when (state.reason) {
                    CaptureOutcome.Reason.NO_PERMISSION -> "Screen capture wasn't allowed."
                    CaptureOutcome.Reason.NO_FRAME -> "The screen couldn't be captured. Try again."
                    CaptureOutcome.Reason.ERROR -> "Screen capture failed. Try again."
                },
            )
            is ScreenUiState.TranslationFailed -> Message(
                context.translationErrorMessage(state.error),
                onRetry = if (state.error.retryable) vm::retry else null,
            )
            is ScreenUiState.Done -> Results(state, context)
            else -> Unit
        }
    }
}

@Composable
private fun Results(state: ScreenUiState.Done, context: Context) {
    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (state.translation.isMock) {
            item { Banner("Development mock: these are not real translations.") }
        }
        if (state.droppedForLimits > 0) {
            item { Banner("Some text was left out because the screen had too much text (${state.droppedForLimits} blocks).") }
        }
        items(state.translation.items, key = { it.id }) { item -> ResultCard(item, context) }
    }
}

@Composable
private fun ResultCard(item: ScreenItem, context: Context) {
    Card(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                when {
                    item.translated != null -> Text(item.translated, style = MaterialTheme.typography.bodyLarge)
                    item.failed -> Text("Couldn't translate this part (${item.errorCode}).", color = MaterialTheme.colorScheme.error)
                    else -> Text("Skipped", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text(item.original, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (item.uncertain) {
                    Text("Check this one: the meaning may be ambiguous.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.tertiary)
                }
            }
            if (item.translated != null) {
                IconButton(onClick = { copy(context, item.translated) }) {
                    Icon(Icons.Filled.ContentCopy, contentDescription = "Copy translation")
                }
            }
        }
    }
}

@Composable
private fun Progress(text: String) {
    Row(Modifier.padding(top = 24.dp).semantics { liveRegion = LiveRegionMode.Polite }, verticalAlignment = Alignment.CenterVertically) {
        CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
        Text(text, Modifier.padding(start = 12.dp))
    }
}

@Composable
private fun Message(text: String, onRetry: (() -> Unit)? = null) {
    Column(Modifier.padding(top = 24.dp).semantics { liveRegion = LiveRegionMode.Polite }, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(text)
        if (onRetry != null) OutlinedButton(onClick = onRetry) { Text("Retry") }
    }
}

@Composable
private fun Banner(text: String) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer)) {
        Text(text, Modifier.padding(12.dp), color = MaterialTheme.colorScheme.onTertiaryContainer)
    }
}

private fun copy(context: Context, text: String) {
    context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText(com.aibokey.keyboard.keyboard.CopiedText.OWN_LABEL, text))
}

private fun copyAll(context: Context, items: List<ScreenItem>) {
    copy(context, items.mapNotNull { it.translated }.joinToString("\n\n"))
}

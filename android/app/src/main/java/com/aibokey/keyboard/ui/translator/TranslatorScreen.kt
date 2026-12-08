package com.aibokey.keyboard.ui.translator

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.lifecycle.viewmodel.compose.viewModel
import com.aibokey.keyboard.appContainer
import com.aibokey.keyboard.languages.Languages
import com.aibokey.keyboard.languages.Quality
import com.aibokey.keyboard.settings.UserSettings
import com.aibokey.keyboard.translation.translationErrorMessage
import com.aibokey.keyboard.ui.components.AppScaffold
import com.aibokey.keyboard.ui.components.LanguagePairBar
import com.aibokey.keyboard.ui.components.ModeSelector
import com.aibokey.keyboard.ui.languages.LanguagePickerContent
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TranslatorScreen(incoming: Boolean, initialText: String?, onBack: (() -> Unit)?) {
    val context = LocalContext.current
    val container = context.appContainer
    val vm: TranslatorViewModel = viewModel(key = "translator-$incoming") {
        TranslatorViewModel(container.translationRepository, container.settingsRepository, incoming, initialText)
    }
    val state by vm.state.collectAsStateWithLifecycle()
    val catalog by container.languageRepository.catalog.collectAsStateWithLifecycle()
    val settings by container.settingsRepository.settings.collectAsStateWithLifecycle(UserSettings())
    val scope = rememberCoroutineScope()
    var picking by remember { mutableStateOf<Boolean?>(null) } // true = source, false = target

    fun name(code: String) = if (code == Languages.AUTO) "Detect language" else container.languageRepository.find(code)?.name ?: code

    AppScaffold(title = if (incoming) "Translate a message" else "Translation test", onBack = onBack) { padding ->
        Column(
            Modifier.padding(padding).padding(horizontal = 16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            LanguagePairBar(
                sourceLabel = name(state.source),
                targetLabel = name(state.target),
                onSourceClick = { picking = true },
                onTargetClick = { picking = false },
                onSwap = vm::swap,
                swapEnabled = state.source != Languages.AUTO || state.result?.detectedSourceLanguage != null,
            )
            ModeSelector(state.mode, vm::setMode)
            OutlinedTextField(
                value = state.input,
                onValueChange = vm::onInputChange,
                label = { Text(if (incoming) "Message to understand" else "Text to translate") },
                modifier = Modifier.fillMaxWidth().heightIn(min = 120.dp),
                supportingText = { Text("${state.input.length} / 2000") },
                isError = state.input.length > 2000,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (incoming) {
                    // Clipboard is read only on this explicit tap; never in the background.
                    OutlinedButton(onClick = { readClipboard(context)?.let(vm::onInputChange) }) {
                        Icon(Icons.Filled.ContentPaste, contentDescription = null, Modifier.size(18.dp))
                        Text("Paste", Modifier.padding(start = 6.dp))
                    }
                }
                if (state.input.isNotEmpty()) TextButton(onClick = vm::clear) { Text("Clear") }
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.End) {
                    if (state.loading) {
                        TextButton(onClick = vm::cancel) { Text("Cancel") }
                    }
                    Button(onClick = vm::translate, enabled = state.input.isNotBlank() && !state.loading) { Text("Translate") }
                }
            }

            AnimatedVisibility(state.loading) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
                    CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                    Text("Translating…", Modifier.padding(start = 12.dp))
                }
            }

            state.error?.let { error ->
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
                    Column(Modifier.fillMaxWidth().padding(16.dp).semantics { liveRegion = LiveRegionMode.Polite }) {
                        Text(context.translationErrorMessage(error), color = MaterialTheme.colorScheme.onErrorContainer)
                        if (error.retryable) {
                            TextButton(onClick = vm::translate) {
                                Icon(Icons.Filled.Refresh, contentDescription = null, Modifier.size(18.dp))
                                Text("Retry", Modifier.padding(start = 6.dp))
                            }
                        }
                    }
                }
            }

            state.result?.let { result ->
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        val detected = result.detectedSourceLanguage?.let { " (detected: ${name(it)})" }.orEmpty()
                        Text("Original$detected", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.secondary)
                        SelectionContainer { Text(state.translatedInput.orEmpty(), style = MaterialTheme.typography.bodyLarge) }
                        Text(
                            "${name(result.targetLanguage)} · ${if (result.mode.name == "NATURAL") "Natural" else "Direct"}",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        SelectionContainer {
                            Text(
                                result.text,
                                style = MaterialTheme.typography.titleLarge,
                                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                            )
                        }
                        val warnings = buildList {
                            if (result.isMock) add("Development mock: this is not a real translation.")
                            if (result.uncertain) add("The meaning may be ambiguous. Please check before relying on it.")
                            listOfNotNull(result.detectedSourceLanguage, state.source, state.target)
                                .mapNotNull { container.languageRepository.find(it) }
                                .filter { it.quality == Quality.LIMITED }
                                .distinctBy { it.code }
                                .forEach { add("${it.name} translation quality may be limited.") }
                        }
                        warnings.forEach { WarningRow(it) }
                        Row {
                            TextButton(onClick = { copyToClipboard(context, result.text) }) {
                                Icon(Icons.Filled.ContentCopy, contentDescription = null, Modifier.size(18.dp))
                                Text("Copy translation", Modifier.padding(start = 6.dp))
                            }
                        }
                    }
                }
            }
        }
    }

    picking?.let { isSource ->
        ModalBottomSheet(onDismissRequest = { picking = null }) {
            LanguagePickerContent(
                languages = catalog.languages,
                favorites = settings.favorites,
                recents = settings.recents,
                selected = if (isSource) state.source else state.target,
                includeAuto = isSource && catalog.autoDetection,
                onSelect = { code ->
                    if (isSource) vm.setSource(code) else vm.setTarget(code)
                    picking = null
                },
                onToggleFavorite = { code -> scope.launch { container.settingsRepository.toggleFavorite(code) } },
                modifier = Modifier.heightIn(max = 560.dp),
            )
        }
    }
}

@Composable
private fun WarningRow(text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Filled.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(16.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(start = 6.dp))
    }
}

private fun readClipboard(context: Context): String? {
    val clipboard = context.getSystemService(ClipboardManager::class.java) ?: return null
    val clip = clipboard.primaryClip ?: return null
    if (clip.itemCount == 0) return null
    return clip.getItemAt(0).coerceToText(context)?.toString()?.take(2000)
}

private fun copyToClipboard(context: Context, text: String) {
    val clipboard = context.getSystemService(ClipboardManager::class.java) ?: return
    val clip = ClipData.newPlainText(com.aibokey.keyboard.keyboard.CopiedText.OWN_LABEL, text)
    clipboard.setPrimaryClip(clip)
    // Android 13+ shows its own copy confirmation.
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) Toast.makeText(context, "Copied", Toast.LENGTH_SHORT).show()
}

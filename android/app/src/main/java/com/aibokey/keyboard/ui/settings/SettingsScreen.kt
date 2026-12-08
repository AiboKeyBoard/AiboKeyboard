package com.aibokey.keyboard.ui.settings

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aibokey.keyboard.BuildConfig
import com.aibokey.keyboard.appContainer
import com.aibokey.keyboard.settings.AfterTranslate
import com.aibokey.keyboard.settings.KeyboardHeight
import com.aibokey.keyboard.settings.ThemePreference
import com.aibokey.keyboard.settings.UserSettings
import com.aibokey.keyboard.translation.Politeness
import com.aibokey.keyboard.ui.components.AppScaffold
import com.aibokey.keyboard.ui.components.ModeSelector
import com.aibokey.keyboard.ui.components.SectionTitle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onPickSource: () -> Unit,
    onPickTarget: () -> Unit,
    onOpenAccount: (() -> Unit)? = null,
    onOpenSubscription: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val container = context.appContainer
    val repo = container.settingsRepository
    val settings by repo.settings.collectAsStateWithLifecycle(UserSettings())
    val scope = rememberCoroutineScope()
    var diagnostics by remember { mutableStateOf<String?>(null) }
    var confirmReset by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val authState by container.authRepository.state.collectAsStateWithLifecycle()
    var showCredits by remember { mutableStateOf(false) }

    fun name(code: String) = container.languageRepository.find(code)?.name ?: code

    AppScaffold(title = "Settings", onBack = onBack) { padding ->
        Column(Modifier.padding(padding).padding(horizontal = 16.dp).verticalScroll(rememberScrollState())) {
            if (onOpenAccount != null || onOpenSubscription != null) {
                SectionTitle("Account")
                if (onOpenAccount != null) {
                    ListItem(
                        headlineContent = { Text("Account") },
                        supportingContent = {
                            Text(
                                when (val s = authState) {
                                    is com.aibokey.keyboard.auth.AuthState.SignedIn -> s.me.email.ifBlank { "Signed in" }
                                    else -> "Sign in with Google"
                                },
                            )
                        },
                        modifier = Modifier.clickable(onClick = onOpenAccount),
                    )
                }
                if (onOpenSubscription != null) {
                    ListItem(
                        headlineContent = { Text("Plan & quota") },
                        supportingContent = { Text("Free or Plus subscription and remaining translations") },
                        modifier = Modifier.clickable(onClick = onOpenSubscription),
                    )
                }
                if (authState is com.aibokey.keyboard.auth.AuthState.SignedIn) {
                    ListItem(
                        headlineContent = { Text("Sign out") },
                        modifier = Modifier.clickable {
                            scope.launch { container.authRepository.signOut() }
                        },
                    )
                    ListItem(
                        headlineContent = { Text("Delete account") },
                        supportingContent = { Text("Permanently deletes your AIbokey account on our servers") },
                        modifier = Modifier.clickable { confirmDelete = true },
                    )
                }
            }

            SectionTitle("Translation")
            ListItem(
                headlineContent = { Text("Default source language") },
                supportingContent = { Text(if (settings.autoDetect) "Detect automatically" else name(settings.sourceLanguage)) },
                modifier = Modifier.clickable(onClick = onPickSource),
            )
            ListItem(
                headlineContent = { Text("Default target language") },
                supportingContent = { Text(name(settings.targetLanguage)) },
                modifier = Modifier.clickable(onClick = onPickTarget),
            )
            SwitchRow("Detect source language automatically", "Uses the translation service to identify the language", settings.autoDetect) {
                scope.launch { repo.setAutoDetect(it) }
            }
            Text("Default mode", Modifier.padding(top = 8.dp, bottom = 4.dp))
            ModeSelector(settings.mode, { scope.launch { repo.setMode(it) } })
            Text("Politeness (Japanese, Korean and similar languages)", Modifier.padding(top = 16.dp, bottom = 4.dp))
            Choice(
                options = Politeness.entries.map { it to it.name.lowercase().replaceFirstChar(Char::uppercase) },
                selected = settings.politeness,
                onSelect = { scope.launch { repo.setPoliteness(it) } },
            )
            Text("After Translate", Modifier.padding(top = 16.dp, bottom = 4.dp))
            Choice(
                options = listOf(
                    AfterTranslate.REVIEW to "Review",
                    AfterTranslate.INSERT to "Insert",
                    AfterTranslate.SEND to "Send",
                ),
                selected = settings.afterTranslate,
                onSelect = { scope.launch { repo.setAfterTranslate(it) } },
            )
            Text(
                when (settings.afterTranslate) {
                    AfterTranslate.REVIEW -> "You see the translation first and tap Insert."
                    AfterTranslate.INSERT -> "The translation replaces your message; you press send."
                    AfterTranslate.SEND -> "The translation replaces your message and is sent when the app's Enter key " +
                        "sends (in apps like WhatsApp, tap their send button). Uncertain translations are shown first."
                },
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(top = 4.dp, bottom = 8.dp),
            )
            SwitchRow(
                "Translate copied messages",
                "When you copy a message and open the keyboard, it is translated into ${name(settings.sourceLanguage)}. " +
                    "The copied text is sent to the translation service; passwords, codes and links are skipped.",
                settings.translateCopied,
            ) { scope.launch { repo.setTranslateCopied(it) } }

            SectionTitle("Network")
            SwitchRow("Translate over mobile data", "When off, translation works only on unmetered networks such as Wi-Fi", settings.allowMeteredNetwork) {
                scope.launch { repo.setAllowMeteredNetwork(it) }
            }

            SectionTitle("Keyboard")
            Text("Key height", Modifier.padding(bottom = 4.dp))
            Choice(
                options = KeyboardHeight.entries.map { it to it.name.lowercase().replaceFirstChar(Char::uppercase) },
                selected = settings.keyboardHeight,
                onSelect = { scope.launch { repo.setKeyboardHeight(it) } },
            )
            SwitchRow("Vibrate on key press", null, settings.keyHaptics) { scope.launch { repo.setKeyHaptics(it) } }
            SwitchRow(
                "Number row",
                "A row of digits above the letters. When off, hold q to p for 1 to 0.",
                settings.numberRow,
            ) { scope.launch { repo.setNumberRow(it) } }
            SwitchRow(
                "Show Sinhala letters on keys",
                "In සිං (Sinhala) mode, each key shows the Sinhala letter it types. Hold a key for more letters.",
                settings.showKeyHints,
            ) { scope.launch { repo.setShowKeyHints(it) } }
            SwitchRow(
                "Clipboard history",
                "The clipboard button shows what you copied in the last hour, and the copies you pin. On this phone " +
                    "only; passwords and codes are never kept. Turning this off deletes the history.",
                settings.clipboardHistory,
            ) { enabled ->
                scope.launch {
                    repo.setClipboardHistory(enabled)
                    if (!enabled) {
                        val store = container.clipboardHistory
                        store.history.clearAll()
                        val text = store.history.serialize()
                        withContext(Dispatchers.IO) { store.write(text) }
                    }
                }
            }

            SectionTitle("Suggestions & spelling")
            SwitchRow(
                "Word suggestions",
                "Shows likely words above the keys while you type. Works offline; nothing is sent.",
                settings.suggestions,
            ) { scope.launch { repo.setSuggestions(it) } }
            SwitchRow(
                "Correct spelling automatically",
                "Fixes clear typos when you press space (teh → the, hoda → හොඳ). Press Backspace right after to undo.",
                settings.autoCorrect,
            ) { scope.launch { repo.setAutoCorrect(it) } }
            SwitchRow(
                "Learn words I type",
                "Remembers words you pick or type often, and which words you type after which, to predict your next " +
                    "word. On this phone only; never in password or private fields.",
                settings.learnWords,
            ) { scope.launch { repo.setLearnWords(it) } }
            ListItem(
                headlineContent = { Text("Clear learned words") },
                supportingContent = { Text("Forgets every word and word pair AIbokey has learned from your typing") },
                modifier = Modifier.clickable {
                    scope.launch {
                        withContext(Dispatchers.IO) { container.userWords.clearAll() }
                        Toast.makeText(context, "Learned words cleared", Toast.LENGTH_SHORT).show()
                    }
                },
            )

            SectionTitle("Appearance")
            Choice(
                options = listOf(ThemePreference.SYSTEM to "System", ThemePreference.LIGHT to "Light", ThemePreference.DARK to "Dark"),
                selected = settings.theme,
                onSelect = { scope.launch { repo.setTheme(it) } },
            )

            SectionTitle("Data")
            ListItem(
                headlineContent = { Text("Clear cached data") },
                supportingContent = { Text("Removes the cached language list") },
                modifier = Modifier.clickable {
                    scope.launch {
                        container.languageRepository.clearCache()
                        Toast.makeText(context, "Cache cleared", Toast.LENGTH_SHORT).show()
                    }
                },
            )
            ListItem(
                headlineContent = { Text("Reset all preferences") },
                supportingContent = { Text("Languages, favorites, recents and settings") },
                modifier = Modifier.clickable { confirmReset = true },
            )
            ListItem(
                headlineContent = { Text("Translation history") },
                supportingContent = { Text("Not stored. AIbokey keeps no history of your messages.") },
            )

            SectionTitle("About")
            ListItem(headlineContent = { Text("Version") }, supportingContent = { Text("${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}, ${BuildConfig.BUILD_TYPE})") })
            ListItem(
                headlineContent = { Text("Check translation server") },
                supportingContent = {
                    Text(
                        diagnostics
                            ?: if (BuildConfig.DEBUG) "Server: ${container.apiBaseUrl}" else "Tap to check service status",
                    )
                },
                modifier = Modifier.clickable {
                    diagnostics = "Checking…"
                    scope.launch {
                        val started = System.nanoTime()
                        diagnostics = try {
                            val health = container.api.health()
                            val ms = (System.nanoTime() - started) / 1_000_000
                            if (BuildConfig.DEBUG) {
                                "Reachable in $ms ms · translation ${if (health.translationAvailable) "available" else "not configured"}"
                            } else {
                                "Service status: Online (${ms} ms)"
                            }
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            if (BuildConfig.DEBUG) "Unreachable" else "Service status: Offline"
                        }
                    }
                },
            )
            ListItem(
                headlineContent = { Text("Dictionary credits") },
                supportingContent = { Text("Word lists and word pairs used for suggestions and spell check") },
                modifier = Modifier.clickable { showCredits = true },
            )
            HorizontalDivider(Modifier.padding(vertical = 16.dp))
        }
    }

    if (showCredits) {
        AlertDialog(
            onDismissRequest = { showCredits = false },
            title = { Text("Dictionary credits") },
            text = {
                Text(
                    "Sinhala word list: built from Sinhala Wikipedia (si.wikipedia.org) by Wikipedia contributors, " +
                        "licensed CC BY-SA 4.0, plus AIbokey's own everyday-word list. The derived list is shared " +
                        "under CC BY-SA 4.0.\n\n" +
                        "English word list: SCOWL (Spell Checker Oriented Word Lists), copyright Kevin Atkinson and " +
                        "contributors, used under its permissive licence. Word frequencies: OpenSubtitles 2018 " +
                        "frequency list by Hermit Dave (FrequencyWords), CC BY-SA 4.0.\n\n" +
                        "Word pairs for next-word prediction: English from Tatoeba sentences (tatoeba.org), " +
                        "CC BY 2.0 FR; Sinhala and Singlish from Sinhala Wikipedia, CC BY-SA 4.0.",
                )
            },
            confirmButton = { TextButton(onClick = { showCredits = false }) { Text("OK") } },
        )
    }

    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            title = { Text("Reset preferences?") },
            text = { Text("This restores default languages and settings and clears favorites and recents.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmReset = false
                    scope.launch {
                        repo.resetAll()
                        container.languageRepository.clearCache()
                    }
                }) { Text("Reset") }
            },
            dismissButton = { TextButton(onClick = { confirmReset = false }) { Text("Cancel") } },
        )
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete account?") },
            text = {
                Text("This permanently deletes your AIbokey account, subscription link and quota records from our servers. Play Store subscriptions must be cancelled separately in Google Play.")
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    scope.launch {
                        container.authRepository.deleteAccount()
                        Toast.makeText(context, "Account deleted", Toast.LENGTH_SHORT).show()
                    }
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun SwitchRow(title: String, subtitle: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = subtitle?.let { { Text(it) } },
        trailingContent = { Switch(checked = checked, onCheckedChange = null) },
        modifier = Modifier.clickable { onChange(!checked) },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun <T> Choice(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit) {
    SingleChoiceSegmentedButtonRow {
        options.forEachIndexed { index, (value, label) ->
            SegmentedButton(
                selected = value == selected,
                onClick = { onSelect(value) },
                shape = SegmentedButtonDefaults.itemShape(index, options.size),
            ) { Text(label, maxLines = 1) }
        }
    }
}

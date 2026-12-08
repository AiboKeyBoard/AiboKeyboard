package com.aibokey.keyboard.ui.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.automirrored.filled.Message
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.ScreenshotMonitor
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aibokey.keyboard.appContainer
import com.aibokey.keyboard.settings.UserSettings
import com.aibokey.keyboard.ui.components.AppScaffold
import com.aibokey.keyboard.ui.components.LanguagePairBar
import com.aibokey.keyboard.ui.components.ModeSelector
import com.aibokey.keyboard.ui.components.SectionTitle
import com.aibokey.keyboard.ui.onboarding.ActivationSteps
import com.aibokey.keyboard.ui.onboarding.KeyboardStatus
import kotlinx.coroutines.launch

@Composable
fun HomeScreen(
    onPickSource: () -> Unit,
    onPickTarget: () -> Unit,
    onOpenTester: () -> Unit,
    onOpenIncoming: () -> Unit,
    onOpenScreen: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenPrivacy: () -> Unit,
    onOpenHelp: () -> Unit,
    onOpenAccount: () -> Unit = {},
    onOpenSubscription: () -> Unit = {},
) {
    val context = LocalContext.current
    val container = context.appContainer
    val settings by container.settingsRepository.settings.collectAsStateWithLifecycle(UserSettings())
    val catalog by container.languageRepository.catalog.collectAsStateWithLifecycle()
    val authState by container.authRepository.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var status by remember { mutableStateOf(KeyboardStatus.read(context)) }
    LifecycleResumeEffect(Unit) {
        status = KeyboardStatus.read(context)
        onPauseOrDispose { }
    }

    fun name(code: String) = catalog.languages.firstOrNull { it.code == code }?.name ?: code

    AppScaffold(title = "AIbokey", onBack = null) { padding ->
        Column(Modifier.padding(padding).padding(horizontal = 16.dp).verticalScroll(rememberScrollState())) {
            if (!status.enabled || !status.selected) {
                SectionTitle("Finish setup")
                ActivationSteps(status, onEnable = { KeyboardStatus.openEnableSettings(context) }, onSelect = { KeyboardStatus.showPicker(context) })
            }

            SectionTitle("Account")
            Card(Modifier.fillMaxWidth()) {
                when (val auth = authState) {
                    is com.aibokey.keyboard.auth.AuthState.SignedIn -> {
                        val chat = auth.me.quota["chat"]
                        HomeAction(
                            Icons.Filled.Settings,
                            "Plan: ${auth.me.plan.replaceFirstChar { it.uppercase() }}",
                            chat?.let { "${it.remaining} chat translations left" } ?: auth.me.email,
                            onOpenSubscription,
                        )
                    }
                    else -> HomeAction(
                        Icons.Filled.Lock,
                        "Sign in with Google",
                        "Use your free daily translation quota",
                        onOpenAccount,
                    )
                }
            }

            SectionTitle("Keyboard languages")
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    LanguagePairBar(
                        sourceLabel = if (settings.autoDetect) "Detect language" else name(settings.sourceLanguage),
                        targetLabel = name(settings.targetLanguage),
                        onSourceClick = onPickSource,
                        onTargetClick = onPickTarget,
                        onSwap = { scope.launch { container.settingsRepository.swapLanguages() } },
                    )
                    ModeSelector(settings.mode, { mode -> scope.launch { container.settingsRepository.setMode(mode) } })
                    Text(
                        if (settings.mode.name == "NATURAL") "Natural: conveys meaning and tone like a native speaker."
                        else "Direct: stays close to your original wording.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.secondary,
                    )
                    if (!catalog.fromServer) {
                        Text(
                            "Showing the built-in language list; the translation server hasn't been reached yet.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.secondary,
                        )
                    }
                }
            }

            SectionTitle("Translate")
            Card(Modifier.fillMaxWidth()) {
                HomeAction(Icons.AutoMirrored.Filled.Message, "Understand a message", "Paste or share text you received", onOpenIncoming)
                HomeAction(Icons.Filled.ScreenshotMonitor, "Translate my screen", "Capture the screen once and read it translated", onOpenScreen)
                HomeAction(Icons.Filled.Translate, "Try a translation", "Test languages and modes before chatting", onOpenTester)
            }

            SectionTitle("More")
            Card(Modifier.fillMaxWidth().padding(bottom = 24.dp)) {
                HomeAction(Icons.Filled.Settings, "Settings", "Defaults, keyboard, network, theme", onOpenSettings)
                HomeAction(Icons.Filled.Lock, "Privacy", "What is sent, and your data controls", onOpenPrivacy)
                HomeAction(Icons.AutoMirrored.Filled.HelpOutline, "Help & troubleshooting", null, onOpenHelp)
            }
        }
    }
}

@Composable
private fun HomeAction(icon: ImageVector, title: String, subtitle: String?, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = subtitle?.let { { Text(it) } },
        leadingContent = { Icon(icon, contentDescription = null) },
        modifier = Modifier.clickable(onClick = onClick),
    )
}

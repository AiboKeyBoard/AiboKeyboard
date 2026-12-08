package com.aibokey.keyboard.ui.onboarding

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.outlined.Circle
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect

@Composable
fun OnboardingScreen(onFinished: () -> Unit) {
    var page by rememberSaveable { mutableIntStateOf(0) }
    Column(
        Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        when (page) {
            0 -> WelcomePage()
            1 -> PrivacyPage()
            else -> ActivationPage()
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            if (page > 0) TextButton(onClick = { page-- }) { Text("Back") } else Spacer(Modifier.size(1.dp))
            Button(onClick = { if (page < 2) page++ else onFinished() }) { Text(if (page < 2) "Continue" else "Finish") }
        }
    }
}

@Composable
private fun Hero(icon: ImageVector, title: String, body: String) {
    Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(56.dp))
    Text(title, style = MaterialTheme.typography.headlineMedium)
    Text(body, style = MaterialTheme.typography.bodyLarge)
}

@Composable
private fun WelcomePage() {
    Hero(
        Icons.Filled.Translate,
        "Type in your language. Send in theirs.",
        "AIbokey is a keyboard that translates your message before you send it, and helps you understand messages you receive.",
    )
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("How it works", style = MaterialTheme.typography.titleMedium)
            Text("1. Type your message in any chat app, e.g. in Sinhala or Singlish.")
            Text("2. Tap Translate on the keyboard.")
            Text("3. The translation replaces your message and is sent where the app allows it.")
            Text("4. Prefer to check first? Settings → After Translate → Review.")
            Text("Copied a message? Open the keyboard to see it translated.")
        }
    }
}

@Composable
private fun PrivacyPage() {
    Hero(
        Icons.Filled.Lock,
        "Your messages stay yours",
        "Ordinary typing never leaves your phone. Text is sent for translation only when you tap Translate.",
    )
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("• Translation is disabled in password and private fields.")
            Text("• Copied messages are translated when you open the keyboard (passwords and codes are skipped). You can turn this off.")
            Text("• We don't keep a translation history.")
            Text("• Text you translate is processed by our server and an AI translation provider. See Privacy for details.")
        }
    }
}

@Composable
private fun ActivationPage() {
    val context = LocalContext.current
    var status by remember { mutableStateOf(KeyboardStatus.read(context)) }
    LifecycleResumeEffect(Unit) {
        status = KeyboardStatus.read(context)
        onPauseOrDispose { }
    }
    Hero(Icons.Filled.Keyboard, "Turn on the keyboard", "Android requires you to enable new keyboards yourself.")
    ActivationSteps(status, onEnable = { KeyboardStatus.openEnableSettings(context) }, onSelect = { KeyboardStatus.showPicker(context) })
    Text(
        "Android shows a standard warning that keyboards can collect what you type. AIbokey only sends text when you tap Translate.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.secondary,
    )
}

@Composable
fun ActivationSteps(status: KeyboardStatus, onEnable: () -> Unit, onSelect: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        StepRow(done = status.enabled, title = "Enable AIbokey Keyboard", action = "Open settings", onAction = onEnable)
        StepRow(done = status.selected, title = "Select it as your keyboard", action = "Choose keyboard", onAction = onSelect, enabled = status.enabled)
    }
}

@Composable
private fun StepRow(done: Boolean, title: String, action: String, onAction: () -> Unit, enabled: Boolean = true) {
    Card(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(
                if (done) Icons.Filled.CheckCircle else Icons.Outlined.Circle,
                contentDescription = if (done) "Done" else "Not done",
                tint = if (done) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary,
            )
            Text(title, Modifier.weight(1f).padding(horizontal = 12.dp))
            if (!done) OutlinedButton(onClick = onAction, enabled = enabled) { Text(action) }
        }
    }
}

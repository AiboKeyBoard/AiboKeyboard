package com.aibokey.keyboard.ui.translator

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aibokey.keyboard.appContainer
import com.aibokey.keyboard.settings.UserSettings
import com.aibokey.keyboard.ui.theme.AIbokeyTheme

/** Receives text the user explicitly shares or selects ("Translate with AIbokey"). */
class IncomingTranslationActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val text = when (intent?.action) {
            Intent.ACTION_SEND -> intent.getStringExtra(Intent.EXTRA_TEXT)
            Intent.ACTION_PROCESS_TEXT -> intent.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)?.toString()
            else -> null
        }?.take(MAX_CHARS)
        setContent {
            val settings by appContainer.settingsRepository.settings.collectAsStateWithLifecycle(UserSettings())
            AIbokeyTheme(settings.theme) {
                TranslatorScreen(incoming = true, initialText = text, onBack = { finish() })
            }
        }
    }

    companion object {
        private const val MAX_CHARS = 2000
    }
}

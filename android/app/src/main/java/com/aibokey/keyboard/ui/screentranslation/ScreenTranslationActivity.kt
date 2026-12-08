package com.aibokey.keyboard.ui.screentranslation

import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.aibokey.keyboard.appContainer
import com.aibokey.keyboard.settings.UserSettings
import com.aibokey.keyboard.ui.theme.AIbokeyTheme
import kotlinx.coroutines.launch

/**
 * Translucent host for one screen translation: asks for capture consent, captures a single frame of whatever is
 * underneath, reads it on-device and shows the translations. Draws nothing until the frame has been captured.
 */
class ScreenTranslationActivity : ComponentActivity() {

    private val vm: ScreenTranslationViewModel by viewModels {
        viewModelFactory {
            initializer {
                val c = appContainer
                ScreenTranslationViewModel(applicationContext, c.ocrEngine, c.screenTranslationRepository, c.settingsRepository)
            }
        }
    }

    private val consent = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        vm.onConsentResult(result.resultCode, result.data)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val settings by appContainer.settingsRepository.settings.collectAsStateWithLifecycle(UserSettings())
            AIbokeyTheme(settings.theme) {
                ScreenTranslationContent(vm, onClose = ::finish)
            }
        }
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                vm.state.collect { state ->
                    when (state) {
                        ScreenUiState.AwaitingConsent -> if (!vm.consentLaunched) {
                            vm.consentLaunched = true
                            val manager = getSystemService(MediaProjectionManager::class.java)
                            consent.launch(manager.createScreenCaptureIntent())
                        }
                        ScreenUiState.Cancelled -> finish()
                        else -> Unit
                    }
                }
            }
        }
    }

    companion object {
        fun intent(context: Context): Intent =
            Intent(context, ScreenTranslationActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}

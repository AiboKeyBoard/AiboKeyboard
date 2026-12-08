package com.aibokey.keyboard

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.aibokey.keyboard.settings.UserSettings
import com.aibokey.keyboard.ui.account.SignInScreen
import com.aibokey.keyboard.ui.help.HelpScreen
import com.aibokey.keyboard.ui.home.HomeScreen
import com.aibokey.keyboard.ui.languages.LanguagePickerScreen
import com.aibokey.keyboard.ui.languages.PickerRole
import com.aibokey.keyboard.ui.onboarding.OnboardingScreen
import com.aibokey.keyboard.ui.privacy.PrivacyScreen
import com.aibokey.keyboard.ui.screentranslation.ScreenTranslatorScreen
import com.aibokey.keyboard.ui.settings.SettingsScreen
import com.aibokey.keyboard.ui.subscription.PaywallScreen
import com.aibokey.keyboard.ui.theme.AIbokeyTheme
import com.aibokey.keyboard.ui.translator.TranslatorScreen
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private var pendingDestination by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        pendingDestination = intent?.getStringExtra(EXTRA_DESTINATION)
        setContent {
            val settings by appContainer.settingsRepository.settings.collectAsStateWithLifecycle(null)
            AIbokeyTheme(settings?.theme ?: UserSettings().theme) {
                Surface(Modifier.fillMaxSize()) {
                    settings?.let { AppNavigation(it.onboardingComplete) } ?: Box(Modifier.fillMaxSize())
                }
            }
        }
        lifecycle.addObserver(androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_START) {
                (application as AIbokeyApp).container.appScope.launch {
                    appContainer.authRepository.restoreSession()
                }
            }
        })
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        pendingDestination = intent.getStringExtra(EXTRA_DESTINATION)
    }

    @Composable
    private fun AppNavigation(onboardingComplete: Boolean) {
        val nav = rememberNavController()
        val scope = rememberCoroutineScope()
        val start by produceState(if (onboardingComplete) Routes.HOME else Routes.ONBOARDING) { }

        LaunchedEffect(pendingDestination, onboardingComplete) {
            if (!onboardingComplete) return@LaunchedEffect
            when (pendingDestination) {
                DEST_SETTINGS -> nav.navigate(Routes.SETTINGS) { launchSingleTop = true }
                DEST_SIGN_IN -> nav.navigate(Routes.SIGN_IN) { launchSingleTop = true }
                DEST_SUBSCRIPTION -> nav.navigate(Routes.SUBSCRIPTION) { launchSingleTop = true }
            }
            pendingDestination = null
        }

        NavHost(navController = nav, startDestination = start) {
            composable(Routes.ONBOARDING) {
                OnboardingScreen(onFinished = {
                    scope.launch { appContainer.settingsRepository.setOnboardingComplete() }
                    nav.navigate(Routes.HOME) { popUpTo(Routes.ONBOARDING) { inclusive = true } }
                })
            }
            composable(Routes.HOME) {
                HomeScreen(
                    onPickSource = { nav.navigate(Routes.PICK_SOURCE) },
                    onPickTarget = { nav.navigate(Routes.PICK_TARGET) },
                    onOpenTester = { nav.navigate(Routes.TESTER) },
                    onOpenIncoming = { nav.navigate(Routes.INCOMING) },
                    onOpenScreen = { nav.navigate(Routes.SCREEN) },
                    onOpenSettings = { nav.navigate(Routes.SETTINGS) },
                    onOpenPrivacy = { nav.navigate(Routes.PRIVACY) },
                    onOpenHelp = { nav.navigate(Routes.HELP) },
                    onOpenAccount = { nav.navigate(Routes.SIGN_IN) },
                    onOpenSubscription = { nav.navigate(Routes.SUBSCRIPTION) },
                )
            }
            composable(Routes.PICK_SOURCE) { LanguagePickerScreen(PickerRole.SOURCE, onDone = nav.backOrHome()) }
            composable(Routes.PICK_TARGET) { LanguagePickerScreen(PickerRole.TARGET, onDone = nav.backOrHome()) }
            composable(Routes.TESTER) { TranslatorScreen(incoming = false, initialText = null, onBack = nav.backOrHome()) }
            composable(Routes.INCOMING) { TranslatorScreen(incoming = true, initialText = null, onBack = nav.backOrHome()) }
            composable(Routes.SCREEN) { ScreenTranslatorScreen(onBack = nav.backOrHome()) }
            composable(Routes.SETTINGS) {
                SettingsScreen(
                    onBack = nav.backOrHome(),
                    onPickSource = { nav.navigate(Routes.PICK_SOURCE) },
                    onPickTarget = { nav.navigate(Routes.PICK_TARGET) },
                    onOpenAccount = { nav.navigate(Routes.SIGN_IN) },
                    onOpenSubscription = { nav.navigate(Routes.SUBSCRIPTION) },
                )
            }
            composable(Routes.SIGN_IN) {
                SignInScreen(
                    onBack = nav.backOrHome(),
                    onSignedIn = { nav.navigate(Routes.SUBSCRIPTION) { popUpTo(Routes.HOME) } },
                )
            }
            composable(Routes.SUBSCRIPTION) {
                PaywallScreen(
                    onBack = nav.backOrHome(),
                    onNeedSignIn = { nav.navigate(Routes.SIGN_IN) },
                )
            }
            composable(Routes.PRIVACY) { PrivacyScreen(onBack = nav.backOrHome(), onOpenSettings = { nav.navigate(Routes.SETTINGS) }) }
            composable(Routes.HELP) { HelpScreen(onBack = nav.backOrHome()) }
        }
    }

    private fun NavHostController.backOrHome(): () -> Unit = {
        if (!popBackStack()) navigate(Routes.HOME)
    }

    private object Routes {
        const val ONBOARDING = "onboarding"
        const val HOME = "home"
        const val PICK_SOURCE = "languages/source"
        const val PICK_TARGET = "languages/target"
        const val TESTER = "translator/test"
        const val INCOMING = "translator/incoming"
        const val SCREEN = "screen"
        const val SETTINGS = "settings"
        const val SIGN_IN = "account/sign-in"
        const val SUBSCRIPTION = "account/subscription"
        const val PRIVACY = "privacy"
        const val HELP = "help"
    }

    companion object {
        const val EXTRA_DESTINATION = "com.aibokey.keyboard.DESTINATION"
        const val DEST_SETTINGS = "settings"
        const val DEST_SIGN_IN = "sign_in"
        const val DEST_SUBSCRIPTION = "subscription"
    }
}

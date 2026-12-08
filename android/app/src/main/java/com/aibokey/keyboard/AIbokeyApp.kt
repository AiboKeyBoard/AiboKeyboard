package com.aibokey.keyboard

import android.app.Application
import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStore
import com.aibokey.keyboard.auth.AuthRepository
import com.aibokey.keyboard.auth.TokenAuthenticator
import com.aibokey.keyboard.auth.TokenStore
import com.aibokey.keyboard.billing.BillingManager
import com.aibokey.keyboard.keyboard.ClipboardHistoryStore
import com.aibokey.keyboard.keyboard.suggest.Dictionaries
import com.aibokey.keyboard.keyboard.suggest.UserWordsStore
import com.aibokey.keyboard.languages.LanguageRepository
import com.aibokey.keyboard.screen.MlKitOcrEngine
import com.aibokey.keyboard.screen.OcrEngine
import com.aibokey.keyboard.screen.ScreenTranslationRepository
import com.aibokey.keyboard.settings.KeystoreSecretCipher
import com.aibokey.keyboard.settings.SettingsRepository
import com.aibokey.keyboard.translation.AndroidNetworkStatus
import com.aibokey.keyboard.translation.DefaultTranslationRepository
import com.aibokey.keyboard.translation.NetworkCheck
import com.aibokey.keyboard.translation.TranslationApi
import com.aibokey.keyboard.translation.TranslationRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.IOException

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")
private val Context.tokenDataStore: DataStore<Preferences> by preferencesDataStore(name = "auth_tokens")

/** Manual dependency container shared by the app UI and the keyboard service (same process). */
class AppContainer(context: Context) {
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val settingsRepository = SettingsRepository(context.settingsDataStore)
    val networkStatus = AndroidNetworkStatus(context)
    val secrets = KeystoreSecretCipher()
    val tokenStore = TokenStore(context.tokenDataStore, secrets)

    private val refreshApi: TranslationApi by lazy {
        TranslationApi.create(BuildConfig.API_BASE_URL)
    }

    private val authenticator = TokenAuthenticator(tokenStore, refreshApi)

    val api: TranslationApi by lazy {
        TranslationApi.create(
            baseUrl = BuildConfig.API_BASE_URL,
            accessToken = { tokenStore.cachedAccessToken },
            authenticator = authenticator,
        )
    }
    val apiBaseUrl: String = BuildConfig.API_BASE_URL

    val authRepository: AuthRepository by lazy {
        AuthRepository(
            context = context.applicationContext,
            api = api,
            tokenStore = tokenStore,
            googleWebClientId = BuildConfig.GOOGLE_WEB_CLIENT_ID,
        )
    }

    val billingManager: BillingManager by lazy {
        BillingManager(context.applicationContext, api, authRepository)
    }

    init {
        appScope.launch {
            try {
                settingsRepository.purgeLegacyApiKeys()
            } catch (_: IOException) {
                // Storage is unreadable right now; the next start tries again.
            }
            tokenStore.hydrate()
        }
    }

    private val networkCheck: suspend () -> NetworkCheck = {
        when {
            !networkStatus.isOnline() -> NetworkCheck.OFFLINE
            networkStatus.isMetered() && !settingsRepository.current().allowMeteredNetwork -> NetworkCheck.METERED_BLOCKED
            else -> NetworkCheck.OK
        }
    }

    val translationRepository: TranslationRepository by lazy { DefaultTranslationRepository(api, networkCheck) }
    val screenTranslationRepository: ScreenTranslationRepository by lazy { ScreenTranslationRepository(api, networkCheck) }
    val ocrEngine: OcrEngine by lazy { MlKitOcrEngine() }

    val languageRepository: LanguageRepository by lazy { LanguageRepository(api, settingsRepository) }

    /** Learned words (app-private files, excluded from backup). */
    val userWords: UserWordsStore by lazy { UserWordsStore(context.filesDir) }

    /** Clipboard history (an app-private file, excluded from backup). */
    val clipboardHistory: ClipboardHistoryStore by lazy {
        ClipboardHistoryStore(java.io.File(context.filesDir, "clipboard_history.tsv"))
    }

    /** Offline suggestion dictionaries from the app's assets, loaded on first use. */
    val dictionaries: Dictionaries by lazy {
        val assets = context.applicationContext.assets
        Dictionaries(
            open = { path -> assets.open(path) },
            userWords = { userWords.get(it) },
            userPairs = { userWords.pairs(it) },
        )
    }
}

class AIbokeyApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        container.appScope.launch {
            container.languageRepository.loadCached()
            container.languageRepository.refresh()
        }
    }
}

val Context.appContainer: AppContainer get() = (applicationContext as AIbokeyApp).container

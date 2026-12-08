package com.aibokey.keyboard.keyboard

import android.content.Context
import android.content.Intent
import android.widget.EditText
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until
import com.aibokey.keyboard.BuildConfig
import com.aibokey.keyboard.R
import com.aibokey.keyboard.appContainer
import com.aibokey.keyboard.debug.ImeTestActivity
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.net.HttpURLConnection
import java.net.URL

/**
 * Drives the real IME through its accessibility tree (keys are ExploreByTouchHelper virtual views),
 * so these tests also verify that every key is reachable by TalkBack.
 *
 * Translation tests need the backend at BuildConfig.API_BASE_URL with TRANSLATION_PROVIDERS=mock;
 * they are skipped (not failed) when it is not reachable.
 */
@RunWith(AndroidJUnit4::class)
class TranslationKeyboardImeTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context: Context = instrumentation.targetContext
    private val device = UiDevice.getInstance(instrumentation)
    private val pkg = context.packageName
    private val ime = "$pkg/.keyboard.TranslationKeyboardService"
    private var previousIme: String? = null

    @Before
    fun setUp() {
        previousIme = shell("settings get secure default_input_method").trim().takeIf { it.isNotEmpty() && it != "null" }
        shell("ime enable $ime")
        shell("ime set $ime")
        shell("settings put secure show_ime_with_hard_keyboard 1")
        runBlocking { context.appContainer.settingsRepository.resetAll() }

        device.wakeUp()
        dismissSystemDialogs()
        context.startActivity(
            Intent(context, ImeTestActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
        )
        assertNotNull("test activity not shown", device.wait(Until.findObject(By.res(pkg, "test_message")), LAUNCH_TIMEOUT))
    }

    /** Slow emulators often show "isn't responding" dialogs for unrelated system apps over the test activity. */
    private fun dismissSystemDialogs() {
        repeat(3) {
            val button = device.findObject(By.res("android", "aerr_wait")) ?: device.findObject(By.res("android", "aerr_close"))
                ?: return
            button.click()
            device.waitForIdle()
        }
    }

    @After
    fun tearDown() {
        previousIme?.let { shell("ime set $it") }
    }

    @Test
    fun typingCommitsCharactersAndBackspaceDeletes() {
        focus("test_message")
        typeWord("hi")
        key(context.getString(R.string.kb_key_space)).click()
        typeWord("yo")
        waitForText("test_message", "hi yo")

        key(context.getString(R.string.kb_key_backspace)).click()
        waitForText("test_message", "hi y")
    }

    @Test
    fun shiftCapitalisesOnceAndSymbolsLayoutTypesDigits() {
        focus("test_message")
        key(context.getString(R.string.kb_key_shift)).click()
        // While shift is on, keys announce (and type) capitals.
        key("A").click()
        typeWord("b")
        waitForText("test_message", "Ab")
        key(context.getString(R.string.kb_key_symbols)).click()
        key("7").click()
        waitForText("test_message", "Ab7")
    }

    @Test
    fun sinhalaPhoneticComposesWordsAndBackspaceStepsBack() {
        focus("test_message")
        key(context.getString(R.string.kb_key_script_to_sinhala)).click()
        typeWord("kaa")
        waitForText("test_message", "කා")
        // Backspace undoes one keystroke of the word being typed.
        key(context.getString(R.string.kb_key_backspace)).click()
        waitForText("test_message", "ක")
        key(context.getString(R.string.kb_key_space)).click()
        typeWord("mama")
        key(context.getString(R.string.kb_key_space)).click()
        waitForText("test_message", "ක මම ")
    }

    @Test
    fun emojiPanelTypesEmojiAndBackspaceRemovesEachWhole() {
        focus("test_message")
        typeWord("a")
        key(context.getString(R.string.kb_key_emoji)).click()
        emoji("😂").click()
        waitForText("test_message", "a😂")

        key(context.getString(R.string.kb_emoji_flags)).click()
        emoji("🇱🇰").click()
        waitForText("test_message", "a😂🇱🇰")

        // A flag is two code points: one press must not leave half of it.
        key(context.getString(R.string.kb_key_backspace)).click()
        waitForText("test_message", "a😂")
        key(context.getString(R.string.kb_key_backspace)).click()
        waitForText("test_message", "a")

        key(context.getString(R.string.kb_key_letters)).click()
        typeWord("b")
        waitForText("test_message", "ab")
    }

    @Test
    fun passwordFieldsDisableTranslation() {
        focus("test_password")
        val status = waitFor("kb_status")
        assertEquals(context.getString(R.string.kb_sensitive_field), status.text)

        // Typing still works; the translate button does nothing in a sensitive field.
        typeWord("pw")
        waitFor("kb_translate").click()
        device.waitForIdle()
        assertEquals(context.getString(R.string.kb_sensitive_field), waitFor("kb_status").text)
        assertNull(device.findObject(By.res(pkg, "kb_result")))
        assertNull(device.findObject(By.res(pkg, "kb_action_primary")))
        waitForText("test_password", "pw")
    }

    @Test
    fun emptyFieldShowsNothingToTranslate() {
        focus("test_message")
        waitFor("kb_translate").click()
        assertNotNull(device.wait(Until.findObject(By.text(context.getString(R.string.kb_nothing_to_translate))), TIMEOUT))
    }

    @Test
    fun translationIsPreviewedAndOnlyInsertedOnConfirm() {
        assumeTrue("Backend with mock provider not reachable at ${BuildConfig.API_BASE_URL}", backendReachable())
        focus("test_message")
        typeWord("hello")
        waitForText("test_message", "hello")

        waitFor("kb_translate").click()
        val insert = device.wait(Until.findObject(By.res(pkg, "kb_action_primary")), NETWORK_TIMEOUT)
        assertNotNull("preview did not appear: ${device.findObject(By.res(pkg, "kb_status"))?.text}", insert)
        val result = waitFor("kb_result").text
        assertTrue("expected an identified mock translation, got: $result", result.startsWith("[MOCK"))
        assertNotNull(device.findObject(By.textContains(context.getString(R.string.kb_mock_warning))))

        // Nothing changes in the field until the user confirms.
        assertEquals("hello", fieldText("test_message"))
        insert.click()
        waitForText("test_message", result)
    }

    @Test
    fun insertIsRefusedWhenTheMessageChangedAfterTranslating() {
        assumeTrue("Backend with mock provider not reachable at ${BuildConfig.API_BASE_URL}", backendReachable())
        focus("test_message")
        typeWord("hello")
        waitFor("kb_translate").click()
        val insert = device.wait(Until.findObject(By.res(pkg, "kb_action_primary")), NETWORK_TIMEOUT)
        assertNotNull(insert)

        // Typing while a preview is shown goes to the field (not editing mode), changing the source.
        typeWord("x")
        waitForText("test_message", "hellox")
        insert.click()

        assertNotNull(device.wait(Until.findObject(By.text(context.getString(R.string.kb_text_changed))), TIMEOUT))
        assertEquals("hellox", fieldText("test_message"))
    }

    // ---- helpers ---------------------------------------------------------------------------------

    /** Focuses a field and makes sure the Latin layout is showing (the keyboard remembers the last script). */
    private fun focus(id: String) {
        device.findObject(By.res(pkg, id)).click()
        assertNotNull("keyboard did not appear", device.wait(Until.findObject(By.res(pkg, "kb_translate")), TIMEOUT))
        device.waitForIdle()
        // The keyboard remembers the last script; tests start in English.
        device.findObject(By.desc(context.getString(R.string.kb_key_script_to_english)))?.let {
            it.click()
            key(context.getString(R.string.kb_key_script_to_sinhala))
        }
    }

    private fun key(description: String): UiObject2 =
        device.wait(Until.findObject(By.desc(description)), TIMEOUT) ?: error(
            "Key '$description' not found; visible keys: " +
                device.findObjects(By.clazz("android.inputmethodservice.Keyboard\$Key")).map { it.contentDescription },
        )

    private fun emoji(emoji: String): UiObject2 =
        device.wait(Until.findObject(By.pkg(pkg).text(emoji)), TIMEOUT) ?: error("Emoji '$emoji' not shown in the panel")

    private fun typeWord(word: String) {
        var i = 0
        while (i < word.length) {
            val cp = word.codePointAt(i)
            key(String(Character.toChars(cp))).click()
            i += Character.charCount(cp)
        }
    }

    private fun waitFor(id: String): UiObject2 =
        device.wait(Until.findObject(By.res(pkg, id)), TIMEOUT) ?: error("View '$id' not found")

    private fun fieldText(id: String): String {
        val viewId = context.resources.getIdentifier(id, "id", pkg)
        var text = ""
        instrumentation.runOnMainSync {
            val activity = ActivityLifecycleMonitorRegistry.getInstance()
                .getActivitiesInStage(Stage.RESUMED)
                .firstOrNull { it is ImeTestActivity }
            text = activity?.findViewById<EditText>(viewId)?.text?.toString().orEmpty()
        }
        return text
    }

    private fun waitForText(id: String, expected: String) {
        val deadline = System.currentTimeMillis() + TIMEOUT
        while (System.currentTimeMillis() < deadline) {
            if (fieldText(id) == expected) return
            Thread.sleep(50)
        }
        assertEquals(expected, fieldText(id))
    }

    private fun shell(command: String): String = device.executeShellCommand(command)

    private fun backendReachable(): Boolean = try {
        (URL(BuildConfig.API_BASE_URL.trimEnd('/') + "/health").openConnection() as HttpURLConnection).run {
            connectTimeout = 1500
            readTimeout = 1500
            val ok = responseCode == 200
            disconnect()
            ok
        }
    } catch (_: Exception) {
        false
    }

    private companion object {
        const val TIMEOUT = 5_000L
        const val LAUNCH_TIMEOUT = 15_000L
        const val NETWORK_TIMEOUT = 15_000L
    }
}

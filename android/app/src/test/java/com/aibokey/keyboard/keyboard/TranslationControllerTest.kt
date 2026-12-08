package com.aibokey.keyboard.keyboard

import com.aibokey.keyboard.translation.Translation
import com.aibokey.keyboard.translation.TranslationError
import com.aibokey.keyboard.translation.TranslationMode
import com.aibokey.keyboard.translation.TranslationRepository
import com.aibokey.keyboard.translation.TranslationRequest
import com.aibokey.keyboard.translation.TranslationResult
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TranslationControllerTest {

    /** Each call waits for the test to complete it, so responses can be delivered out of order. */
    private class ControlledRepository : TranslationRepository {
        val calls = mutableListOf<Pair<TranslationRequest, CompletableDeferred<TranslationResult>>>()
        override suspend fun translate(request: TranslationRequest): TranslationResult {
            val deferred = CompletableDeferred<TranslationResult>()
            calls += request to deferred
            return deferred.await()
        }
    }

    private val snapshot = SourceSnapshot(text = "hello", before = "hello", after = "", fromSelection = false)
    private fun request(text: String = "hello", mode: TranslationMode = TranslationMode.NATURAL) =
        TranslationRequest(text, "en", "si", mode)

    private fun translation(text: String, mode: TranslationMode = TranslationMode.NATURAL) = TranslationResult.Success(
        Translation(text, "en", "si", mode, null, uncertain = false, provider = "deepseek", requestId = "r"),
    )

    private fun TestScope.controller(repo: TranslationRepository) =
        TranslationController(repo, TestScope(UnconfinedTestDispatcher(testScheduler)))

    @Test
    fun `loading then ready`() = runTest {
        val repo = ControlledRepository()
        val controller = controller(repo)

        controller.translate(snapshot, request())
        assertTrue(controller.state.value is PanelState.Loading)

        repo.calls.single().second.complete(translation("ආයුබෝවන්"))
        val ready = controller.state.value as PanelState.Ready
        assertEquals("ආයුබෝවන්", ready.finalText)
        assertEquals(snapshot, ready.snapshot)
    }

    @Test
    fun `a stale response never replaces a newer request`() = runTest {
        val repo = ControlledRepository()
        val controller = controller(repo)

        controller.translate(snapshot, request("first"))
        controller.translate(snapshot, request("second"))
        // The second answer arrives first, then the old one.
        repo.calls[1].second.complete(translation("second-result"))
        repo.calls[0].second.complete(translation("first-result"))

        assertEquals("second-result", (controller.state.value as PanelState.Ready).finalText)
    }

    @Test
    fun `cancel drops the in-flight result`() = runTest {
        val repo = ControlledRepository()
        val controller = controller(repo)

        controller.translate(snapshot, request())
        controller.cancel()
        repo.calls.single().second.complete(translation("late"))

        assertEquals(PanelState.Hidden, controller.state.value)
    }

    @Test
    fun `failure exposes error and retry re-sends the same request`() = runTest {
        val repo = ControlledRepository()
        val controller = controller(repo)

        controller.translate(snapshot, request())
        repo.calls[0].second.complete(TranslationResult.Failure(TranslationError.Timeout))
        assertEquals(TranslationError.Timeout, (controller.state.value as PanelState.Failed).error)

        controller.retry()
        assertEquals(2, repo.calls.size)
        assertEquals(repo.calls[0].first, repo.calls[1].first)
        repo.calls[1].second.complete(translation("ok"))
        assertTrue(controller.state.value is PanelState.Ready)
    }

    @Test
    fun `switching mode re-translates and toggling back uses the session cache`() = runTest {
        val repo = ControlledRepository()
        val controller = controller(repo)

        controller.translate(snapshot, request())
        repo.calls[0].second.complete(translation("natural"))

        controller.switchMode(TranslationMode.DIRECT)
        assertEquals(TranslationMode.DIRECT, repo.calls[1].first.mode)
        repo.calls[1].second.complete(translation("direct", TranslationMode.DIRECT))
        assertEquals("direct", (controller.state.value as PanelState.Ready).finalText)

        controller.switchMode(TranslationMode.NATURAL)
        assertEquals(2, repo.calls.size)
        assertEquals("natural", (controller.state.value as PanelState.Ready).finalText)
    }

    @Test
    fun `ending the session forgets cached translations`() = runTest {
        val repo = ControlledRepository()
        val controller = controller(repo)

        controller.translate(snapshot, request())
        repo.calls[0].second.complete(translation("cached"))
        controller.endSession()
        assertEquals(PanelState.Hidden, controller.state.value)

        controller.translate(snapshot, request())
        assertEquals(2, repo.calls.size)
    }

    @Test
    fun `sensitive fields block translation entirely`() = runTest {
        val repo = ControlledRepository()
        val controller = controller(repo)

        controller.markSensitive()
        controller.translate(snapshot, request())

        assertEquals(PanelState.Sensitive, controller.state.value)
        assertTrue(repo.calls.isEmpty())
    }

    @Test
    fun `marking sensitive cancels an in-flight request`() = runTest {
        val repo = ControlledRepository()
        val controller = controller(repo)

        controller.translate(snapshot, request())
        controller.markSensitive()
        repo.calls.single().second.complete(translation("late"))

        assertEquals(PanelState.Sensitive, controller.state.value)
    }

    @Test
    fun `editing the preview is code point aware and never touches the original translation`() = runTest {
        val repo = ControlledRepository()
        val controller = controller(repo)
        controller.translate(snapshot, request())
        repo.calls[0].second.complete(translation("hi"))

        controller.appendToEdit("!")
        assertEquals("hi", (controller.state.value as PanelState.Ready).finalText)

        controller.startEditing()
        assertTrue(controller.isEditing)
        controller.appendToEdit(" 😀")
        assertEquals("hi 😀", (controller.state.value as PanelState.Ready).finalText)
        controller.backspaceEdit()
        assertEquals("hi ", (controller.state.value as PanelState.Ready).finalText)
        controller.stopEditing()
        assertFalse(controller.isEditing)

        val ready = controller.state.value as PanelState.Ready
        assertEquals("hi ", ready.finalText)
        assertEquals("hi", ready.translation.text)
    }

    @Test
    fun `backspace in the preview removes a flag or a joined emoji whole`() = runTest {
        val repo = ControlledRepository()
        val controller = controller(repo)
        controller.translate(snapshot, request())
        repo.calls[0].second.complete(translation("hi"))
        controller.startEditing()

        controller.appendToEdit("🇱🇰")
        controller.appendToEdit("❤️")
        assertEquals("hi🇱🇰❤️", (controller.state.value as PanelState.Ready).finalText)
        controller.backspaceEdit()
        assertEquals("hi🇱🇰", (controller.state.value as PanelState.Ready).finalText)
        controller.backspaceEdit()
        assertEquals("hi", (controller.state.value as PanelState.Ready).finalText)
    }

    @Test
    fun `backspace on an empty edit buffer is a no-op`() = runTest {
        val repo = ControlledRepository()
        val controller = controller(repo)
        controller.translate(snapshot, request())
        repo.calls[0].second.complete(translation("a"))
        controller.startEditing()
        controller.backspaceEdit()
        controller.backspaceEdit()
        assertEquals("", (controller.state.value as PanelState.Ready).finalText)
    }
}

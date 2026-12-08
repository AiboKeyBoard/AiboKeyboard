package com.aibokey.keyboard.auth

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.aibokey.keyboard.settings.SecretCipher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class TokenStoreTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private class FakeCipher : SecretCipher {
        override fun encrypt(plaintext: String): String = "enc:$plaintext"
        override fun decrypt(encoded: String): String? =
            if (encoded.startsWith("enc:")) encoded.removePrefix("enc:") else null
    }

    private fun TestScope.store() = TokenStore(
        PreferenceDataStoreFactory.create(scope = backgroundScope) {
            tmp.newFile("tokens.preferences_pb").also { it.delete() }
        },
        FakeCipher(),
    )

    @Test
    fun `tokens round trip encrypted`() = runTest {
        val store = store()
        store.save(AuthTokens("access-1", "refresh-1"))
        assertEquals("access-1", store.cachedAccessToken)

        store.hydrate()
        assertEquals(AuthTokens("access-1", "refresh-1"), store.current())
    }

    @Test
    fun `clear removes tokens`() = runTest {
        val store = store()
        store.save(AuthTokens("a", "r"))
        store.clear()
        assertNull(store.cachedAccessToken)
        assertNull(store.current())
    }
}

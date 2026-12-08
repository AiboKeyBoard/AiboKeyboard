package com.aibokey.keyboard.settings

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import java.security.KeyStore
import java.util.Base64

/** Runs against the device's real Android Keystore. */
@RunWith(AndroidJUnit4::class)
class KeystoreSecretCipherTest {

    private val cipher = KeystoreSecretCipher(ALIAS)

    @After
    fun deleteTestKeys() {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        listOf(ALIAS, OTHER_ALIAS).forEach { if (store.containsAlias(it)) store.deleteEntry(it) }
    }

    @Test
    fun secretRoundTripsAndIsNotStoredAsPlaintext() {
        val sealed = cipher.encrypt(SECRET)

        assertEquals(SECRET, cipher.decrypt(sealed))
        assertFalse(sealed.contains(SECRET))
        assertFalse(String(Base64.getDecoder().decode(sealed), Charsets.ISO_8859_1).contains(SECRET))
    }

    @Test
    fun sameSecretEncryptsDifferentlyEachTime() {
        val first = cipher.encrypt(SECRET)
        val second = cipher.encrypt(SECRET)

        assertNotEquals(first, second)
        assertEquals(SECRET, cipher.decrypt(first))
        assertEquals(SECRET, cipher.decrypt(second))
    }

    @Test
    fun aSecondInstanceWithTheSameAliasCanDecrypt() {
        val sealed = cipher.encrypt(SECRET)

        assertEquals(SECRET, KeystoreSecretCipher(ALIAS).decrypt(sealed))
    }

    @Test
    fun modifiedTruncatedOrForeignDataIsRejected() {
        val sealed = Base64.getDecoder().decode(cipher.encrypt(SECRET))
        val flipped = sealed.copyOf().also { it[it.size - 1] = (it[it.size - 1].toInt() xor 1).toByte() }

        assertNull(cipher.decrypt(Base64.getEncoder().encodeToString(flipped)))
        assertNull(cipher.decrypt(Base64.getEncoder().encodeToString(sealed.copyOf(8))))
        assertNull(cipher.decrypt(""))
        assertNull(cipher.decrypt("not base64 !!"))
        assertNull(cipher.decrypt(SECRET))
    }

    @Test
    fun dataEncryptedUnderAnotherKeyIsRejected() {
        val sealed = KeystoreSecretCipher(OTHER_ALIAS).encrypt(SECRET)

        assertNull(cipher.decrypt(sealed))
    }

    private companion object {
        const val ALIAS = "aibokey.test.secrets"
        const val OTHER_ALIAS = "aibokey.test.secrets.other"
        const val SECRET = "sk-test-0123456789abcdef"
    }
}

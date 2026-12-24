package app.aaru.data.session

import androidx.test.ext.junit.runners.AndroidJUnit4
import java.security.KeyStore
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

/** On a device, because the Keystore is the device's: `:core:data:connectedDebugAndroidTest`. */
@RunWith(AndroidJUnit4::class)
class KeystoreTokenCipherTest {
    private val alias = "aaru.session.test"
    private val cipher = KeystoreTokenCipher(alias)
    private val token = "secret-token".encodeToByteArray()

    @After
    fun forgetKey() {
        KeyStore.getInstance("AndroidKeyStore").run {
            load(null)
            deleteEntry(alias)
        }
    }

    @Test
    fun opensWhatItSealed() {
        val sealed = cipher.seal(token)
        assertArrayEquals(token, KeystoreTokenCipher(alias).open(sealed))
        assertFalse(sealed.decodeToString().contains("secret-token"))
        // A new nonce each time, so the same token never looks the same twice.
        assertFalse(sealed.contentEquals(cipher.seal(token)))
    }

    @Test
    fun aChangedOrForeignTokenIsNoToken() {
        val sealed = cipher.seal(token)
        val changed = sealed.copyOf().also { it[it.lastIndex] = (it.last() + 1).toByte() }
        assertNull(cipher.open(changed))
        assertNull(cipher.open(ByteArray(4)))
        forgetKey()
        assertNull(cipher.open(sealed))
        cipher.seal(token)
        assertNull(cipher.open(sealed))
    }
}
